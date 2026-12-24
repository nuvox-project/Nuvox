package com.marco.nuvox.data

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class DownloadedSong(
    val videoId: String,
    val title: String,
    val artist: String,
    val thumbnail: String,
    val localPath: String,
    val downloadedAt: Long,
    val isVideo: Boolean = false,
    /** ID de la playlist de origen (null = descarga suelta). */
    val playlistId: String? = null,
    /** Nombre de la playlist de origen, tal como se mostraba en la UI. */
    val playlistName: String? = null,
    /** Thumbnail de portada de la playlist, usado para el encabezado de carpeta. */
    val playlistThumbnail: String? = null,
    /** ID externo de la pista en su plataforma de origen (Spotify/Deezer/Archive/etc.). */
    val sourceId: String? = null,
    /** Código ISRC internacional si estaba disponible al descargar. */
    val isrc: String? = null
)

object DownloadsStore {
    private val DOWNLOADED_SONGS_KEY = stringPreferencesKey("downloaded_songs")

    private val jsonParser = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private fun ds(context: Any) = NuvoxDataStores.get(context, "downloads_prefs")

    fun getDownloads(context: Any): Flow<List<DownloadedSong>> {
        return ds(context).data.map { preferences ->
            val jsonString = preferences[DOWNLOADED_SONGS_KEY] ?: "[]"
            try {
                jsonParser.decodeFromString<List<DownloadedSong>>(jsonString)
            } catch (e: Exception) {
                emptyList()
            }
        }
    }

    suspend fun addDownload(context: Any, song: DownloadedSong) {
        writeDownload(context, song, replaceExisting = true)
    }

    suspend fun restoreDownload(context: Any, song: DownloadedSong): Boolean =
        writeDownload(context, song, replaceExisting = false)

    private suspend fun writeDownload(context: Any, song: DownloadedSong, replaceExisting: Boolean): Boolean {
        var saved = false
        ds(context).edit { preferences ->
            val jsonString = preferences[DOWNLOADED_SONGS_KEY] ?: "[]"
            val current = jsonParser.decodeFromString<List<DownloadedSong>>(jsonString)
            val sameVariant: (DownloadedSong) -> Boolean = {
                it.videoId == song.videoId && it.isVideo == song.isVideo
            }
            if (!replaceExisting && current.any { sameVariant(it) && java.io.File(it.localPath).isFile }) {
                return@edit
            }
            preferences[DOWNLOADED_SONGS_KEY] = jsonParser.encodeToString(listOf(song) + current.filterNot(sameVariant))
            saved = true
        }
        return saved
    }

    /** Borra el archivo y quita su registro solo si la operación terminó. */
    suspend fun deleteDownloadedFile(context: Any, song: DownloadedSong): Boolean =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            var deleted = false
            try {
                ds(context).edit { prefs ->
                    val songs = jsonParser.decodeFromString<List<DownloadedSong>>(prefs[DOWNLOADED_SONGS_KEY] ?: "[]")
                    if (song !in songs) return@edit
                    val file = java.io.File(song.localPath)
                    if (file.exists() && !file.delete()) return@edit
                    prefs[DOWNLOADED_SONGS_KEY] = jsonParser.encodeToString(songs - song)
                    deleted = true
                }
                deleted
            } catch (e: java.io.IOException) {
                false
            } catch (e: SecurityException) {
                false
            }
        }

    suspend fun removeDownload(context: Any, videoId: String) {
        ds(context).edit { preferences ->
            val jsonString = preferences[DOWNLOADED_SONGS_KEY] ?: "[]"
            val currentList = jsonParser.libraryListOrNull<DownloadedSong>(jsonString)?.toMutableList() ?: return@edit

            currentList.removeAll { it.videoId == videoId }
            preferences[DOWNLOADED_SONGS_KEY] = jsonParser.encodeToString(currentList)
        }
    }

    /** Elimina todas las canciones que pertenezcan a [playlistId]. */
    suspend fun removePlaylistDownloads(context: Any, playlistId: String) {
        ds(context).edit { preferences ->
            val jsonString = preferences[DOWNLOADED_SONGS_KEY] ?: "[]"
            val currentList = jsonParser.libraryListOrNull<DownloadedSong>(jsonString)?.toMutableList() ?: return@edit
            currentList.removeAll { it.playlistId == playlistId }
            preferences[DOWNLOADED_SONGS_KEY] = jsonParser.encodeToString(currentList)
        }
    }
}
