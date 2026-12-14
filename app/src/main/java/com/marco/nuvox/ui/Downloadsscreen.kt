package com.marco.nuvox.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.marco.nuvox.data.DownloadStatus
import com.marco.nuvox.data.DownloadedSong
import com.marco.nuvox.data.AlbumsStore
import com.marco.nuvox.data.DownloadsStore
import com.marco.nuvox.data.PlaylistsStore
import java.io.File
import com.marco.nuvox.data.SearchResult
import com.marco.nuvox.data.deleteDownload
import com.marco.nuvox.data.deletePlaylistDownloads
import com.marco.nuvox.data.publishAudioToMusicFolder
import com.marco.nuvox.data.toSearchResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun DownloadsScreen(
    onBackClick: () -> Unit,
    onSongClick: (List<SearchResult>, Int) -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    val downloads by DownloadsStore.getDownloads(context).collectAsState(initial = emptyList())
    val playlists by PlaylistsStore.getPlaylists(context).collectAsState(initial = emptyList())
    val albums by AlbumsStore.getSavedAlbums(context).collectAsState(initial = emptyList())
    val downloadingIds by DownloadStatus.downloading.collectAsState()

    LaunchedEffect(downloads) {
        withContext(Dispatchers.IO) {
            downloads.asSequence()
                .filterNot { it.isVideo }
                .map { File(it.localPath) }
                .filter { it.isFile }
                .forEach { publishAudioToMusicFolder(context, it) }
        }
    }

    val (playlistGroups, singleSongs) = remember(downloads, playlists, albums) {
        val groups = linkedMapOf<String, MutableList<DownloadedSong>>()
        val singles = mutableListOf<DownloadedSong>()

        downloads.forEach { song ->
            val explicitPid = song.playlistId?.takeIf { it.isNotBlank() }
            val parentFolder = runCatching { File(song.localPath).parentFile }.getOrNull()
            val diskFolderName = parentFolder?.name?.takeIf {
                it.isNotBlank() && !it.equals("Nuvox", ignoreCase = true) && !it.equals("downloads", ignoreCase = true)
            }
            val matchedPl = if (explicitPid == null) playlists.firstOrNull { pl -> pl.songs.any { it.videoId == song.videoId } } else null
            val matchedAl = if (explicitPid == null && matchedPl == null) albums.firstOrNull { al -> al.songs.any { it.videoId == song.videoId } } else null

            when {
                explicitPid != null -> groups.getOrPut(explicitPid) { mutableListOf() }.add(song)
                diskFolderName != null -> {
                    val enriched = song.copy(playlistId = "folder_$diskFolderName", playlistName = song.playlistName ?: diskFolderName)
                    groups.getOrPut("folder_$diskFolderName") { mutableListOf() }.add(enriched)
                }
                matchedPl != null -> {
                    val enriched = song.copy(playlistId = matchedPl.id, playlistName = matchedPl.name, playlistThumbnail = matchedPl.songs.firstOrNull()?.thumbnail)
                    groups.getOrPut(matchedPl.id) { mutableListOf() }.add(enriched)
                }
                matchedAl != null -> {
                    val enriched = song.copy(playlistId = matchedAl.id, playlistName = matchedAl.title, playlistThumbnail = matchedAl.thumbnail)
                    groups.getOrPut(matchedAl.id) { mutableListOf() }.add(enriched)
                }
                else -> singles.add(song)
            }
        }
        Pair(groups, singles)
    }

    var expandedPlaylists by remember { mutableStateOf(setOf<String>()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF121212))
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBackClick) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver", tint = Color.White)
            }
            Column {
                Text(
                    text = "Descargas",
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                if (downloads.isNotEmpty()) {
                    Text(
                        text = if (downloads.size == 1) "1 canción" else "${downloads.size} canciones",
                        color = Color(0xFFB3B3B3),
                        fontSize = 13.sp
                    )
                }
            }
        }

        if (downloadingIds.isNotEmpty()) {
            Text(
                text = if (downloadingIds.size == 1) "Descargando 1 canción…" else "Descargando ${downloadingIds.size} canciones…",
                color = Color(0xFF1ED760),
                fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }

        if (downloads.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(horizontal = 32.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Todavía no descargaste ninguna canción.",
                    color = Color.Gray,
                    fontSize = 16.sp
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                playlistGroups.forEach { (playlistId, songsInPlaylist) ->
                    val firstSong = songsInPlaylist.firstOrNull()
                    val playlistName = firstSong?.playlistName?.takeIf { it.isNotBlank() } ?: "Playlist descargada"
                    val coverUrl = firstSong?.playlistThumbnail?.takeIf { it.isNotBlank() } ?: firstSong?.thumbnail.orEmpty()
                    val isExpanded = expandedPlaylists.contains(playlistId)

                    item(key = "folder_$playlistId") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF1E1E1E))
                                .clickable {
                                    expandedPlaylists = if (isExpanded) {
                                        expandedPlaylists - playlistId
                                    } else {
                                        expandedPlaylists + playlistId
                                    }
                                }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AsyncImage(
                                model = coverUrl,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color.DarkGray)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = playlistName,
                                    color = Color.White,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (songsInPlaylist.size == 1) "Carpeta • 1 canción" else "Carpeta • ${songsInPlaylist.size} canciones",
                                    color = Color(0xFF1ED760),
                                    fontSize = 12.sp
                                )
                            }
                            Icon(
                                imageVector = if (isExpanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                                contentDescription = if (isExpanded) "Contraer carpeta" else "Expandir carpeta",
                                tint = Color.White
                            )
                            IconButton(onClick = {
                                coroutineScope.launch {
                                    deletePlaylistDownloads(context, playlistId, songsInPlaylist)
                                }
                            }) {
                                Icon(
                                    Icons.Rounded.Delete,
                                    contentDescription = "Eliminar carpeta completa",
                                    tint = Color(0xFFB3B3B3)
                                )
                            }
                        }
                    }

                    if (isExpanded) {
                        val playlistSearchResults = songsInPlaylist.map { it.toSearchResult() }
                        itemsIndexed(
                            items = songsInPlaylist,
                            key = { _, song -> "pl_${playlistId}_${song.videoId}" }
                        ) { index, song ->
                            DownloadedSongRow(
                                song = song,
                                isIndented = true,
                                onClick = { onSongClick(playlistSearchResults, index) },
                                onDelete = {
                                    coroutineScope.launch { deleteDownload(context, song) }
                                }
                            )
                        }
                    }
                }

                if (singleSongs.isNotEmpty() && playlistGroups.isNotEmpty()) {
                    item(key = "header_singles") {
                        Text(
                            text = "Canciones sueltas",
                            color = Color(0xFFB3B3B3),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)
                        )
                    }
                }

                val singleSearchResults = singleSongs.map { it.toSearchResult() }
                itemsIndexed(
                    items = singleSongs,
                    key = { _, song -> "single_${song.videoId}" }
                ) { index, song ->
                    DownloadedSongRow(
                        song = song,
                        isIndented = false,
                        onClick = { onSongClick(singleSearchResults, index) },
                        onDelete = {
                            coroutineScope.launch { deleteDownload(context, song) }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun DownloadedSongRow(
    song: DownloadedSong,
    isIndented: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = if (isIndented) 20.dp else 0.dp)
            .clickable { onClick() }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AsyncImage(
            model = song.thumbnail,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color.DarkGray)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.title,
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = song.artist,
                color = Color(0xFFB3B3B3),
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(onClick = onDelete) {
            Icon(
                Icons.Rounded.Delete,
                contentDescription = "Eliminar descarga",
                tint = Color(0xFFB3B3B3)
            )
        }
    }
}
