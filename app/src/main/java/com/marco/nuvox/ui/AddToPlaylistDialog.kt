package com.marco.nuvox.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.marco.nuvox.data.PlaylistsStore
import com.marco.nuvox.data.SearchResult
import com.marco.nuvox.data.toFavoriteSong
import kotlinx.coroutines.launch

// Diálogo reutilizable: lista las playlists del usuario para agregar una o más
// canciones, y además permite crear una playlist nueva en el acto (ideal para
// guardar toda la cola o un mix sin salir del reproductor).
@Composable
fun AddToPlaylistDialog(
    songs: List<SearchResult>,
    onDismiss: () -> Unit,
    defaultNewPlaylistName: String? = null
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val playlists by PlaylistsStore.getPlaylists(context).collectAsState(initial = emptyList())

    val tracks = remember(songs) {
        songs.filter { it.videoId.isNotBlank() }.map { it.toFavoriteSong() }
    }
    var saving by remember { mutableStateOf(false) }

    fun save(action: suspend () -> String) {
        if (saving) return
        saving = true
        coroutineScope.launch {
            try {
                Toast.makeText(context, action(), Toast.LENGTH_SHORT).show()
                onDismiss()
            } catch (e: java.io.IOException) {
                Toast.makeText(context, "No se pudo guardar la playlist", Toast.LENGTH_SHORT).show()
            } finally {
                saving = false
            }
        }
    }

    var isCreatingNew by remember { mutableStateOf(defaultNewPlaylistName != null) }
    var newPlaylistName by remember(defaultNewPlaylistName) {
        mutableStateOf(
            defaultNewPlaylistName?.takeIf { it.isNotBlank() }
                ?: songs.firstOrNull()?.let { song ->
                    if (songs.size == 1) song.title else "Mix: ${song.title}"
                }.orEmpty()
        )
    }

    LibraryAlertDialog(
        scrollText = false,
        onDismissRequest = { if (!saving) onDismiss() },
        containerColor = Color(0xFF1A1A1A),
        title = {
            Text(
                text = if (songs.size > 1) "Guardar ${songs.size} canciones en playlist" else "Guardar en playlist",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
        },
        text = {
            LazyColumn(modifier = Modifier.fillMaxWidth()) {
                item {
                    Column {
                        if (isCreatingNew) {
                            OutlinedTextField(
                                value = newPlaylistName,
                                onValueChange = { newPlaylistName = it },
                                label = { Text("Nombre de la nueva playlist", color = Color(0xFFB3B3B3)) },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    focusedBorderColor = Color(0xFF1ED760),
                                    unfocusedBorderColor = Color.Gray,
                                    cursorColor = Color(0xFF1ED760)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TextButton(onClick = { isCreatingNew = false }) {
                                    Text("Cancelar", color = Color.Gray)
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Button(
                                    onClick = {
                                        val finalName = newPlaylistName.trim()
                                        save {
                                            PlaylistsStore.createLocalPlaylist(context, finalName, tracks)
                                            "Guardada en «$finalName»"
                                        }
                                    },
                                    enabled = !saving && newPlaylistName.isNotBlank() && tracks.isNotEmpty(),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color(0xFF1ED760),
                                        contentColor = Color.Black
                                    )
                                ) {
                                    Text("Crear y guardar", fontWeight = FontWeight.Bold)
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            HorizontalDivider(color = Color.White.copy(alpha = 0.1f))
                            Spacer(modifier = Modifier.height(8.dp))
                        } else {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFF1ED760).copy(alpha = 0.14f))
                                    .clickable { isCreatingNew = true }
                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = null,
                                    tint = Color(0xFF1ED760),
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = "Nueva playlist",
                                    color = Color(0xFF1ED760),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                        }

                        if (playlists.isEmpty()) {
                            if (!isCreatingNew) {
                                Text(
                                    text = "Todavía no tenés playlists guardadas. Tocá \"Nueva playlist\" arriba para crear la primera.",
                                    color = Color.Gray,
                                    fontSize = 14.sp
                                )
                            }
                        }
                    }
                }
                items(playlists, key = { it.id }) { playlist ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !saving && tracks.isNotEmpty()) {
                                save {
                                    when (val added = PlaylistsStore.addSongsToPlaylist(context, playlist.id, tracks)) {
                                        null -> "La playlist ya no existe"
                                        0 -> if (tracks.size == 1) "La canción ya está en la playlist"
                                            else "Las canciones ya están en la playlist"
                                        1 -> "Se agregó 1 canción a «${playlist.name}»"
                                        else -> "Se agregaron $added canciones a «${playlist.name}»"
                                    }
                                }
                            }
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                            contentDescription = null,
                            tint = Color.Gray,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = playlist.name,
                                color = Color.White,
                                fontSize = 16.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${playlist.songs.size} canciones",
                                color = Color.Gray,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, enabled = !saving) {
                Text("Cerrar", color = Color.Gray)
            }
        }
    )
}
