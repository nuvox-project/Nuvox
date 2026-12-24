package com.marco.nuvox.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.marco.nuvox.data.DownloadMatcher
import com.marco.nuvox.data.DownloadedSong
import com.marco.nuvox.data.DownloadsStore
import com.marco.nuvox.data.FavoriteSong
import com.marco.nuvox.data.ImportProgress
import com.marco.nuvox.data.ImportTrack
import com.marco.nuvox.data.MediaImportPreview
import com.marco.nuvox.data.MediaLinkImporter
import com.marco.nuvox.data.PlaylistsStore
import com.marco.nuvox.data.SearchResult
import com.marco.nuvox.data.toFavoriteSong
import com.marco.nuvox.util.PlatformLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlaylistImportDialog(
    context: Any,
    initialLink: String,
    startImmediately: Boolean = false,
    dialogModifier: Modifier = Modifier,
    dialogProperties: DialogProperties = DialogProperties(),
    existingDownloads: List<DownloadedSong>? = null,
    coverImage: (@Composable (url: String, modifier: Modifier) -> Unit)? = null,
    onDownloadSelected: ((preview: MediaImportPreview, selectedTracks: List<ImportTrack>, saveInSubfolder: Boolean) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val storeDownloads by remember(context) {
        DownloadsStore.getDownloads(context)
    }.collectAsState(initial = emptyList())
    val activeDownloads = existingDownloads ?: storeDownloads

    var link by remember(initialLink) { mutableStateOf(initialLink) }
    var inspectJob by remember { mutableStateOf<Job?>(null) }
    var saveJob by remember { mutableStateOf<Job?>(null) }
    var loadingProgress by remember { mutableStateOf<ImportProgress?>(null) }
    var saveStatus by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var preview by remember(initialLink) { mutableStateOf<MediaImportPreview?>(null) }

    var searchQuery by remember { mutableStateOf("") }
    var hideAlreadyDownloaded by remember { mutableStateOf(false) }
    var selectedKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var saveInSubfolder by remember { mutableStateOf(true) }

    val importing = inspectJob != null
    val saving = saveJob != null
    val detectedLink = remember(link) { MediaLinkImporter.detectLink(link) }

    fun startInspection(targetLink: String) {
        inspectJob?.cancel()
        error = null
        preview = null
        searchQuery = ""
        hideAlreadyDownloaded = false
        selectedKeys = emptySet()
        loadingProgress = ImportProgress(0, null, "Analizando enlace…")
        inspectJob = scope.launch {
            try {
                val loaded = MediaLinkImporter.inspectLink(
                    text = targetLink,
                    existingDownloads = activeDownloads,
                    onProgress = { progress -> loadingProgress = progress }
                )
                if (loaded.tracks.isEmpty()) {
                    error = "No se encontraron canciones para importar."
                } else {
                    preview = loaded
                    selectedKeys = DownloadMatcher.defaultSelectionKeys(loaded.tracks)
                    saveInSubfolder = loaded.tracks.size > 1
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                PlatformLog.w("NuvoxPlaylistImport", "Falló la inspección del enlace", e)
                error = e.message ?: "No se pudo leer el enlace. Verificá que sea público y volvé a intentar."
            } finally {
                inspectJob = null
                loadingProgress = null
            }
        }
    }

    LaunchedEffect(initialLink, startImmediately) {
        if (startImmediately && initialLink.isNotBlank()) {
            startInspection(initialLink)
        }
    }

    // Si cambian las descargas locales mientras está abierta la vista previa, actualizamos el cruce.
    val syncedPreview = remember(preview, activeDownloads) {
        preview?.let { p ->
            p.copy(tracks = DownloadMatcher.markAlreadyDownloaded(p.tracks, activeDownloads))
        }
    }

    val allAvailableTracks = remember(syncedPreview) {
        syncedPreview?.tracks?.filter { it.available }.orEmpty()
    }
    val visibleTracks = remember(syncedPreview, searchQuery, hideAlreadyDownloaded) {
        syncedPreview?.let {
            DownloadMatcher.filterTracks(it.tracks, searchQuery, hideAlreadyDownloaded)
        }.orEmpty()
    }
    val selectedTracks = remember(syncedPreview, selectedKeys) {
        syncedPreview?.tracks?.filter { it.available && it.key in selectedKeys }.orEmpty()
    }
    val alreadyDownloadedCount = remember(syncedPreview) {
        syncedPreview?.tracks?.count { it.alreadyDownloaded } ?: 0
    }
    val unavailableCount = remember(syncedPreview) {
        syncedPreview?.tracks?.count { !it.available } ?: 0
    }
    val allAvailableSelected = allAvailableTracks.isNotEmpty() &&
        selectedTracks.size == allAvailableTracks.size

    AlertDialog(
        onDismissRequest = {
            if (!saving) {
                inspectJob?.cancel()
                onDismiss()
            }
        },
        modifier = dialogModifier,
        properties = dialogProperties,
        title = {
            Text(
                text = if (syncedPreview == null) "Importar o descargar por link" else "Vista previa de importación",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (syncedPreview == null) {
                    OutlinedTextField(
                        value = link,
                        onValueChange = {
                            link = it
                            error = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Link de YouTube, YT Music, Spotify, Deezer, Apple, Tidal, Qobuz o Archive.org") },
                        singleLine = true,
                        enabled = !importing
                    )

                    if (detectedLink != null && !importing) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "Detectado: ${detectedLink.platform.displayName} · ${detectedLink.kind.displayName}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }

                    if (importing) {
                        val prog = loadingProgress
                        val total = prog?.totalCount
                        val loaded = prog?.loadedCount ?: 0
                        if (total != null && total > 0) {
                            LinearProgressIndicator(
                                progress = { (loaded.toFloat() / total).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                        val statusText = when {
                            prog == null -> "Cargando canciones…"
                            loaded > 0 && total != null && total > 0 -> "Cargando canciones: $loaded / $total…"
                            loaded > 0 -> "Cargando canciones: $loaded…"
                            prog.message.isNotBlank() -> prog.message
                            else -> "Cargando canciones…"
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(statusText, style = MaterialTheme.typography.bodySmall)
                            TextButton(onClick = { inspectJob?.cancel() }) {
                                Text("Cancelar")
                            }
                        }
                    }
                } else {
                    // Cabecera con portada, título y plataforma detectada
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (coverImage != null && syncedPreview.thumbnail.isNotBlank()) {
                            coverImage(
                                syncedPreview.thumbnail,
                                Modifier.size(56.dp).clip(RoundedCornerShape(8.dp))
                            )
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "${syncedPreview.platform.displayName} · ${syncedPreview.kind.displayName}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                            Text(
                                text = syncedPreview.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            val summaryParts = buildList {
                                add("${syncedPreview.tracks.size} canciones")
                                if (alreadyDownloadedCount > 0) add("$alreadyDownloadedCount ya descargadas")
                                if (unavailableCount > 0) add("$unavailableCount no disponibles")
                            }
                            Text(
                                text = summaryParts.joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(
                            enabled = !saving,
                            onClick = {
                                preview = null
                                error = null
                            }
                        ) {
                            Text("Cambiar link")
                        }
                    }

                    syncedPreview.notice?.let { notice ->
                        Surface(
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = notice,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                            )
                        }
                    }

                    // Buscador interno para listas largas
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Filtrar canciones por título o artista") },
                        singleLine = true,
                        enabled = !saving
                    )

                    // Controles rápidos explícitos
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(
                            enabled = !saving && visibleTracks.any { it.available },
                            onClick = {
                                val toAdd = visibleTracks.filter { it.available }.map { it.key }
                                selectedKeys = selectedKeys + toAdd
                            }
                        ) {
                            Text("Seleccionar todas")
                        }
                        OutlinedButton(
                            enabled = !saving && selectedKeys.isNotEmpty(),
                            onClick = { selectedKeys = emptySet() }
                        ) {
                            Text("Ninguna")
                        }
                        FilterChip(
                            selected = hideAlreadyDownloaded,
                            onClick = { hideAlreadyDownloaded = !hideAlreadyDownloaded },
                            enabled = !saving,
                            label = { Text("Ocultar ya descargadas") }
                        )
                    }

                    HorizontalDivider()

                    // Lista scrolleable con checkboxes
                    if (visibleTracks.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "No hay canciones que coincidan con el filtro actual.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 120.dp, max = 300.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            items(visibleTracks, key = { it.key }) { track ->
                                val checked = track.available && track.key in selectedKeys
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable(enabled = track.available && !saving) {
                                            selectedKeys = if (checked) {
                                                selectedKeys - track.key
                                            } else {
                                                selectedKeys + track.key
                                            }
                                        }
                                        .padding(horizontal = 4.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = checked,
                                        enabled = track.available && !saving,
                                        onCheckedChange = { isChecked ->
                                            selectedKeys = if (isChecked) {
                                                selectedKeys + track.key
                                            } else {
                                                selectedKeys - track.key
                                            }
                                        }
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = track.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            color = if (track.available) {
                                                MaterialTheme.colorScheme.onSurface
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        )
                                        val meta = buildList {
                                            if (track.artist.isNotBlank()) add(track.artist)
                                            if (track.durationSeconds > 0) add(formatTrackDuration(track.durationSeconds))
                                            if (!track.available && !track.unavailableReason.isNullOrBlank()) {
                                                add(track.unavailableReason)
                                            }
                                        }.joinToString(" · ")
                                        if (meta.isNotBlank()) {
                                            Text(
                                                text = meta,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(6.dp))
                                    val formatLabel = track.directFormatLabel
                                    if (track.alreadyDownloaded) {
                                        BadgePill("Ya descargada", isWarning = false)
                                    } else if (!track.available) {
                                        BadgePill("No disponible", isWarning = true)
                                    } else if (!formatLabel.isNullOrBlank()) {
                                        BadgePill(formatLabel, isWarning = false)
                                    }
                                }
                            }
                        }
                    }

                    // Opción de subcarpeta para descargas de playlists/álbumes
                    if (onDownloadSelected != null && syncedPreview.tracks.size > 1) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !saving) { saveInSubfolder = !saveInSubfolder }
                                .padding(top = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = saveInSubfolder,
                                enabled = !saving,
                                onCheckedChange = { saveInSubfolder = it }
                            )
                            Text(
                                text = "Guardar en subcarpeta «${syncedPreview.title}»",
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (saving) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Text(
                            text = saveStatus ?: "Guardando playlist…",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }

                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            if (syncedPreview == null) {
                Button(
                    enabled = !importing && !saving && link.isNotBlank(),
                    onClick = { startInspection(link) }
                ) {
                    Text("Analizar link")
                }
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val count = selectedTracks.size
                    OutlinedButton(
                        enabled = !saving && count > 0,
                        onClick = {
                            saveJob = scope.launch {
                                error = null
                                saveStatus = "Preparando playlist ($count canciones)…"
                                try {
                                    val favorites = resolveSelectedToFavorites(selectedTracks) { done, total ->
                                        saveStatus = "Guardando playlist: $done / $total…"
                                    }
                                    if (favorites.isEmpty()) {
                                        error = "No se pudo resolver ninguna canción seleccionada para guardar."
                                    } else {
                                        PlaylistsStore.saveNewPlaylist(context, syncedPreview.title, favorites)
                                        onDismiss()
                                    }
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    PlatformLog.w("NuvoxPlaylistImport", "Falló el guardado de la playlist", e)
                                    error = "No se pudo guardar la playlist. Volvé a intentar."
                                } finally {
                                    saveJob = null
                                    saveStatus = null
                                }
                            }
                        }
                    ) {
                        Text("Guardar playlist ($count)")
                    }
                    if (onDownloadSelected != null) {
                        val downloadLabel = if (allAvailableSelected) {
                            "Descargar todas ($count)"
                        } else {
                            "Descargar seleccionadas ($count)"
                        }
                        Button(
                            enabled = !saving && count > 0,
                            onClick = {
                                onDownloadSelected(syncedPreview, selectedTracks, saveInSubfolder)
                                onDismiss()
                            }
                        ) {
                            Text(downloadLabel)
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(
                enabled = !saving,
                onClick = {
                    inspectJob?.cancel()
                    onDismiss()
                }
            ) {
                Text(if (syncedPreview == null) "Cerrar" else "Cancelar")
            }
        }
    )
}

@Composable
private fun BadgePill(text: String, isWarning: Boolean) {
    val bg = if (isWarning) {
        MaterialTheme.colorScheme.errorContainer
    } else {
        MaterialTheme.colorScheme.secondaryContainer
    }
    val fg = if (isWarning) {
        MaterialTheme.colorScheme.onErrorContainer
    } else {
        MaterialTheme.colorScheme.onSecondaryContainer
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(text = text, style = MaterialTheme.typography.labelSmall, color = fg)
    }
}

private suspend fun resolveSelectedToFavorites(
    tracks: List<ImportTrack>,
    onProgress: (done: Int, total: Int) -> Unit
): List<FavoriteSong> {
    val semaphore = Semaphore(2)
    val progressLock = Mutex()
    var done = 0
    return coroutineScope {
        tracks.map { track ->
            async {
                val directVideoId = track.videoId
                val resolved = if (!directVideoId.isNullOrBlank()) {
                    SearchResult(
                        videoId = directVideoId,
                        title = track.title,
                        artist = track.artist,
                        duration = track.durationSeconds,
                        thumbnail = track.thumbnail,
                        views = "",
                        durationText = formatTrackDuration(track.durationSeconds),
                        publishedTime = ""
                    ).toFavoriteSong()
                } else if (!track.directAudioUrl.isNullOrBlank()) {
                    SearchResult(
                        videoId = track.sourceId ?: track.key,
                        title = track.title,
                        artist = track.artist,
                        duration = track.durationSeconds,
                        thumbnail = track.thumbnail,
                        views = "",
                        durationText = formatTrackDuration(track.durationSeconds),
                        publishedTime = ""
                    ).toFavoriteSong()
                } else {
                    semaphore.withPermit {
                        MediaLinkImporter.resolveTrackToYouTube(track)?.toFavoriteSong()
                    }
                }
                progressLock.withLock {
                    done += 1
                    onProgress(done, tracks.size)
                }
                resolved
            }
        }.awaitAll().filterNotNull()
    }
}

private fun formatTrackDuration(seconds: Int): String {
    if (seconds <= 0) return ""
    val mins = seconds / 60
    val secs = seconds % 60
    return "%d:%02d".format(mins, secs)
}
