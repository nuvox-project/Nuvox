package com.marco.nuvox.player

import android.content.Context
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheEvictor
import androidx.media3.datasource.cache.CacheSpan
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.cache.ContentMetadataMutations
import androidx.media3.datasource.cache.SimpleCache
import com.marco.nuvox.data.AppSettings
import com.marco.nuvox.data.CacheTools
import com.marco.nuvox.util.PlatformLog
import java.io.File
import java.util.TreeSet

/**
 * Evictor LRU con tope modificable en caliente para que cambiar el límite
 * de caché en Ajustes (ej. 512 MB -> 128 MB o Desactivada) recorte espacio
 * inmediatamente sin reiniciar el proceso.
 */
@OptIn(UnstableApi::class)
internal class ConfigurableLruCacheEvictor(
    initialMaxBytes: Long
) : CacheEvictor {
    @Volatile
    var maxBytes: Long = initialMaxBytes.coerceAtLeast(0L)
        private set

    private val leastRecentlyUsed = TreeSet<CacheSpan>(::compareSpansLru)
    private var currentSize: Long = 0L

    override fun requiresCacheSpanTouches(): Boolean = true

    override fun onCacheInitialized() = Unit

    @Synchronized
    override fun onStartFile(cache: Cache, key: String, position: Long, length: Long) {
        if (length != C.LENGTH_UNSET.toLong()) {
            evictCache(cache, length)
        }
    }

    @Synchronized
    override fun onSpanAdded(cache: Cache, span: CacheSpan) {
        leastRecentlyUsed.add(span)
        currentSize += span.length
        evictCache(cache, 0L)
    }

    @Synchronized
    override fun onSpanRemoved(cache: Cache, span: CacheSpan) {
        leastRecentlyUsed.remove(span)
        currentSize = (currentSize - span.length).coerceAtLeast(0L)
    }

    @Synchronized
    override fun onSpanTouched(cache: Cache, oldSpan: CacheSpan, newSpan: CacheSpan) {
        onSpanRemoved(cache, oldSpan)
        onSpanAdded(cache, newSpan)
    }

    @Synchronized
    fun updateMaxBytes(newMaxBytes: Long, cache: Cache?) {
        maxBytes = newMaxBytes.coerceAtLeast(0L)
        if (cache != null) {
            evictCache(cache, 0L)
        }
    }

    private fun evictCache(cache: Cache, requiredSpace: Long) {
        val targetMax = maxBytes
        while (currentSize + requiredSpace > targetMax && leastRecentlyUsed.isNotEmpty()) {
            val oldest = leastRecentlyUsed.first()
            if (!runCatching { cache.removeSpan(oldest) }.isSuccess) {
                leastRecentlyUsed.remove(oldest)
            }
        }
    }

    companion object {
        internal fun compareSpansLru(lhs: CacheSpan, rhs: CacheSpan): Int {
            val delta = lhs.lastTouchTimestamp - rhs.lastTouchTimestamp
            return when {
                delta == 0L -> lhs.compareTo(rhs)
                lhs.lastTouchTimestamp < rhs.lastTouchTimestamp -> -1
                else -> 1
            }
        }
    }
}

/**
 * Caché persistente en disco para streams de audio de Nuvox Android (Media3 SimpleCache).
 *
 * - Singleton por proceso (requisito estricto de SimpleCache sobre la carpeta).
 * - Clave estable por `videoId + AudioQuality` para reutilizar canciones completas
 *   sin volver a invocar NewPipe/Innertube ni gastar datos aunque venza la URL firmada.
 * - Verificación de `itag` en aciertos parciales para no mezclar contenedores distintos.
 */
@OptIn(UnstableApi::class)
object AudioDiskCache {
    private const val TAG = "NuvoxAudioCache"
    private const val CACHE_DIR_NAME = "audio_stream_cache"
    private const val META_ITAG = "nuvox_itag"
    private const val MB_BYTES = 1024L * 1024L

    private val ITAG_REGEX = Regex("[?&]itag=([^&]+)")

    private val initLock = Any()

    @Volatile
    private var simpleCache: SimpleCache? = null

    @Volatile
    private var evictor: ConfigurableLruCacheEvictor? = null

    internal fun buildCacheKey(videoId: String, quality: AudioQuality): String =
        "nuvox-audio:$videoId:${quality.name}"

    internal fun extractItag(url: String): String? =
        ITAG_REGEX.find(url)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }

    internal fun isLiveStreamUrl(url: String): Boolean {
        val lower = url.lowercase()
        return lower.contains(".m3u8") ||
            lower.contains(".mpd") ||
            lower.contains("/manifest/hls") ||
            lower.contains("/manifest/dash")
    }

    fun getOrCreate(context: Context): SimpleCache {
        simpleCache?.let { return it }
        synchronized(initLock) {
            simpleCache?.let { return it }
            val appCtx = context.applicationContext
            val dir = File(appCtx.cacheDir, CACHE_DIR_NAME).apply { mkdirs() }
            val maxBytes = AppSettings.audioCacheMaxMb.coerceAtLeast(0).toLong() * MB_BYTES
            val lruEvictor = ConfigurableLruCacheEvictor(maxBytes)
            val created = SimpleCache(dir, lruEvictor, StandaloneDatabaseProvider(appCtx))
            evictor = lruEvictor
            simpleCache = created
            CacheTools.register(created, dir)
            PlatformLog.d(TAG, "SimpleCache inicializada en ${dir.absolutePath} (límite=${AppSettings.audioCacheMaxMb} MB)")
            return created
        }
    }

    fun updateMaxSizeMb(megabytes: Int) {
        val clampedMb = megabytes.coerceAtLeast(0)
        val cache = simpleCache
        val activeEvictor = evictor
        if (activeEvictor != null) {
            activeEvictor.updateMaxBytes(clampedMb.toLong() * MB_BYTES, cache)
            if (clampedMb == 0 && cache != null) {
                cache.keys.toList().forEach { key ->
                    runCatching { cache.removeResource(key) }
                }
            }
        }
    }

    fun usedBytes(context: Context): Long =
        runCatching { getOrCreate(context).cacheSpace }.getOrDefault(0L)

    fun isCompletelyCached(cache: Cache, cacheKey: String): Boolean {
        val metadata = cache.getContentMetadata(cacheKey)
        val totalLength = ContentMetadata.getContentLength(metadata)
        return totalLength > 0L && cache.isCached(cacheKey, 0L, totalLength)
    }

    /**
     * Si existe una entrada parcial de una sesión anterior con un `itag` distinto
     * (ej. antes WebM 251 y ahora M4A 140), descarta el tramo incompatible antes de
     * continuar descargando para evitar corrupción del contenedor.
     */
    fun preparePartialCacheForItag(cache: Cache, cacheKey: String, itag: String?) {
        if (itag.isNullOrBlank()) return
        val cachedBytes = cache.getCachedBytes(cacheKey, 0L, C.LENGTH_UNSET.toLong())
        val storedItag = cache.getContentMetadata(cacheKey).get(META_ITAG, null as String?)
        if (cachedBytes > 0L && storedItag != null && storedItag != itag) {
            PlatformLog.w(TAG, "itag cambió ($storedItag -> $itag) en caché parcial de $cacheKey; limpiando tramo previo")
            runCatching { cache.removeResource(cacheKey) }
        }
        if (storedItag != itag) {
            runCatching {
                cache.applyContentMetadataMutations(
                    cacheKey,
                    ContentMetadataMutations().set(META_ITAG, itag)
                )
            }
        }
    }

    fun evictVideo(videoId: String) {
        if (videoId.isBlank()) return
        val cache = simpleCache ?: return
        AudioQuality.entries.forEach { q ->
            val key = buildCacheKey(videoId, q)
            runCatching { cache.removeResource(key) }
        }
    }
}
