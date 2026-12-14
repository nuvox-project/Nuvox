package com.marco.nuvox.data

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

// Snapshot completo de un álbum de catálogo guardado por el usuario. Mismo
// criterio que Playlist: se guarda la lista de canciones en el momento de
// guardar (no se vuelve a pedir a YT Music cada vez que se abre desde
// Biblioteca), reusando FavoriteSong como modelo de canción.
@Serializable
data class SavedAlbum(
    val id: String, // browseId del álbum en YT Music (MPRE...)
    val title: String,
    val artist: String,
    val thumbnail: String,
    val songs: List<FavoriteSong> = emptyList(),
    val savedAt: Long
)

object AlbumsStore {
    private val ALBUMS_KEY = stringPreferencesKey("albums_list")

    private fun ds(context: Any) = NuvoxDataStores.get(context, "nuvox_albums")

    // Escucha todos los álbumes guardados en tiempo real
    fun getSavedAlbums(context: Any): Flow<List<SavedAlbum>> {
        return ds(context).data.map { preferences ->
            val jsonString = preferences[ALBUMS_KEY] ?: "[]"
            try {
                Json.decodeFromString<List<SavedAlbum>>(jsonString)
            } catch (e: Exception) {
                emptyList()
            }
        }
    }

    // Helper puro, mismo criterio que PinsStore.isPinned — para pintar el
    // ícono de guardado sin leer el DataStore de nuevo.
    fun isSaved(albums: List<SavedAlbum>, albumId: String): Boolean {
        return albums.any { it.id == albumId }
    }

    // Guarda un álbum nuevo (evita duplicados por id, lo manda al principio)
    suspend fun saveAlbum(context: Any, album: SavedAlbum) {
        ds(context).edit { preferences ->
            val currentJson = preferences[ALBUMS_KEY] ?: "[]"
            val currentList = Json.libraryListOrNull<SavedAlbum>(currentJson)?.toMutableList() ?: return@edit

            val alreadyExists = currentList.any { it.id == album.id }
            if (!alreadyExists) {
                currentList.add(0, album)
            }

            preferences[ALBUMS_KEY] = Json.encodeToString(currentList)
        }
    }

    // Quita un álbum guardado
    suspend fun removeAlbum(context: Any, albumId: String) {
        ds(context).edit { preferences ->
            val currentJson = preferences[ALBUMS_KEY] ?: "[]"
            val currentList = Json.libraryListOrNull<SavedAlbum>(currentJson)?.toMutableList() ?: return@edit

            currentList.removeAll { it.id == albumId }

            preferences[ALBUMS_KEY] = Json.encodeToString(currentList)
        }
    }

    // Guarda si no estaba guardado, lo quita si ya estaba. Devuelve el
    // estado nuevo (true = quedó guardado, false = se quitó) para que la UI
    // no tenga que esperar la próxima emisión del Flow.
    suspend fun toggleAlbumSaved(context: Any, album: SavedAlbum): Boolean {
        var nowSaved = false
        ds(context).edit { preferences ->
            val currentJson = preferences[ALBUMS_KEY] ?: "[]"
            val currentList = Json.libraryListOrNull<SavedAlbum>(currentJson)?.toMutableList() ?: return@edit

            val existingIndex = currentList.indexOfFirst { it.id == album.id }
            if (existingIndex != -1) {
                currentList.removeAt(existingIndex)
                nowSaved = false
            } else {
                currentList.add(0, album)
                nowSaved = true
            }

            preferences[ALBUMS_KEY] = Json.encodeToString(currentList)
        }
        return nowSaved
    }
}
