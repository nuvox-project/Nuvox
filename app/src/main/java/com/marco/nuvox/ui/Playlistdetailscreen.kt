package com.marco.nuvox.ui

import android.content.Context
import android.content.Intent
import android.graphics.drawable.BitmapDrawable
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OndemandVideo
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.marco.nuvox.data.AlbumOrPlaylistDetails
import com.marco.nuvox.data.AlbumsStore
import com.marco.nuvox.data.AppSettings
import com.marco.nuvox.data.MixedSearchItem
import com.marco.nuvox.data.SearchKind
import com.marco.nuvox.data.FavoritesStore
import com.marco.nuvox.data.PinResult
import com.marco.nuvox.data.PinnedItem
import com.marco.nuvox.data.PinnedItemType
import com.marco.nuvox.data.PinsStore
import com.marco.nuvox.data.PlaylistHeader
import com.marco.nuvox.data.PlaylistsStore
import com.marco.nuvox.data.SavedAlbum
import com.marco.nuvox.data.SearchResult
import com.marco.nuvox.data.YTMusicApi
import com.marco.nuvox.data.DownloadStatus
import com.marco.nuvox.data.DownloadsStore
import com.marco.nuvox.data.downloadSong
import com.marco.nuvox.data.toFavoriteSong
import com.marco.nuvox.data.toSearchResult
import com.marco.nuvox.player.SimilarSongsEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI

private val PLAY_COUNT_REGEX = Regex(
    pattern = """^\d+([.,]\d+)?\s*[KMBkmbMm]?\s*(de\s+)?(reproducciones|vistas|views|plays|oyentes|suscriptores).*$""",
    option = RegexOption.IGNORE_CASE
)

private val DURATION_ONLY_REGEX = Regex("""^\d{1,2}:\d{2}(:\d{2})?$""")

private fun isPlayCountOrNoise(text: String): Boolean {
    val trimmed = text.trim()
    if (trimmed.isBlank()) return true
    if (PLAY_COUNT_REGEX.matches(trimmed)) return true
    if (DURATION_ONLY_REGEX.matches(trimmed)) return true
    val lower = trimmed.lowercase()
    return lower.endsWith("reproducciones") ||
            lower.endsWith("vistas") ||
            lower.endsWith("views") ||
            lower.endsWith("plays")
}

private fun sanitizeTrackArtist(rawArtist: String, fallbackArtist: String?): String {
    val parts = rawArtist
        .split("•", "·", "|")
        .map { it.trim() }
        .filter { it.isNotBlank() && !isPlayCountOrNoise(it) }

    if (parts.isNotEmpty()) {
        return parts.first()
    }

    val cleanFallback = fallbackArtist?.trim()
        ?.takeIf { it.isNotBlank() && !it.equals("YouTube Music", ignoreCase = true) && !isPlayCountOrNoise(it) }

    return cleanFallback ?: ""
}

private fun fetchRealArtistForVideo(videoId: String): String? {
    return try {
        val url = URI.create("https://www.youtube.com/oembed?url=https://www.youtube.com/watch?v=$videoId&format=json").toURL()
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 5_000
            readTimeout = 5_000
        }
        val author = if (conn.responseCode in 200..299) {
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            JSONObject(body).optString("author_name")
                .removeSuffix(" - Topic")
                .removeSuffix("VEVO")
                .trim()
                .takeIf { it.isNotBlank() }
        } else null
        conn.disconnect()
        author
    } catch (_: Exception) {
        null
    }
}

/** Color promedio de la portada (oscurecido) para teñir el degradado de la cabecera, como Spotify. */
private suspend fun dominantColorOf(context: Context, url: String): Color? = withContext(Dispatchers.IO) {
    try {
        val request = ImageRequest.Builder(context).data(url).allowHardware(false).size(64).build()
        val result = context.imageLoader.execute(request) as? SuccessResult ?: return@withContext null
        val bmp = (result.drawable as? BitmapDrawable)?.bitmap ?: return@withContext null
        var r = 0L; var g = 0L; var b = 0L; var n = 0
        for (x in 0 until bmp.width step 2) {
            for (y in 0 until bmp.height step 2) {
                val px = bmp.getPixel(x, y)
                val pr = (px shr 16) and 0xFF
                val pg = (px shr 8) and 0xFF
                val pb = px and 0xFF
                if (maxOf(pr, pg, pb) < 28 || minOf(pr, pg, pb) > 232) continue
                r += pr; g += pg; b += pb; n++
            }
        }
        if (n == 0) return@withContext null
        val f = 0.62f / 255f
        Color(red = (r / n) * f, green = (g / n) * f, blue = (b / n) * f)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
}

private fun looksLikeCatalogBrowseId(id: String): Boolean {
    return id.startsWith("VL") ||
            id.startsWith("MPRE") ||
            id.startsWith("OLAK") ||
            id.startsWith("RDCLAK") ||
            id.startsWith("PL") ||
            id.startsWith("RD")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistDetailScreen(
    playlistId: String,
    catalogTitle: String? = null,
    catalogArtist: String? = null,
    catalogThumbnail: String? = null,
    onBackClick: () -> Unit,
    onSongClick: (List<SearchResult>, Int) -> Unit,
    onArtistClick: (String) -> Unit = {},
    // Abre otra playlist/álbum (sección "También te puede gustar"). Si es null, esa sección no se muestra.
    onRelatedClick: ((String, String) -> Unit)? = null
) {
    val context = LocalContext.current
    val downloadVideos = rememberVideoDownloader()
    val coroutineScope = rememberCoroutineScope()

    val playlists by PlaylistsStore.getPlaylists(context).collectAsState(initial = emptyList())
    val localPlaylist = remember(playlists, playlistId) { playlists.find { it.id == playlistId } }

    val isCatalogAlbum = localPlaylist == null && (catalogTitle != null || looksLikeCatalogBrowseId(playlistId))

    var catalogAlbumSongs by remember(playlistId) { mutableStateOf<List<SearchResult>?>(null) }
    var catalogHeader by remember(playlistId) { mutableStateOf<PlaylistHeader?>(null) }
    var catalogAlbumLoading by remember(playlistId) { mutableStateOf(false) }
    var catalogAlbumFailed by remember(playlistId) { mutableStateOf(false) }

    var inPlaylistQuery by remember { mutableStateOf("") }
    var currentSort by remember(playlistId) { mutableStateOf(PlaylistSortOption.CUSTOM) }
    var showSortSheet by remember { mutableStateOf(false) }
    val searchFocusRequester = remember { FocusRequester() }
    var focusSearchTrigger by remember { mutableIntStateOf(0) }
    var pendingDownloadTarget by remember { mutableStateOf<List<SearchResult>?>(null) }

    LaunchedEffect(playlistId, isCatalogAlbum) {
        if (isCatalogAlbum) {
            catalogAlbumLoading = true
            catalogAlbumFailed = false
            val details: AlbumOrPlaylistDetails? = try {
                withContext(Dispatchers.IO) {
                    YTMusicApi.getAlbumOrPlaylistDetails(playlistId, catalogArtist ?: "")
                }
            } catch (_: Exception) {
                null
            }
            if (details == null || details.tracks.isEmpty()) {
                catalogAlbumFailed = true
                catalogAlbumLoading = false
            } else {
                val fallbackCreator = details.header?.creatorName ?: catalogArtist
                val sanitizedTracks = details.tracks.map { track ->
                    val cleanedArtist = sanitizeTrackArtist(track.artist, fallbackCreator)
                    track.copy(artist = cleanedArtist)
                }
                catalogAlbumSongs = sanitizedTracks
                catalogHeader = details.header
                catalogAlbumLoading = false

                val missingArtistIds = sanitizedTracks.filter { it.artist.isBlank() }.map { it.videoId }.distinct()
                if (missingArtistIds.isNotEmpty()) {
                    val resolvedMap = withContext(Dispatchers.IO) {
                        coroutineScope {
                            missingArtistIds.map { vid ->
                                async {
                                    vid to fetchRealArtistForVideo(vid)
                                }
                            }.awaitAll().toMap()
                        }
                    }
                    catalogAlbumSongs = sanitizedTracks.map { track ->
                        if (track.artist.isBlank()) {
                            val resolved = resolvedMap[track.videoId]
                            if (!resolved.isNullOrBlank()) track.copy(artist = resolved) else track
                        } else {
                            track
                        }
                    }
                }
            }
        }
    }

    val favorites by FavoritesStore.getFavorites(context).collectAsState(initial = emptyList())
    val favoriteIds = remember(favorites) { favorites.map { it.videoId }.toSet() }
    val downloads by DownloadsStore.getDownloads(context).collectAsState(initial = emptyList())
    val downloadedIds = remember(downloads) { downloads.map { it.videoId }.toSet() }
    val downloadingIds by DownloadStatus.downloading.collectAsState()

    val pins by PinsStore.getPins(context).collectAsState(initial = emptyList())
    val savedAlbums by AlbumsStore.getSavedAlbums(context).collectAsState(initial = emptyList())
    var renameText by remember(playlistId) { mutableStateOf<String?>(null) }
    var confirmDelete by remember(playlistId) { mutableStateOf(false) }
    var songForPlaylist by remember(playlistId) { mutableStateOf<SearchResult?>(null) }
    var showOptionsSheet by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    val notFound = !isCatalogAlbum && localPlaylist == null
    val catalogAlbumErrored = isCatalogAlbum && !catalogAlbumLoading && catalogAlbumFailed

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF121212))) {
        if (isCatalogAlbum && catalogAlbumLoading) {
            Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver", tint = Color.White)
                    }
                }
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Color(0xFF1ED760))
                }
            }
            return@Box
        }

        if (notFound || catalogAlbumErrored) {
            Column(
                modifier = Modifier.fillMaxSize().statusBarsPadding(),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver", tint = Color.White)
                    }
                }
                Box(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (catalogAlbumErrored)
                            "No se pudo cargar este álbum o playlist. Probá de nuevo más tarde."
                        else
                            "Esta playlist ya no existe.",
                        color = Color.Gray,
                        fontSize = 16.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
            return@Box
        }

        val displayName = catalogHeader?.title ?: localPlaylist?.name ?: catalogTitle.orEmpty()
        val songsAsResults = remember(localPlaylist, catalogAlbumSongs, catalogHeader, catalogArtist) {
            val rawList = localPlaylist?.songs?.map { it.toSearchResult() } ?: catalogAlbumSongs.orEmpty()
            val fallbackCreator = catalogHeader?.creatorName ?: catalogArtist
            rawList.map { song ->
                val cleanArtist = sanitizeTrackArtist(song.artist, fallbackCreator)
                if (cleanArtist != song.artist) song.copy(artist = cleanArtist) else song
            }
        }
        val visibleSongs = remember(songsAsResults, inPlaylistQuery, currentSort) {
            val q = inPlaylistQuery.trim()
            val filtered = if (q.isBlank()) songsAsResults
            else songsAsResults.filter {
                it.title.contains(q, ignoreCase = true) || it.artist.contains(q, ignoreCase = true)
            }
            when (currentSort) {
                PlaylistSortOption.CUSTOM -> filtered
                PlaylistSortOption.TITLE -> filtered.sortedWith(
                    compareBy<SearchResult>({ it.title.lowercase() }, { it.artist.lowercase() })
                )
                PlaylistSortOption.ARTIST -> filtered.sortedWith(
                    compareBy<SearchResult>({ it.artist.lowercase() }, { it.title.lowercase() })
                )
            }
        }
        val duplicateCount = remember(songsAsResults) {
            songsAsResults.size - songsAsResults.distinctBy { it.videoId }.size
        }

        var recommendedSongs by remember(playlistId) { mutableStateOf<List<SearchResult>>(emptyList()) }
        var isLoadingRecommendations by remember(playlistId) { mutableStateOf(false) }
        LaunchedEffect(playlistId, songsAsResults, localPlaylist) {
            recommendedSongs = emptyList()
            val seed = songsAsResults.firstOrNull()
            if (localPlaylist != null && seed != null) {
                isLoadingRecommendations = true
                recommendedSongs = try {
                    withContext(Dispatchers.IO) {
                        SimilarSongsEngine.generate(
                            context = context,
                            seed = seed,
                            limit = 12,
                            useHistory = !AppSettings.incognitoMode,
                            exclude = songsAsResults
                        )
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    emptyList()
                } finally {
                    isLoadingRecommendations = false
                }
            } else {
                isLoadingRecommendations = false
            }
        }

        val coverThumbnail = catalogHeader?.thumbnail?.takeIf { it.isNotBlank() }
            ?: localPlaylist?.songs?.firstOrNull()?.thumbnail
            ?: catalogThumbnail?.takeIf { it.isNotBlank() }
            ?: songsAsResults.firstOrNull()?.thumbnail

        val sectionLabel = if (isCatalogAlbum && playlistId.startsWith("MPRE")) "Álbum" else "Playlist"
        val pinId = localPlaylist?.id ?: playlistId
        val isPinned = remember(pins, pinId) { PinsStore.isPinned(pins, pinId, PinnedItemType.PLAYLIST) }
        val isAlbumSaved = remember(savedAlbums, playlistId, isCatalogAlbum) {
            isCatalogAlbum && AlbumsStore.isSaved(savedAlbums, playlistId)
        }

        val cleanDuplicatesAction: () -> Unit = {
            coroutineScope.launch {
                if (duplicateCount <= 0) {
                    snackbarHostState.showSnackbar("No hay canciones duplicadas en esta lista")
                } else if (localPlaylist != null) {
                    val removed = PlaylistsStore.deduplicatePlaylists(context, setOf(localPlaylist.id))
                    snackbarHostState.showSnackbar("Se limpiaron $removed canciones duplicadas")
                } else {
                    catalogAlbumSongs = catalogAlbumSongs?.distinctBy { it.videoId }
                    snackbarHostState.showSnackbar("Se ocultaron $duplicateCount canciones duplicadas")
                }
            }
        }

        val saveCopyToLocalLibraryAction: () -> Unit = {
            if (songsAsResults.isNotEmpty()) {
                coroutineScope.launch {
                    val copyName = if (localPlaylist != null) "$displayName (Copia)" else displayName.ifBlank { "Mi Playlist" }
                    withContext(Dispatchers.IO) {
                        PlaylistsStore.createMixPlaylistFromSong(
                            context = context,
                            seedSong = songsAsResults.first(),
                            relatedSongs = songsAsResults.drop(1),
                            customName = copyName
                        )
                    }
                    snackbarHostState.showSnackbar("Guardada una copia en tu Biblioteca local")
                }
            } else {
                coroutineScope.launch { snackbarHostState.showSnackbar("La lista está vacía") }
            }
        }

        val density = LocalDensity.current
        // WindowInsets.statusBars es @Composable: se lee acá, no dentro de una corrutina.
        val statusBarTopPx = WindowInsets.statusBars.getTop(density)
        val listState = rememberLazyListState()
        val screenBg = Color(0xFF121212)
        val shuffleOn by com.marco.nuvox.player.PlaybackQueue.shuffleEnabledFlow.collectAsState()

        // Color de la portada para el degradado (se calcula una vez por portada).
        var headerTint by remember(coverThumbnail) { mutableStateOf(Color(0xFF3A3A3A)) }
        LaunchedEffect(coverThumbnail) {
            if (!coverThumbnail.isNullOrBlank()) {
                dominantColorOf(context, coverThumbnail)?.let { headerTint = it }
            }
        }

        // "También te puede gustar": playlists/álbumes parecidos según el nombre.
        var relatedItems by remember(playlistId) { mutableStateOf<List<MixedSearchItem>>(emptyList()) }
        LaunchedEffect(playlistId, displayName, isCatalogAlbum) {
            if (onRelatedClick != null && isCatalogAlbum && displayName.isNotBlank()) {
                relatedItems = try {
                    YTMusicApi.searchMixed(displayName)
                        .filter {
                            (it.kind == SearchKind.PLAYLIST || it.kind == SearchKind.ALBUM) &&
                                    it.id != playlistId && it.thumbnail.isNotBlank()
                        }
                        .distinctBy { it.id }
                        .take(6)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    emptyList()
                }
            }
        }

        // 0f = cabecera completa, 1f = barra superior colapsada con título.
        val collapseThresholdPx = with(density) { 300.dp.toPx() }
        val collapse by remember {
            derivedStateOf {
                if (listState.firstVisibleItemIndex > 0) 1f
                else (listState.firstVisibleItemScrollOffset / collapseThresholdPx).coerceIn(0f, 1f)
            }
        }

        val shuffleAction: () -> Unit = {
            if (songsAsResults.isEmpty()) {
                coroutineScope.launch { snackbarHostState.showSnackbar("Esta $sectionLabel no tiene canciones") }
            } else {
                val startIndex = songsAsResults.indices.random()
                if (!com.marco.nuvox.player.PlaybackQueue.shuffleEnabledFlow.value) {
                    com.marco.nuvox.player.PlaybackQueue.toggleShuffle()
                }
                onSongClick(songsAsResults, startIndex)
            }
        }

        LaunchedEffect(focusSearchTrigger) {
            if (focusSearchTrigger > 0) {
                try {
                    searchFocusRequester.requestFocus()
                } catch (_: Exception) {
                    // La barra todavía no está compuesta (lista vacía): no hay nada que enfocar.
                }
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 120.dp)
        ) {
            // --- CABECERA estilo Spotify: degradado + portada + datos + fila de acciones ---
            item(key = "playlist_header") {
                val header = catalogHeader
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(headerTint, screenBg)))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(top = 56.dp)
                            .padding(horizontal = 16.dp)
                    ) {
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Box(
                                modifier = Modifier
                                    .size(220.dp)
                                    .shadow(20.dp, RoundedCornerShape(4.dp))
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Color(0xFF2A2A2A)),
                                contentAlignment = Alignment.Center
                            ) {
                                if (coverThumbnail != null) {
                                    AsyncImage(
                                        model = coverThumbnail,
                                        contentDescription = "Portada de $displayName",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(
                                        Icons.AutoMirrored.Rounded.QueueMusic,
                                        contentDescription = null,
                                        tint = Color(0xFF5A5A5A),
                                        modifier = Modifier.size(64.dp)
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(20.dp))
                        Text(
                            text = displayName,
                            color = Color.White,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )

                        if (header != null) {
                            if (header.subtitleText.isNotBlank()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(text = header.subtitleText, color = Color(0xFFB3B3B3), fontSize = 13.sp)
                            }
                            val creatorName = header.creatorName
                            if (!creatorName.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.clickable { onArtistClick(creatorName) }
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF1ED760)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = creatorName.first().uppercase(),
                                            color = Color.Black,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = creatorName,
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            val statsLine = listOfNotNull(header.viewsText, header.trackCountText, header.durationText)
                                .joinToString(" • ")
                            if (statsLine.isNotBlank()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(text = statsLine, color = Color(0xFFB3B3B3), fontSize = 13.sp)
                            }
                        } else {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "$sectionLabel • ${songsAsResults.size} canciones",
                                color = Color(0xFFB3B3B3),
                                fontSize = 13.sp
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Fila de acciones: miniatura, guardar, descargar, más ... aleatorio, play
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (coverThumbnail != null) {
                                AsyncImage(
                                    model = coverThumbnail,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(Color.DarkGray)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                            }
                            if (isCatalogAlbum) {
                                IconButton(onClick = {
                                    coroutineScope.launch {
                                        AlbumsStore.toggleAlbumSaved(
                                            context,
                                            SavedAlbum(
                                                id = playlistId,
                                                title = displayName,
                                                artist = catalogHeader?.creatorName ?: catalogArtist ?: "",
                                                thumbnail = coverThumbnail ?: "",
                                                songs = songsAsResults.map { it.toFavoriteSong() },
                                                savedAt = System.currentTimeMillis()
                                            )
                                        )
                                    }
                                }) {
                                    Icon(
                                        imageVector = if (isAlbumSaved) Icons.Rounded.Check else Icons.Rounded.Add,
                                        contentDescription = if (isAlbumSaved) "Quitar de guardados" else "Guardar en Biblioteca",
                                        tint = if (isAlbumSaved) Color(0xFF1ED760) else Color(0xFFB3B3B3)
                                    )
                                }
                            }
                            if (songsAsResults.isNotEmpty()) {
                                val allPlaylistDownloaded = remember(songsAsResults, downloadedIds) {
                                    songsAsResults.isNotEmpty() && songsAsResults.all { it.videoId in downloadedIds }
                                }
                                IconButton(onClick = { pendingDownloadTarget = songsAsResults }) {
                                    Icon(
                                        imageVector = if (allPlaylistDownloaded) Icons.Rounded.DownloadDone else Icons.Rounded.Download,
                                        contentDescription = if (allPlaylistDownloaded) "Playlist descargada" else "Descargar playlist entera",
                                        tint = if (allPlaylistDownloaded) Color(0xFF1ED760) else Color(0xFFB3B3B3)
                                    )
                                }
                            }
                            IconButton(onClick = { showOptionsSheet = true }) {
                                Icon(Icons.Rounded.MoreVert, contentDescription = "Más opciones", tint = Color(0xFFB3B3B3))
                            }
                            Spacer(modifier = Modifier.weight(1f))
                            if (songsAsResults.isNotEmpty()) {
                                IconButton(onClick = shuffleAction) {
                                    Icon(
                                        Icons.Rounded.Shuffle,
                                        contentDescription = "Reproducir en aleatorio",
                                        tint = if (shuffleOn) Color(0xFF1ED760) else Color(0xFFB3B3B3),
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            }
                            if (visibleSongs.isNotEmpty()) {
                                Spacer(modifier = Modifier.width(4.dp))
                                Box(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF1ED760))
                                        .clickable { onSongClick(visibleSongs, 0) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Rounded.PlayArrow,
                                        contentDescription = "Reproducir todo",
                                        tint = Color.Black,
                                        modifier = Modifier.size(32.dp)
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                    }
                }
            }

            // --- BARRA "Buscar en la playlist" + "Ordenar" (debajo de la cabecera, arriba de las canciones) ---
            if (songsAsResults.isNotEmpty()) {
                item(key = "playlist_search_sort_bar") {
                    PlaylistSearchAndSortBar(
                        query = inPlaylistQuery,
                        onQueryChange = { inPlaylistQuery = it },
                        currentSort = currentSort,
                        onSortClick = { showSortSheet = true },
                        focusRequester = searchFocusRequester
                    )
                }
            }

            // --- LISTA DE CANCIONES ---
            if (visibleSongs.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp).padding(horizontal = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (inPlaylistQuery.isNotBlank())
                                "No hay canciones que coincidan con \"$inPlaylistQuery\"."
                            else if (isCatalogAlbum)
                                "Este álbum o playlist no tiene canciones para mostrar."
                            else
                                "Todavía no agregaste canciones a esta playlist.",
                            color = Color.Gray,
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                itemsIndexed(visibleSongs, key = { idx, s -> "playlist_song_${s.videoId}_$idx" }) { index, song ->
                    PlaylistSongRow(
                        song = song,
                        isFavorite = favoriteIds.contains(song.videoId),
                        isDownloaded = downloadedIds.contains(song.videoId),
                        isDownloading = downloadingIds.contains(song.videoId),
                        onClick = { onSongClick(visibleSongs, index) },
                        onPlayNext = {
                            com.marco.nuvox.player.PlaybackQueue.insertNext(song)
                            coroutineScope.launch { snackbarHostState.showSnackbar("Se reproducirá a continuación") }
                        },
                        onAddToQueue = {
                            com.marco.nuvox.player.PlaybackQueue.appendToQueue(song)
                            coroutineScope.launch { snackbarHostState.showSnackbar("Agregada a la fila") }
                        },
                        onToggleFavorite = {
                            coroutineScope.launch { FavoritesStore.toggleFavorite(context, song.toFavoriteSong()) }
                        },
                        onAddToPlaylist = { songForPlaylist = song },
                        onRemoveFromPlaylist = if (localPlaylist == null) null else {
                            {
                                coroutineScope.launch {
                                    PlaylistsStore.removeSongFromPlaylist(context, playlistId, song.videoId)
                                }
                            }
                        }
                    )
                }
            }

            // --- TAMBIÉN TE PUEDE GUSTAR ---
            if (localPlaylist != null && inPlaylistQuery.isBlank() &&
                (isLoadingRecommendations || recommendedSongs.isNotEmpty())
            ) {
                item(key = "recommended_songs_$playlistId") {
                    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                        Spacer(modifier = Modifier.height(24.dp))
                        Text(
                            text = "Canciones recomendadas",
                            color = Color.White,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "Agregá solo las que te gusten.",
                            color = Color(0xFFB3B3B3),
                            fontSize = 13.sp,
                            modifier = Modifier.padding(top = 3.dp, bottom = 10.dp)
                        )
                        if (isLoadingRecommendations && recommendedSongs.isEmpty()) {
                            CircularProgressIndicator(
                                color = Color(0xFF1ED760),
                                modifier = Modifier.size(22.dp).align(Alignment.CenterHorizontally),
                                strokeWidth = 2.dp
                            )
                        }
                        recommendedSongs.forEachIndexed { index, recommendation ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onSongClick(recommendedSongs, index) }
                                    .padding(vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AsyncImage(
                                    model = recommendation.thumbnail,
                                    contentDescription = recommendation.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(48.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xFF2A2A2A))
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        recommendation.title,
                                        color = Color.White,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        recommendation.artist,
                                        color = Color(0xFFB3B3B3),
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(onClick = {
                                    coroutineScope.launch {
                                        val added = withContext(Dispatchers.IO) {
                                            PlaylistsStore.addSongsToPlaylist(
                                                context,
                                                playlistId,
                                                listOf(recommendation.toFavoriteSong())
                                            )
                                        }
                                        if (added == null) {
                                            snackbarHostState.showSnackbar("No se pudo agregar la canción")
                                        } else if (added == 0) {
                                            snackbarHostState.showSnackbar("La canción ya está en esta playlist")
                                        } else {
                                            recommendedSongs = recommendedSongs.filterNot { it.videoId == recommendation.videoId }
                                            snackbarHostState.showSnackbar("Agregada a ${localPlaylist.name}")
                                        }
                                    }
                                }) {
                                    Icon(
                                        Icons.Rounded.AddCircleOutline,
                                        contentDescription = "Agregar ${recommendation.title} a ${localPlaylist.name}",
                                        tint = Color.White
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (relatedItems.isNotEmpty() && inPlaylistQuery.isBlank() && onRelatedClick != null) {
                item(key = "related_section") {
                    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                        Spacer(modifier = Modifier.height(24.dp))
                        Text(
                            text = "También te puede gustar",
                            color = Color.White,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        relatedItems.chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                pair.forEach { rel ->
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable { onRelatedClick(rel.id, rel.title) }
                                    ) {
                                        AsyncImage(
                                            model = rel.thumbnail,
                                            contentDescription = rel.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(1f)
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(Color(0xFF2A2A2A))
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = rel.title,
                                            color = Color.White,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = rel.subtitle,
                                            color = Color(0xFFB3B3B3),
                                            fontSize = 12.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        // Barra superior fija: atrás siempre visible; al scrollear se tiñe y muestra título + play.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(headerTint.copy(alpha = collapse))
                .statusBarsPadding()
                .height(56.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBackClick) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver", tint = Color.White)
            }
            Text(
                text = displayName,
                color = Color.White.copy(alpha = collapse),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
            )
            if (collapse > 0.95f && visibleSongs.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .padding(end = 12.dp)
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF1ED760))
                        .clickable { onSongClick(visibleSongs, 0) },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Reproducir todo", tint = Color.Black)
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp)
        )

        // --- MENÚ DE 3 PUNTOS ---
        if (showOptionsSheet) {
            PlaylistOptionsSheet(
                playlistName = displayName,
                subtitle = "$sectionLabel • ${songsAsResults.size} canciones",
                thumbnail = coverThumbnail,
                isPinned = isPinned,
                onShuffle = {
                    showOptionsSheet = false
                    if (songsAsResults.isEmpty()) {
                        coroutineScope.launch { snackbarHostState.showSnackbar("Esta $sectionLabel no tiene canciones") }
                    } else {
                        val startIndex = songsAsResults.indices.random()
                        if (!com.marco.nuvox.player.PlaybackQueue.shuffleEnabledFlow.value) {
                            com.marco.nuvox.player.PlaybackQueue.toggleShuffle()
                        }
                        onSongClick(songsAsResults, startIndex)
                    }
                },
                onSearchInList = {
                    showOptionsSheet = false
                    coroutineScope.launch {
                        // Deja la barra justo debajo de la barra superior fija (status bar + 56.dp).
                        val topBarPx = statusBarTopPx + with(density) { 56.dp.roundToPx() }
                        listState.animateScrollToItem(1, scrollOffset = -topBarPx)
                        focusSearchTrigger++
                    }
                },
                onStartMix = {
                    showOptionsSheet = false
                    songsAsResults.firstOrNull()?.let { seed ->
                        com.marco.nuvox.player.PlaybackQueue.startMix(seed, coroutineScope)
                    }
                },
                onPlayNext = {
                    showOptionsSheet = false
                    songsAsResults.asReversed().forEach { com.marco.nuvox.player.PlaybackQueue.insertNext(it) }
                    coroutineScope.launch { snackbarHostState.showSnackbar("Se reproducirá a continuación") }
                },
                onAddToQueue = {
                    showOptionsSheet = false
                    songsAsResults.forEach { com.marco.nuvox.player.PlaybackQueue.appendToQueue(it) }
                    coroutineScope.launch { snackbarHostState.showSnackbar("Agregada a la fila") }
                },
                onAddToPlaylistRequest = {
                    showOptionsSheet = false
                    saveCopyToLocalLibraryAction()
                },
                onShare = {
                    showOptionsSheet = false
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(
                            Intent.EXTRA_TEXT,
                            if (isCatalogAlbum || catalogHeader != null)
                                "$displayName\nhttps://music.youtube.com/playlist?list=$playlistId"
                            else
                                displayName
                        )
                    }
                    context.startActivity(Intent.createChooser(shareIntent, null))
                },
                onPinToggle = {
                    showOptionsSheet = false
                    coroutineScope.launch {
                        val result = PinsStore.togglePin(
                            context,
                            PinnedItem(
                                id = pinId,
                                type = PinnedItemType.PLAYLIST,
                                title = displayName,
                                subtitle = sectionLabel,
                                thumbnail = coverThumbnail ?: "",
                                pinnedAt = System.currentTimeMillis()
                            )
                        )
                        if (result == PinResult.LIMIT_REACHED) {
                            snackbarHostState.showSnackbar("Ya tenés 4 ítems pineados")
                        }
                    }
                },
                onRenamePlaylist = localPlaylist?.let { playlist ->
                    { showOptionsSheet = false; renameText = playlist.name }
                },
                onDeletePlaylist = if (localPlaylist != null) {
                    { showOptionsSheet = false; confirmDelete = true }
                } else null,
                onDismiss = { showOptionsSheet = false }
            )
        }

        songForPlaylist?.let { song ->
            AddToPlaylistDialog(songs = listOf(song), onDismiss = { songForPlaylist = null })
        }

        renameText?.let { name ->
            LibraryAlertDialog(
                onDismissRequest = { renameText = null },
                title = { Text("Renombrar playlist") },
                text = {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { renameText = it },
                        label = { Text("Nombre") },
                        singleLine = true
                    )
                },
                confirmButton = {
                    TextButton(enabled = name.isNotBlank(), onClick = {
                        renameText = null
                        coroutineScope.launch { PlaylistsStore.renamePlaylist(context, playlistId, name) }
                    }) { Text("Guardar") }
                },
                dismissButton = { TextButton(onClick = { renameText = null }) { Text("Cancelar") } }
            )
        }

        if (confirmDelete && localPlaylist != null) {
            LibraryAlertDialog(
                onDismissRequest = { confirmDelete = false },
                title = { Text("¿Eliminar playlist?") },
                text = { Text(localPlaylist.name) },
                confirmButton = {
                    TextButton(onClick = {
                        confirmDelete = false
                        coroutineScope.launch {
                            PlaylistsStore.deletePlaylist(context, playlistId)
                            Toast.makeText(context, "Playlist eliminada", Toast.LENGTH_SHORT).show()
                            onBackClick()
                        }
                    }) { Text("Eliminar") }
                },
                dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancelar") } }
            )
        }

        // Selector de orden (Orden personalizado / Título / Artista)
        if (showSortSheet) {
            PlaylistSortSheet(
                currentSort = currentSort,
                onSelect = {
                    currentSort = it
                    showSortSheet = false
                },
                onDismiss = { showSortSheet = false }
            )
        }

        // Selector de formato para descargar toda la playlist (Solo Audio vs Video MP4)
        pendingDownloadTarget?.let { targetSongs ->
            LibraryAlertDialog(
                onDismissRequest = { pendingDownloadTarget = null },
                containerColor = Color(0xFF1A1A1A),
                shape = RoundedCornerShape(22.dp),
                title = {
                    Column {
                        Text(
                            text = "Descargar playlist (${targetSongs.size} temas)",
                            color = Color.White,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 18.sp
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = displayName,
                            color = Color(0xFFA7A7A7),
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFF242424))
                                .border(1.dp, Color(0xFF1ED760).copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                                .clickable {
                                    val listToDownload = targetSongs
                                    pendingDownloadTarget = null
                                    coroutineScope.launch {
                                        listToDownload.forEach { s ->
                                            downloadSong(
                                                context = context,
                                                song = s,
                                                playlistId = playlistId,
                                                playlistName = displayName,
                                                playlistThumbnail = coverThumbnail ?: ""
                                            )
                                        }
                                        snackbarHostState.showSnackbar("Descargando ${listToDownload.size} canciones en segundo plano...")
                                    }
                                }
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF1ED760).copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Headphones, contentDescription = null, tint = Color(0xFF1ED760))
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Solo Audio (${targetSongs.size} canciones)", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text("Escuchá toda la playlist sin conexión", color = Color(0xFFA7A7A7), fontSize = 11.sp)
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFF242424))
                                .border(1.dp, Color(0xFF3B82F6).copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                                .clickable {
                                    val listToDownload = targetSongs
                                    pendingDownloadTarget = null
                                    downloadVideos(listToDownload, 720)
                                }
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF3B82F6).copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.OndemandVideo, contentDescription = null, tint = Color(0xFF3B82F6))
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Video + Audio (${targetSongs.size} videos)", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text("Guarda los videoclips completos offline", color = Color(0xFFA7A7A7), fontSize = 11.sp)
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { pendingDownloadTarget = null }) {
                        Text("Cancelar", color = Color.Gray, fontWeight = FontWeight.Bold)
                    }
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProPlaylistOptionsBottomSheet(
    playlistName: String,
    songCount: Int,
    duplicateCount: Int,
    isPinned: Boolean,
    onDownloadEntirePlaylist: () -> Unit,
    onSaveLocalCopy: () -> Unit,
    onCleanDuplicates: () -> Unit,
    onShuffle: () -> Unit,
    onSearchInList: () -> Unit,
    onStartMix: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onPinToggle: () -> Unit,
    onShare: () -> Unit,
    onDismiss: () -> Unit
) {
    LibraryBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF181818),
        dragHandle = { BottomSheetDefaults.DragHandle(color = Color.Gray) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                Text(
                    text = "OPCIONES DE PLAYLIST PRO",
                    color = Color(0xFF1ED760),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = playlistName,
                    color = Color.White,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "$songCount canciones",
                    color = Color.Gray,
                    fontSize = 12.sp
                )
            }

            HorizontalDivider(color = Color(0xFF2A2A2A), modifier = Modifier.padding(vertical = 8.dp))

            // 3 Acciones Pro destacadas
            ProSheetOptionRow(
                icon = Icons.Rounded.Download,
                title = "Descargar playlist entera",
                subtitle = "Bajar las $songCount canciones para escuchar offline",
                accentTint = Color(0xFF1ED760),
                onClick = onDownloadEntirePlaylist
            )
            ProSheetOptionRow(
                icon = Icons.Rounded.LibraryAdd,
                title = "Guardar una copia en tu biblioteca local",
                subtitle = "Crea una versión editable en tus playlists de Nuvox",
                accentTint = Color(0xFF3B82F6),
                onClick = onSaveLocalCopy
            )
            ProSheetOptionRow(
                icon = Icons.Rounded.CleaningServices,
                title = if (duplicateCount > 0) "Limpiar canciones duplicadas ($duplicateCount)" else "Limpiar canciones duplicadas",
                subtitle = if (duplicateCount > 0) "Se detectaron $duplicateCount copias repetidas en la lista" else "Verifica y elimina temas repetidos",
                accentTint = Color(0xFFF59E0B),
                onClick = onCleanDuplicates
            )

            HorizontalDivider(color = Color(0xFF2A2A2A), modifier = Modifier.padding(vertical = 8.dp))

            ProSheetOptionRow(
                icon = Icons.Rounded.Shuffle,
                title = "Reproducir en modo aleatorio",
                onClick = onShuffle
            )
            ProSheetOptionRow(
                icon = Icons.Rounded.Search,
                title = "Buscar dentro de la playlist",
                onClick = onSearchInList
            )
            ProSheetOptionRow(
                icon = Icons.Rounded.AutoAwesome,
                title = "Iniciar Mix IA basado en esta lista",
                onClick = onStartMix
            )
            ProSheetOptionRow(
                icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                title = "Reproducir siguiente",
                onClick = onPlayNext
            )
            ProSheetOptionRow(
                icon = Icons.AutoMirrored.Rounded.QueueMusic,
                title = "Agregar toda la lista a la cola",
                onClick = onAddToQueue
            )
            ProSheetOptionRow(
                icon = Icons.Rounded.PushPin,
                title = if (isPinned) "Desfijar de Tu Biblioteca" else "Fijar arriba en Tu Biblioteca",
                onClick = onPinToggle
            )
            ProSheetOptionRow(
                icon = Icons.Rounded.Share,
                title = "Compartir playlist",
                onClick = onShare
            )
        }
    }
}

@Composable
private fun ProSheetOptionRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    accentTint: Color = Color.White,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = accentTint,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = Color(0xFFA7A7A7),
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
fun PlaylistSongRow(
    song: SearchResult,
    isFavorite: Boolean,
    isDownloaded: Boolean = false,
    isDownloading: Boolean = false,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onRemoveFromPlaylist: (() -> Unit)? = null,
    onPlayNext: (() -> Unit)? = null,
    onAddToQueue: (() -> Unit)? = null,
    onAddToPlaylist: (() -> Unit)? = null
) {
    val nowPlaying = isNowPlaying(song.videoId)
    val displayArtist = song.artist.takeIf { it.isNotBlank() && !isPlayCountOrNoise(it) } ?: "Artista"
    var menuOpen by remember { mutableStateOf(false) }
    val hasMenu = onPlayNext != null || onAddToQueue != null || onAddToPlaylist != null || onRemoveFromPlaylist != null
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .nowPlayingBackground(nowPlaying)
            .clickable { onClick() }
            .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box {
            AsyncImage(
                model = song.thumbnail,
                contentDescription = "Portada",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color.DarkGray)
            )
            if (nowPlaying) NowPlayingCoverOverlay(4.dp)
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.title,
                color = if (nowPlaying) NowPlayingGreen else Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isDownloaded) {
                    Icon(
                        imageVector = Icons.Rounded.DownloadDone,
                        contentDescription = "Canción descargada",
                        tint = Color(0xFF1ED760),
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                } else if (isDownloading) {
                    CircularProgressIndicator(
                        color = Color(0xFF1ED760),
                        strokeWidth = 1.8.dp,
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                }
                Text(
                    text = displayArtist,
                    color = Color(0xFFB3B3B3),
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        IconButton(onClick = onToggleFavorite) {
            Icon(
                imageVector = if (isFavorite) Icons.Rounded.Check else Icons.Rounded.Add,
                contentDescription = if (isFavorite) "En Favoritos" else "Agregar a Favoritos",
                tint = if (isFavorite) Color(0xFF1ED760) else Color.Gray
            )
        }
        if (hasMenu) {
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "Más opciones", tint = Color.Gray)
                }
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                    modifier = Modifier.background(Color(0xFF282828))
                ) {
                    if (onPlayNext != null) {
                        DropdownMenuItem(
                            text = { Text("Reproducir siguiente", color = Color.White) },
                            onClick = { menuOpen = false; onPlayNext() }
                        )
                    }
                    if (onAddToQueue != null) {
                        DropdownMenuItem(
                            text = { Text("Agregar a la fila", color = Color.White) },
                            onClick = { menuOpen = false; onAddToQueue() }
                        )
                    }
                    if (onAddToPlaylist != null) {
                        DropdownMenuItem(
                            text = { Text("Agregar a playlist", color = Color.White) },
                            onClick = { menuOpen = false; onAddToPlaylist() }
                        )
                    }
                    if (onRemoveFromPlaylist != null) {
                        DropdownMenuItem(
                            text = { Text("Quitar de la playlist", color = Color.White) },
                            onClick = { menuOpen = false; onRemoveFromPlaylist() }
                        )
                    }
                }
            }
        } else {
            Spacer(modifier = Modifier.width(12.dp))
        }
    }
}

enum class PlaylistSortOption(val label: String) {
    CUSTOM("Orden personalizado"),
    TITLE("Título"),
    ARTIST("Artista")
}

@Composable
fun PlaylistSearchAndSortBar(
    query: String,
    onQueryChange: (String) -> Unit,
    currentSort: PlaylistSortOption,
    onSortClick: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Caja "Buscar en la playlist" estilo Spotify
        Box(
            modifier = Modifier
                .weight(1f)
                .height(38.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color.White.copy(alpha = 0.14f))
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = "Buscar en la playlist",
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                androidx.compose.foundation.text.BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = androidx.compose.ui.text.TextStyle(
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(Color.White),
                    modifier = Modifier
                        .weight(1f)
                        .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier),
                    decorationBox = { innerTextField ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (query.isEmpty()) {
                                Text(
                                    text = "Buscar en la playlist",
                                    color = Color.White.copy(alpha = 0.85f),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            innerTextField()
                        }
                    }
                )
                if (query.isNotEmpty()) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Limpiar búsqueda",
                        tint = Color.White.copy(alpha = 0.8f),
                        modifier = Modifier
                            .size(18.dp)
                            .clickable { onQueryChange("") }
                    )
                }
            }
        }

        // Botón "Ordenar"
        Box(
            modifier = Modifier
                .height(38.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color.White.copy(alpha = 0.14f))
                .clickable { onSortClick() }
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (currentSort == PlaylistSortOption.CUSTOM) "Ordenar" else currentSort.label,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlaylistSortSheet(
    currentSort: PlaylistSortOption,
    onSelect: (PlaylistSortOption) -> Unit,
    onDismiss: () -> Unit
) {
    LibraryBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF181818),
        dragHandle = { BottomSheetDefaults.DragHandle(color = Color.Gray) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp)
        ) {
            Text(
                text = "Ordenar por",
                color = Color.White,
                fontSize = 19.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
            )
            PlaylistSortOption.entries.forEach { option ->
                val selected = option == currentSort
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelect(option) }
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = option.label,
                        color = if (selected) Color(0xFF1ED760) else Color.White,
                        fontSize = 16.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier.weight(1f)
                    )
                    if (selected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Seleccionado",
                            tint = Color(0xFF1ED760)
                        )
                    }
                }
            }
        }
    }
}
