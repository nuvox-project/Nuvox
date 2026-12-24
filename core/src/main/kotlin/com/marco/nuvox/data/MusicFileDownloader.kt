package com.marco.nuvox.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.util.concurrent.atomic.AtomicLong

/**
 * Descargador paralelo por bloques HTTP Range (evita el estrangulamiento ~50 KB/s
 * de googlevideo.com en conexiones GET abiertas sin rango acotado).
 * Compartido entre Nuvox Android (:app) y Nuvox Tube (:app-tube).
 */
class MusicFileDownloader(
    private val client: OkHttpClient,
    private val videoUserAgent: String? = null
) {
    companion object {
        private const val CHUNK_SIZE = 512L * 1024L
        private const val MAX_CONCURRENT_CHUNKS = 6
        private val CLIENT_PARAM_REGEX = Regex("[?&]c=([^&]+)")
    }

    private fun applyHeaders(url: String, builder: Request.Builder): Request.Builder {
        if (videoUserAgent != null) {
            return builder.addHeader("User-Agent", videoUserAgent)
        }
        val clientName = CLIENT_PARAM_REGEX.find(url)?.groupValues?.getOrNull(1)?.uppercase()
        return when (clientName) {
            "ANDROID_VR" -> builder.addHeader(
                "User-Agent",
                "com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip"
            )
            "IOS" -> builder.addHeader(
                "User-Agent",
                "com.google.ios.youtube/19.45.4 (iPhone16,2; U; CPU iOS 18_1_0 like Mac OS X;)"
            )
            "ANDROID_CREATOR" -> builder.addHeader(
                "User-Agent",
                "com.google.android.apps.youtube.creator/24.30.100 (Linux; U; Android 14; es_AR) gzip"
            )
            "ANDROID", "ANDROID_TESTSUITE" -> builder.addHeader(
                "User-Agent",
                "com.google.android.youtube/19.45.38 (Linux; U; Android 14) gzip"
            )
            else -> builder
                .addHeader(
                    "User-Agent",
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
                )
                .addHeader("Origin", "https://music.youtube.com")
                .addHeader("Referer", "https://music.youtube.com/")
        }
    }

    suspend fun descargar(
        url: String,
        file: File,
        onProgress: ((Long, Long) -> Unit)? = null
    ): Boolean = descargar(url, file, Long.MAX_VALUE, onProgress)

    suspend fun descargar(
        url: String,
        file: File,
        maxBytes: Long,
        onProgress: ((Long, Long) -> Unit)? = null
    ): Boolean = try {
        descargarPorChunks(url, file, maxBytes, onProgress)
    } catch (e: DownloadTooLargeException) {
        throw e
    } catch (e: IOException) {
        currentCoroutineContext().ensureActive()
        onProgress?.invoke(0, -1)
        descargarSimple(url, file, maxBytes, onProgress)
    }

    private class DownloadTooLargeException(message: String) : IOException(message)

    // Al cancelar la corrutina, interrumpimos también el socket activo de OkHttp.
    private suspend fun <T> readResponse(request: Request, read: (Response) -> T): T =
        suspendCancellableCoroutine { continuation ->
            val call = client.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            continuation.resumeWith(runCatching { call.execute().use(read) })
        }

    private suspend fun descargarPorChunks(
        audioUrl: String,
        file: File,
        maxBytes: Long,
        onProgress: ((Long, Long) -> Unit)?
    ): Boolean {
        val probeRequest = applyHeaders(
            audioUrl,
            Request.Builder().url(audioUrl).addHeader("Range", "bytes=0-0")
        ).build()

        var wholeFile = false
        val totalLength = readResponse(probeRequest) { probeResponse ->
            if (probeResponse.code == 200) {
                wholeFile = guardarCompleto(probeResponse, file, maxBytes, onProgress)
                return@readResponse null
            }
            val range = probeResponse.header("Content-Range")
            val total = range?.substringAfterLast('/')?.toLongOrNull()
            if (probeResponse.code != 206 || total == null || total <= 0 || range != "bytes 0-0/$total") {
                throw IOException("El servidor no confirmó el tamaño del archivo")
            }
            if (total > maxBytes) {
                throw DownloadTooLargeException("Descarga demasiado grande ($total bytes > $maxBytes)")
            }
            total
        } ?: return wholeFile

        val received = AtomicLong()
        onProgress?.invoke(0, totalLength)

        RandomAccessFile(file, "rw").use { raf -> raf.setLength(totalLength) }

        val workerCount = minOf(
            MAX_CONCURRENT_CHUNKS.toLong(),
            ((totalLength + CHUNK_SIZE - 1) / CHUNK_SIZE).coerceAtLeast(1L)
        ).toInt()

        val nextOffset = AtomicLong()
        RandomAccessFile(file, "rw").use { raf ->
            coroutineScope {
                List(workerCount) {
                    async(Dispatchers.IO) {
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val start = nextOffset.getAndAdd(CHUNK_SIZE)
                            if (start >= totalLength) break
                            val end = minOf(start + CHUNK_SIZE, totalLength) - 1
                            descargarChunk(audioUrl, start..end, totalLength, raf) { count ->
                                onProgress?.invoke(received.addAndGet(count.toLong()), totalLength)
                            }
                        }
                    }
                }.awaitAll()
            }
        }
        return true
    }

    private suspend fun descargarChunk(
        audioUrl: String,
        range: LongRange,
        totalLength: Long,
        raf: RandomAccessFile,
        received: (Int) -> Unit
    ) {
        val request = applyHeaders(
            audioUrl,
            Request.Builder().url(audioUrl).addHeader("Range", "bytes=${range.first}-${range.last}")
        ).build()

        readResponse(request) { response ->
            val expectedRange = "bytes ${range.first}-${range.last}/$totalLength"
            if (response.code != 206 || response.header("Content-Range") != expectedRange) {
                throw IOException("Respuesta incorrecta para el rango $range")
            }
            val bytes = ByteArray((range.last - range.first + 1).toInt())
            val body = response.body ?: throw IOException("Fragmento vacío")
            body.byteStream().use { input ->
                var offset = 0
                while (offset < bytes.size) {
                    val count = input.read(bytes, offset, bytes.size - offset)
                    if (count < 0) throw IOException("Fragmento incompleto")
                    offset += count
                    received(count)
                }
                if (input.read() != -1) throw IOException("Fragmento demasiado largo")
            }
            synchronized(raf) {
                raf.seek(range.first)
                raf.write(bytes)
            }
        }
    }

    private suspend fun descargarSimple(
        audioUrl: String,
        file: File,
        maxBytes: Long,
        onProgress: ((Long, Long) -> Unit)?
    ): Boolean {
        val request = applyHeaders(audioUrl, Request.Builder().url(audioUrl)).build()
        return readResponse(request) { guardarCompleto(it, file, maxBytes, onProgress) }
    }

    private fun guardarCompleto(
        response: Response,
        file: File,
        maxBytes: Long,
        onProgress: ((Long, Long) -> Unit)?
    ): Boolean {
        val body = response.body ?: return false
        if (response.code != 200 || response.header("Content-Range") != null) return false
        val declaredLength = body.contentLength()
        if (declaredLength > maxBytes) {
            throw DownloadTooLargeException("Descarga demasiado grande ($declaredLength bytes > $maxBytes)")
        }
        val input = body.byteStream()
        var written = 0L
        FileOutputStream(file).use { output ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                written += count
                if (written > maxBytes) {
                    throw DownloadTooLargeException("Descarga excedió el límite de $maxBytes bytes")
                }
                output.write(buffer, 0, count)
                onProgress?.invoke(written, declaredLength)
            }
        }
        return written > 0 && (declaredLength < 0 || written == declaredLength)
    }
}
