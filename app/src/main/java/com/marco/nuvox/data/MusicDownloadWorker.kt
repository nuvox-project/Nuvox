package com.marco.nuvox.data

import android.content.Context
import android.os.Build
import android.os.Environment
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.File
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

class MusicDownloadWorker(
    private val context: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(context, workerParams) {

    private companion object {
        const val MAX_RETRY_COUNT = 2
        const val MAX_ATTEMPTS = MAX_RETRY_COUNT + 1
    }

    private val downloader = MusicFileDownloader(OkHttpClient.Builder()
        .connectTimeout(60, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build())

    override suspend fun doWork(): androidx.work.ListenableWorker.Result = withContext(Dispatchers.IO) {
        val tWorkerStart = System.currentTimeMillis()

        val videoId = inputData.getString("videoId")
            ?: return@withContext androidx.work.ListenableWorker.Result.failure()
        val title = inputData.getString("title") ?: "Desconocido"
        val artist = inputData.getString("artist") ?: "Desconocido"
        val thumbnail = inputData.getString("thumbnail") ?: ""
        val playlistId = inputData.getString("playlistId")?.takeIf { it.isNotBlank() }
        val playlistName = inputData.getString("playlistName")?.takeIf { it.isNotBlank() }
        val playlistThumbnail = inputData.getString("playlistThumbnail")?.takeIf { it.isNotBlank() }

        var partial: File? = null
        try {
            DownloadNotifications.ensureChannel(context)
            setForeground(createForegroundInfo(title))
            val tAntesDeUrl = System.currentTimeMillis()
            val audioUrl = YTMusicApi.getAudioUrl(videoId)
            val tDespuesDeUrl = System.currentTimeMillis()
            Log.d("NuvoxWorker", "getAudioUrl() tardó ${tDespuesDeUrl - tAntesDeUrl} ms (videoId=$videoId)")

            if (audioUrl.isNullOrBlank()) {
                return@withContext androidx.work.ListenableWorker.Result.failure()
            }

            val safeTitle = title.replace(Regex("[\\\\/:*?\"<>|]"), "").trim()
            // Conservamos una copia privada para reproducción offline y, desde Android 10,
            // publicamos otra en Music/Nuvox mediante MediaStore.
            val musicDir = context.getExternalFilesDir(Environment.DIRECTORY_MUSIC)
                ?: context.filesDir  // fallback a almacenamiento interno si el externo no está disponible
            val baseNuvoxDir = File(musicDir, "Nuvox").apply { mkdirs() }

            val targetDir = if (!playlistName.isNullOrBlank()) {
                val safeFolder = playlistName.replace(Regex("[\\\\/:*?\"<>|]"), "").trim()
                    .ifEmpty { "Playlist" }
                File(baseNuvoxDir, safeFolder).apply { mkdirs() }
            } else {
                baseNuvoxDir
            }

            val file = File(targetDir, "$safeTitle - $videoId.m4a")

            val staging = File.createTempFile("nuvox-", ".part", targetDir)
            partial = staging
            val tAntesDeDescarga = System.currentTimeMillis()
            val descargaOk = downloader.descargar(audioUrl, staging)
            val tDespuesDeDescarga = System.currentTimeMillis()

            if (!descargaOk || !staging.renameTo(file)) {
                return@withContext if (runAttemptCount < MAX_RETRY_COUNT) {
                    androidx.work.ListenableWorker.Result.retry()
                } else {
                    androidx.work.ListenableWorker.Result.failure(
                        musicDownloadError("No se pudo descargar la canción tras $MAX_ATTEMPTS intentos.")
                    )
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !publishAudioToMusicFolder(context, file)) {
                Log.w("NuvoxWorker", "No se pudo publicar el audio en Music/Nuvox; queda disponible dentro de Nuvox")
            }

            Log.d(
                "NuvoxWorker",
                "Descarga completa tardó ${tDespuesDeDescarga - tAntesDeDescarga} ms " +
                        "(${file.length()} bytes escritos en ${file.absolutePath})"
            )

            DownloadsStore.addDownload(
                context,
                DownloadedSong(
                    videoId = videoId,
                    title = title,
                    artist = artist,
                    thumbnail = thumbnail,
                    localPath = file.absolutePath,
                    downloadedAt = System.currentTimeMillis(),
                    playlistId = playlistId,
                    playlistName = playlistName,
                    playlistThumbnail = playlistThumbnail
                )
            )

            Log.d("NuvoxWorker", "doWork() TOTAL: ${System.currentTimeMillis() - tWorkerStart} ms")
            androidx.work.ListenableWorker.Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("NuvoxWorker", "Excepción en doWork(): ${e.message}", e)
            androidx.work.ListenableWorker.Result.failure()
        } finally {
            partial?.delete()
            DownloadStatus.markEnd(videoId)
        }
    }

    private fun createForegroundInfo(songTitle: String): ForegroundInfo {
        val notification = DownloadNotifications.buildDownloadingNotification(context, songTitle).build()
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

}
