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

internal class MusicFileDownloader(
    private val client: OkHttpClient,
    private val videoUserAgent: String? = null
) {
    companion object {
        private const val CHUNK_SIZE = 1_000_000L
        private const val MAX_CONCURRENT_CHUNKS = 4
    }

    private val userAgentHeaders: (Request.Builder) -> Request.Builder = { builder ->
        if (videoUserAgent != null) builder.addHeader("User-Agent", videoUserAgent)
        else builder
            .addHeader("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/115.0.0.0 Safari/537.36")
            .addHeader("Origin", "https://music.youtube.com")
            .addHeader("Referer", "https://music.youtube.com/")
    }

    suspend fun descargar(
        url: String,
        file: File,
        onProgress: ((Long, Long) -> Unit)? = null
    ): Boolean = try {
        descargarPorChunks(url, file, onProgress)
    } catch (e: IOException) {
        currentCoroutineContext().ensureActive()
        onProgress?.invoke(0, -1)
        descargarSimple(url, file, onProgress)
    }

    // El worker ya trabaja en IO. Al cancelar, interrumpimos también la lectura del socket.
    private suspend fun <T> readResponse(request: Request, read: (Response) -> T): T =
        suspendCancellableCoroutine { continuation ->
            val call = client.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            continuation.resumeWith(runCatching { call.execute().use(read) })
        }

    private suspend fun descargarPorChunks(
        audioUrl: String, file: File, onProgress: ((Long, Long) -> Unit)?
    ): Boolean {
        val probeRequest = userAgentHeaders(
            Request.Builder().url(audioUrl).addHeader("Range", "bytes=0-0")
        ).build()

        var wholeFile = false
        val totalLength = readResponse(probeRequest) { probeResponse ->
            if (probeResponse.code == 200) {
                wholeFile = guardarCompleto(probeResponse, file, onProgress)
                return@readResponse null
            }
            val range = probeResponse.header("Content-Range")
            val total = range?.substringAfterLast('/')?.toLongOrNull()
            if (probeResponse.code != 206 || total == null || total <= 0 || range != "bytes 0-0/$total") {
                throw IOException("El servidor no confirmó el tamaño del archivo")
            }
            total
        } ?: return wholeFile
        val received = AtomicLong()
        onProgress?.invoke(0, totalLength)

        RandomAccessFile(file, "rw").use { raf -> raf.setLength(totalLength) }

        // También para videos largos se mantienen como máximo cuatro fragmentos en memoria.
        val nextOffset = AtomicLong()
        RandomAccessFile(file, "rw").use { raf ->
            coroutineScope {
                List(MAX_CONCURRENT_CHUNKS) {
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
        audioUrl: String, range: LongRange, totalLength: Long, raf: RandomAccessFile, received: (Int) -> Unit
    ) {
        val request = userAgentHeaders(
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

    private suspend fun descargarSimple(audioUrl: String, file: File, onProgress: ((Long, Long) -> Unit)?): Boolean {
        val request = userAgentHeaders(Request.Builder().url(audioUrl)).build()
        return readResponse(request) { guardarCompleto(it, file, onProgress) }
    }

    private fun guardarCompleto(response: Response, file: File, onProgress: ((Long, Long) -> Unit)?): Boolean {
        val body = response.body ?: return false
        if (response.code != 200 || response.header("Content-Range") != null) return false
        val input = body.byteStream()
        var written = 0L
        FileOutputStream(file).use { output ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                output.write(buffer, 0, count)
                written += count
                onProgress?.invoke(written, body.contentLength())
            }
        }
        return written > 0 && (body.contentLength() < 0 || written == body.contentLength())
    }
}
