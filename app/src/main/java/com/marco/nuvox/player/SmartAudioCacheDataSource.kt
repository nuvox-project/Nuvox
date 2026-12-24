package com.marco.nuvox.player

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.PlaceholderDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSink
import androidx.media3.datasource.cache.CacheDataSource
import com.marco.nuvox.data.AppSettings
import com.marco.nuvox.util.PlatformLog
import java.io.EOFException
import java.io.IOException
import java.net.HttpURLConnection

/**
 * Envuelve [HttpDataSource] para pedir bloques acotados HTTP Range de 1 MB a
 * `googlevideo.com/videoplayback` (evitando el límite de ~50 KB/s en lecturas
 * sin rango final) y alinear el User-Agent con el cliente (`c=`) de la URL firmada.
 */
@OptIn(UnstableApi::class)
internal class PlaybackChunkedHttpDataSource(
    private val upstream: HttpDataSource
) : DataSource by upstream {
    private var request: DataSpec? = null
    private var consumed = 0L
    private var remaining = UNKNOWN
    private var chunkRemaining = 0L

    override fun open(dataSpec: DataSpec): Long {
        val urlString = dataSpec.uri.toString()
        val matchedUa = userAgentForStreamUrl(urlString)
        upstream.setRequestProperty("User-Agent", matchedUa)

        val host = dataSpec.uri.host.orEmpty()
        if (dataSpec.httpMethod != DataSpec.HTTP_METHOD_GET ||
            !(host.equals("googlevideo.com", true) || host.endsWith(".googlevideo.com", true)) ||
            dataSpec.uri.path != "/videoplayback"
        ) {
            return upstream.open(dataSpec)
        }

        request = dataSpec.buildUpon()
            .setFlags(dataSpec.flags and DataSpec.FLAG_ALLOW_GZIP.inv())
            .build()
        consumed = 0L
        remaining = dataSpec.length
        openChunk()
        return if (dataSpec.length == UNKNOWN) remaining else dataSpec.length
    }

    private fun openChunk() {
        val spec = checkNotNull(request)
        val size = if (remaining == UNKNOWN) CHUNK_SIZE else minOf(CHUNK_SIZE, remaining)
        val chunk = spec.subrange(consumed, size)
        upstream.open(chunk)
        when (upstream.responseCode) {
            416 -> {
                remaining = 0L
                chunkRemaining = 0L
            }
            HttpURLConnection.HTTP_PARTIAL -> {
                val header = upstream.responseHeaders["Content-Range"]?.firstOrNull().orEmpty()
                val range = CONTENT_RANGE.matchEntire(header)
                val first = range?.groupValues?.get(1)?.toLongOrNull()
                val last = range?.groupValues?.get(2)?.toLongOrNull()
                val total = range?.groupValues?.get(3)?.toLongOrNull()
                if (first != chunk.position || last == null || last < first || last - first >= size ||
                    (total != null && last >= total)
                ) {
                    throw IOException("Content-Range inválido para bloque de audio")
                }
                chunkRemaining = last - first + 1L
                if (total != null) {
                    val available = total - first
                    remaining = if (remaining == UNKNOWN) available else minOf(available, remaining)
                }
            }
            else -> {
                upstream.close()
                request = null
                remaining = upstream.open(spec.subrange(consumed))
            }
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (request == null) return upstream.read(buffer, offset, length)
        if (remaining == 0L) return C.RESULT_END_OF_INPUT
        if (chunkRemaining == 0L) {
            upstream.close()
            openChunk()
            if (request == null) return upstream.read(buffer, offset, length)
            if (remaining == 0L) return C.RESULT_END_OF_INPUT
        }
        val count = upstream.read(buffer, offset, minOf(length.toLong(), chunkRemaining).toInt())
        if (count == C.RESULT_END_OF_INPUT) throw EOFException("Bloque HTTP de audio incompleto")
        consumed += count
        chunkRemaining -= count
        if (remaining != UNKNOWN) remaining -= count
        return count
    }

    override fun close() {
        request = null
        consumed = 0L
        remaining = UNKNOWN
        chunkRemaining = 0L
        upstream.close()
    }

    companion object {
        private const val CHUNK_SIZE = 1024L * 1024L
        private const val UNKNOWN = C.LENGTH_UNSET.toLong()
        private val CONTENT_RANGE = Regex("""bytes (\d+)-(\d+)/(\d+|\*)""", RegexOption.IGNORE_CASE)
        private val CLIENT_PARAM_REGEX = Regex("[?&]c=([^&]+)")
        private const val DEFAULT_WEB_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"

        internal fun userAgentForStreamUrl(url: String): String {
            return when (CLIENT_PARAM_REGEX.find(url)?.groupValues?.getOrNull(1)?.uppercase()) {
                "ANDROID_VR" ->
                    "com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip"
                "IOS" ->
                    "com.google.ios.youtube/19.45.4 (iPhone16,2; U; CPU iOS 18_1_0 like Mac OS X;)"
                "ANDROID_CREATOR" ->
                    "com.google.android.apps.youtube.creator/24.30.100 (Linux; U; Android 14; es_AR) gzip"
                "ANDROID", "ANDROID_TESTSUITE" ->
                    "com.google.android.youtube/19.45.38 (Linux; U; Android 14) gzip"
                else -> DEFAULT_WEB_UA
            }
        }
    }
}

/**
 * DataSource inteligente para reproducción de audio en Nuvox:
 *  1. Archivos locales (`content://`) o descargas manuales (`file://`) se leen directo
 *     sin duplicar espacio en la caché temporal.
 *  2. Si una pista online ya está 100 % en [AudioDiskCache], la sirve directo desde disco
 *     sin consultar la red ni extraer URL (arranque instantáneo < 5 ms, incluso sin conexión).
 *  3. En aciertos parciales o pistas nuevas, resuelve la URL, valida compatibilidad de `itag`
 *     y almacena progresivamente en [SimpleCache] respetando Modo Incógnito y el límite en MB.
 */
@OptIn(UnstableApi::class)
internal class SmartAudioCacheDataSource(
    private val appContext: Context,
    private val cache: Cache,
    private val directDataSource: DataSource,
    private val cacheReadOnlyDataSource: DataSource,
    private val cacheReadWriteDataSource: DataSource
) : DataSource {

    private var activeDelegate: DataSource? = null
    // Mantener la misma representación en todas las lecturas y seeks del extractor.
    private var previewOriginalUri: Uri? = null
    private var previewStreamUri: Uri? = null

    override fun addTransferListener(transferListener: TransferListener) {
        directDataSource.addTransferListener(transferListener)
        cacheReadOnlyDataSource.addTransferListener(transferListener)
        cacheReadWriteDataSource.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        val uri = dataSpec.uri
        if (uri.scheme != PlaybackQueue.NUVOX_URI_SCHEME || uri.authority != PlaybackQueue.NUVOX_RESOLVE_AUTHORITY) {
            activeDelegate = directDataSource
            return directDataSource.open(dataSpec)
        }

        val videoId = uri.lastPathSegment
            ?: throw IOException("URI de Nuvox sin videoId: $uri")

        // 1. Descarga manual o archivo del dispositivo: abrir directo sin duplicar en caché
        PlaybackQueue.findDownloadedOrDeviceUri(appContext, videoId)?.let { localUri ->
            activeDelegate = directDataSource
            return directDataSource.open(dataSpec.buildUpon().setUri(localUri).build())
        }

        val fresh = previewOriginalUri != uri
        if (fresh) {
            previewOriginalUri = uri
            previewStreamUri = if (dataSpec.position == 0L) PreviewFlacSource.resolve(appContext, uri) else null
        }
        previewStreamUri?.let { stream ->
            try {
                val length = directDataSource.open(dataSpec.buildUpon().setUri(stream).build())
                activeDelegate = directDataSource
                PreviewFlacSource.report(uri, "Fuente de audio: Jamendo")
                return length
            } catch (error: IOException) {
                runCatching { directDataSource.close() }
                if (!fresh) throw error
                previewStreamUri = null
                PreviewFlacSource.report(uri, "No se pudo iniciar el stream FLAC de Jamendo.")
            }
        }

        val quality = PlaybackQueue.currentStreamingQuality(appContext)
        val cacheKey = AudioDiskCache.buildCacheKey(videoId, quality)
        val maxMb = AppSettings.audioCacheMaxMb

        // 2. Acierto completo en disco: lectura instantánea sin extracción de URL ni consumo de red
        if (maxMb > 0 && AudioDiskCache.isCompletelyCached(cache, cacheKey)) {
            PlatformLog.d("NuvoxAudioCache", "HIT completo en disco para $videoId ($quality) — 0 red")
            activeDelegate = cacheReadOnlyDataSource
            return cacheReadOnlyDataSource.open(dataSpec.buildUpon().setKey(cacheKey).build())
        }

        // 3. Resolución online + almacenamiento progresivo en caché
        val resolvedUri = PlaybackQueue.resolveRemoteStreamUri(videoId, quality)
        val cacheAllowed = maxMb > 0 &&
            !AppSettings.incognitoMode &&
            !AudioDiskCache.isLiveStreamUrl(resolvedUri.toString())

        return if (cacheAllowed) {
            AudioDiskCache.preparePartialCacheForItag(
                cache = cache,
                cacheKey = cacheKey,
                itag = AudioDiskCache.extractItag(resolvedUri.toString())
            )
            activeDelegate = cacheReadWriteDataSource
            cacheReadWriteDataSource.open(
                dataSpec.buildUpon()
                    .setUri(resolvedUri)
                    .setKey(cacheKey)
                    .build()
            )
        } else {
            activeDelegate = directDataSource
            directDataSource.open(dataSpec.buildUpon().setUri(resolvedUri).build())
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
        (activeDelegate ?: throw IOException("DataSource no abierto")).read(buffer, offset, length)

    override fun getUri(): Uri? = activeDelegate?.uri

    override fun getResponseHeaders(): Map<String, List<String>> =
        activeDelegate?.responseHeaders ?: emptyMap()

    override fun close() {
        val delegate = activeDelegate
        activeDelegate = null
        delegate?.close()
    }

    class Factory(
        context: Context
    ) : DataSource.Factory {
        private val appContext = context.applicationContext
        private val cache by lazy { AudioDiskCache.getOrCreate(appContext) }

        private val httpFactory = DefaultHttpDataSource.Factory()
            .setConnectTimeoutMs(12_000)
            .setReadTimeoutMs(15_000)
            .setAllowCrossProtocolRedirects(true)

        private val chunkedHttpFactory = DataSource.Factory {
            PlaybackChunkedHttpDataSource(httpFactory.createDataSource())
        }

        private val directFactory = DefaultDataSource.Factory(appContext, chunkedHttpFactory)

        private val readOnlyFactory by lazy {
            CacheDataSource.Factory()
                .setCache(cache)
                .setUpstreamDataSourceFactory(PlaceholderDataSource.FACTORY)
                .setCacheWriteDataSinkFactory(null)
        }

        private val readWriteFactory by lazy {
            CacheDataSource.Factory()
                .setCache(cache)
                .setUpstreamDataSourceFactory(directFactory)
                .setCacheWriteDataSinkFactory(
                    CacheDataSink.Factory()
                        .setCache(cache)
                        .setFragmentSize(5L * 1024L * 1024L)
                )
                .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        }

        override fun createDataSource(): DataSource = SmartAudioCacheDataSource(
            appContext = appContext,
            cache = cache,
            directDataSource = directFactory.createDataSource(),
            cacheReadOnlyDataSource = readOnlyFactory.createDataSource(),
            cacheReadWriteDataSource = readWriteFactory.createDataSource()
        )
    }
}
