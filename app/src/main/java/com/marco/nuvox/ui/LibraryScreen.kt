package com.marco.nuvox.ui

import androidx.compose.runtime.saveable.rememberSaveable
import android.content.Intent
import android.Manifest
import android.content.ContentUris
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.PushPin

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OndemandVideo
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.session.MediaController
import coil.compose.AsyncImage
import com.marco.nuvox.data.AlbumsStore
import com.marco.nuvox.data.ArtistsStore
import com.marco.nuvox.data.ChannelsStore
import com.marco.nuvox.data.DownloadStatus
import com.marco.nuvox.data.DownloadedSong
import com.marco.nuvox.data.DownloadsStore
import java.io.File
import com.marco.nuvox.data.EpisodeProgressStore
import com.marco.nuvox.data.FavoritesStore
import com.marco.nuvox.data.FeedEpisode
import com.marco.nuvox.data.FollowedArtist
import com.marco.nuvox.data.FollowedChannel
import com.marco.nuvox.data.FollowedEpisodesFeed
import com.marco.nuvox.data.FollowedPodcast
import com.marco.nuvox.data.PinResult
import com.marco.nuvox.data.PinnedItem
import com.marco.nuvox.data.PinnedItemType
import com.marco.nuvox.data.PinsStore
import com.marco.nuvox.data.Playlist
import com.marco.nuvox.data.PlaylistsStore
import com.marco.nuvox.data.PodcastsStore
import com.marco.nuvox.data.RecentsStore
import com.marco.nuvox.data.SavedAlbum
import com.marco.nuvox.data.SearchResult
import com.marco.nuvox.data.YTMusicApi
import com.marco.nuvox.data.localArtworkUri
import com.marco.nuvox.data.songArtworkUri
import com.marco.nuvox.data.deleteDownload
import com.marco.nuvox.data.deletePlaylistDownloads
import com.marco.nuvox.data.downloadSong
import com.marco.nuvox.data.toFavoriteSong
import com.marco.nuvox.data.toSearchResult
import com.marco.nuvox.player.PlaybackQueue
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class SortOption(val displayName: String) {
    RECENT("Agregados recientemente"),
    ALPHABETICAL("Alfabéticamente"),
    OLDEST("Más antiguos")
}

enum class LibraryFilter { NONE, PLAYLISTS, SONGS, ALBUMS, PODCASTS, CHANNELS, DOWNLOADS }

private data class SmartAutoPlaylist(
    val id: String,
    val title: String,
    val subtitle: String,
    val badge: String,
    val accentColor: Color,
    val icon: ImageVector,
    val songs: List<SearchResult>
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    controller: MediaController?,
    onSongClick: (List<SearchResult>, Int) -> Unit,
    onPlaylistClick: (String) -> Unit,
    onArtistClick: (String) -> Unit = {},
    onAlbumClick: (SavedAlbum) -> Unit = {},
    onAddPodcastClick: () -> Unit = {},
    onPodcastClick: (FollowedPodcast) -> Unit = {},
    onChannelClick: (FollowedChannel) -> Unit = {},
    onNavigateSettings: () -> Unit = {},
    onRecentEpisodesClick: (() -> Unit)? = null,
    onImportSpotify: () -> Unit
) {
    val context = LocalContext.current
    val downloadVideos = rememberVideoDownloader()
    val coroutineScope = rememberCoroutineScope()
    val coverRefreshTried = remember { mutableSetOf<String>() }
    val backgroundBlack = Color(0xFF121212)
    val textWhite = Color.White

    val favorites by FavoritesStore.getFavorites(context).collectAsState(initial = emptyList())
    val playlists by PlaylistsStore.getPlaylists(context).collectAsState(initial = emptyList())
    val recents by RecentsStore.getRecents(context).collectAsState(initial = emptyList())
    val followedArtists by ArtistsStore.getFollowedArtists(context).collectAsState(initial = emptyList())
    val downloads by DownloadsStore.getDownloads(context).collectAsState(initial = emptyList())
    val downloadingIds by DownloadStatus.downloading.collectAsState()
    val pins by PinsStore.getPins(context).collectAsState(initial = emptyList())
    val savedAlbums by AlbumsStore.getSavedAlbums(context).collectAsState(initial = emptyList())
    val followedPodcasts by PodcastsStore.getFollowedPodcasts(context).collectAsState(initial = emptyList())
    val followedChannels by ChannelsStore.getFollowedChannels(context).collectAsState(initial = emptyList())

    val hiddenLibrarySongIds = remember { mutableStateListOf<String>() }

    val feedProgressFlow = remember { EpisodeProgressStore.progressFlow(context) }
    val feedProgressState = feedProgressFlow.collectAsState()
    val feedQueueState = PlaybackQueue.queueFlow.collectAsState()
    val feedIndexState = PlaybackQueue.currentIndexFlow.collectAsState()
    val feedCurrentVideoId by remember {
        derivedStateOf { feedQueueState.value.getOrNull(feedIndexState.value)?.videoId }
    }

    var showCreateMenuSheet by remember { mutableStateOf(false) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var songsForPlaylistDialog by remember { mutableStateOf<List<SearchResult>?>(null) }
    var songForOptionsSheet by remember { mutableStateOf<SearchResult?>(null) }
    var songOptionsPinType by remember { mutableStateOf(PinnedItemType.SONG) }
    var playlistForOptionsSheet by remember { mutableStateOf<Playlist?>(null) }
    var playlistPendingDelete by remember { mutableStateOf<Playlist?>(null) }
    var creatorForOptionsSheet by remember { mutableStateOf<FollowedArtist?>(null) }
    var selectedSmartPlaylist by remember { mutableStateOf<SmartAutoPlaylist?>(null) }
    var showLibraryMenu by remember { mutableStateOf(false) }

    var pendingDownloadTarget by remember { mutableStateOf<List<SearchResult>?>(null) }
    var pendingDownloadFolderMeta by remember { mutableStateOf<Triple<String, String, String>?>(null) }
    var expandedDownloadedFolders by remember { mutableStateOf<Set<String>>(emptySet()) }

    val snackbarHostState = remember { SnackbarHostState() }

    var currentSort by rememberSaveable { mutableStateOf(SortOption.RECENT) }
    var showSortSheet by remember { mutableStateOf(false) }
    var activeFilter by rememberSaveable { mutableStateOf(LibraryFilter.NONE) }
    var isGridView by rememberSaveable { mutableStateOf(true) }
    var activeSubFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var showLocalFilesScreen by rememberSaveable { mutableStateOf(false) }
    var showAndroidSettingsDialog by remember { mutableStateOf(false) }
    var localAudioFiles by remember { mutableStateOf<List<SearchResult>>(emptyList()) }
    val audioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }
    var hasAudioPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED
        )
    }
    var audioRefresh by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        hasAudioPermission = ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED
        if (showLocalFilesScreen) audioRefresh++
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasAudioPermission = granted
        if (!granted) {
            showAndroidSettingsDialog = true
        }
    }
    LaunchedEffect(hasAudioPermission, audioRefresh) {
        localAudioFiles = if (hasAudioPermission) {
            withContext(Dispatchers.IO) { scanDeviceAudioFiles(context) }
        } else emptyList()
    }

    var podcastsSubTab by rememberSaveable { mutableStateOf(PodcastSubTab.FOLLOWING) }
    var feedEpisodes by remember { mutableStateOf<List<FeedEpisode>>(emptyList()) }
    var isFeedLoading by remember { mutableStateOf(false) }
    var feedLoadedOnce by remember { mutableStateOf(false) }
    var feedReloadKey by remember { mutableIntStateOf(0) }
    var forceNextFeedRefresh by remember { mutableStateOf(false) }

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var isSearchActive by rememberSaveable { mutableStateOf(false) }
    val searchFocusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val query = searchQuery.trim()

    val removeSongFromLibraryView: (SearchResult) -> Unit = { song ->
        coroutineScope.launch {
            val existingDownload = downloads.find { it.videoId == song.videoId }
            if (activeFilter == LibraryFilter.DOWNLOADS && existingDownload != null &&
                !deleteDownload(context, existingDownload)
            ) return@launch
            if (!hiddenLibrarySongIds.contains(song.videoId)) hiddenLibrarySongIds.add(song.videoId)
            if (favorites.any { it.videoId == song.videoId }) {
                FavoritesStore.toggleFavorite(context, song.toFavoriteSong())
            }
            Toast.makeText(context, "Quitada: \"${song.title}\"", Toast.LENGTH_SHORT).show()
        }
    }

    val allKnownSongs = remember(favorites, playlists, recents, downloads, hiddenLibrarySongIds.size) {
        val map = LinkedHashMap<String, SearchResult>()
        recents.forEach { r ->
            if (r.videoId.isNotBlank() && r.videoId !in hiddenLibrarySongIds) {
                map[r.videoId] = SearchResult(
                    videoId = r.videoId,
                    title = r.title,
                    artist = r.artist,
                    duration = 210,
                    thumbnail = r.thumbnail,
                    views = "",
                    durationText = "",
                    publishedTime = ""
                )
            }
        }
        favorites.forEach { f ->
            if (f.videoId.isNotBlank() && f.videoId !in hiddenLibrarySongIds) {
                map[f.videoId] = f.toSearchResult()
            }
        }
        playlists.forEach { pl ->
            pl.songs.forEach { s ->
                if (s.videoId.isNotBlank() && s.videoId !in hiddenLibrarySongIds && !map.containsKey(s.videoId)) {
                    map[s.videoId] = s.toSearchResult()
                }
            }
        }
        downloads.forEach { d ->
            if (d.videoId.isNotBlank() && d.videoId !in hiddenLibrarySongIds && !map.containsKey(d.videoId)) {
                map[d.videoId] = d.toSearchResult()
            }
        }
        map.values.toList()
    }

    val topArtistName = remember(favorites, playlists, recents) {
        val counts = mutableMapOf<String, Int>()
        recents.forEach { r ->
            val a = r.artist.trim()
            if (a.isNotBlank()) counts[a] = (counts[a] ?: 0) + 2
        }
        favorites.forEach { f ->
            val a = f.artist.trim()
            if (a.isNotBlank()) counts[a] = (counts[a] ?: 0) + 2
        }
        playlists.forEach { pl ->
            pl.songs.forEach { s ->
                val a = s.artist.trim()
                if (a.isNotBlank()) counts[a] = (counts[a] ?: 0) + 1
            }
        }
        counts.maxByOrNull { it.value }?.key ?: "Descubriendo"
    }

    val estimatedMinutes = remember(allKnownSongs.size, recents.size) {
        ((allKnownSongs.size * 3.5) + (recents.size * 3.2)).toInt()
    }

    val smartPlaylists = remember(favorites, playlists, recents, allKnownSongs, hiddenLibrarySongIds.size) {
        val list = mutableListOf<SmartAutoPlaylist>()

        val freq = mutableMapOf<String, Int>()
        val byId = mutableMapOf<String, SearchResult>()
        recents.forEachIndexed { idx, r ->
            if (r.videoId.isNotBlank() && r.videoId !in hiddenLibrarySongIds) {
                freq[r.videoId] = (freq[r.videoId] ?: 0) + (25 - idx).coerceAtLeast(3)
                byId[r.videoId] = SearchResult(r.videoId, r.title, r.artist, 210, r.thumbnail, "", "", "")
            }
        }
        favorites.forEach { f ->
            if (f.videoId !in hiddenLibrarySongIds) {
                freq[f.videoId] = (freq[f.videoId] ?: 0) + 5
                byId[f.videoId] = f.toSearchResult()
            }
        }
        playlists.forEach { pl ->
            pl.songs.forEach { s ->
                if (s.videoId !in hiddenLibrarySongIds) {
                    freq[s.videoId] = (freq[s.videoId] ?: 0) + 3
                    if (!byId.containsKey(s.videoId)) byId[s.videoId] = s.toSearchResult()
                }
            }
        }
        val onRepeatSongs = freq.entries
            .sortedByDescending { it.value }
            .mapNotNull { byId[it.key] }
            .take(25)

        if (onRepeatSongs.isNotEmpty()) {
            list.add(
                SmartAutoPlaylist(
                    id = "smart_repeat",
                    title = "En repetición",
                    subtitle = "Tus ${onRepeatSongs.size} canciones más presentes",
                    badge = "AUTO MIX",
                    accentColor = Color(0xFF1ED760),
                    icon = Icons.Rounded.Repeat,
                    songs = onRepeatSongs
                )
            )
        }

        val recentAdded = favorites
            .filter { it.videoId !in hiddenLibrarySongIds }
            .sortedByDescending { it.addedAt }
            .map { it.toSearchResult() }
            .ifEmpty { allKnownSongs }
            .take(25)

        if (recentAdded.isNotEmpty()) {
            list.add(
                SmartAutoPlaylist(
                    id = "smart_recent",
                    title = "Recién sumadas",
                    subtitle = "Lo último que guardaste en Nuvox",
                    badge = "FRESCO",
                    accentColor = Color(0xFF3B82F6),
                    icon = Icons.Rounded.AutoAwesome,
                    songs = recentAdded
                )
            )
        }

        val recentIds = recents.take(10).map { it.videoId }.toSet()
        val forgotten = favorites
            .filter { it.videoId !in hiddenLibrarySongIds }
            .sortedBy { it.addedAt }
            .filter { it.videoId !in recentIds }
            .map { it.toSearchResult() }
            .take(20)

        if (forgotten.size >= 4) {
            list.add(
                SmartAutoPlaylist(
                    id = "smart_forgotten",
                    title = "Joyas olvidadas",
                    subtitle = "Temas guardados para volver a escuchar",
                    badge = "RESCATE",
                    accentColor = Color(0xFFA855F7),
                    icon = Icons.Rounded.History,
                    songs = forgotten
                )
            )
        }

        list
    }

    val duplicatePlaylistsInfo = remember(playlists) {
        var totalExtraCopies = 0
        val affectedIds = mutableSetOf<String>()
        playlists.forEach { pl ->
            val uniqueCount = pl.songs.distinctBy { it.videoId }.size
            val diff = pl.songs.size - uniqueCount
            if (diff > 0) {
                totalExtraCopies += diff
                affectedIds.add(pl.id)
            }
        }
        totalExtraCopies to affectedIds
    }

    val sortedFavorites = remember(favorites, currentSort, hiddenLibrarySongIds.size) {
        val visible = favorites.filter { it.videoId !in hiddenLibrarySongIds }
        when (currentSort) {
            SortOption.RECENT -> visible.sortedByDescending { it.addedAt }
            SortOption.ALPHABETICAL -> visible.sortedBy { it.title.lowercase() }
            SortOption.OLDEST -> visible.sortedBy { it.addedAt }
        }
    }

    val sortedPlaylists = remember(playlists, currentSort) {
        when (currentSort) {
            SortOption.RECENT -> playlists.sortedByDescending { it.createdAt }
            SortOption.ALPHABETICAL -> playlists.sortedBy { it.name.lowercase() }
            SortOption.OLDEST -> playlists.sortedBy { it.createdAt }
        }
    }

    val sortedAlbums = remember(savedAlbums, currentSort) {
        when (currentSort) {
            SortOption.RECENT -> savedAlbums.sortedByDescending { it.savedAt }
            SortOption.ALPHABETICAL -> savedAlbums.sortedBy { it.title.lowercase() }
            SortOption.OLDEST -> savedAlbums.sortedBy { it.savedAt }
        }
    }

    val filteredPlaylists = remember(sortedPlaylists, query) {
        if (query.isBlank()) sortedPlaylists
        else sortedPlaylists.filter { it.name.contains(query, ignoreCase = true) }
    }

    val filteredFavorites = remember(sortedFavorites, query) {
        if (query.isBlank()) sortedFavorites
        else sortedFavorites.filter {
            it.title.contains(query, ignoreCase = true) || it.artist.contains(query, ignoreCase = true)
        }
    }

    val filteredAlbums = remember(sortedAlbums, query) {
        if (query.isBlank()) sortedAlbums
        else sortedAlbums.filter {
            it.title.contains(query, ignoreCase = true) || it.artist.contains(query, ignoreCase = true)
        }
    }

    val filteredFollowedArtists = remember(followedArtists, query) {
        if (query.isBlank()) followedArtists
        else followedArtists.filter { it.name.contains(query, ignoreCase = true) }
    }

    val filteredPodcasts = remember(followedPodcasts, query) {
        if (query.isBlank()) followedPodcasts
        else followedPodcasts.filter { it.title.contains(query, ignoreCase = true) }
    }

    val filteredChannels = remember(followedChannels, query) {
        if (query.isBlank()) followedChannels
        else followedChannels.filter { it.name.contains(query, ignoreCase = true) }
    }

    val filteredFeedEpisodes = remember(feedEpisodes, query) {
        if (query.isBlank()) feedEpisodes
        else feedEpisodes.filter {
            it.podcastTitle.contains(query, ignoreCase = true) ||
                    it.episode.title.contains(query, ignoreCase = true)
        }
    }

    val filteredDownloads = remember(downloads, query, hiddenLibrarySongIds.size) {
        val visible = downloads.filter { it.videoId !in hiddenLibrarySongIds }
        if (query.isBlank()) visible
        else visible.filter {
            it.title.contains(query, ignoreCase = true) || it.artist.contains(query, ignoreCase = true)
        }
    }

    val filteredDownloadedAsSearchResults = remember(filteredDownloads) { filteredDownloads.map { it.toSearchResult() } }
    val (downloadedFolderGroups, downloadedSingleSongs) = remember(filteredDownloads, playlists, savedAlbums) {
        val groups = linkedMapOf<String, MutableList<DownloadedSong>>()
        val singles = mutableListOf<DownloadedSong>()
        filteredDownloads.forEach { song ->
            val explicitPid = song.playlistId?.takeIf { it.isNotBlank() }
            val parentFolder = runCatching { File(song.localPath).parentFile }.getOrNull()
            val diskFolderName = parentFolder?.name?.takeIf { it.isNotBlank() && !it.equals("Nuvox", ignoreCase = true) && !it.equals("downloads", ignoreCase = true) }
            val matchedPl = if (explicitPid == null) playlists.firstOrNull { pl -> pl.songs.any { it.videoId == song.videoId } } else null
            val matchedAl = if (explicitPid == null && matchedPl == null) savedAlbums.firstOrNull { al -> al.songs.any { it.videoId == song.videoId } } else null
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

    LaunchedEffect(activeFilter, podcastsSubTab, followedPodcasts, feedReloadKey) {
        if (activeFilter != LibraryFilter.PODCASTS || podcastsSubTab != PodcastSubTab.FOLLOWING) {
            return@LaunchedEffect
        }
        if (followedPodcasts.isEmpty()) {
            feedEpisodes = emptyList()
            return@LaunchedEffect
        }
        val force = forceNextFeedRefresh
        forceNextFeedRefresh = false
        isFeedLoading = true
        try {
            feedEpisodes = FollowedEpisodesFeed.load(followedPodcasts, forceRefresh = force)
            feedLoadedOnce = true
        } finally {
            isFeedLoading = false
        }
    }

    LaunchedEffect(feedEpisodes) {
        EpisodeProgressStore.registerPodcastEpisodes(context, feedEpisodes.map { it.episode.videoId })
    }

    LaunchedEffect(followedPodcasts.filter { it.thumbnail.isBlank() }.joinToString { it.browseId }) {
        followedPodcasts.filter { it.thumbnail.isBlank() }.forEach { p ->
            val cover = YTMusicApi.getPodcastChannelDetails(p.browseId)?.thumbnail
            if (!cover.isNullOrBlank()) PodcastsStore.updateThumbnail(context, p.browseId, cover)
        }
    }

    val showPlaylists = activeFilter == LibraryFilter.NONE || activeFilter == LibraryFilter.PLAYLISTS
    val showSongs = activeFilter == LibraryFilter.NONE || activeFilter == LibraryFilter.SONGS
    val showAlbums = activeFilter == LibraryFilter.NONE || activeFilter == LibraryFilter.ALBUMS
    val showChannelsCarousel = activeFilter == LibraryFilter.NONE &&
            (filteredFollowedArtists.isNotEmpty() || filteredChannels.isNotEmpty())
    val showPinnedSection = query.isBlank() && pins.isNotEmpty()

    val onPinnedItemClick: (PinnedItem) -> Unit = { pin ->
        when (pin.type) {
            PinnedItemType.PLAYLIST -> onPlaylistClick(pin.id)
            PinnedItemType.CREATOR -> onArtistClick(pin.title)
            PinnedItemType.SONG, PinnedItemType.DOWNLOAD -> onSongClick(listOf(pin.toSearchResult()), 0)
        }
    }
    val onUnpin: (PinnedItem) -> Unit = { pin ->
        coroutineScope.launch { PinsStore.togglePin(context, pin) }
    }

    val cleanDuplicateSongsInPlaylists: () -> Unit = {
        coroutineScope.launch {
            val cleanedCount = PlaylistsStore.deduplicatePlaylists(context, playlists.map { it.id }.toSet())
            if (cleanedCount > 0) {
                snackbarHostState.showSnackbar("Se limpiaron $cleanedCount canciones duplicadas")
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(backgroundBlack)
                .statusBarsPadding()
        ) {
            // --- CABECERA ESTILO SPOTIFY + VISTA ARCHIVOS LOCALES ---
            if (showLocalFilesScreen) {
                BackHandler { showLocalFilesScreen = false }
                SpotifyLocalFilesView(
                    hasPermission = hasAudioPermission,
                    localSongs = localAudioFiles,
                    onBack = { showLocalFilesScreen = false },
                    onRequestPermission = {
                        if (hasAudioPermission) audioRefresh++ else permissionLauncher.launch(audioPermission)
                    },
                    onSongClick = onSongClick
                )
                if (showAndroidSettingsDialog) {
                    SpotifyPermissionSettingsDialog(
                        onGoToSettings = {
                            showAndroidSettingsDialog = false
                            val intent = Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", context.packageName, null)
                            )
                            context.startActivity(intent)
                        },
                        onCancel = { showAndroidSettingsDialog = false }
                    )
                }
                return@Column
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF1ED760))
                        .clickable { onNavigateSettings() },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "G",
                        color = Color.Black,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 16.sp
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = "Tu biblioteca",
                    color = textWhite,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = {
                        isSearchActive = !isSearchActive
                        if (!isSearchActive) searchQuery = ""
                    }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = "Buscar",
                        tint = textWhite,
                        modifier = Modifier.size(26.dp)
                    )
                }
                IconButton(onClick = { showCreateMenuSheet = true }) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Crear",
                        tint = textWhite,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            if (isSearchActive) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 8.dp)
                        .focusRequester(searchFocusRequester),
                    placeholder = { Text("Buscar en Tu biblioteca...", color = Color.Gray) },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = Color.Gray) },
                    trailingIcon = {
                        IconButton(onClick = {
                            isSearchActive = false
                            searchQuery = ""
                            keyboardController?.hide()
                        }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Cerrar búsqueda", tint = Color.Gray)
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = textWhite,
                        unfocusedTextColor = textWhite,
                        focusedBorderColor = Color(0xFF1ED760),
                        unfocusedBorderColor = Color(0xFF2A2A2A),
                        cursorColor = Color.White
                    )
                )
                LaunchedEffect(Unit) { searchFocusRequester.requestFocus() }
            }

            SpotifyNestedFilterRow(
                activeFilter = activeFilter,
                activeSubFilter = activeSubFilter,
                onSelectPrimary = { filter ->
                    if (activeFilter == filter) {
                        if (activeSubFilter != null) {
                            activeSubFilter = null
                        } else {
                            activeFilter = LibraryFilter.NONE
                        }
                    } else {
                        activeFilter = filter
                        activeSubFilter = null
                    }
                },
                onSelectSub = { sub ->
                    activeSubFilter = if (activeSubFilter == sub) null else sub
                },
                onClearAll = {
                    activeFilter = LibraryFilter.NONE
                    activeSubFilter = null
                }
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { showSortSheet = true },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SwapVert,
                        contentDescription = "Ordenar",
                        tint = Color(0xFF1ED760),
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = currentSort.displayName,
                        color = textWhite,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                IconButton(onClick = { isGridView = !isGridView }) {
                    Icon(
                        imageVector = if (isGridView) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
                        contentDescription = "Cambiar vista Cuadrícula / Lista",
                        tint = textWhite
                    )
                }
            }

            val isEmptyOverall = activeFilter == LibraryFilter.NONE &&
                    filteredPlaylists.isEmpty() &&
                    filteredFavorites.isEmpty() &&
                    filteredAlbums.isEmpty() &&
                    !showChannelsCarousel
            val isEmptyForFilter = (activeFilter == LibraryFilter.PLAYLISTS && filteredPlaylists.isEmpty()) ||
                    (activeFilter == LibraryFilter.SONGS && filteredFavorites.isEmpty()) ||
                    (activeFilter == LibraryFilter.ALBUMS && filteredAlbums.isEmpty())
            val showLocalFolder = query.isBlank() && (activeFilter == LibraryFilter.NONE ||
                    activeFilter == LibraryFilter.DOWNLOADS ||
                    (activeFilter == LibraryFilter.PLAYLISTS && (activeSubFilter == null || activeSubFilter == "descargado")))

            // --- VISTA EN CUADRÍCULA (OPERATIVA EN TODAS LAS PESTAÑAS: CANALES, PODCASTS, DESCARGAS, ETC.) ---
            if (isGridView) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 120.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    if (query.isBlank() && activeFilter == LibraryFilter.NONE && allKnownSongs.isNotEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            LibraryPulseDashboard(
                                totalSongs = allKnownSongs.size,
                                estimatedMinutes = estimatedMinutes,
                                topArtist = topArtistName,
                                onShuffleAll = {
                                    val shuffled = allKnownSongs.shuffled()
                                    if (shuffled.isNotEmpty()) onSongClick(shuffled, 0)
                                }
                            )
                        }
                    }
                    if (duplicatePlaylistsInfo.first > 0 && (activeFilter == LibraryFilter.NONE || activeFilter == LibraryFilter.PLAYLISTS)) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            DuplicateSongsBanner(
                                duplicateCount = duplicatePlaylistsInfo.first,
                                playlistCount = duplicatePlaylistsInfo.second.size,
                                onCleanClick = cleanDuplicateSongsInPlaylists
                            )
                        }
                    }
                    if (showPinnedSection) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            PinnedSection(
                                pins = pins,
                                onPinnedItemClick = onPinnedItemClick,
                                onUnpin = onUnpin
                            )
                        }
                    }
                    if (query.isBlank() && (activeFilter == LibraryFilter.NONE || activeFilter == LibraryFilter.PLAYLISTS) && smartPlaylists.isNotEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            SmartPlaylistsSection(
                                smartPlaylists = smartPlaylists,
                                onOpenSmartPlaylist = { selectedSmartPlaylist = it },
                                onPlaySmartPlaylist = { sp ->
                                    if (sp.songs.isNotEmpty()) onSongClick(sp.songs, 0)
                                }
                            )
                        }
                    }
                    if (showChannelsCarousel) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            UnifiedChannelsCarousel(
                                followedArtists = filteredFollowedArtists,
                                followedChannels = filteredChannels,
                                onArtistClick = { artist -> onArtistClick(artist.name) },
                                onArtistOptionsClick = { artist -> creatorForOptionsSheet = artist },
                                onChannelClick = onChannelClick
                            )
                        }
                    }

                    if (showLocalFolder) {
                        item(key = "grid_local_files_card") {
                            SpotifyLocalFilesGridItem(localAudioFiles.size) { showLocalFilesScreen = true }
                        }
                    }
                    when (activeFilter) {
                        LibraryFilter.CHANNELS -> {
                            if (filteredFollowedArtists.isEmpty() && filteredChannels.isEmpty()) {
                                item(span = { GridItemSpan(maxLineSpan) }) {
                                    val message = if (query.isNotBlank())
                                        "No se encontraron canales para \"$query\"."
                                    else
                                        "Aún no seguís a ningún canal o artista."
                                    EmptyLibraryMessage(message)
                                }
                            } else {
                                items(filteredFollowedArtists, key = { "grid_ch_artist_${it.name}" }) { artist ->
                                    ChannelGridItem(
                                        name = artist.name,
                                        subtitle = "Artista",
                                        thumbnail = artist.thumbnail,
                                        onClick = { onArtistClick(artist.name) },
                                        onActionClick = { creatorForOptionsSheet = artist },
                                        actionIcon = Icons.Rounded.MoreVert
                                    )
                                }
                                items(filteredChannels, key = { "grid_ch_channel_${it.channelId}" }) { channel ->
                                    ChannelGridItem(
                                        name = channel.name,
                                        subtitle = "Canal",
                                        thumbnail = channel.thumbnail,
                                        onClick = { onChannelClick(channel) },
                                        onActionClick = {
                                            coroutineScope.launch { ChannelsStore.unfollow(context, channel.channelId) }
                                        },
                                        actionIcon = Icons.Rounded.Close
                                    )
                                }
                                item(key = "grid_add_artists_action") {
                                    SpotifyAddArtistGridItem(onClick = { isSearchActive = true })
                                }
                                item(key = "grid_import_music_artists") {
                                    SpotifyImportMusicGridItem(onClick = { showLocalFilesScreen = true })
                                }
                            }
                        }

                        LibraryFilter.PODCASTS -> {
                            if (onRecentEpisodesClick != null) {
                                item(span = { GridItemSpan(maxLineSpan) }, key = "grid_recent_episodes_entry") {
                                    RecentEpisodesEntryRow(onClick = onRecentEpisodesClick)
                                }
                            }
                            item(span = { GridItemSpan(maxLineSpan) }, key = "grid_podcast_subtabs") {
                                PodcastSubTabs(
                                    selected = podcastsSubTab,
                                    onSelect = { podcastsSubTab = it }
                                )
                            }
                            if (podcastsSubTab == PodcastSubTab.FOLLOWING) {
                                when {
                                    followedPodcasts.isEmpty() -> {
                                        item(span = { GridItemSpan(maxLineSpan) }) {
                                            FollowingEmptyState(onExploreClick = onAddPodcastClick)
                                        }
                                    }
                                    feedEpisodes.isEmpty() && (isFeedLoading || !feedLoadedOnce) -> {
                                        item(span = { GridItemSpan(maxLineSpan) }) {
                                            FollowingLoading()
                                        }
                                    }
                                    filteredFeedEpisodes.isEmpty() -> {
                                        item(span = { GridItemSpan(maxLineSpan) }) {
                                            if (query.isNotBlank()) {
                                                FollowingMessage("No se encontraron episodios para \"$query\".")
                                            } else {
                                                FollowingMessage(
                                                    message = "No se pudieron cargar los episodios.",
                                                    onRetry = {
                                                        forceNextFeedRefresh = true
                                                        feedReloadKey++
                                                    }
                                                )
                                            }
                                        }
                                    }
                                    else -> {
                                        item(span = { GridItemSpan(maxLineSpan) }) {
                                            FollowingHeader()
                                        }
                                        items(
                                            filteredFeedEpisodes,
                                            key = { "grid_feed_${it.podcastBrowseId}_${it.episode.videoId}" }
                                        ) { feedEpisode ->
                                            val isCurrent = feedCurrentVideoId == feedEpisode.episode.videoId
                                            FeedEpisodeGridItem(
                                                item = feedEpisode,
                                                isCurrent = isCurrent,
                                                onPlay = { onSongClick(listOf(feedEpisode.asSearchResult()), 0) }
                                            )
                                        }
                                    }
                                }
                            } else {
                                if (filteredPodcasts.isEmpty()) {
                                    item(span = { GridItemSpan(maxLineSpan) }) {
                                        val message = if (query.isNotBlank())
                                            "No se encontraron podcasts para \"$query\"."
                                        else
                                            "Aún no seguís ningún podcast."
                                        EmptyLibraryMessage(message)
                                    }
                                } else {
                                    items(filteredPodcasts, key = { "grid_podcast_${it.browseId}" }) { podcast ->
                                        PodcastGridItem(
                                            podcast = podcast,
                                            onClick = { onPodcastClick(podcast) },
                                            onUnfollow = {
                                                coroutineScope.launch { PodcastsStore.unfollow(context, podcast.browseId) }
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        LibraryFilter.DOWNLOADS -> {
                            if (filteredDownloads.isEmpty()) {
                                item(span = { GridItemSpan(maxLineSpan) }) {
                                    val message = if (query.isNotBlank())
                                        "No se encontraron descargas para \"$query\"."
                                    else
                                        "Todavía no descargaste ninguna canción o video."
                                    EmptyLibraryMessage(message)
                                }
                            } else {
                                downloadedFolderGroups.forEach { (folderId, folderSongs) ->
                                    val folderName = folderSongs.firstOrNull()?.playlistName?.takeIf { it.isNotBlank() } ?: "Carpeta descargada"
                                    val folderThumb = folderSongs.firstOrNull()?.playlistThumbnail?.takeIf { it.isNotBlank() } ?: folderSongs.firstOrNull()?.thumbnail
                                    val isExpanded = folderId in expandedDownloadedFolders
                                    val folderSearchResults = folderSongs.map { it.toSearchResult() }
                                    item(key = "grid_dl_folder_${folderId}", span = { GridItemSpan(maxLineSpan) }) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 4.dp, vertical = 4.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(Color(0xFF1E1E1E))
                                                .clickable {
                                                    expandedDownloadedFolders = if (isExpanded) expandedDownloadedFolders - folderId else expandedDownloadedFolders + folderId
                                                }
                                                .padding(10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(modifier = Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF2A2A2A)), contentAlignment = Alignment.Center) {
                                                if (!folderThumb.isNullOrBlank()) {
                                                    AsyncImage(model = folderThumb, contentDescription = folderName, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                                } else {
                                                    Icon(Icons.Rounded.Folder, contentDescription = null, tint = Color(0xFF1ED760), modifier = Modifier.size(28.dp))
                                                }
                                            }
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(text = folderName, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Spacer(modifier = Modifier.height(2.dp))
                                                Text(text = if (folderSongs.size == 1) "Carpeta • 1 canción" else "Carpeta • ${folderSongs.size} canciones", color = Color(0xFF1ED760), fontSize = 12.sp)
                                            }
                                            IconButton(onClick = { if (folderSearchResults.isNotEmpty()) onSongClick(folderSearchResults, 0) }) {
                                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color(0xFF1ED760))
                                            }
                                            Icon(
                                                imageVector = if (isExpanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                                                contentDescription = null,
                                                tint = Color.White
                                            )
                                            IconButton(onClick = { coroutineScope.launch { deletePlaylistDownloads(context, folderId, folderSongs) } }) {
                                                Icon(Icons.Rounded.Delete, contentDescription = null, tint = Color.Gray)
                                            }
                                        }
                                    }
                                    if (isExpanded) {
                                        folderSongs.forEachIndexed { idx, downloaded ->
                                            item(key = "grid_folder_song_${folderId}_${downloaded.videoId}", span = { GridItemSpan(maxLineSpan) }) {
                                                val sr = downloaded.toSearchResult()
                                                Box(modifier = Modifier.padding(start = 12.dp)) {
                                                    LibraryItemRow(
                                                        song = sr,
                                                        onClick = { onSongClick(folderSearchResults, idx) },
                                                        onRemoveClick = { coroutineScope.launch { deleteDownload(context, downloaded) } },
                                                        onDownloadClick = null,
                                                        onAddToPlaylist = {
                                                            songForOptionsSheet = sr
                                                            songOptionsPinType = PinnedItemType.DOWNLOAD
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                val singleSearchResultsGrid = downloadedSingleSongs.map { it.toSearchResult() }
                                itemsIndexed(downloadedSingleSongs, key = { _, d -> "grid_download_${d.videoId}" }) { index, downloaded ->
                                    val sr = downloaded.toSearchResult()
                                    LibraryGridItem(
                                        song = sr,
                                        onClick = { onSongClick(singleSearchResultsGrid, index) },
                                        onRemoveClick = { removeSongFromLibraryView(sr) }
                                    )
                                }
                            }
                        }

                        else -> {
                            if ((isEmptyOverall || isEmptyForFilter) && !showLocalFolder) {
                                item(span = { GridItemSpan(maxLineSpan) }) {
                                    val message = when {
                                        query.isNotBlank() -> "No se encontraron resultados para \"$query\"."
                                        isEmptyForFilter -> "No hay elementos para este filtro."
                                        else -> "Aún no tienes música guardada."
                                    }
                                    EmptyLibraryMessage(message)
                                }
                            } else {
                                if (showPlaylists && (activeSubFilter == null || activeSubFilter == "por_ti")) {
                                    item(key = "grid_liked_songs_card") {
                                        SpotifyLikedSongsGridItem(
                                            count = filteredFavorites.size,
                                            onClick = {
                                                val list = filteredFavorites.map { it.toSearchResult() }
                                                if (list.isNotEmpty()) onSongClick(list, 0)
                                                else activeFilter = LibraryFilter.SONGS
                                            }
                                        )
                                    }
                                }
                                if (showPlaylists) {
                                    items(filteredPlaylists, key = { "grid_pl_${it.id}" }) { playlist ->
                                        PlaylistGridItem(
                                            playlist = playlist,
                                            onClick = { onPlaylistClick(playlist.id) },
                                            onOptionsClick = { playlistForOptionsSheet = playlist }
                                        )
                                    }
                                }
                                if (showAlbums) {
                                    items(filteredAlbums, key = { "grid_album_${it.id}" }) { album ->
                                        AlbumGridItem(
                                            album = album,
                                            onClick = { onAlbumClick(album) }
                                        )
                                    }
                                }
                                if (showSongs) {
                                    itemsIndexed(filteredFavorites, key = { _, s -> "grid_song_${s.videoId}" }) { index, song ->
                                        val sr = song.toSearchResult()
                                        LibraryGridItem(
                                            song = sr,
                                            onClick = {
                                                val searchList = filteredFavorites.map { it.toSearchResult() }
                                                onSongClick(searchList, index)
                                            },
                                            onRemoveClick = { removeSongFromLibraryView(sr) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // --- VISTA EN LISTA ---
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 120.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    if (query.isBlank() && activeFilter == LibraryFilter.NONE && allKnownSongs.isNotEmpty()) {
                        item(key = "library_pulse_dashboard") {
                            Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                                LibraryPulseDashboard(
                                    totalSongs = allKnownSongs.size,
                                    estimatedMinutes = estimatedMinutes,
                                    topArtist = topArtistName,
                                    onShuffleAll = {
                                        val shuffled = allKnownSongs.shuffled()
                                        if (shuffled.isNotEmpty()) onSongClick(shuffled, 0)
                                    }
                                )
                            }
                        }
                    }

                    if (duplicatePlaylistsInfo.first > 0 && (activeFilter == LibraryFilter.NONE || activeFilter == LibraryFilter.PLAYLISTS)) {
                        item(key = "duplicates_banner") {
                            Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                                DuplicateSongsBanner(
                                    duplicateCount = duplicatePlaylistsInfo.first,
                                    playlistCount = duplicatePlaylistsInfo.second.size,
                                    onCleanClick = cleanDuplicateSongsInPlaylists
                                )
                            }
                        }
                    }

                    if (showPinnedSection) {
                        item(key = "pinned_section") {
                            PinnedSection(
                                pins = pins,
                                onPinnedItemClick = onPinnedItemClick,
                                onUnpin = onUnpin
                            )
                        }
                    }

                    if (query.isBlank() && (activeFilter == LibraryFilter.NONE || activeFilter == LibraryFilter.PLAYLISTS) && smartPlaylists.isNotEmpty()) {
                        item(key = "smart_playlists_row") {
                            SmartPlaylistsSection(
                                smartPlaylists = smartPlaylists,
                                onOpenSmartPlaylist = { selectedSmartPlaylist = it },
                                onPlaySmartPlaylist = { sp ->
                                    if (sp.songs.isNotEmpty()) onSongClick(sp.songs, 0)
                                }
                            )
                        }
                    }

                    if (showChannelsCarousel) {
                        item(key = "channels_carousel") {
                            UnifiedChannelsCarousel(
                                followedArtists = filteredFollowedArtists,
                                followedChannels = filteredChannels,
                                onArtistClick = { artist -> onArtistClick(artist.name) },
                                onArtistOptionsClick = { artist -> creatorForOptionsSheet = artist },
                                onChannelClick = onChannelClick
                            )
                        }
                    }

                    if (showLocalFolder) {
                        item(key = "list_local_files") {
                            CreateMenuItem(Icons.Rounded.Folder, "Archivos locales", "Música de este dispositivo") {
                                showLocalFilesScreen = true
                            }
                        }
                    }
                    if (activeFilter == LibraryFilter.CHANNELS) {
                        if (filteredFollowedArtists.isEmpty() && filteredChannels.isEmpty()) {
                            item {
                                val message = if (query.isNotBlank())
                                    "No se encontraron canales para \"$query\"."
                                else
                                    "Aún no seguís a ningún canal o artista. Tocá \"Seguir\" en un artista, canal o reproductor para verlo acá."
                                EmptyLibraryMessage(message)
                            }
                        } else {
                            items(filteredFollowedArtists, key = { "ch_artist_${it.name}" }) { artist ->
                                UnifiedArtistChannelRow(
                                    artist = artist,
                                    onClick = { onArtistClick(artist.name) },
                                    onOptionsClick = { creatorForOptionsSheet = artist }
                                )
                            }
                            items(filteredChannels, key = { "ch_channel_${it.channelId}" }) { channel ->
                                ChannelRow(
                                    channel = channel,
                                    onClick = { onChannelClick(channel) },
                                    onUnfollow = {
                                        coroutineScope.launch { ChannelsStore.unfollow(context, channel.channelId) }
                                    }
                                )
                            }
                        }
                    } else if (activeFilter == LibraryFilter.PODCASTS) {
                        if (onRecentEpisodesClick != null) {
                            item(key = "recent_episodes_entry") {
                                RecentEpisodesEntryRow(onClick = onRecentEpisodesClick)
                            }
                        }

                        item(key = "podcast_subtabs") {
                            PodcastSubTabs(
                                selected = podcastsSubTab,
                                onSelect = { podcastsSubTab = it }
                            )
                        }

                        if (podcastsSubTab == PodcastSubTab.FOLLOWING) {
                            when {
                                followedPodcasts.isEmpty() -> {
                                    item(key = "following_empty") {
                                        FollowingEmptyState(onExploreClick = onAddPodcastClick)
                                    }
                                }
                                feedEpisodes.isEmpty() && (isFeedLoading || !feedLoadedOnce) -> {
                                    item(key = "following_loading") {
                                        FollowingLoading()
                                    }
                                }
                                filteredFeedEpisodes.isEmpty() -> {
                                    item(key = "following_none") {
                                        if (query.isNotBlank()) {
                                            FollowingMessage("No se encontraron episodios para \"$query\".")
                                        } else {
                                            FollowingMessage(
                                                message = "No se pudieron cargar los episodios. Revisá tu conexión e intentá de nuevo.",
                                                onRetry = {
                                                    forceNextFeedRefresh = true
                                                    feedReloadKey++
                                                }
                                            )
                                        }
                                    }
                                }
                                else -> {
                                    item(key = "following_header") {
                                        FollowingHeader()
                                    }
                                    items(
                                        filteredFeedEpisodes,
                                        key = { "feed_${it.podcastBrowseId}_${it.episode.videoId}" }
                                    ) { feedEpisode ->
                                        val progress = feedProgressState.value[feedEpisode.episode.videoId]
                                        val isCurrent = feedCurrentVideoId == feedEpisode.episode.videoId
                                        FeedEpisodeRow(
                                            item = feedEpisode,
                                            isCurrent = isCurrent,
                                            progress = progress,
                                            onPlay = { onSongClick(listOf(feedEpisode.asSearchResult()), 0) },
                                            onOpenPodcast = {
                                                followedPodcasts
                                                    .firstOrNull { it.browseId == feedEpisode.podcastBrowseId }
                                                    ?.let { onPodcastClick(it) }
                                            }
                                        )
                                    }
                                }
                            }
                        } else {
                            if (filteredPodcasts.isEmpty()) {
                                item {
                                    val message = if (query.isNotBlank())
                                        "No se encontraron podcasts para \"$query\"."
                                    else
                                        "Aún no seguís ningún podcast. Tocá + y elegí \"Agregar podcast\" para sumar el primero."
                                    EmptyLibraryMessage(message)
                                }
                            } else {
                                items(filteredPodcasts, key = { "podcast_${it.browseId}" }) { podcast ->
                                    PodcastRow(
                                        podcast = podcast,
                                        onClick = { onPodcastClick(podcast) },
                                        onUnfollow = {
                                            coroutineScope.launch { PodcastsStore.unfollow(context, podcast.browseId) }
                                        },
                                        onCoverError = {
                                            if (coverRefreshTried.add(podcast.browseId)) {
                                                coroutineScope.launch {
                                                    val cover = YTMusicApi.getPodcastChannelDetails(podcast.browseId)?.thumbnail
                                                    if (!cover.isNullOrBlank()) PodcastsStore.updateThumbnail(context, browseId = podcast.browseId, thumbnail = cover)
                                                }
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    } else if (activeFilter == LibraryFilter.DOWNLOADS) {
                        if (filteredDownloads.isEmpty()) {
                            item {
                                val message = if (query.isNotBlank())
                                    "No se encontraron descargas para \"$query\"."
                                else
                                    "Todavía no descargaste ninguna canción o video. Tocá el ícono de descarga en el reproductor o en el menú ⋮."
                                EmptyLibraryMessage(message)
                            }
                        } else {
                            downloadedFolderGroups.forEach { (folderId, folderSongs) ->
                                val folderName = folderSongs.firstOrNull()?.playlistName?.takeIf { it.isNotBlank() } ?: "Carpeta descargada"
                                val folderThumb = folderSongs.firstOrNull()?.playlistThumbnail?.takeIf { it.isNotBlank() } ?: folderSongs.firstOrNull()?.thumbnail
                                val isExpanded = folderId in expandedDownloadedFolders
                                val folderSearchResults = folderSongs.map { it.toSearchResult() }
                                item(key = "list_dl_folder_${folderId}") {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 4.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color(0xFF1E1E1E))
                                            .clickable {
                                                expandedDownloadedFolders = if (isExpanded) expandedDownloadedFolders - folderId else expandedDownloadedFolders + folderId
                                            }
                                            .padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(modifier = Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF2A2A2A)), contentAlignment = Alignment.Center) {
                                            if (!folderThumb.isNullOrBlank()) {
                                                AsyncImage(model = folderThumb, contentDescription = folderName, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                            } else {
                                                Icon(Icons.Rounded.Folder, contentDescription = null, tint = Color(0xFF1ED760), modifier = Modifier.size(28.dp))
                                            }
                                        }
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(text = folderName, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(text = if (folderSongs.size == 1) "Carpeta • 1 canción" else "Carpeta • ${folderSongs.size} canciones", color = Color(0xFF1ED760), fontSize = 12.sp)
                                        }
                                        IconButton(onClick = { if (folderSearchResults.isNotEmpty()) onSongClick(folderSearchResults, 0) }) {
                                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color(0xFF1ED760))
                                        }
                                        Icon(
                                            imageVector = if (isExpanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                                            contentDescription = null,
                                            tint = Color.White
                                        )
                                        IconButton(onClick = { coroutineScope.launch { deletePlaylistDownloads(context, folderId, folderSongs) } }) {
                                            Icon(Icons.Rounded.Delete, contentDescription = null, tint = Color.Gray)
                                        }
                                    }
                                }
                                if (isExpanded) {
                                    itemsIndexed(folderSongs, key = { _, d -> "list_folder_song_${folderId}_${d.videoId}" }) { idx, downloaded ->
                                        val sr = downloaded.toSearchResult()
                                        Box(modifier = Modifier.padding(start = 20.dp)) {
                                            LibraryItemRow(
                                                song = sr,
                                                onClick = { onSongClick(folderSearchResults, idx) },
                                                onRemoveClick = { coroutineScope.launch { deleteDownload(context, downloaded) } },
                                                onDownloadClick = null,
                                                onAddToPlaylist = {
                                                    songForOptionsSheet = sr
                                                    songOptionsPinType = PinnedItemType.DOWNLOAD
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                            val singleSearchResultsList = downloadedSingleSongs.map { it.toSearchResult() }
                            itemsIndexed(downloadedSingleSongs, key = { _, d -> "download_${d.videoId}" }) { index, downloaded ->
                                val sr = downloaded.toSearchResult()
                                LibraryItemRow(
                                    song = sr,
                                    onClick = { onSongClick(singleSearchResultsList, index) },
                                    onRemoveClick = { removeSongFromLibraryView(sr) },
                                    onDownloadClick = null,
                                    onAddToPlaylist = {
                                        songForOptionsSheet = sr
                                        songOptionsPinType = PinnedItemType.DOWNLOAD
                                    }
                                )
                            }
                        }
                    } else if ((isEmptyOverall || isEmptyForFilter) && !showLocalFolder) {
                        item {
                            val message = when {
                                query.isNotBlank() -> "No se encontraron resultados para \"$query\"."
                                isEmptyForFilter -> "No hay elementos para este filtro."
                                else -> "Aún no tienes música guardada."
                            }
                            EmptyLibraryMessage(message)
                        }
                    } else {
                        if (showPlaylists) {
                            items(filteredPlaylists, key = { "list_pl_${it.id}" }) { playlist ->
                                val dismissState = rememberSwipeToDismissBoxState(
                                    confirmValueChange = { value ->
                                        if (value == SwipeToDismissBoxValue.EndToStart) {
                                            playlistPendingDelete = playlist
                                        }
                                        false
                                    }
                                )
                                SwipeToDismissBox(
                                    state = dismissState,
                                    enableDismissFromStartToEnd = false,
                                    enableDismissFromEndToStart = true,
                                    backgroundContent = {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(horizontal = 16.dp, vertical = 4.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(Color(0xFFFF5252))
                                                .padding(end = 20.dp),
                                            contentAlignment = Alignment.CenterEnd
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Delete,
                                                contentDescription = "Eliminar playlist",
                                                tint = Color.White,
                                                modifier = Modifier.size(24.dp)
                                            )
                                        }
                                    }
                                ) {
                                    Box(modifier = Modifier.background(backgroundBlack)) {
                                        PlaylistRow(
                                            playlist = playlist,
                                            onClick = { onPlaylistClick(playlist.id) },
                                            onDownloadPlaylistClick = {
                                                val listSongs = playlist.songs.map { it.toSearchResult() }
                                                if (listSongs.isNotEmpty()) {
                                                    pendingDownloadFolderMeta = Triple(playlist.id, playlist.name, playlist.songs.firstOrNull()?.thumbnail ?: "")
                                                    pendingDownloadTarget = listSongs
                                                } else {
                                                    Toast.makeText(context, "Esta playlist está vacía", Toast.LENGTH_SHORT).show()
                                                }
                                            },
                                            onOptionsClick = { playlistForOptionsSheet = playlist }
                                        )
                                    }
                                }
                            }
                        }
                        if (showAlbums) {
                            items(filteredAlbums, key = { "list_album_${it.id}" }) { album ->
                                AlbumRow(
                                    album = album,
                                    onClick = { onAlbumClick(album) }
                                )
                            }
                        }
                        if (showSongs) {
                            itemsIndexed(filteredFavorites, key = { _, s -> "list_song_${s.videoId}" }) { index, song ->
                                val sr = song.toSearchResult()
                                LibraryItemRow(
                                    song = sr,
                                    onClick = {
                                        val searchList = filteredFavorites.map { it.toSearchResult() }
                                        onSongClick(searchList, index)
                                    },
                                    onRemoveClick = { removeSongFromLibraryView(sr) },
                                    onDownloadClick = { pendingDownloadTarget = listOf(sr) },
                                    onAddToPlaylist = {
                                        songForOptionsSheet = sr
                                        songOptionsPinType = PinnedItemType.SONG
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 16.dp)
        )
    }

    // --- DIÁLOGO SELECTOR DE DESCARGA: SOLO AUDIO vs VIDEO (1 o VARIOS TEMAS) ---
    pendingDownloadTarget?.let { targetSongs ->
        val isBatch = targetSongs.size > 1
        LibraryAlertDialog(
            onDismissRequest = { pendingDownloadTarget = null },
            containerColor = Color(0xFF1A1A1A),
            shape = RoundedCornerShape(22.dp),
            title = {
                Column {
                    Text(
                        text = if (isBatch) "Descargar ${targetSongs.size} elementos" else "Elegí el formato de descarga",
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 19.sp
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (isBatch) {
                            "Podés bajar toda la lista solo en audio o con video incluido"
                        } else {
                            targetSongs.first().title
                        },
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
                                val folderMeta = pendingDownloadFolderMeta
                                pendingDownloadTarget = null
                                pendingDownloadFolderMeta = null
                                coroutineScope.launch {
                                    listToDownload.forEach { s ->
                                        if (folderMeta != null) downloadSong(context, s, folderMeta.first, folderMeta.second, folderMeta.third)
                                        else downloadSong(context, s)
                                    }
                                    snackbarHostState.showSnackbar(
                                        if (listToDownload.size == 1) "Descargando audio: \"${listToDownload.first().title}\""
                                        else "Descargando ${listToDownload.size} audios en segundo plano..."
                                    )
                                }
                            }
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF1ED760).copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Headphones,
                                contentDescription = null,
                                tint = Color(0xFF1ED760)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isBatch) "Solo Audio (${targetSongs.size} temas)" else "Solo Audio (Alta Calidad)",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                            Text(
                                text = "Ideal para escuchar sin conexión gastando poco espacio",
                                color = Color(0xFFA7A7A7),
                                fontSize = 11.sp
                            )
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
                                pendingDownloadFolderMeta = null
                                downloadVideos(listToDownload, 720)
                            }
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF3B82F6).copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.OndemandVideo,
                                contentDescription = null,
                                tint = Color(0xFF3B82F6)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isBatch) "Video + Audio (${targetSongs.size} videos)" else "Video + Audio (MP4)",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                            Text(
                                text = "Guarda el videoclip completo para verlo offline",
                                color = Color(0xFFA7A7A7),
                                fontSize = 11.sp
                            )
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

    selectedSmartPlaylist?.let { smart ->
        val visibleTracks = smart.songs.filter { it.videoId !in hiddenLibrarySongIds }
        SmartPlaylistBottomSheet(
            smartPlaylist = smart.copy(songs = visibleTracks),
            onPlayAll = {
                selectedSmartPlaylist = null
                if (visibleTracks.isNotEmpty()) onSongClick(visibleTracks, 0)
            },
            onDownloadAll = {
                selectedSmartPlaylist = null
                if (visibleTracks.isNotEmpty()) {
                    pendingDownloadTarget = visibleTracks
                }
            },
            onSaveAsLocalPlaylist = {
                val title = smart.title
                selectedSmartPlaylist = null
                if (visibleTracks.isNotEmpty()) {
                    coroutineScope.launch {
                        PlaylistsStore.createMixPlaylistFromSong(
                            context = context,
                            seedSong = visibleTracks.first(),
                            relatedSongs = visibleTracks.drop(1),
                            customName = title
                        )
                        snackbarHostState.showSnackbar("\"$title\" guardada en tus playlists")
                    }
                }
            },
            onTrackClick = { idx ->
                selectedSmartPlaylist = null
                if (idx in visibleTracks.indices) {
                    onSongClick(visibleTracks, idx)
                }
            },
            onRemoveTrack = { song ->
                removeSongFromLibraryView(song)
            },
            onDismiss = { selectedSmartPlaylist = null }
        )
    }

    songForOptionsSheet?.let { song ->
        val existingDownload = downloads.find { it.videoId == song.videoId }
        val isPinned = PinsStore.isPinned(pins, song.videoId, songOptionsPinType)
        SongOptionsSheet(
            target = OptionsTarget.Song(title = song.title, artist = song.artist, thumbnail = song.thumbnail),
            isDownloaded = existingDownload != null,
            isDownloading = downloadingIds.contains(song.videoId),
            isPinned = isPinned,
            onPinToggle = {
                coroutineScope.launch {
                    val result = PinsStore.togglePin(
                        context,
                        PinnedItem(
                            id = song.videoId,
                            type = songOptionsPinType,
                            title = song.title,
                            subtitle = song.artist,
                            thumbnail = song.thumbnail,
                            pinnedAt = System.currentTimeMillis()
                        )
                    )
                    if (result == PinResult.LIMIT_REACHED) {
                        snackbarHostState.showSnackbar("Ya tenés 4 ítems pineados")
                    }
                }
                songForOptionsSheet = null
            },
            onAddToPlaylist = {
                songForOptionsSheet = null
                songsForPlaylistDialog = listOf(song)
            },
            onDownloadToggle = {
                songForOptionsSheet = null
                if (existingDownload != null) {
                    coroutineScope.launch { deleteDownload(context, existingDownload) }
                } else {
                    pendingDownloadTarget = listOf(song)
                }
            },
            onPlayNext = {
                PlaybackQueue.insertNext(song)
                songForOptionsSheet = null
            },
            onAddToQueue = {
                PlaybackQueue.appendToQueue(song)
                songForOptionsSheet = null
            },
            onShare = {
                shareSong(context, song)
                songForOptionsSheet = null
            },
            onStartMix = {
                PlaybackQueue.startMix(song, coroutineScope)
                songForOptionsSheet = null
            },
            onPinToShortcut = {
                pinSongShortcut(context, song)
                songForOptionsSheet = null
            },
            onDismiss = { songForOptionsSheet = null }
        )
    }

    playlistForOptionsSheet?.let { playlist ->
        val isPinned = PinsStore.isPinned(pins, playlist.id, PinnedItemType.PLAYLIST)
        val playlistSongs = remember(playlist) { playlist.songs.map { it.toSearchResult() } }
        PlaylistOptionsSheet(
            playlistName = playlist.name,
            isPinned = isPinned,
            onShuffle = {
                if (playlistSongs.isEmpty()) {
                    coroutineScope.launch { snackbarHostState.showSnackbar("Esta playlist no tiene canciones") }
                } else {
                    val startIndex = playlistSongs.indices.random()
                    if (!PlaybackQueue.shuffleEnabledFlow.value) {
                        PlaybackQueue.toggleShuffle()
                    }
                    onSongClick(playlistSongs, startIndex)
                }
                playlistForOptionsSheet = null
            },
            onSearchInList = {
                playlistForOptionsSheet = null
            },
            onStartMix = {
                playlistSongs.firstOrNull()?.let { seed ->
                    PlaybackQueue.startMix(seed, coroutineScope)
                }
                playlistForOptionsSheet = null
            },
            onPlayNext = {
                playlistSongs.asReversed().forEach { PlaybackQueue.insertNext(it) }
                playlistForOptionsSheet = null
            },
            onAddToQueue = {
                playlistSongs.forEach { PlaybackQueue.appendToQueue(it) }
                playlistForOptionsSheet = null
            },
            onAddToPlaylistRequest = {
                playlistForOptionsSheet = null
                songsForPlaylistDialog = playlistSongs
            },
            onShare = {
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, playlist.name)
                }
                context.startActivity(Intent.createChooser(shareIntent, null))
                playlistForOptionsSheet = null
            },
            onPinToggle = {
                coroutineScope.launch {
                    val result = PinsStore.togglePin(
                        context,
                        PinnedItem(
                            id = playlist.id,
                            type = PinnedItemType.PLAYLIST,
                            title = playlist.name,
                            subtitle = "Playlist",
                            thumbnail = playlist.songs.firstOrNull()?.thumbnail ?: "",
                            pinnedAt = System.currentTimeMillis()
                        )
                    )
                    if (result == PinResult.LIMIT_REACHED) {
                        snackbarHostState.showSnackbar("Ya tenés 4 ítems pineados")
                    }
                }
                playlistForOptionsSheet = null
            },
            subtitle = "Playlist • ${playlist.songs.size} canciones",
            onSortClick = {
                playlistForOptionsSheet = null
                showSortSheet = true
            },
            onDeletePlaylist = {
                playlistForOptionsSheet = null
                playlistPendingDelete = playlist
            },
            onDismiss = { playlistForOptionsSheet = null }
        )
    }

    playlistPendingDelete?.let { target ->
        LibraryAlertDialog(
            onDismissRequest = { playlistPendingDelete = null },
            containerColor = Color(0xFF1A1A1A),
            title = {
                Text(
                    text = "Eliminar playlist",
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "¿Seguro que querés eliminar \"${target.name}\" de Tu Biblioteca?",
                    color = Color(0xFFB3B3B3)
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val idToDelete = target.id
                        playlistPendingDelete = null
                        coroutineScope.launch {
                            PlaylistsStore.deletePlaylist(context, idToDelete)
                            Toast.makeText(context, "Playlist eliminada", Toast.LENGTH_SHORT).show()
                        }
                    }
                ) {
                    Text(
                        text = "Eliminar",
                        color = Color(0xFFFF5252),
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { playlistPendingDelete = null }) {
                    Text("Cancelar", color = Color.Gray)
                }
            }
        )
    }

    creatorForOptionsSheet?.let { artist ->
        val isPinned = PinsStore.isPinned(pins, artist.name, PinnedItemType.CREATOR)
        CreatorOptionsSheet(
            artistName = artist.name,
            isPinned = isPinned,
            onPinToggle = {
                coroutineScope.launch {
                    val result = PinsStore.togglePin(
                        context,
                        PinnedItem(
                            id = artist.name,
                            type = PinnedItemType.CREATOR,
                            title = artist.name,
                            subtitle = "Canal",
                            thumbnail = artist.thumbnail,
                            pinnedAt = System.currentTimeMillis()
                        )
                    )
                    if (result == PinResult.LIMIT_REACHED) {
                        snackbarHostState.showSnackbar("Ya tenés 4 ítems pineados")
                    }
                }
                creatorForOptionsSheet = null
            },
            onUnfollow = {
                coroutineScope.launch { ArtistsStore.unfollow(context, artist.name) }
                creatorForOptionsSheet = null
            },
            onDismiss = { creatorForOptionsSheet = null }
        )
    }

    if (showCreateMenuSheet) {
        val sheetState = rememberModalBottomSheetState()
        LibraryBottomSheet(
            onDismissRequest = { showCreateMenuSheet = false },
            sheetState = sheetState,
            containerColor = Color(0xFF1A1A1A),
            dragHandle = { BottomSheetDefaults.DragHandle(color = Color.Gray) }
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(bottom = 32.dp)) {
                Text(
                    text = "Crear", color = Color.White, fontSize = 20.sp,
                    fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 16.dp, bottom = 16.dp)
                )

                if (activeFilter == LibraryFilter.PODCASTS) {
                    CreateMenuItem(
                        icon = Icons.Rounded.Add,
                        title = "Agregar podcast",
                        subtitle = "Explorá podcasts para seguir",
                        onClick = {
                            coroutineScope.launch {
                                sheetState.hide()
                                showCreateMenuSheet = false
                                onAddPodcastClick()
                            }
                        }
                    )
                }

                CreateMenuItem(
                    icon = Icons.Rounded.MusicNote,
                    title = "Nueva playlist",
                    subtitle = "Creá una playlist con canciones o episodios",
                    onClick = {
                        coroutineScope.launch { sheetState.hide() }.invokeOnCompletion {
                            showCreateMenuSheet = false
                            showCreateDialog = true
                        }
                    }
                )

                CreateMenuItem(
                    icon = Icons.Rounded.MusicNote,
                    title = "Importar playlist",
                    subtitle = "Pegá el enlace de una playlist pública",
                    onClick = {
                        coroutineScope.launch {
                            sheetState.hide()
                            showCreateMenuSheet = false
                            onImportSpotify()
                        }
                    }
                )

                CreateMenuItem(
                    icon = Icons.Rounded.GroupAdd,
                    title = "Playlist colaborativa",
                    subtitle = "Crea una playlist con tus personas favoritas",
                    onClick = {
                        coroutineScope.launch { sheetState.hide() }.invokeOnCompletion {
                            showCreateMenuSheet = false
                            showCreateDialog = true
                        }
                    }
                )

                CreateMenuItem(
                    icon = Icons.Rounded.AutoAwesome,
                    title = "Fusión",
                    subtitle = "Combina los gustos de tus personas favoritas en una playlist",
                    onClick = {
                        coroutineScope.launch { sheetState.hide() }.invokeOnCompletion {
                            showCreateMenuSheet = false
                            val repeat = smartPlaylists.firstOrNull()
                            if (repeat != null && repeat.songs.isNotEmpty()) {
                                coroutineScope.launch {
                                    PlaylistsStore.createMixPlaylistFromSong(
                                        context = context,
                                        seedSong = repeat.songs.first(),
                                        relatedSongs = repeat.songs.drop(1),
                                        customName = "Fusión Nuvox"
                                    )
                                    snackbarHostState.showSnackbar("Fusión creada en tu Biblioteca")
                                }
                            }
                        }
                    }
                )

                CreateMenuItem(
                    icon = Icons.Rounded.CreateNewFolder,
                    title = "Carpeta",
                    subtitle = "Organiza tus playlists",
                    onClick = {
                        coroutineScope.launch { sheetState.hide() }.invokeOnCompletion {
                            showCreateMenuSheet = false
                            showLocalFilesScreen = true
                        }
                    }
                )
            }
        }
    }

    if (showSortSheet) {
        val sheetState = rememberModalBottomSheetState()
        LibraryBottomSheet(
            onDismissRequest = { showSortSheet = false },
            sheetState = sheetState,
            containerColor = Color(0xFF1A1A1A),
            dragHandle = { BottomSheetDefaults.DragHandle(color = Color.Gray) }
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(bottom = 32.dp)) {
                Text(
                    text = "Ordenar por", color = Color.White, fontSize = 20.sp,
                    fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 16.dp, bottom = 16.dp)
                )
                SortOption.entries.forEach { option ->
                    val isSelected = currentSort == option
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                currentSort = option
                                coroutineScope.launch { sheetState.hide() }.invokeOnCompletion {
                                    if (!sheetState.isVisible) showSortSheet = false
                                }
                            }
                            .padding(horizontal = 16.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = option.displayName,
                            color = if (isSelected) Color(0xFF1DB954) else Color.White,
                            fontSize = 16.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        var playlistName by remember { mutableStateOf("") }
        LibraryAlertDialog(
            onDismissRequest = { showCreateDialog = false },
            containerColor = Color(0xFF1A1A1A),
            title = { Text("Nueva playlist", color = textWhite, fontWeight = FontWeight.Bold) },
            text = {
                TextField(
                    value = playlistName,
                    onValueChange = { playlistName = it },
                    placeholder = { Text("Nombre", color = Color.Gray) },
                    singleLine = true,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color(0xFF2A2A2A),
                        unfocusedContainerColor = Color(0xFF2A2A2A),
                        focusedTextColor = textWhite,
                        unfocusedTextColor = textWhite,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        cursorColor = Color.White
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(enabled = playlistName.isNotBlank(), onClick = {
                    val name = playlistName
                    showCreateDialog = false
                    coroutineScope.launch { PlaylistsStore.createPlaylist(context, name) }
                }) { Text("Crear", color = if (playlistName.isNotBlank()) Color(0xFF1DB954) else Color.Gray) }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text("Cancelar", color = Color.Gray) }
            }
        )
    }

    songsForPlaylistDialog?.let { songs ->
        AddToPlaylistDialog(songs = songs, onDismiss = { songsForPlaylistDialog = null })
    }
}

@Composable
private fun ChannelGridItem(
    name: String,
    subtitle: String,
    thumbnail: String,
    onClick: () -> Unit,
    onActionClick: () -> Unit,
    actionIcon: ImageVector
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(modifier = Modifier.aspectRatio(1f).fillMaxWidth()) {
            if (thumbnail.isNotBlank()) {
                AsyncImage(
                    model = thumbnail,
                    contentDescription = name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .background(Color(0xFF2A2A2A))
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .background(Color(0xFF2A2A2A)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Person, contentDescription = null, tint = Color.Gray, modifier = Modifier.size(36.dp))
                }
            }
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .align(Alignment.TopEnd)
                    .clip(CircleShape)
                    .background(Color(0xFF121212).copy(alpha = 0.8f))
                    .clickable { onActionClick() },
                contentAlignment = Alignment.Center
            ) {
                Icon(actionIcon, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(text = name, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        Text(text = subtitle, color = Color.Gray, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun PodcastGridItem(
    podcast: FollowedPodcast,
    onClick: () -> Unit,
    onUnfollow: () -> Unit
) {
    val context = LocalContext.current
    val imageRequest = remember(podcast.browseId, podcast.thumbnail) {
        podcastCoverRequest(context, podcast.browseId, podcast.thumbnail)
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .aspectRatio(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF2A2A2A))
        ) {
            if (podcast.thumbnail.isNotBlank()) {
                AsyncImage(
                    model = imageRequest,
                    contentDescription = podcast.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = Color.Gray,
                    modifier = Modifier.size(32.dp).align(Alignment.Center)
                )
            }
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .align(Alignment.TopEnd)
                    .padding(3.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.7f))
                    .clickable { onUnfollow() },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "Dejar de seguir", tint = Color.White, modifier = Modifier.size(14.dp))
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(text = podcast.title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(text = "Podcast", color = Color.Gray, fontSize = 11.sp, maxLines = 1)
    }
}

@Composable
private fun FeedEpisodeGridItem(
    item: FeedEpisode,
    isCurrent: Boolean,
    onPlay: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onPlay() },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .aspectRatio(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF2A2A2A))
        ) {
            val thumb = item.episode.thumbnail.ifBlank { item.podcastThumbnail }
            if (thumb.isNotBlank()) {
                AsyncImage(
                    model = thumb,
                    contentDescription = item.episode.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .align(Alignment.BottomEnd)
                    .padding(4.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF1ED760)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = "Reproducir", tint = Color.Black, modifier = Modifier.size(16.dp))
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = item.episode.title,
            color = if (isCurrent) Color(0xFF1ED760) else Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = item.podcastTitle,
            color = Color.Gray,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun LibraryPulseDashboard(
    totalSongs: Int,
    estimatedMinutes: Int,
    topArtist: String,
    onShuffleAll: () -> Unit
) {
    val timeText = if (estimatedMinutes >= 60) {
        val h = estimatedMinutes / 60
        val m = estimatedMinutes % 60
        "${h}h ${m}m"
    } else {
        "${estimatedMinutes} min"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(Color(0xFF172E20), Color(0xFF1A1A1A))
                )
            )
            .border(1.dp, Color(0xFF1ED760).copy(alpha = 0.28f), RoundedCornerShape(16.dp))
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "TU PULSO MUSICAL",
                    color = Color(0xFF1ED760),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Artista #1: $topArtist",
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xFF1ED760))
                    .clickable { onShuffleAll() }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shuffle,
                    contentDescription = "Aleatorio",
                    tint = Color.Black,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Mezclar todo",
                    color = Color.Black,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            PulseMetricPill(
                label = "Canciones",
                value = "$totalSongs",
                modifier = Modifier.weight(1f)
            )
            PulseMetricPill(
                label = "Tiempo estimado",
                value = timeText,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun PulseMetricPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, color = Color(0xFFB3B3B3), fontSize = 11.sp)
        Text(text = value, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun DuplicateSongsBanner(
    duplicateCount: Int,
    playlistCount: Int,
    onCleanClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF2B2111))
            .border(1.dp, Color(0xFFF59E0B).copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Rounded.CleaningServices,
            contentDescription = null,
            tint = Color(0xFFF59E0B),
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Se detectaron $duplicateCount duplicados",
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "En $playlistCount ${if (playlistCount == 1) "playlist local" else "playlists locales"}",
                color = Color(0xFFD1D5DB),
                fontSize = 11.sp
            )
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(Color(0xFFF59E0B))
                .clickable { onCleanClick() }
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Text(
                text = "Limpiar",
                color = Color.Black,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun SmartPlaylistsSection(
    smartPlaylists: List<SmartAutoPlaylist>,
    onOpenSmartPlaylist: (SmartAutoPlaylist) -> Unit,
    onPlaySmartPlaylist: (SmartAutoPlaylist) -> Unit
) {
    Column(modifier = Modifier.padding(vertical = 6.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = Color(0xFF1ED760),
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Playlists inteligentes",
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(smartPlaylists, key = { it.id }) { sp ->
                val cover = sp.songs.firstOrNull()?.thumbnail.orEmpty()
                Box(
                    modifier = Modifier
                        .width(210.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF1C1C1C))
                        .border(1.dp, sp.accentColor.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                        .clickable { onOpenSmartPlaylist(sp) }
                        .padding(12.dp)
                ) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(sp.accentColor.copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                if (cover.isNotBlank()) {
                                    AsyncImage(
                                        model = cover,
                                        contentDescription = sp.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(
                                        imageVector = sp.icon,
                                        contentDescription = null,
                                        tint = sp.accentColor,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = sp.badge,
                                    color = sp.accentColor,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = sp.title,
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(sp.accentColor)
                                    .clickable { onPlaySmartPlaylist(sp) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = "Reproducir",
                                    tint = Color.Black,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = sp.subtitle,
                            color = Color(0xFFB3B3B3),
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SmartPlaylistBottomSheet(
    smartPlaylist: SmartAutoPlaylist,
    onPlayAll: () -> Unit,
    onDownloadAll: () -> Unit,
    onSaveAsLocalPlaylist: () -> Unit,
    onTrackClick: (Int) -> Unit,
    onRemoveTrack: (SearchResult) -> Unit,
    onDismiss: () -> Unit
) {
    LibraryBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF161616),
        scrollContent = false
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            item {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = smartPlaylist.badge,
                                color = smartPlaylist.accentColor,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = smartPlaylist.title,
                                color = Color.White,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "${smartPlaylist.songs.size} canciones seleccionadas",
                                color = Color.Gray,
                                fontSize = 12.sp
                            )
                        }
                        IconButton(onClick = onDownloadAll) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = "Descargar lista en Audio o Video",
                                tint = smartPlaylist.accentColor
                            )
                        }
                        OutlinedButton(
                            onClick = onSaveAsLocalPlaylist,
                            shape = RoundedCornerShape(50)
                        ) {
                            Text("Guardar", color = Color.White, fontSize = 12.sp)
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Button(
                            onClick = onPlayAll,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = smartPlaylist.accentColor,
                                contentColor = Color.Black
                            ),
                            shape = RoundedCornerShape(50)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Play", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
            itemsIndexed(
                items = smartPlaylist.songs,
                key = { idx, s -> "smart_track_${idx}_${s.videoId}" }
            ) { idx, song ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onTrackClick(idx) }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AsyncImage(
                        model = songArtworkUri(LocalContext.current, song.videoId, song.thumbnail),
                        contentDescription = song.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.DarkGray)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = song.title,
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = song.artist,
                            color = Color.Gray,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = { onRemoveTrack(song) },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Quitar canción",
                            tint = Color.Gray,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun UnifiedChannelsCarousel(
    followedArtists: List<FollowedArtist>,
    followedChannels: List<FollowedChannel>,
    onArtistClick: (FollowedArtist) -> Unit,
    onArtistOptionsClick: (FollowedArtist) -> Unit,
    onChannelClick: (FollowedChannel) -> Unit
) {
    Column {
        Text(
            text = "Canales que seguís",
            color = Color.White,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            items(followedArtists, key = { "carousel_artist_${it.name}" }) { artist ->
                CreatorCard(
                    artist = artist,
                    onClick = { onArtistClick(artist) },
                    onOptionsClick = { onArtistOptionsClick(artist) }
                )
            }
            items(followedChannels, key = { "carousel_channel_${it.channelId}" }) { ch ->
                Column(
                    modifier = Modifier
                        .width(84.dp)
                        .clickable { onChannelClick(ch) },
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    AsyncImage(
                        model = ch.thumbnail,
                        contentDescription = ch.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF2A2A2A))
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = ch.name,
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(14.dp))
    }
}

@Composable
fun UnifiedArtistChannelRow(
    artist: FollowedArtist,
    onClick: () -> Unit,
    onOptionsClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(Color(0xFF2A2A2A)),
            contentAlignment = Alignment.Center
        ) {
            if (artist.thumbnail.isNotBlank()) {
                AsyncImage(
                    model = artist.thumbnail,
                    contentDescription = artist.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(Icons.Rounded.Person, contentDescription = "Canal", tint = Color.Gray, modifier = Modifier.size(24.dp))
            }
        }
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = artist.name,
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Canal de artista",
                color = Color.Gray,
                fontSize = 13.sp,
                maxLines = 1
            )
        }
        IconButton(onClick = onOptionsClick) {
            Icon(Icons.Rounded.MoreVert, contentDescription = "Opciones", tint = Color.Gray, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
fun PinnedSection(
    pins: List<PinnedItem>,
    onPinnedItemClick: (PinnedItem) -> Unit,
    onUnpin: (PinnedItem) -> Unit
) {
    Column {
        Text(
            text = "Fijados",
            color = Color.White,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            items(pins, key = { "pin_${it.type}_${it.id}" }) { pin ->
                PinnedCard(
                    pin = pin,
                    onClick = { onPinnedItemClick(pin) },
                    onUnpin = { onUnpin(pin) }
                )
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
fun PinnedCard(pin: PinnedItem, onClick: () -> Unit, onUnpin: () -> Unit) {
    val shape = if (pin.type == PinnedItemType.CREATOR) CircleShape else RoundedCornerShape(8.dp)
    Column(
        modifier = Modifier
            .width(84.dp)
            .clickable { onClick() },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(modifier = Modifier.size(72.dp)) {
            AsyncImage(
                model = pin.thumbnail,
                contentDescription = pin.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(shape)
                    .background(Color(0xFF2A2A2A))
            )
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .align(Alignment.TopEnd)
                    .clip(CircleShape)
                    .background(Color(0xFF121212))
                    .clickable { onUnpin() },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "Despinear", tint = Color.White, modifier = Modifier.size(14.dp))
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = pin.title,
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun EmptyLibraryMessage(text: String) {
    Box(
        modifier = Modifier.fillMaxWidth().padding(vertical = 64.dp).padding(horizontal = 32.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = Color.Gray, fontSize = 14.sp, textAlign = TextAlign.Center)
    }
}

@Composable
fun CreatorCard(artist: FollowedArtist, onClick: () -> Unit, onOptionsClick: () -> Unit) {
    Column(
        modifier = Modifier
            .width(84.dp)
            .clickable { onClick() },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(modifier = Modifier.size(72.dp)) {
            AsyncImage(
                model = artist.thumbnail,
                contentDescription = artist.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(Color(0xFF2A2A2A))
            )
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .align(Alignment.TopEnd)
                    .clip(CircleShape)
                    .background(Color(0xFF121212))
                    .clickable { onOptionsClick() },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.MoreVert, contentDescription = "Opciones", tint = Color.White, modifier = Modifier.size(14.dp))
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = artist.name,
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun CreateMenuItem(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = title, tint = Color.LightGray, modifier = Modifier.size(28.dp))
        Spacer(modifier = Modifier.width(16.dp))
        Column {
            Text(text = title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(text = subtitle, color = Color.Gray, fontSize = 14.sp)
        }
    }
}

@Composable
fun LibraryFilterChip(text: String, isSelected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(32.dp))
            .background(if (isSelected) Color(0xFF1DB954) else Color(0xFF2A2A2A).copy(alpha = 0.5f))
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Text(
            text = text,
            color = if (isSelected) Color.Black else Color.White,
            fontSize = 12.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PlaylistRow(
    playlist: Playlist,
    onClick: () -> Unit,
    onDownloadPlaylistClick: (() -> Unit)? = null,
    onOptionsClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onOptionsClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val coverThumbnail = playlist.songs.firstOrNull()?.thumbnail

        Box(
            modifier = Modifier.size(64.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF2A2A2A)),
            contentAlignment = Alignment.Center
        ) {
            if (coverThumbnail != null) {
                AsyncImage(
                    model = coverThumbnail,
                    contentDescription = "Portada de ${playlist.name}",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = "Playlist", tint = Color.Gray, modifier = Modifier.size(28.dp))
            }
        }
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = playlist.name, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(modifier = Modifier.height(4.dp))
            Text(text = "Playlist • ${playlist.songs.size} canciones", color = Color.Gray, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (onDownloadPlaylistClick != null) {
            IconButton(onClick = onDownloadPlaylistClick) {
                Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = "Descargar playlist en Audio o Video",
                    tint = Color(0xFF1ED760),
                    modifier = Modifier.size(21.dp)
                )
            }
        }
        IconButton(onClick = onOptionsClick) {
            Icon(Icons.Rounded.MoreVert, contentDescription = "Más", tint = Color.Gray, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
fun LibraryItemRow(
    song: SearchResult,
    onClick: () -> Unit,
    onRemoveClick: (() -> Unit)? = null,
    onDownloadClick: (() -> Unit)? = null,
    onAddToPlaylist: () -> Unit
) {
    val nowPlaying = isNowPlaying(song.videoId)
    Row(
        modifier = Modifier.fillMaxWidth().nowPlayingBackground(nowPlaying).clickable { onClick() }.padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box {
            AsyncImage(
                model = songArtworkUri(LocalContext.current, song.videoId, song.thumbnail), contentDescription = "Portada", contentScale = ContentScale.Crop,
                modifier = Modifier.size(64.dp).clip(RoundedCornerShape(8.dp)).background(Color.DarkGray)
            )
            if (nowPlaying) NowPlayingCoverOverlay(8.dp)
        }
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = song.title, color = if (nowPlaying) NowPlayingGreen else Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(modifier = Modifier.height(4.dp))
            Text(text = song.artist, color = Color.Gray, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (onDownloadClick != null) {
            IconButton(onClick = onDownloadClick, modifier = Modifier.size(34.dp)) {
                Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = "Descargar audio o video",
                    tint = Color(0xFF1ED760),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        if (onRemoveClick != null) {
            IconButton(onClick = onRemoveClick, modifier = Modifier.size(34.dp)) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Quitar canción",
                    tint = Color.Gray,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
        IconButton(onClick = onAddToPlaylist, modifier = Modifier.size(34.dp)) {
            Icon(Icons.Rounded.MoreVert, contentDescription = "Más", tint = Color.Gray, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
fun AlbumRow(album: SavedAlbum, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable { onClick() }.padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(64.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF2A2A2A)),
            contentAlignment = Alignment.Center
        ) {
            if (album.thumbnail.isNotBlank()) {
                AsyncImage(
                    model = album.thumbnail,
                    contentDescription = "Portada de ${album.title}",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = "Álbum", tint = Color.Gray, modifier = Modifier.size(28.dp))
            }
        }
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = album.title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(modifier = Modifier.height(4.dp))
            Text(text = "Álbum • ${album.artist}", color = Color.Gray, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PlaylistGridItem(playlist: Playlist, onClick: () -> Unit, onOptionsClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onOptionsClick),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val coverThumbnail = playlist.songs.firstOrNull()?.thumbnail

        Box(
            modifier = Modifier.aspectRatio(1f).fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Color(0xFF2A2A2A))
        ) {
            if (coverThumbnail != null) {
                AsyncImage(
                    model = coverThumbnail,
                    contentDescription = "Portada de ${playlist.name}",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    Icons.AutoMirrored.Rounded.QueueMusic,
                    contentDescription = "Playlist",
                    tint = Color.Gray,
                    modifier = Modifier.size(36.dp).align(Alignment.Center)
                )
            }
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF121212).copy(alpha = 0.7f))
                    .clickable { onOptionsClick() },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.MoreVert, contentDescription = "Más", tint = Color.White, modifier = Modifier.size(18.dp))
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(text = playlist.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(text = "Playlist", color = Color.Gray, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun AlbumGridItem(album: SavedAlbum, onClick: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().clickable { onClick() },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier.aspectRatio(1f).fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Color(0xFF2A2A2A))
        ) {
            if (album.thumbnail.isNotBlank()) {
                AsyncImage(
                    model = album.thumbnail,
                    contentDescription = "Portada de ${album.title}",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    Icons.AutoMirrored.Rounded.QueueMusic,
                    contentDescription = "Álbum",
                    tint = Color.Gray,
                    modifier = Modifier.size(36.dp).align(Alignment.Center)
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(text = album.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(text = album.artist, color = Color.Gray, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun LibraryGridItem(
    song: SearchResult,
    onClick: () -> Unit,
    onRemoveClick: (() -> Unit)? = null
) {
    val nowPlaying = isNowPlaying(song.videoId)
    Column(
        modifier = Modifier.fillMaxWidth().clickable { onClick() },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box {
            AsyncImage(
                model = songArtworkUri(LocalContext.current, song.videoId, song.thumbnail), contentDescription = "Portada", contentScale = ContentScale.Crop,
                modifier = Modifier.aspectRatio(1f).fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Color.DarkGray)
            )
            if (nowPlaying) NowPlayingCoverOverlay(8.dp)
            if (onRemoveClick != null) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .align(Alignment.TopEnd)
                        .padding(3.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.65f))
                        .clickable { onRemoveClick() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Quitar canción",
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(text = song.title, color = if (nowPlaying) NowPlayingGreen else Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(text = song.artist, color = Color.Gray, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

fun String.upscaledCover(): String =
    if (contains("googleusercontent.com") || contains("ggpht.com")) {
        replace(Regex("w\\d+-h\\d+"), "w544-h544")
    } else this

@Composable
fun PodcastRow(
    podcast: FollowedPodcast,
    onClick: () -> Unit,
    onUnfollow: () -> Unit,
    onCoverError: () -> Unit = {}
) {
    val context = LocalContext.current
    val imageRequest = remember(podcast.browseId, podcast.thumbnail) {
        podcastCoverRequest(context, podcast.browseId, podcast.thumbnail)
    }
    Row(
        modifier = Modifier.fillMaxWidth().clickable { onClick() }.padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF2A2A2A)),
            contentAlignment = Alignment.Center
        ) {
            if (podcast.thumbnail.isNotBlank()) {
                AsyncImage(
                    model = imageRequest,
                    contentDescription = "Portada de ${podcast.title}",
                    contentScale = ContentScale.Crop,
                    onError = { onCoverError() },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(Icons.Rounded.MusicNote, contentDescription = "Podcast", tint = Color.Gray, modifier = Modifier.size(24.dp))
            }
        }
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = podcast.title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(modifier = Modifier.height(4.dp))
            val subtitleLine = if (podcast.subtitle.isNotBlank()) "Podcast • ${podcast.subtitle}" else "Podcast"
            Text(text = subtitleLine, color = Color.Gray, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconButton(onClick = onUnfollow) {
            Icon(Icons.Rounded.Close, contentDescription = "Dejar de seguir", tint = Color.Gray, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
fun ChannelRow(channel: FollowedChannel, onClick: () -> Unit, onUnfollow: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable { onClick() }.padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(56.dp).clip(CircleShape).background(Color(0xFF2A2A2A)),
            contentAlignment = Alignment.Center
        ) {
            if (channel.thumbnail.isNotBlank()) {
                AsyncImage(
                    model = channel.thumbnail,
                    contentDescription = "Imagen de ${channel.name}",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(Icons.Rounded.Person, contentDescription = "Canal", tint = Color.Gray, modifier = Modifier.size(24.dp))
            }
        }
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = channel.name, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(modifier = Modifier.height(4.dp))
            Text(text = "Canal de podcast", color = Color.Gray, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconButton(onClick = onUnfollow) {
            Icon(Icons.Rounded.Close, contentDescription = "Dejar de seguir", tint = Color.Gray, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
private fun SpotifyNestedFilterRow(
    activeFilter: LibraryFilter,
    activeSubFilter: String?,
    onSelectPrimary: (LibraryFilter) -> Unit,
    onSelectSub: (String) -> Unit,
    onClearAll: () -> Unit
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        if (activeFilter != LibraryFilter.NONE) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF2A2A2A))
                    .clickable { onClearAll() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Limpiar filtros",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        when (activeFilter) {
            LibraryFilter.NONE -> {
                LibraryFilterChip(
                    text = "Playlists",
                    isSelected = false,
                    onClick = { onSelectPrimary(LibraryFilter.PLAYLISTS) }
                )
                LibraryFilterChip(
                    text = "Artistas",
                    isSelected = false,
                    onClick = { onSelectPrimary(LibraryFilter.CHANNELS) }
                )
                LibraryFilterChip(
                    text = "Descargado",
                    isSelected = false,
                    onClick = { onSelectPrimary(LibraryFilter.DOWNLOADS) }
                )
                LibraryFilterChip(
                    text = "Podcasts",
                    isSelected = false,
                    onClick = { onSelectPrimary(LibraryFilter.PODCASTS) }
                )
            }

            LibraryFilter.PLAYLISTS -> {
                if (activeSubFilter != null) {
                    val subLabel = when (activeSubFilter) {
                        "por_ti" -> "Por ti"
                        "de_nuvox" -> "De Nuvox"
                        "descargado" -> "Descargado"
                        else -> activeSubFilter
                    }
                    SpotifyMergedPill(
                        primaryText = "Playlists",
                        subText = subLabel,
                        onPrimaryClick = { onSelectPrimary(LibraryFilter.PLAYLISTS) },
                        onSubClick = { onSelectSub(activeSubFilter) }
                    )
                } else {
                    LibraryFilterChip(
                        text = "Playlists",
                        isSelected = true,
                        onClick = { onSelectPrimary(LibraryFilter.PLAYLISTS) }
                    )
                    LibraryFilterChip(
                        text = "Por ti",
                        isSelected = false,
                        onClick = { onSelectSub("por_ti") }
                    )
                    LibraryFilterChip(
                        text = "De Nuvox",
                        isSelected = false,
                        onClick = { onSelectSub("de_nuvox") }
                    )
                    LibraryFilterChip(
                        text = "Descargado",
                        isSelected = false,
                        onClick = { onSelectSub("descargado") }
                    )
                }
            }

            LibraryFilter.DOWNLOADS -> {
                if (activeSubFilter == "playlists") {
                    SpotifyMergedPill(
                        primaryText = "Descargado",
                        subText = "Playlists",
                        onPrimaryClick = { onSelectPrimary(LibraryFilter.DOWNLOADS) },
                        onSubClick = { onSelectSub("playlists") }
                    )
                } else {
                    LibraryFilterChip(
                        text = "Descargado",
                        isSelected = true,
                        onClick = { onSelectPrimary(LibraryFilter.DOWNLOADS) }
                    )
                    LibraryFilterChip(
                        text = "Playlists",
                        isSelected = false,
                        onClick = { onSelectSub("playlists") }
                    )
                }
            }

            LibraryFilter.CHANNELS -> {
                LibraryFilterChip(
                    text = "Artistas",
                    isSelected = true,
                    onClick = { onSelectPrimary(LibraryFilter.CHANNELS) }
                )
            }

            LibraryFilter.ALBUMS -> {
                LibraryFilterChip(
                    text = "Álbumes",
                    isSelected = true,
                    onClick = { onSelectPrimary(LibraryFilter.ALBUMS) }
                )
            }

            LibraryFilter.PODCASTS -> {
                LibraryFilterChip(
                    text = "Podcasts",
                    isSelected = true,
                    onClick = { onSelectPrimary(LibraryFilter.PODCASTS) }
                )
            }

            LibraryFilter.SONGS -> {
                LibraryFilterChip(
                    text = "Canciones",
                    isSelected = true,
                    onClick = { onSelectPrimary(LibraryFilter.SONGS) }
                )
            }
        }
    }
}

@Composable
private fun SpotifyMergedPill(
    primaryText: String,
    subText: String,
    onPrimaryClick: () -> Unit,
    onSubClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(32.dp))
            .background(Color(0xFF1ED760))
    ) {
        Box(
            modifier = Modifier
                .clickable { onPrimaryClick() }
                .padding(start = 14.dp, end = 10.dp, top = 8.dp, bottom = 8.dp)
        ) {
            Text(
                text = primaryText,
                color = Color.Black,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Box(
            modifier = Modifier
                .width(1.dp)
                .height(16.dp)
                .background(Color.Black.copy(alpha = 0.25f))
        )
        Box(
            modifier = Modifier
                .clickable { onSubClick() }
                .padding(start = 10.dp, end = 14.dp, top = 8.dp, bottom = 8.dp)
        ) {
            Text(
                text = subText,
                color = Color.Black,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun SpotifyLikedSongsGridItem(
    count: Int,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
    ) {
        Box(
            modifier = Modifier
                .aspectRatio(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(
                    Brush.linearGradient(
                        colors = listOf(Color(0xFF450AF5), Color(0xFFC4EFD9))
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Favorite,
                contentDescription = "Tus me gusta",
                tint = Color.White,
                modifier = Modifier.size(48.dp)
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Tus me gusta",
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Rounded.PushPin,
                contentDescription = null,
                tint = Color(0xFF1ED760),
                modifier = Modifier.size(13.dp)
            )
            Spacer(modifier = Modifier.width(3.dp))
            Text(
                text = "Playlist • $count canciones",
                color = Color.Gray,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SpotifyLocalFilesGridItem(
    localCount: Int,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
    ) {
        Box(
            modifier = Modifier
                .aspectRatio(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(Color(0xFF1E3264)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Folder,
                contentDescription = "Archivos locales",
                tint = Color(0xFF1ED760),
                modifier = Modifier.size(48.dp)
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Archivos locales",
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = if (localCount > 0) "Playlist • $localCount archivos" else "Playlist • Nuvox",
            color = Color.Gray,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SpotifyAddArtistGridItem(onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .aspectRatio(1f)
                .fillMaxWidth()
                .clip(CircleShape)
                .background(Color(0xFF242424)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = "Agregar artistas",
                tint = Color.White,
                modifier = Modifier.size(42.dp)
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Agregar artistas",
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun SpotifyImportMusicGridItem(onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .aspectRatio(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF242424)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Download,
                contentDescription = "Importar tu música",
                tint = Color.White,
                modifier = Modifier.size(38.dp)
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Importar tu música",
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun SpotifyLocalFilesView(
    hasPermission: Boolean,
    localSongs: List<SearchResult>,
    onBack: () -> Unit,
    onRequestPermission: () -> Unit,
    onSongClick: (List<SearchResult>, Int) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF1E3B2B), Color(0xFF121212), Color(0xFF121212))
                )
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Volver",
                    tint = Color.White
                )
            }
        }

        Text(
            text = "Archivos locales",
            color = Color.White,
            fontSize = 26.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )

        if (!hasPermission || localSongs.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "Agrega tus propios archivos de audio a Tu biblioteca",
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = if (!hasPermission)
                            "¿Tienes una canción o un podcast personal que no está en Nuvox?"
                        else
                            "No se encontraron archivos de música en tu dispositivo.",
                        color = Color(0xFFB3B3B3),
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    Button(
                        onClick = onRequestPermission,
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = Color.Black
                        ),
                        contentPadding = PaddingValues(horizontal = 28.dp, vertical = 12.dp)
                    ) {
                        Text(
                            text = if (hasPermission) "Volver a buscar" else "Agregar audio",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.sp
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(bottom = 120.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(localSongs, key = { _, s -> s.videoId }) { index, song ->
                    LibraryItemRow(
                        song = song,
                        onClick = { onSongClick(localSongs, index) },
                        onAddToPlaylist = {}
                    )
                }
            }
        }
    }
}

@Composable
private fun SpotifyPermissionSettingsDialog(
    onGoToSettings: () -> Unit,
    onCancel: () -> Unit
) {
    LibraryAlertDialog(
        onDismissRequest = onCancel,
        containerColor = Color.White,
        shape = RoundedCornerShape(20.dp),
        title = {
            Text(
                text = "¿Quieres permitir que Nuvox acceda a los archivos de este dispositivo?",
                color = Color.Black,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 18.sp,
                textAlign = TextAlign.Center
            )
        },
        text = {
            Text(
                text = "Esto te permite agregar archivos desde este dispositivo a Tu biblioteca.",
                color = Color(0xFF4A4A4A),
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Button(
                    onClick = onGoToSettings,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF1ED760),
                        contentColor = Color.Black
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp)
                ) {
                    Text(
                        text = "Ir a la configuración de Android",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }
                TextButton(onClick = onCancel) {
                    Text(
                        text = "Cancelar",
                        color = Color.Black,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    )
}

private fun scanDeviceAudioFiles(context: android.content.Context): List<SearchResult> {
    val results = mutableListOf<SearchResult>()
    val projection = arrayOf(
        MediaStore.Audio.Media._ID,
        MediaStore.Audio.Media.TITLE,
        MediaStore.Audio.Media.ARTIST,
        MediaStore.Audio.Media.DURATION,
        MediaStore.Audio.Media.DATE_MODIFIED
    )
    val columns = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        projection + MediaStore.MediaColumns.VOLUME_NAME
    } else projection
    val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"
    val sortOrder = "${MediaStore.Audio.Media.DATE_ADDED} DESC"
    try {
        context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            columns,
            selection,
            null,
            sortOrder
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val durCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val modifiedCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_MODIFIED)
            val volumeCol = cursor.getColumnIndex(MediaStore.MediaColumns.VOLUME_NAME)
            while (cursor.moveToNext() && results.size < 250) {
                val id = cursor.getLong(idCol)
                val title = cursor.getString(titleCol) ?: "Audio local"
                val artist = cursor.getString(artistCol)?.takeIf { it != "<unknown>" } ?: "Archivo local"
                val durationSec = (cursor.getLong(durCol) / 1000L).toInt().coerceAtLeast(1)
                val volume = if (volumeCol >= 0) cursor.getString(volumeCol) else null
                val collection = volume?.let(MediaStore.Audio.Media::getContentUri)
                    ?: MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                val artworkTrackUri = ContentUris.withAppendedId(collection, id)
                val contentUri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
                results.add(
                    SearchResult(
                        videoId = contentUri.toString(),
                        title = title,
                        artist = artist,
                        duration = durationSec,
                        thumbnail = localArtworkUri(context, artworkTrackUri, cursor.getLong(modifiedCol)).toString(),
                        views = "Local",
                        durationText = "",
                        publishedTime = ""
                    )
                )
            }
        }
    } catch (_: Exception) {
    }
    return results
}
