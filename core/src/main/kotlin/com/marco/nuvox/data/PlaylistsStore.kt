package com.marco.nuvox.data

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

// Modelo de una playlist propia del usuario.
@Serializable
data class Playlist(
    val id: String,
    val name: String,
    val songs: List<FavoriteSong> = emptyList(),
    val createdAt: Long
)

object PlaylistsStore {
    private fun ds(context: Any) = NuvoxDataStores.get(context, "nuvox_playlists")

    private val PLAYLISTS_KEY = stringPreferencesKey("playlists_list")

    // Escucha todas las playlists en tiempo real
    fun getPlaylists(context: Any): Flow<List<Playlist>> {
        return ds(context).data.map { preferences ->
            val jsonString = preferences[PLAYLISTS_KEY] ?: "[]"
            try {
                Json.decodeFromString<List<Playlist>>(jsonString)
            } catch (e: Exception) {
                emptyList()
            }
        }
    }

    // Crea una playlist nueva vacía con el nombre indicado
    suspend fun createPlaylist(context: Any, name: String) {
        createLocalPlaylist(context, name)
    }

    suspend fun createLocalPlaylist(context: Any, name: String, songs: List<FavoriteSong> = emptyList()) {
        saveNewPlaylist(context, validatedName(name), songs.distinctBy { it.videoId })
    }

    suspend fun renamePlaylist(context: Any, playlistId: String, name: String) {
        val cleanName = validatedName(name)
        editPlaylists(context) { playlists ->
            playlists.map { if (it.id == playlistId) it.copy(name = cleanName) else it }
        }
    }

    suspend fun movePlaylist(context: Any, playlistId: String, delta: Int) {
        editPlaylists(context) { playlists ->
            val index = playlists.indexOfFirst { it.id == playlistId }
            val target = index + delta
            if (index < 0 || target !in playlists.indices) playlists
            else playlists.toMutableList().apply { add(target, removeAt(index)) }
        }
    }

    private fun validatedName(name: String): String = name.trim().also {
        require(it.isNotEmpty()) { "El nombre de la playlist no puede estar vacío." }
    }

    private suspend fun editPlaylists(context: Any, transform: (List<Playlist>) -> List<Playlist>) {
        ds(context).edit { preferences ->
            val current = Json.libraryListOrNull<Playlist>(preferences[PLAYLISTS_KEY] ?: "[]") ?: return@edit
            val updated = transform(current)
            if (updated != current) preferences[PLAYLISTS_KEY] = Json.encodeToString(updated)
        }
    }

    suspend fun deduplicatePlaylists(context: Any, playlistIds: Set<String>): Int {
        var removed = 0
        editPlaylists(context) { playlists ->
            playlists.map { playlist ->
                if (playlist.id !in playlistIds) playlist
                else {
                    val uniqueSongs = playlist.songs.distinctBy { it.videoId }
                    removed += playlist.songs.size - uniqueSongs.size
                    playlist.copy(songs = uniqueSongs)
                }
            }
        }
        return removed
    }

    // Devuelve la cantidad agregada, o null si la playlist ya no existe.
    suspend fun addSongsToPlaylist(context: Any, playlistId: String, songs: List<FavoriteSong>): Int? {
        var added: Int? = null
        editPlaylists(context) { playlists ->
            playlists.map { playlist ->
                if (playlist.id != playlistId) playlist
                else {
                    val ids = playlist.songs.mapTo(HashSet()) { it.videoId }
                    val newSongs = songs.filter { ids.add(it.videoId) }
                    added = newSongs.size
                    playlist.copy(songs = playlist.songs + newSongs)
                }
            }
        }
        return added
    }

    suspend fun saveNewPlaylist(context: Any, name: String, songs: List<FavoriteSong>) {
        ds(context).edit { preferences ->
            val currentJson = preferences[PLAYLISTS_KEY] ?: "[]"
            val currentList = Json.libraryListOrNull<Playlist>(currentJson)?.toMutableList() ?: return@edit

            val newPlaylist = Playlist(
                id = UUID.randomUUID().toString(),
                name = name,
                songs = songs,
                createdAt = System.currentTimeMillis()
            )
            currentList.add(0, newPlaylist)

            preferences[PLAYLISTS_KEY] = Json.encodeToString(currentList)
        }
    }

    // Crea y guarda en Tu Biblioteca una playlist completa generada a partir de una canción semilla
    suspend fun createMixPlaylistFromSong(
        context: Any,
        seedSong: SearchResult,
        relatedSongs: List<SearchResult>,
        customName: String? = null
    ): Playlist {
        val playlistName = customName?.takeIf { it.isNotBlank() } ?: "Mix: ${seedSong.title}"
        val allTracks = (listOf(seedSong) + relatedSongs)
            .filter { it.videoId.isNotBlank() }
            .distinctBy { it.videoId }
            .map { it.toFavoriteSong() }

        val createdPlaylist = Playlist(
            id = UUID.randomUUID().toString(),
            name = playlistName,
            songs = allTracks,
            createdAt = System.currentTimeMillis()
        )

        ds(context).edit { preferences ->
            val currentJson = preferences[PLAYLISTS_KEY] ?: "[]"
            val currentList = Json.libraryListOrNull<Playlist>(currentJson)?.toMutableList() ?: return@edit
            currentList.add(0, createdPlaylist)
            preferences[PLAYLISTS_KEY] = Json.encodeToString(currentList)
        }

        return createdPlaylist
    }

    // Alias para evitar cualquier error de referencia desde la UI
    suspend fun generatePlaylistFromSong(
        context: Any,
        seedSong: SearchResult,
        relatedSongs: List<SearchResult>,
        customName: String? = null
    ): Playlist {
        return createMixPlaylistFromSong(context, seedSong, relatedSongs, customName)
    }

    // Agrega una canción a una playlist existente
    suspend fun addSongToPlaylist(context: Any, playlistId: String, song: FavoriteSong, allowDuplicate: Boolean = false) {
        if (!allowDuplicate) {
            addSongsToPlaylist(context, playlistId, listOf(song))
            return
        }
        ds(context).edit { preferences ->
            val currentJson = preferences[PLAYLISTS_KEY] ?: "[]"
            val currentList = Json.libraryListOrNull<Playlist>(currentJson)?.toMutableList() ?: return@edit

            val index = currentList.indexOfFirst { it.id == playlistId }
            if (index != -1) {
                val playlist = currentList[index]
                currentList[index] = playlist.copy(songs = playlist.songs + song)
            }

            preferences[PLAYLISTS_KEY] = Json.encodeToString(currentList)
        }
    }

    // Quita una canción de una playlist
    suspend fun removeSongFromPlaylist(context: Any, playlistId: String, videoId: String) {
        ds(context).edit { preferences ->
            val currentJson = preferences[PLAYLISTS_KEY] ?: "[]"
            val currentList = Json.libraryListOrNull<Playlist>(currentJson)?.toMutableList() ?: return@edit

            val index = currentList.indexOfFirst { it.id == playlistId }
            if (index != -1) {
                val playlist = currentList[index]
                currentList[index] = playlist.copy(songs = playlist.songs.filterNot { it.videoId == videoId })
            }

            preferences[PLAYLISTS_KEY] = Json.encodeToString(currentList)
        }
    }

    // Quita varias canciones de una playlist en una sola operación
    suspend fun removeSongsFromPlaylist(context: Any, playlistId: String, videoIds: Set<String>) {
        if (videoIds.isEmpty()) return
        ds(context).edit { preferences ->
            val currentJson = preferences[PLAYLISTS_KEY] ?: "[]"
            val currentList = Json.libraryListOrNull<Playlist>(currentJson)?.toMutableList() ?: return@edit

            val index = currentList.indexOfFirst { it.id == playlistId }
            if (index != -1) {
                val playlist = currentList[index]
                currentList[index] = playlist.copy(songs = playlist.songs.filterNot { it.videoId in videoIds })
            }

            preferences[PLAYLISTS_KEY] = Json.encodeToString(currentList)
        }
    }

    // Elimina una playlist completa
    suspend fun deletePlaylist(context: Any, playlistId: String) {
        ds(context).edit { preferences ->
            val currentJson = preferences[PLAYLISTS_KEY] ?: "[]"
            val currentList = Json.libraryListOrNull<Playlist>(currentJson)?.toMutableList() ?: return@edit

            currentList.removeAll { it.id == playlistId }

            preferences[PLAYLISTS_KEY] = Json.encodeToString(currentList)
        }
    }

    internal suspend fun mergeConnectPlaylists(context: Any, playlists: List<Playlist>) {
        if (playlists.isEmpty()) return
        ds(context).edit { preferences ->
            val current = Json.decodeFromString<List<Playlist>>(preferences[PLAYLISTS_KEY] ?: "[]")
            val merged = com.marco.nuvox.connect.mergeConnectPlaylists(current, playlists)
            if (merged != current) preferences[PLAYLISTS_KEY] = Json.encodeToString(merged)
        }
    }

    // Restaura playlists desde un backup
    suspend fun restorePlaylists(context: Any, playlists: List<Playlist>): Int {
        if (playlists.isEmpty()) return 0
        var imported = 0
        ds(context).edit { preferences ->
            val currentJson = preferences[PLAYLISTS_KEY] ?: "[]"
            val currentList = Json.decodeFromString<List<Playlist>>(currentJson)
            val existingIds = currentList.mapTo(HashSet()) { it.id }
            val newOnes = playlists.filter { existingIds.add(it.id) }
            imported = newOnes.size
            if (imported > 0) preferences[PLAYLISTS_KEY] = Json.encodeToString(newOnes + currentList)
        }
        return imported
    }
}
