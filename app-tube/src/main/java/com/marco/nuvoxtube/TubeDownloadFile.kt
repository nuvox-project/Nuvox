package com.marco.nuvoxtube

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import com.marco.nuvox.data.AudioContainerFormat
import com.marco.nuvox.data.AudioContainerInspector
import com.marco.nuvox.data.DownloadedSong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

internal fun tubeDownloadWorkName(videoId: String, audioOnly: Boolean): String =
    "tube-download:$videoId:${if (audioOnly) "audio" else "video"}"

internal fun DownloadedSong.legacyTubeSibling(directory: File): DownloadedSong? {
    val file = File(localPath).canonicalFile
    if (file.parentFile != directory.canonicalFile) return null
    val audioExtensions = AudioContainerFormat.entries.map { it.extension }
    val videoExtensions = listOf("mp4")
    val expectedExtensions = if (isVideo) videoExtensions else audioExtensions
    val siblingExtensions = if (isVideo) audioExtensions else videoExtensions
    if (expectedExtensions.none { ext -> file.name.endsWith(" - $videoId.$ext", ignoreCase = true) }) {
        return null
    }
    val sibling = siblingExtensions.asSequence()
        .map { other -> File(file.parentFile, "${file.nameWithoutExtension}.$other").canonicalFile }
        .firstOrNull { candidate ->
            candidate.parentFile == file.parentFile && candidate.isFile && candidate.length() > 0L
        } ?: return null
    return copy(localPath = sibling.absolutePath, isVideo = !isVideo, downloadedAt = sibling.lastModified())
}

private val publicationLock = Mutex()

internal suspend fun publishTubeDownload(staging: File?, destination: File, register: suspend () -> Boolean) {
    publicationLock.withLock {
        // Una cancelación entre el movimiento y el registro dejaría un archivo huérfano.
        withContext(NonCancellable) {
            val created = !destination.exists()
            if (created && (staging == null || !staging.renameTo(destination))) {
                throw IOException("No se pudo guardar la descarga")
            }
            if (!destination.isFile || destination.length() == 0L) {
                throw IOException("La descarga guardada está vacía o no es un archivo")
            }
            val registered = try {
                register()
            } catch (e: Exception) {
                if (created && !destination.delete()) {
                    e.addSuppressed(IOException("No se pudo revertir el archivo de la descarga"))
                }
                throw e
            }
            if (!registered && created && !destination.delete()) {
                throw IOException("No se pudo limpiar la descarga duplicada")
            }
        }
    }
}

/**
 * Publica una copia visible en el almacenamiento compartido del teléfono (MediaStore)
 * desde Android 10+ para que aparezca en Mis Archivos, Galería y reproductores externos:
 *  - Solo audio -> Music/NuvoxTube/
 *  - Video MP4  -> Movies/NuvoxTube/
 */
internal fun publishTubeMediaToPublicStorage(
    context: Context,
    file: File,
    isVideo: Boolean
): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return true
    if (!file.isFile || file.length() <= 0L) return false

    val resolver = context.contentResolver
    val collection = if (isVideo) {
        MediaStore.Video.Media.EXTERNAL_CONTENT_URI
    } else {
        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
    }
    val relativePath = if (isVideo) {
        "${Environment.DIRECTORY_MOVIES}/NuvoxTube/"
    } else {
        "${Environment.DIRECTORY_MUSIC}/NuvoxTube/"
    }
    val mimeType = if (isVideo) {
        "video/mp4"
    } else {
        AudioContainerInspector.detect(file)?.mimeType ?: "audio/mp4"
    }

    return try {
        val existing = resolver.query(
            collection,
            arrayOf(MediaStore.MediaColumns._ID),
            "${MediaStore.MediaColumns.DISPLAY_NAME} = ? AND ${MediaStore.MediaColumns.RELATIVE_PATH} = ?",
            arrayOf(file.name, relativePath),
            null
        )?.use { it.moveToFirst() } == true
        if (existing) return true

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
            put(MediaStore.MediaColumns.TITLE, file.nameWithoutExtension)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(collection, values) ?: return false
        var committed = false
        try {
            val output = resolver.openOutputStream(uri) ?: return false
            output.use { stream -> file.inputStream().use { input -> input.copyTo(stream) } }
            val ready = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            committed = resolver.update(uri, ready, null, null) > 0
            committed
        } finally {
            if (!committed) runCatching { resolver.delete(uri, null, null) }
        }
    } catch (e: Exception) {
        Log.w("NuvoxTube", "No se pudo publicar en almacenamiento compartido (${e.javaClass.simpleName})")
        false
    }
}

internal suspend fun deleteTubePublicMedia(context: Context, song: DownloadedSong): Boolean =
    withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return@withContext true
        val resolver = context.contentResolver
        val collection = if (song.isVideo) {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }
        val relativePath = if (song.isVideo) {
            "${Environment.DIRECTORY_MOVIES}/NuvoxTube/"
        } else {
            "${Environment.DIRECTORY_MUSIC}/NuvoxTube/"
        }
        val displayName = File(song.localPath).name
        try {
            val cursor = resolver.query(
                collection,
                arrayOf(MediaStore.MediaColumns._ID),
                "${MediaStore.MediaColumns.DISPLAY_NAME} = ? AND ${MediaStore.MediaColumns.RELATIVE_PATH} = ?",
                arrayOf(displayName, relativePath),
                null
            ) ?: return@withContext true
            cursor.use {
                val idColumn = it.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                while (it.moveToNext()) {
                    val itemUri = ContentUris.withAppendedId(collection, it.getLong(idColumn))
                    resolver.delete(itemUri, null, null)
                }
            }
            true
        } catch (e: Exception) {
            Log.w("NuvoxTube", "No se pudo eliminar copia pública (${e.javaClass.simpleName})")
            false
        }
    }
