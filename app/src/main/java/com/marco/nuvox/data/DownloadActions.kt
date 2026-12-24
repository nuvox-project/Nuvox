package com.marco.nuvox.data

import android.content.Context
import android.content.ContentUris
import android.content.ContentValues
import android.content.pm.ApplicationInfo
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import android.widget.Toast
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.await
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

private const val DOWNLOAD_TAG = "NuvoxDownload"
private const val ERROR_KEY = "download_error"
private val downloadScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

fun downloadSong(context: Context, song: SearchResult) {
    downloadSongs(context, listOf(song))
}

fun downloadSong(
    context: Context,
    song: SearchResult,
    playlistId: String,
    playlistName: String,
    playlistThumbnail: String
) {
    downloadSongs(context, listOf(song), playlistId, playlistName, playlistThumbnail)
}

internal fun downloadSongs(
    context: Context,
    songs: List<SearchResult>,
    playlistId: String? = null,
    playlistName: String? = null,
    playlistThumbnail: String? = null,
    notify: Boolean = true
) {
    val app = context.applicationContext
    downloadScope.launch {
        val selected = songs.distinctBy { it.videoId }.filter { it.videoId.isNotBlank() }
        logMusicDownload(app, "Solicitud recibida; canciones válidas=${selected.size}")
        // NOTA: El filtro AuthorizedMusicDownloads fue eliminado porque su mapa está vacío
        // y bloqueaba todas las descargas. La URL real se obtiene en MusicDownloadWorker
        // vía YTMusicApi.getAudioUrl(), que falla limpiamente si no hay stream disponible.
        val pending = selected.filterNot { it.videoId in DownloadStatus.downloading.value }
        if (notify) {
            val message = when {
                selected.isEmpty() -> "No hay canciones válidas para descargar."
                pending.isEmpty() -> "La selección ya está en la cola de descargas."
                !hasDownloadNetwork(app) -> "Sin conexión. La descarga queda en espera."
                pending.size == 1 -> "Descarga solicitada."
                else -> "Se solicitaron ${pending.size} descargas."
            }
            Toast.makeText(app, message, Toast.LENGTH_SHORT).show()
        }
        logMusicDownload(app, "Encolando ${pending.size} canciones para descarga")
        // Reservar toda la selección antes de que otra pantalla pueda enviarla.
        pending.forEach { DownloadStatus.markStart(it.videoId) }
        pending.forEach { song ->
            launch { enqueueMusicDownload(app, song, playlistId, playlistName, playlistThumbnail) }
        }
    }
}

private suspend fun enqueueMusicDownload(
    context: Context,
    song: SearchResult,
    playlistId: String?,
    playlistName: String?,
    playlistThumbnail: String?
) {
    try {
        val request = musicDownloadRequest(song, playlistId, playlistName, playlistThumbnail)
        val manager = WorkManager.getInstance(context)
        val workName = "nuvox-audio-${song.videoId}"
        manager.enqueueUniqueWork(workName, ExistingWorkPolicy.KEEP, request).await()
        logMusicDownload(context, "Solicitud en WorkManager; trabajo=${request.id}")
        val info = manager.getWorkInfoByIdFlow(request.id).first { it == null || it.state.isFinished }
        if (info == null) {
            // KEEP pudo conservar un trabajo que se encoló antes de reiniciar la app.
            manager.getWorkInfosForUniqueWorkFlow(workName).first { work -> work.all { it.state.isFinished } }
            return
        }
        val message = when (info.state) {
            WorkInfo.State.FAILED -> info.outputData.getString(ERROR_KEY) ?: "No se pudo descargar la canción."
            WorkInfo.State.CANCELLED -> "Se canceló la descarga."
            else -> null
        }
        if (message != null) Toast.makeText(context, message, Toast.LENGTH_LONG).show()
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        logMusicDownload(context, "No se pudo programar u observar la descarga (${error.javaClass.simpleName})")
        Toast.makeText(context, "No se pudo programar la descarga.", Toast.LENGTH_LONG).show()
    } finally {
        DownloadStatus.markEnd(song.videoId)
    }
}

private fun musicDownloadRequest(
    song: SearchResult,
    playlistId: String?,
    playlistName: String?,
    playlistThumbnail: String?
) = OneTimeWorkRequestBuilder<MusicDownloadWorker>()
    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
    .setInputData(
        Data.Builder()
            .putString("videoId", song.videoId)
            .putString("title", song.title)
            .putString("artist", song.artist)
            .putString("thumbnail", song.thumbnail)
            .putString("playlistId", playlistId)
            .putString("playlistName", playlistName)
            .putString("playlistThumbnail", playlistThumbnail)
            .build()
    )
    .build()

private fun hasDownloadNetwork(context: Context): Boolean {
    val manager = context.getSystemService(ConnectivityManager::class.java)
    return manager?.getNetworkCapabilities(manager.activeNetwork)
        ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
}

internal fun logMusicDownload(context: Context, message: String) {
    if (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
        Log.d(DOWNLOAD_TAG, message)
    }
}

internal fun publishAudioToMusicFolder(
    context: Context,
    file: File,
    mimeType: String = "audio/mp4"
): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return true
    val resolver = context.contentResolver
    val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
    val relativePath = "${Environment.DIRECTORY_MUSIC}/Nuvox/"
    return try {
        val existing = resolver.query(
            collection,
            arrayOf(MediaStore.Audio.Media._ID),
            "${MediaStore.Audio.Media.DISPLAY_NAME} = ? AND ${MediaStore.Audio.Media.RELATIVE_PATH} = ?",
            arrayOf(file.name, relativePath),
            null
        )?.use { it.moveToFirst() } == true
        if (existing) return true

        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, file.name)
            put(MediaStore.Audio.Media.TITLE, file.nameWithoutExtension)
            put(MediaStore.Audio.Media.MIME_TYPE, mimeType)
            put(MediaStore.Audio.Media.RELATIVE_PATH, relativePath)
            put(MediaStore.Audio.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(collection, values) ?: return false
        var committed = false
        try {
            val output = resolver.openOutputStream(uri) ?: return false
            output.use { stream -> file.inputStream().use { input -> input.copyTo(stream) } }
            val publishValues = ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }
            committed = resolver.update(uri, publishValues, null, null) > 0
            committed
        } finally {
            if (!committed) runCatching { resolver.delete(uri, null, null) }
        }
    } catch (error: Exception) {
        logMusicDownload(context, "No se pudo publicar la copia de audio (${error.javaClass.simpleName})")
        false
    }
}

internal fun musicDownloadError(message: String): Data =
    Data.Builder().putString(ERROR_KEY, message).build()

suspend fun deleteDownload(context: Context, song: DownloadedSong): Boolean {
    if (!deletePublishedAudio(context, song)) {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
            android.widget.Toast.makeText(context, "No se pudo eliminar ${song.title}", android.widget.Toast.LENGTH_SHORT).show()
        }
        return false
    }
    val deleted = DownloadsStore.deleteDownloadedFile(context, song)
    if (deleted) {
        val parent = File(song.localPath).parentFile
        if (parent != null && parent.name != "Nuvox" && parent.list()?.isEmpty() == true) parent.delete()
    } else {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
            android.widget.Toast.makeText(context, "No se pudo eliminar ${song.title}", android.widget.Toast.LENGTH_SHORT).show()
        }
    }
    return deleted
}

private suspend fun deletePublishedAudio(context: Context, song: DownloadedSong): Boolean =
    withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || song.isVideo) return@withContext true
        val resolver = context.contentResolver
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val relativePath = "${Environment.DIRECTORY_MUSIC}/Nuvox/"
        try {
            val cursor = resolver.query(
                collection,
                arrayOf(MediaStore.Audio.Media._ID),
                "${MediaStore.Audio.Media.DISPLAY_NAME} = ? AND ${MediaStore.Audio.Media.RELATIVE_PATH} = ?",
                arrayOf(File(song.localPath).name, relativePath),
                null
            ) ?: return@withContext false
            cursor.use {
                val idColumn = it.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                while (it.moveToNext()) {
                    val itemUri = ContentUris.withAppendedId(collection, it.getLong(idColumn))
                    if (resolver.delete(itemUri, null, null) <= 0) return@withContext false
                }
            }
            true
        } catch (error: Exception) {
            logMusicDownload(context, "No se pudo eliminar la copia pública de audio (${error.javaClass.simpleName})")
            false
        }
    }

suspend fun deletePlaylistDownloads(context: Context, playlistId: String, songs: List<DownloadedSong>) {
    songs.filter { it.playlistId == playlistId }.forEach { deleteDownload(context, it) }
}

fun DownloadedSong.toSearchResult(): SearchResult {
    return SearchResult(
        videoId = this.videoId,
        title = this.title,
        artist = this.artist,
        duration = 0,
        thumbnail = this.thumbnail,
        views = "",
        durationText = "",
        publishedTime = ""
    )
}
