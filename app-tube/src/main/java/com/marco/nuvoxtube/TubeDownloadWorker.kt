package com.marco.nuvoxtube

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import java.nio.ByteBuffer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import android.os.Build
import android.os.Environment
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.marco.nuvox.data.AudioContainerFormat
import com.marco.nuvox.data.AudioContainerInspector
import com.marco.nuvox.data.DownloadStatus
import com.marco.nuvox.data.DownloadedSong
import com.marco.nuvox.data.DownloadsStore
import com.marco.nuvox.data.MusicFileDownloader
import com.marco.nuvox.data.YTMusicApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/**
 * Worker que descarga audio o video de YouTube via YTMusicApi/NewPipeExtractor
 * y lo registra en DownloadsStore al terminar.
 *
 * InputData esperado:
 *  - "videoId"   : String  — ID del video de YouTube
 *  - "title"     : String  — Título del video
 *  - "channel"   : String  — Nombre del canal
 *  - "thumbnail" : String  — URL de la miniatura
 *  - "audioOnly" : Boolean — true = solo audio (.m4a), false = video (.mp4)
 */
class TubeDownloadWorker(
    private val context: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(context, workerParams) {

    companion object {
        const val KEY_VIDEO_ID   = "videoId"
        const val KEY_TITLE      = "title"
        const val KEY_CHANNEL    = "channel"
        const val KEY_THUMBNAIL  = "thumbnail"
        const val KEY_AUDIO_ONLY = "audioOnly"

        private const val CHANNEL_ID   = "nuvox_tube_downloads"
        private const val CHANNEL_NAME = "Descargas Nuvox Tube"

        /** Tope de seguridad: 1 GB (videos pueden ser grandes). */
        private const val MAX_DOWNLOAD_BYTES = 1024L * 1024 * 1024
        private const val MAX_RETRY_COUNT = 2
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private val downloader = MusicFileDownloader(client)

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val videoId   = inputData.getString(KEY_VIDEO_ID)   ?: return@withContext Result.failure()
        val title     = inputData.getString(KEY_TITLE)      ?: "Desconocido"
        val channel   = inputData.getString(KEY_CHANNEL)    ?: "Desconocido"
        val thumbnail = inputData.getString(KEY_THUMBNAIL)  ?: ""
        val audioOnly = inputData.getBoolean(KEY_AUDIO_ONLY, true)

        Log.d("TubeDownloadWorker", "Iniciando descarga: videoId=$videoId, audioOnly=$audioOnly, título=\"$title\"")

        // Registramos que esta descarga está en progreso
        val workName = tubeDownloadWorkName(videoId, audioOnly)
        DownloadStatus.markStart(workName)

        val temporales = mutableListOf<File>()
        return@withContext try {
            ensureNotificationChannel()
            setForeground(createForegroundInfo(title))

            // 2. Preparar carpeta de destino y verificar si ya existe una descarga válida en disco
            val safeTitle = title.replace(Regex("[\\\\/:*?\"<>|]"), "").trim().take(100).ifEmpty { "Video" }
            val musicRoot = context.getExternalFilesDir(Environment.DIRECTORY_MUSIC)
                ?: File(context.filesDir, "music")
            val tubeDir = File(musicRoot, "NuvoxTube").apply { mkdirs() }
            val baseName = "$safeTitle - $videoId"

            val existingValidFile = if (audioOnly) {
                AudioContainerFormat.entries
                    .map { fmt -> fmt to File(tubeDir, "$baseName.${fmt.extension}") }
                    .firstOrNull { (fmt, candidate) ->
                        candidate.isFile &&
                            candidate.length() in 1..MAX_DOWNLOAD_BYTES &&
                            AudioContainerInspector.detect(candidate) == fmt
                    }?.second
            } else {
                val candidate = File(tubeDir, "$baseName.mp4")
                candidate.takeIf {
                    it.isFile &&
                        it.length() in 1..MAX_DOWNLOAD_BYTES &&
                        AudioContainerInspector.detect(it) == AudioContainerFormat.M4A
                }
            }

            if (existingValidFile != null) {
                val existingRecord = DownloadedSong(
                    videoId = videoId,
                    title = title,
                    artist = channel,
                    thumbnail = thumbnail,
                    localPath = existingValidFile.absolutePath,
                    downloadedAt = System.currentTimeMillis(),
                    isVideo = !audioOnly
                )
                publishTubeDownload(null, existingValidFile) { DownloadsStore.restoreDownload(context, existingRecord) }
                publishTubeMediaToPublicStorage(context, existingValidFile, isVideo = !audioOnly)
                showCompletedNotification(title)
                return@withContext Result.success()
            }

            fun temporal(): File = File.createTempFile("tube-", ".part", tubeDir).also { temporales.add(it) }
            val salida = temporal()
            val tStartTransfer = System.currentTimeMillis()
            val lastNotificationUpdateMs = AtomicLong(0L)
            val notifyProgress: (Long, Long) -> Unit = { received, total ->
                if (total > 0L) {
                    val now = System.currentTimeMillis()
                    val prev = lastNotificationUpdateMs.get()
                    if (now - prev >= 400L && lastNotificationUpdateMs.compareAndSet(prev, now)) {
                        val pct = ((received * 100L) / total).toInt().coerceIn(0, 100)
                        updateProgressNotification(title, pct)
                    }
                }
            }

            val resolvedExtension: String
            if (audioOnly) {
                val url = YTMusicApi.getDownloadAudioUrl(videoId, extraSkip = runAttemptCount)
                    ?: YTMusicApi.getVideoSources(videoId, 360)?.audioUrl
                    ?: throw IOException("Audio no disponible")
                descargar(url, salida, MAX_DOWNLOAD_BYTES, notifyProgress)
                val container = AudioContainerInspector.detect(salida)
                    ?: throw IOException("Contenedor de audio no reconocido o archivo corrupto")
                resolvedExtension = container.extension
            } else {
                val sources = YTMusicApi.getVideoSources(videoId, 720) ?: throw IOException("Video no disponible")
                val progressive = sources.progressiveUrl
                if (!progressive.isNullOrBlank()) {
                    descargar(progressive, salida, MAX_DOWNLOAD_BYTES, notifyProgress)
                } else {
                    val videoUrl = sources.videoOnlyUrl ?: throw IOException("Falta la pista de video")
                    val audioUrl = sources.audioUrl ?: throw IOException("Falta la pista de audio")
                    val video = temporal()
                    val audio = temporal()
                    val videoBytes = AtomicLong(0L)
                    val videoTotal = AtomicLong(0L)
                    val audioBytes = AtomicLong(0L)
                    val audioTotal = AtomicLong(0L)
                    val pushCombinedProgress = {
                        val total = videoTotal.get() + audioTotal.get()
                        if (total > MAX_DOWNLOAD_BYTES) {
                            // El chequeo estricto también ocurre al terminar antes de muxear
                        }
                        notifyProgress(videoBytes.get() + audioBytes.get(), total)
                    }
                    coroutineScope {
                        val vJob = async {
                            descargar(videoUrl, video, MAX_DOWNLOAD_BYTES) { rec, tot ->
                                videoBytes.set(rec)
                                if (tot > 0) videoTotal.set(tot)
                                pushCombinedProgress()
                            }
                        }
                        val aJob = async {
                            descargar(audioUrl, audio, MAX_DOWNLOAD_BYTES) { rec, tot ->
                                audioBytes.set(rec)
                                if (tot > 0) audioTotal.set(tot)
                                pushCombinedProgress()
                            }
                        }
                        vJob.await()
                        aJob.await()
                    }
                    if (video.length() + audio.length() > MAX_DOWNLOAD_BYTES) {
                        throw IOException("Descarga combinada demasiado grande")
                    }
                    combinarPistas(video, audio, salida)
                }
                if (AudioContainerInspector.detect(salida) != AudioContainerFormat.M4A) {
                    throw IOException("Contenedor MP4 de video no válido o archivo corrupto")
                }
                resolvedExtension = "mp4"
            }
            Log.d(
                "TubeDownloadWorker",
                "Transferencia completa en ${System.currentTimeMillis() - tStartTransfer} ms (${salida.length()} bytes)"
            )
            currentCoroutineContext().ensureActive()
            if (salida.length() !in 1..MAX_DOWNLOAD_BYTES) {
                throw IOException("No se pudo guardar la descarga")
            }

            val file = File(tubeDir, "$baseName.$resolvedExtension")
            Log.d("TubeDownloadWorker", "Destino verificado ($resolvedExtension): ${file.absolutePath}")
            val record = DownloadedSong(
                videoId = videoId,
                title = title,
                artist = channel,
                thumbnail = thumbnail,
                localPath = file.absolutePath,
                downloadedAt = System.currentTimeMillis(),
                isVideo = !audioOnly
            )

            publishTubeDownload(salida, file) { DownloadsStore.restoreDownload(context, record) }
            if (!publishTubeMediaToPublicStorage(context, file, isVideo = !audioOnly)) {
                Log.w("TubeDownloadWorker", "No se pudo publicar en almacenamiento compartido; disponible dentro de Nuvox Tube")
            }

            showCompletedNotification(title)
            Log.d("TubeDownloadWorker", "Registro en DownloadsStore OK para videoId=$videoId")

            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("TubeDownloadWorker", "Excepción en doWork() (intento=$runAttemptCount): ${e.message}", e)
            if (audioOnly) {
                YTMusicApi.reportAudioUrlRejected(videoId)
                if (runAttemptCount < MAX_RETRY_COUNT) {
                    return@withContext Result.retry()
                }
            }
            showCompletedNotification(title, success = false)
            Result.failure()
        } finally {
            temporales.forEach { it.delete() }
            DownloadStatus.markEnd(workName)
        }
    }

    /**
     * Descarga paralela por fragmentos HTTP Range mediante MusicFileDownloader (:core),
     * evitando el límite ~50 KB/s que aplica googlevideo.com a conexiones GET sin Range.
     */
    private suspend fun descargar(
        url: String,
        file: File,
        limite: Long,
        onProgress: ((Long, Long) -> Unit)? = null
    ) {
        val ok = downloader.descargar(url, file, maxBytes = limite, onProgress = onProgress)
        if (!ok || !file.isFile || file.length() !in 1..limite) {
            throw IOException("Descarga incompleta o inválida")
        }
    }

    private fun updateProgressNotification(title: String, percent: Int) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setContentTitle("Descargando ($percent%)")
            .setContentText(title)
            .setSmallIcon(R.drawable.ic_stat_download)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, percent, false)
            .build()
        nm.notify(id.hashCode(), notification)
    }

    private suspend fun combinarPistas(video: File, audio: File, salida: File) {
        val imagen = MediaExtractor()
        val sonido = MediaExtractor()
        try {
            fun seleccionar(extractor: MediaExtractor, archivo: File, tipo: String): MediaFormat {
                extractor.setDataSource(archivo.absolutePath)
                val index = (0 until extractor.trackCount).firstOrNull {
                    extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith(tipo) == true
                } ?: throw IOException("Falta una pista de tipo $tipo")
                extractor.selectTrack(index)
                if (extractor.sampleTime < 0) throw IOException("Pista vacía")
                return extractor.getTrackFormat(index)
            }
            val formatoVideo = seleccionar(imagen, video, "video/")
            val formatoAudio = seleccionar(sonido, audio, "audio/")
            val muxer = MediaMuxer(salida.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            try {
                val pistaVideo = muxer.addTrack(formatoVideo)
                val pistaAudio = muxer.addTrack(formatoAudio)
                val capacidad = listOf(formatoVideo, formatoAudio).maxOf {
                    if (it.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) it.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) else 0
                }.coerceAtLeast(4 * 1024 * 1024)
                val buffer = ByteBuffer.allocateDirect(capacidad)
                val info = MediaCodec.BufferInfo()
                muxer.start()
                while (imagen.sampleTime >= 0 || sonido.sampleTime >= 0) {
                    currentCoroutineContext().ensureActive()
                    val usarVideo = sonido.sampleTime < 0 || (imagen.sampleTime >= 0 && imagen.sampleTime <= sonido.sampleTime)
                    val extractor = if (usarVideo) imagen else sonido
                    buffer.clear()
                    val size = extractor.readSampleData(buffer, 0)
                    if (size <= 0) throw IOException("Muestra incompleta")
                    val sync = (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0
                    info.set(0, size, extractor.sampleTime, if (sync) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
                    muxer.writeSampleData(if (usarVideo) pistaVideo else pistaAudio, buffer, info)
                    extractor.advance()
                }
                muxer.stop()
            } finally {
                muxer.release()
            }
        } finally {
            imagen.release()
            sonido.release()
        }
    }

    /**
     * Crea el canal de notificaciones (obligatorio en Android 8+).
     * Llamarlo varias veces es inocuo.
     */
    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Progreso de descargas de Nuvox Tube"
                    setShowBadge(false)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    /**
     * Construye el ForegroundInfo que WorkManager usa para promover la tarea
     * a foreground service con una notificación visible.
     */
    private fun createForegroundInfo(title: String): ForegroundInfo {
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setContentTitle("Descargando")
            .setContentText(title)
            .setSmallIcon(R.drawable.ic_stat_download)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(0, 0, true)
            .build()

        val notificationId = id.hashCode()

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                notificationId,
                notification,
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            ForegroundInfo(notificationId, notification)
        }
    }

    private fun showCompletedNotification(title: String, success: Boolean = true) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val openIntent = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            } else PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setContentTitle(if (success) "Descarga completada" else "No se pudo descargar")
            .setContentText(title)
            .setSmallIcon(R.drawable.ic_stat_download)
            .setContentIntent(openIntent)
            .setAutoCancel(true)
            .build()
        nm.notify(id.hashCode() + 1, notification)
    }
}
