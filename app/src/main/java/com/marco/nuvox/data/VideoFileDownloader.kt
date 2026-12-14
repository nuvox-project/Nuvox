package com.marco.nuvox.data

import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Build
import android.os.Environment
import android.os.SystemClock
import android.provider.MediaStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

internal class VideoDownloadException(message: String) : IOException(message)

internal const val VIDEO_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"

private val transfer = MusicFileDownloader(
    OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build(),
    videoUserAgent = VIDEO_USER_AGENT
)

internal suspend fun downloadVideoFile(
    context: Context,
    song: SearchResult,
    preferredHeight: Int,
    progress: (String, Long, Long) -> Unit
) = withContext(Dispatchers.IO) {
    val sources = withTimeoutOrNull(45_000L) {
        YTMusicApi.getVideoSources(song.videoId, maxHeight = preferredHeight)
            ?: throw VideoDownloadException("No hay una fuente de video disponible.")
    } ?: throw VideoDownloadException("Se agotó el tiempo al buscar el video.")
    if (sources.isLive) throw VideoDownloadException("No se pueden descargar transmisiones en vivo.")

    val dir = File(context.filesDir, "downloads").apply { mkdirs() }
    val safeTitle = song.title.replace(Regex("[^a-zA-Z0-9._ -]"), "_").take(50).trim()
    val target = File(dir, "${song.videoId}_${safeTitle}.mp4")
    val output = File.createTempFile("nuvox-video-", ".part", dir)
    try {
        val videoUrl = sources.videoOnlyUrl
        val audioUrl = sources.audioUrl
        val progressive = sources.progressiveUrl
        var ready = false
        if (!videoUrl.isNullOrBlank() && !audioUrl.isNullOrBlank()) {
            val video = File.createTempFile("nuvox-image-", ".part", dir)
            var audio: File? = null
            try {
                val track = File.createTempFile("nuvox-sound-", ".part", dir)
                audio = track
                downloadTrack(videoUrl, video, "Descargando video", progress)
                downloadTrack(audioUrl, track, "Descargando audio", progress)
                progress("Uniendo video y audio", 0, -1)
                ready = muxVideoAndAudio(video, track, output) && hasBothTracks(output)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (progressive.isNullOrBlank()) throw error
            } finally {
                video.delete()
                audio?.delete()
            }
        }
        if (!ready) {
            if (progressive.isNullOrBlank()) throw VideoDownloadException("No hay un MP4 compatible con audio.")
            downloadTrack(progressive, output, "Descargando video con audio", progress)
            if (!hasBothTracks(output)) throw VideoDownloadException("El archivo no contiene imagen y sonido.")
        }

        currentCoroutineContext().ensureActive()
        progress("Guardando video", 0, -1)
        if (!output.renameTo(target)) throw VideoDownloadException("No se pudo guardar el MP4. Revisá el espacio disponible.")
        DownloadsStore.addDownload(
            context,
            DownloadedSong(
                videoId = song.videoId,
                title = song.title,
                artist = song.artist,
                thumbnail = song.thumbnail,
                localPath = target.absolutePath,
                downloadedAt = System.currentTimeMillis(),
                isVideo = true
            )
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            publishVideo(context, target, "${safeTitle}_${song.artist}.mp4")
        }
    } finally {
        output.delete()
    }
}

private suspend fun downloadTrack(
    url: String, file: File, stage: String, progress: (String, Long, Long) -> Unit
) = coroutineScope {
    progress(stage, 0, -1)
    val lastByte = AtomicLong(SystemClock.elapsedRealtime())
    val watchdog = launch {
        while (true) {
            delay(2_000)
            if (SystemClock.elapsedRealtime() - lastByte.get() >= 30_000L) {
                throw VideoDownloadException("La transferencia lleva 30 segundos sin recibir datos.")
            }
        }
    }
    try {
        val complete = transfer.descargar(url, file) { bytes, total ->
            if (bytes > 0) lastByte.set(SystemClock.elapsedRealtime())
            progress(stage, bytes, total)
        }
        if (!complete) throw VideoDownloadException("El servidor no entregó la pista completa.")
    } finally {
        watchdog.cancel()
    }
}

private fun hasBothTracks(file: File): Boolean {
    val extractor = MediaExtractor()
    return try {
        extractor.setDataSource(file.absolutePath)
        listOf("video/", "audio/").all { prefix ->
            val index = findMediaTrack(extractor, prefix)?.first ?: return false
            extractor.selectTrack(index)
            extractor.seekTo(0L, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            val hasSamples = extractor.sampleTrackIndex == index
            extractor.unselectTrack(index)
            hasSamples
        }
    } finally {
        extractor.release()
    }
}

@androidx.annotation.RequiresApi(Build.VERSION_CODES.Q)
private fun publishVideo(context: Context, file: File, name: String) {
    val resolver = context.contentResolver
    try {
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, name)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/Nuvox")
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return
        var published = false
        try {
            resolver.openOutputStream(uri)?.use { output ->
                file.inputStream().use { it.copyTo(output) }
            } ?: return
            val ready = ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }
            published = resolver.update(uri, ready, null, null) > 0
        } finally {
            if (!published) resolver.delete(uri, null, null)
        }
    } catch (_: IOException) {
        // El MP4 ya quedó registrado en Descargas de Nuvox.
    } catch (_: RuntimeException) {
        // La galería puede rechazar la copia pública.
    }
}

private suspend fun muxVideoAndAudio(videoFile: File, audioFile: File, outputFile: File): Boolean {
    val videoExtractor = MediaExtractor()
    val audioExtractor = MediaExtractor()
    var muxer: MediaMuxer? = null
    var muxerStarted = false
    try {
        videoExtractor.setDataSource(videoFile.absolutePath)
        audioExtractor.setDataSource(audioFile.absolutePath)
        val videoTrack = findMediaTrack(videoExtractor, "video/") ?: return false
        val audioTrack = findMediaTrack(audioExtractor, "audio/") ?: return false
        val (videoTrackIndex, videoFormat) = videoTrack
        val (audioTrackIndex, audioFormat) = audioTrack

        videoExtractor.selectTrack(videoTrackIndex)
        audioExtractor.selectTrack(audioTrackIndex)
        val videoBuffer = createMuxBuffer(videoFormat)
        val audioBuffer = createMuxBuffer(audioFormat)

        val activeMuxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        muxer = activeMuxer
        val outputVideoTrack = activeMuxer.addTrack(videoFormat)
        val outputAudioTrack = activeMuxer.addTrack(audioFormat)
        activeMuxer.start()
        muxerStarted = true

        val videoInfo = MediaCodec.BufferInfo()
        val audioInfo = MediaCodec.BufferInfo()
        val job = currentCoroutineContext()
        while (videoExtractor.sampleTime >= 0L || audioExtractor.sampleTime >= 0L) {
            job.ensureActive()
            val videoTime = videoExtractor.sampleTime
            val audioTime = audioExtractor.sampleTime
            if (audioTime < 0L || (videoTime >= 0L && videoTime <= audioTime)) {
                writeMuxSample(videoExtractor, activeMuxer, outputVideoTrack, videoBuffer, videoInfo)
            } else {
                writeMuxSample(audioExtractor, activeMuxer, outputAudioTrack, audioBuffer, audioInfo)
            }
        }
        activeMuxer.stop()
        muxerStarted = false
        return outputFile.length() > 0L
    } finally {
        if (muxerStarted) runCatching { muxer?.stop() }
        muxer?.release()
        videoExtractor.release()
        audioExtractor.release()
    }
}

private fun findMediaTrack(extractor: MediaExtractor, mimePrefix: String): Pair<Int, MediaFormat>? =
    (0 until extractor.trackCount).firstNotNullOfOrNull { index ->
        val format = extractor.getTrackFormat(index)
        val mime = format.getString(MediaFormat.KEY_MIME)
        if (mime?.startsWith(mimePrefix) == true) index to format else null
    }

private fun createMuxBuffer(format: MediaFormat) = ByteBuffer.allocateDirect(
    runCatching { format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) }
        .getOrDefault(4 * 1024 * 1024)
        .coerceAtLeast(64 * 1024)
)

private fun writeMuxSample(
    extractor: MediaExtractor,
    muxer: MediaMuxer,
    outputTrack: Int,
    buffer: ByteBuffer,
    bufferInfo: MediaCodec.BufferInfo
) {
    buffer.clear()
    val sampleSize = extractor.readSampleData(buffer, 0)
    if (sampleSize <= 0) throw IOException("Muestra multimedia incompleta")
    val keyFrame = extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0
    bufferInfo.set(0, sampleSize, extractor.sampleTime, if (keyFrame) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
    muxer.writeSampleData(outputTrack, buffer, bufferInfo)
    extractor.advance()
}
