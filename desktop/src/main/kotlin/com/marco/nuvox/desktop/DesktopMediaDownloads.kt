package com.marco.nuvox.desktop

import com.marco.nuvox.data.AudioContainerFormat
import com.marco.nuvox.data.AudioContainerInspector
import com.marco.nuvox.data.DownloadedSong
import com.marco.nuvox.data.ImportTrack
import com.marco.nuvox.data.MediaLinkImporter
import com.marco.nuvox.data.MusicFileDownloader
import com.marco.nuvox.data.SearchResult
import com.marco.nuvox.data.YTMusicApi
import com.marco.nuvox.player.AudioQuality
import com.marco.nuvoxtube.TubeVideo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.TimeUnit

/** Googlevideo puede limitar las respuestas largas. Cada parte se verifica antes de continuar. */
internal suspend fun downloadMedia(client: OkHttpClient, url: String, file: File, limit: Long): String =
    withContext(Dispatchers.IO) {
        var start = 0L
        var total: Long? = null
        var mime = ""
        var whole = false
        val rangePattern = Regex("""bytes (\d+)-(\d+)/(\d+)""")
        while (true) {
            currentCoroutineContext().ensureActive()
            val end = minOf(start + 8 * 1024 * 1024 - 1, (total ?: Long.MAX_VALUE) - 1)
            val request = Request.Builder().url(url)
                .header("Referer", "https://www.youtube.com/")
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/124.0 Safari/537.36")
                .apply { if (!whole) header("Range", "bytes=$start-$end") }.build()
            client.newCall(request).execute().use { response ->
                val body = response.body ?: throw IOException("Respuesta vacía")
                val range = response.header("Content-Range")
                val expected = if (response.code == 200 && range == null) {
                    start = 0
                    total = body.contentLength().takeIf { it >= 0 }
                    total
                } else if (!whole && response.code == 206) {
                    val parts = range?.let { rangePattern.matchEntire(it)?.groupValues }
                    val first = parts?.get(1)?.toLongOrNull()
                    val last = parts?.get(2)?.toLongOrNull()
                    val size = parts?.get(3)?.toLongOrNull()
                    if (first != start || last == null || size == null || last !in start..end ||
                        last >= size || (total != null && total != size)) {
                        whole = true
                        return@use
                    }
                    total = size
                    last - start + 1
                } else throw IOException("Respuesta HTTP ${response.code} al descargar")
                if ((total ?: 0) > limit) throw IOException("El archivo supera el límite de descarga")
                if (start == 0L) mime = response.header("Content-Type").orEmpty()
                var written = 0L
                java.io.FileOutputStream(file, start > 0).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    val input = body.byteStream()
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val count = input.read(buffer)
                        if (count == -1) break
                        written += count
                        if (start + written > limit || (expected != null && written > expected)) {
                            throw IOException("La respuesta excede el tamaño esperado")
                        }
                        output.write(buffer, 0, count)
                    }
                }
                if (written == 0L || (expected != null && written != expected)) throw IOException("Transferencia incompleta")
                start += written
                if (response.code == 200 || start == total) return@withContext mime
            }
        }
        @Suppress("UNREACHABLE_CODE")
        error("Transferencia interrumpida")
    }

private val videoHttp = OkHttpClient.Builder().readTimeout(60, TimeUnit.SECONDS).build()

internal suspend fun saveTubeVideo(video: TubeVideo, directory: File): TubeVideo = withContext(Dispatchers.IO) {
    val sources = YTMusicApi.getVideoSources(video.id, 1080) ?: throw IOException("Video no disponible")
    require(Regex("[a-zA-Z0-9_-]{11}").matches(video.id)) { "Identificador de video inválido" }
    directory.mkdirs()
    val temps = mutableListOf<File>()
    fun temp(): File = File.createTempFile("tube-", ".part", directory).also { temps.add(it) }
    val limit = 1024L * 1024 * 1024
    try {
        val output = temp()
        val progressive = sources.progressiveUrl
        val extension = if (!progressive.isNullOrBlank()) {
            val mime = downloadMedia(videoHttp, progressive, output, limit)
            if ("webm" in mime) "webm" else "mp4"
        } else {
            val picture = sources.videoOnlyUrl ?: throw IOException("Falta la pista de video")
            val sound = sources.audioUrl ?: throw IOException("Falta la pista de audio")
            val image = temp()
            val audio = temp()
            downloadMedia(videoHttp, picture, image, limit)
            downloadMedia(videoHttp, sound, audio, limit - image.length())
            val process = try {
                ProcessBuilder("ffmpeg", "-nostdin", "-loglevel", "error", "-y", "-i", image.path, "-i", audio.path,
                    "-map", "0:v:0", "-map", "1:a:0", "-c", "copy", "-f", "matroska", output.path)
                    .redirectError(ProcessBuilder.Redirect.DISCARD).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
            } catch (e: IOException) { throw IOException("Este video necesita FFmpeg instalado para unir imagen y audio", e) }
            try {
                while (!process.waitFor(250, TimeUnit.MILLISECONDS)) currentCoroutineContext().ensureActive()
                if (process.exitValue() != 0) throw IOException("FFmpeg no pudo unir las pistas")
            } finally {
                if (process.isAlive) process.destroyForcibly().waitFor()
            }
            "mkv"
        }
        if (output.length() !in 1..limit) throw IOException("El video final tiene un tamaño inválido")
        currentCoroutineContext().ensureActive()
        val dest = File(directory, "${video.id}.$extension")
        Files.move(output.toPath(), dest.toPath(), StandardCopyOption.REPLACE_EXISTING)
        video.copy(localPath = dest.absolutePath)
    } finally {
        temps.forEach { it.delete() }
    }
}

internal data class FailedBatchTrack(
    val track: ImportTrack,
    val error: String
)

internal data class BatchDownloadState(
    val batchTitle: String = "",
    val totalCount: Int = 0,
    val completedCount: Int = 0,
    val activeTracks: List<ImportTrack> = emptyList(),
    val failedItems: List<FailedBatchTrack> = emptyList(),
    val isRunning: Boolean = false,
    val isCancelled: Boolean = false
) {
    val hasBanner: Boolean
        get() = isRunning || failedItems.isNotEmpty() || (totalCount > 0 && (completedCount > 0 || isCancelled))

    fun summaryText(): String {
        val errCount = failedItems.size
        val errPart = if (errCount > 0) " · $errCount con error" else ""
        return when {
            isRunning -> "Descargando $completedCount de $totalCount$errPart"
            isCancelled -> "Lote cancelado: $completedCount de $totalCount$errPart"
            errCount > 0 -> "Lote finalizado: $completedCount de $totalCount$errPart"
            else -> "Descargadas $completedCount de $totalCount canciones"
        }
    }
}

private val INVALID_WIN_CHARS = Regex("""[<>:"/\\|?*\u0000-\u001F]""")
private val MULTI_SPACES = Regex("""\s+""")

internal fun sanitizeDownloadSubfolderName(raw: String): String {
    val cleaned = INVALID_WIN_CHARS.replace(raw, " ")
        .let { MULTI_SPACES.replace(it, " ") }
        .trim()
        .trimEnd('.', ' ')
        .take(80)
    return cleaned.ifBlank { "Playlist" }
}

internal fun sanitizeDownloadFileName(raw: String, fallback: String): String {
    val cleaned = INVALID_WIN_CHARS.replace(raw, " ")
        .let { MULTI_SPACES.replace(it, " ") }
        .trim()
        .trimEnd('.', ' ')
        .take(96)
    return cleaned.ifBlank { fallback }
}

/**
 * Descarga un archivo de audio con [MusicFileDownloader] y valida los magic bytes reales
 * mediante [AudioContainerInspector] antes de moverlo al destino final.
 */
internal suspend fun downloadAudioWithVerification(
    client: OkHttpClient,
    url: String,
    targetDir: File,
    fileStem: String,
    limitBytes: Long = 1024L * 1024 * 1024
): Pair<File, AudioContainerFormat> = withContext(Dispatchers.IO) {
    Files.createDirectories(targetDir.toPath())
    val tmp = File.createTempFile("nuvox-batch-", ".part", targetDir)
    try {
        val downloader = MusicFileDownloader(client)
        val ok = downloader.descargar(url, tmp, limitBytes)
        if (!ok || tmp.length() <= 0L) {
            throw IOException("Descarga vacía o incompleta")
        }
        val format = AudioContainerInspector.detect(tmp)
            ?: throw IOException("El archivo recibido no es un contenedor de audio válido")
        val safeStem = sanitizeDownloadFileName(fileStem, "track-${System.currentTimeMillis()}")
        val dest = File(targetDir, "$safeStem.${format.extension}")
        Files.move(tmp.toPath(), dest.toPath(), StandardCopyOption.REPLACE_EXISTING)
        dest to format
    } catch (e: CancellationException) {
        tmp.delete()
        throw e
    } catch (e: Exception) {
        tmp.delete()
        throw e
    }
}

private data class BatchJobConfig(
    val title: String,
    val playlistId: String?,
    val playlistThumbnail: String?,
    val baseFolder: File,
    val saveInSubfolder: Boolean,
    val quality: AudioQuality,
    val onTrackDownloaded: suspend (DownloadedSong) -> Unit
)

internal class BatchDownloadCoordinator(
    private val scope: CoroutineScope,
    private val maxConcurrency: Int = 3,
    private val resolveExternalTrack: suspend (ImportTrack) -> SearchResult? = { MediaLinkImporter.resolveTrackToYouTube(it) },
    private val resolveAudioUrl: suspend (String, AudioQuality) -> String? = { id, q -> YTMusicApi.getAudioUrl(id, q) },
    private val reportRejectedUrl: (String) -> Unit = { id -> YTMusicApi.reportAudioUrlRejected(id) },
    private val downloadFile: suspend (url: String, targetDir: File, fileStem: String) -> Pair<File, AudioContainerFormat> = { url, dir, stem ->
        downloadAudioWithVerification(videoHttp, url, dir, stem)
    }
) {
    private val _state = MutableStateFlow(BatchDownloadState())
    val state: StateFlow<BatchDownloadState> = _state.asStateFlow()

    private val stateLock = Mutex()
    private var activeJob: Job? = null
    private var lastConfig: BatchJobConfig? = null

    fun startBatch(
        title: String,
        playlistId: String?,
        playlistThumbnail: String?,
        tracks: List<ImportTrack>,
        baseFolder: File,
        saveInSubfolder: Boolean,
        quality: AudioQuality,
        onTrackDownloaded: suspend (DownloadedSong) -> Unit
    ) {
        val available = tracks.filter { it.available }
        if (available.isEmpty()) return
        val config = BatchJobConfig(
            title = title,
            playlistId = playlistId,
            playlistThumbnail = playlistThumbnail,
            baseFolder = baseFolder,
            saveInSubfolder = saveInSubfolder,
            quality = quality,
            onTrackDownloaded = onTrackDownloaded
        )
        lastConfig = config
        launchQueue(available, config)
    }

    fun cancelBatch() {
        activeJob?.cancel()
        activeJob = null
        val cur = _state.value
        if (cur.isRunning) {
            _state.value = cur.copy(
                activeTracks = emptyList(),
                isRunning = false,
                isCancelled = true
            )
        }
    }

    fun dismissSummary() {
        if (!_state.value.isRunning) {
            _state.value = BatchDownloadState()
        }
    }

    fun retryFailed() {
        val cur = _state.value
        val config = lastConfig ?: return
        if (cur.isRunning || cur.failedItems.isEmpty()) return
        val toRetry = cur.failedItems.map { it.track }
        launchQueue(toRetry, config)
    }

    private fun launchQueue(tracks: List<ImportTrack>, config: BatchJobConfig) {
        activeJob?.cancel()
        val permits = maxConcurrency.coerceIn(1, 3)
        val targetDir = if (config.saveInSubfolder && config.title.isNotBlank()) {
            File(config.baseFolder, sanitizeDownloadSubfolderName(config.title))
        } else {
            config.baseFolder
        }
        _state.value = BatchDownloadState(
            batchTitle = config.title,
            totalCount = tracks.size,
            completedCount = 0,
            activeTracks = emptyList(),
            failedItems = emptyList(),
            isRunning = true,
            isCancelled = false
        )

        activeJob = scope.launch(Dispatchers.IO) {
            val semaphore = Semaphore(permits)
            try {
                coroutineScope {
                    tracks.map { track ->
                        async {
                            semaphore.withPermit {
                                currentCoroutineContext().ensureActive()
                                stateLock.withLock {
                                    _state.value = _state.value.copy(
                                        activeTracks = _state.value.activeTracks + track
                                    )
                                }
                                try {
                                    val downloaded = downloadSingleTrack(track, targetDir, config)
                                    config.onTrackDownloaded(downloaded)
                                    stateLock.withLock {
                                        _state.value = _state.value.copy(
                                            completedCount = _state.value.completedCount + 1,
                                            activeTracks = _state.value.activeTracks.filterNot { it.key == track.key }
                                        )
                                    }
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    val reason = e.message?.takeIf { it.isNotBlank() } ?: "Error al descargar"
                                    stateLock.withLock {
                                        _state.value = _state.value.copy(
                                            activeTracks = _state.value.activeTracks.filterNot { it.key == track.key },
                                            failedItems = _state.value.failedItems + FailedBatchTrack(track, reason)
                                        )
                                    }
                                }
                            }
                        }
                    }.awaitAll()
                }
                stateLock.withLock {
                    _state.value = _state.value.copy(
                        activeTracks = emptyList(),
                        isRunning = false,
                        isCancelled = false
                    )
                }
            } catch (e: CancellationException) {
                _state.value = _state.value.copy(
                    activeTracks = emptyList(),
                    isRunning = false,
                    isCancelled = true
                )
                throw e
            }
        }
    }

    private suspend fun downloadSingleTrack(
        track: ImportTrack,
        targetDir: File,
        config: BatchJobConfig
    ): DownloadedSong {
        // 1. Descarga directa (ej. Archive.org FLAC/MP3/WAV)
        val directUrl = track.directAudioUrl
        if (!directUrl.isNullOrBlank()) {
            val stem = sanitizeDownloadFileName(
                "${track.artist} - ${track.title}".trim(' ', '-'),
                track.sourceId ?: track.key
            )
            val (file, _) = downloadFile(directUrl, targetDir, stem)
            return DownloadedSong(
                videoId = track.sourceId ?: track.key,
                title = track.title,
                artist = track.artist,
                thumbnail = track.thumbnail,
                localPath = file.absolutePath,
                downloadedAt = System.currentTimeMillis(),
                playlistId = config.playlistId,
                playlistName = config.title.takeIf { it.isNotBlank() },
                playlistThumbnail = config.playlistThumbnail,
                sourceId = track.sourceId,
                isrc = track.isrc
            )
        }

        // 2. Resolución perezosa del videoId en YT Music justo antes de descargar
        val resolvedVideoId: String
        val resolvedThumb: String
        val directVideoId = track.videoId
        if (!directVideoId.isNullOrBlank()) {
            resolvedVideoId = directVideoId
            resolvedThumb = track.thumbnail
        } else {
            val match = resolveExternalTrack(track)
                ?: throw IOException("No se encontró coincidencia oficial en YouTube Music")
            resolvedVideoId = match.videoId
            resolvedThumb = track.thumbnail.ifBlank { match.thumbnail }
        }

        var lastError: Exception = IOException("No se pudo obtener el audio de esta canción")
        val stem = if (config.saveInSubfolder) {
            sanitizeDownloadFileName("${track.artist} - ${track.title}".trim(' ', '-'), resolvedVideoId)
        } else {
            resolvedVideoId
        }
        for (attempt in 0 until 3) {
            currentCoroutineContext().ensureActive()
            val audioUrl = try {
                resolveAudioUrl(resolvedVideoId, config.quality)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
                null
            }
            if (audioUrl.isNullOrBlank()) {
                lastError = IOException("No se pudo obtener la URL de audio")
                break
            }
            try {
                val (file, _) = downloadFile(audioUrl, targetDir, stem)
                return DownloadedSong(
                    videoId = resolvedVideoId,
                    title = track.title,
                    artist = track.artist,
                    thumbnail = resolvedThumb,
                    localPath = file.absolutePath,
                    downloadedAt = System.currentTimeMillis(),
                    playlistId = config.playlistId,
                    playlistName = config.title.takeIf { it.isNotBlank() },
                    playlistThumbnail = config.playlistThumbnail,
                    sourceId = track.sourceId,
                    isrc = track.isrc
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
                reportRejectedUrl(resolvedVideoId)
            }
        }
        throw lastError
    }
}
