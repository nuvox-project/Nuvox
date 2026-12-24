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
            val audioUrl = YTMusicApi.getDownloadAudioUrl(videoId, extraSkip = runAttemptCount)
            val tDespuesDeUrl = System.currentTimeMillis()
            Log.d("NuvoxWorker", "getDownloadAudioUrl() tardó ${tDespuesDeUrl - tAntesDeUrl} ms (videoId=$videoId, intento=$runAttemptCount)")

            if (audioUrl.isNullOrBlank()) {
                return@withContext androidx.work.ListenableWorker.Result.failure(
                    musicDownloadError("No hay una pista de audio descargable disponible para esta canción.")
                )
            }

            val safeTitle = title.replace(Regex("[\\\\/:*?\"<>|]"), "").trim().ifEmpty { "Audio" }
            // Conservamos una copia privada para reproducción offline y, desde Android 10,
            // publicamos otra en Music/Nuvox mediante MediaStore con su contenedor real.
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

            val staging = File.createTempFile("nuvox-", ".part", targetDir)
            partial = staging
            val tAntesDeDescarga = System.currentTimeMillis()
            val descargaOk = downloader.descargar(audioUrl, staging)
            val tDespuesDeDescarga = System.currentTimeMillis()

            val container = if (descargaOk) AudioContainerInspector.detect(staging) else null
            if (!descargaOk || container == null) {
                YTMusicApi.reportAudioUrlRejected(videoId)
                if (descargaOk && container == null) {
                    Log.w("NuvoxWorker", "Formato de audio no reconocido o archivo corrupto para videoId=$videoId")
                }
                return@withContext if (runAttemptCount < MAX_RETRY_COUNT) {
                    androidx.work.ListenableWorker.Result.retry()
                } else {
                    androidx.work.ListenableWorker.Result.failure(
                        musicDownloadError("No se pudo descargar un archivo de audio válido tras $MAX_ATTEMPTS intentos.")
                    )
                }
            }

            val baseName = "$safeTitle - $videoId"
            val file = File(targetDir, "$baseName.${container.extension}")
            if (file.exists() && !file.delete()) {
                Log.w("NuvoxWorker", "No se pudo reemplazar el archivo previo ${file.absolutePath}")
            }

            if (!staging.renameTo(file)) {
                return@withContext if (runAttemptCount < MAX_RETRY_COUNT) {
                    androidx.work.ListenableWorker.Result.retry()
                } else {
                    androidx.work.ListenableWorker.Result.failure(
                        musicDownloadError("No se pudo guardar la canción descargada tras $MAX_ATTEMPTS intentos.")
                    )
                }
            }

            // Si existía una descarga previa del mismo tema con otra extensión, limpiamos el duplicado viejo.
            AudioContainerFormat.entries.forEach { other ->
                if (other != container) {
                    val stale = File(targetDir, "$baseName.${other.extension}")
                    if (stale.isFile) runCatching { stale.delete() }
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                !publishAudioToMusicFolder(context, file, container.mimeType)
            ) {
                Log.w("NuvoxWorker", "No se pudo publicar el audio en Music/Nuvox; queda disponible dentro de Nuvox")
            }

            Log.d(
                "NuvoxWorker",
                "Descarga completa (${container.extension}, ${container.mimeType}) tardó ${tDespuesDeDescarga - tAntesDeDescarga} ms " +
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
