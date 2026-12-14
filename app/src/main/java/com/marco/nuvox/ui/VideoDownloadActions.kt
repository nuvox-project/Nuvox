package com.marco.nuvox.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.await
import com.marco.nuvox.data.DownloadNotifications
import com.marco.nuvox.data.DownloadStatus
import com.marco.nuvox.data.SearchResult
import com.marco.nuvox.data.VideoDownloadException
import com.marco.nuvox.data.downloadVideoFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException

private const val VIDEO_DOWNLOAD_ERROR_KEY = "video_download_error"
private val videoDownloadScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
internal val videoDownloadProgress = MutableStateFlow<Map<String, String>>(emptyMap())

@Composable
internal fun rememberVideoDownloader(): (List<SearchResult>, Int) -> Unit {
    val app = LocalContext.current.applicationContext
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) Toast.makeText(app, "Las notificaciones de descarga están desactivadas.", Toast.LENGTH_LONG).show()
    }
    return { songs, height ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        enqueueVideoDownloads(app, songs, height)
    }
}

private fun enqueueVideoDownloads(app: Context, songs: List<SearchResult>, preferredHeight: Int) {
    videoDownloadScope.launch {
        val pending = songs.distinctBy { it.videoId }.filter {
            it.videoId.isNotBlank() && it.videoId !in DownloadStatus.downloading.value
        }
        if (pending.isEmpty()) {
            Toast.makeText(app, "No hay videos nuevos para descargar.", Toast.LENGTH_SHORT).show()
            return@launch
        }
        pending.forEach { DownloadStatus.markStart(it.videoId) }
        Toast.makeText(app, if (pending.size == 1) "Video en cola." else "${pending.size} videos en cola.", Toast.LENGTH_SHORT).show()
        var completed = 0
        var lastError: String? = null
        for (song in pending) {
            try {
                val info = enqueueAndAwaitVideoDownload(app, song, preferredHeight)
                when (info?.state) {
                    WorkInfo.State.SUCCEEDED -> completed++
                    WorkInfo.State.CANCELLED -> lastError = "Descarga cancelada."
                    else -> lastError = info?.outputData?.getString(VIDEO_DOWNLOAD_ERROR_KEY)
                        ?: "No se pudo descargar el video."
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                lastError = "No se pudo programar la descarga de video."
            } finally {
                DownloadStatus.markEnd(song.videoId)
            }
        }
        val message = if (pending.size == 1) {
            lastError ?: "Video guardado en Descargas de Nuvox."
        } else {
            "Se descargaron $completed de ${pending.size} videos."
        }
        Toast.makeText(app, message, Toast.LENGTH_LONG).show()
    }
}

private suspend fun enqueueAndAwaitVideoDownload(
    context: Context,
    song: SearchResult,
    preferredHeight: Int
): WorkInfo? {
    val request = OneTimeWorkRequestBuilder<VideoDownloadWorker>()
        .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
        .setInputData(
            Data.Builder()
                .putString("videoId", song.videoId)
                .putString("title", song.title)
                .putString("artist", song.artist)
                .putString("thumbnail", song.thumbnail)
                .putInt("duration", song.duration)
                .putString("views", song.views)
                .putString("durationText", song.durationText)
                .putString("publishedTime", song.publishedTime)
                .putInt("preferredHeight", preferredHeight)
                .build()
        )
        .build()
    val manager = WorkManager.getInstance(context)
    val workName = "nuvox-video-${song.videoId}"
    manager.enqueueUniqueWork(workName, ExistingWorkPolicy.KEEP, request).await()
    // KEEP puede conservar una solicitud anterior todavía activa.
    val active = manager.getWorkInfosForUniqueWorkFlow(workName).first()
    val work = active.find { it.id == request.id } ?: active.find { !it.state.isFinished }
        ?: return active.singleOrNull()
    return manager.getWorkInfoByIdFlow(work.id).first { it == null || it.state.isFinished }
}

private data class TransferProgress(val stage: String, val bytes: Long, val total: Long)

class VideoDownloadWorker(
    private val context: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result {
        val videoId = inputData.getString("videoId")
            ?: return failure("No se recibió el ID del video.")
        val title = inputData.getString("title") ?: "Video"
        val song = SearchResult(
            videoId = videoId,
            title = title,
            artist = inputData.getString("artist") ?: "Desconocido",
            duration = inputData.getInt("duration", 0),
            thumbnail = inputData.getString("thumbnail") ?: "",
            views = inputData.getString("views") ?: "",
            durationText = inputData.getString("durationText") ?: "",
            publishedTime = inputData.getString("publishedTime") ?: ""
        )

        DownloadStatus.markStart(videoId)
        return try {
            DownloadNotifications.ensureChannel(context)
            val initial = TransferProgress("Buscando video", 0, -1)
            setForeground(createForegroundInfo(song, initial))
            coroutineScope {
                // Las cuatro conexiones pueden informar muchos bloques por segundo.
                val changes = Channel<TransferProgress>(Channel.CONFLATED)
                val observer = launch {
                    for (change in changes) {
                        setForeground(createForegroundInfo(song, change))
                        delay(750)
                    }
                }
                try {
                    downloadVideoFile(context, song, inputData.getInt("preferredHeight", 720)) { stage, bytes, total ->
                        changes.trySend(TransferProgress(stage, bytes, total))
                    }
                } finally {
                    changes.close()
                    observer.cancel()
                }
            }
            Result.success()
        } catch (error: CancellationException) {
            throw error
        } catch (error: VideoDownloadException) {
            failure(error.message ?: "No se pudo descargar el video.")
        } catch (_: IOException) {
            failure("Falló la transferencia. Revisá la conexión y el espacio disponible.")
        } catch (_: Exception) {
            failure("No se pudo preparar el MP4 con audio.")
        } finally {
            videoDownloadProgress.update { it - videoId }
            DownloadStatus.markEnd(videoId)
        }
    }

    private fun createForegroundInfo(song: SearchResult, progress: TransferProgress): ForegroundInfo {
        val percent = if (progress.total > 0) {
            (100.0 * progress.bytes / progress.total).toInt().coerceIn(0, 100)
        } else null
        val amount = when {
            percent != null -> " · $percent %"
            progress.bytes > 0 -> " · ${Formatter.formatShortFileSize(context, progress.bytes)}"
            else -> ""
        }
        val label = progress.stage + amount
        videoDownloadProgress.update { it + (song.videoId to label) }
        val notification = DownloadNotifications
            .buildDownloadingNotification(context, song.title, isVideo = true)
            .setContentTitle(label)
            .setProgress(100, percent ?: 0, percent == null)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Cancelar",
                WorkManager.getInstance(context).createCancelPendingIntent(id))
            .build()
        val notificationId = id.hashCode()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(notificationId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(notificationId, notification)
        }
    }

    private fun failure(message: String) =
        Result.failure(Data.Builder().putString(VIDEO_DOWNLOAD_ERROR_KEY, message).build())
}
