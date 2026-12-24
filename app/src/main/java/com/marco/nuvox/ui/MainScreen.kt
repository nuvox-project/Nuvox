package com.marco.nuvox.ui

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.session.MediaController
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import com.marco.nuvox.data.SpotifyLinkResolver
import com.marco.nuvox.data.SpotifyPlaylistImporter
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.marco.nuvox.data.AppSettings
import com.marco.nuvox.data.ArtistAlbum
import com.marco.nuvox.data.EpisodeProgressStore
import com.marco.nuvox.data.FollowedChannel
import com.marco.nuvox.data.FollowedPodcast
import com.marco.nuvox.data.HomeItem
import com.marco.nuvox.data.PodcastResult
import com.marco.nuvox.data.PodcastsStore
import com.marco.nuvox.data.RecentSong
import com.marco.nuvox.data.RecentsStore
import com.marco.nuvox.data.SavedAlbum
import com.marco.nuvox.data.SearchResult
import com.marco.nuvox.data.SharedSongSearch
import com.marco.nuvox.data.songArtworkUri
import com.marco.nuvox.isPlaylistShare
import com.marco.nuvox.player.MiniPlayer
import com.marco.nuvox.player.PlaybackQueue
import com.marco.nuvox.ui.components.SleepTimerSheet
import com.marco.nuvox.ui.navigation.Screen
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** "45:10" o "1:02:30", para el SearchResult de un episodio. */
private fun formatEpisodeDurationText(totalSeconds: Int): String {
    val h = totalSeconds / 3600
    val m = (totalSeconds % 3600) / 60
    val s = totalSeconds % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

@Composable
fun MainScreen(
    controller: MediaController?,
    onSongClick: (List<SearchResult>, Int) -> Unit,
    // Enlace de playlist o de Spotify pendiente de abrir.
    incomingLink: String? = null,
    onIncomingLinkConsumed: () -> Unit = {},
    incomingShortcut: PlaybackShortcut? = null,
    onShortcutConsumed: () -> Unit = {},
    sharedSong: SharedSongSearch? = null,
    onSharedSongConsumed: () -> Unit = {},
    openImportDialogTick: Int = 0,
) {
    val navController = rememberNavController()
    val items = listOf(Screen.Home, Screen.Search, Screen.Library, Screen.Explore)

    var showFullScreenPlayer by rememberSaveable { mutableStateOf(false) }
    var showSleepTimerSheet by remember { mutableStateOf(false) }
    var activeSearchQuery by rememberSaveable { mutableStateOf("") }
    var searchSongsOnly by rememberSaveable { mutableStateOf(false) }

    var songsForPlaylistDialog by remember { mutableStateOf<List<SearchResult>?>(null) }
    var showAddPodcastDialog by remember { mutableStateOf(false) }

    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current
    AppSettings.init(context)
    val accentColor = Color(AppSettings.accentColorHex)

    var playlistImportLink by remember { mutableStateOf<String?>(null) }
    var pendingSpotifyTrack by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(openImportDialogTick) {
        if (openImportDialogTick > 0) {
            playlistImportLink = ""
        }
    }

    LaunchedEffect(incomingLink) {
        val incoming = incomingLink ?: return@LaunchedEffect
        val link = try {
            if (isPlaylistShare(incoming) ||
                SpotifyLinkResolver.extractTrackId(incoming) != null
            ) incoming else SpotifyPlaylistImporter.resolveShortLink(incoming)
        } catch (_: java.io.IOException) {
            null
        }
        when {
            link != null && isPlaylistShare(link) -> playlistImportLink = link
            link != null && SpotifyLinkResolver.extractTrackId(link) != null -> pendingSpotifyTrack = link
            else -> Toast.makeText(context, "No se pudo abrir ese enlace de Spotify", Toast.LENGTH_LONG).show()
        }
        onIncomingLinkConsumed()
    }

    LaunchedEffect(pendingSpotifyTrack, controller) {
        val link = pendingSpotifyTrack ?: return@LaunchedEffect
        if (controller == null) return@LaunchedEffect
        Toast.makeText(context, "Buscando la canción de Spotify...", Toast.LENGTH_SHORT).show()
        val song = SpotifyLinkResolver.resolve(link)
        if (song != null) {
            onSongClick(listOf(song), 0)
        } else {
            Toast.makeText(context, "No se pudo abrir ese enlace de Spotify", Toast.LENGTH_LONG).show()
        }
        pendingSpotifyTrack = null
    }

    playlistImportLink?.let { link ->
        key(link) {
            PlaylistImportDialog(
                context = context,
                initialLink = link,
                startImmediately = link.isNotEmpty(),
                dialogModifier = libraryDialogModifier(),
                dialogProperties = libraryDialogProperties
            ) {
                playlistImportLink = null
            }
        }
    }

    LaunchedEffect(incomingShortcut, controller) {
        when (val shortcut = incomingShortcut) {
            is PlaybackShortcut.Song -> {
                if (controller == null) return@LaunchedEffect
                onSongClick(listOf(shortcut.track), 0)
            }
            is PlaybackShortcut.Playlist -> navController.navigate(
                "playlist/${Uri.encode(shortcut.id)}?catalogTitle=${Uri.encode(shortcut.title)}" +
                    "&catalogArtist=${Uri.encode(shortcut.subtitle)}&catalogThumbnail=${Uri.encode(shortcut.thumbnail)}"
            )
            null -> return@LaunchedEffect
        }
        onShortcutConsumed()
    }

    val onArtistClick: (String) -> Unit = { artistName ->
        navController.navigate("artist/${Uri.encode(artistName)}")
    }

    val onPlayerAlbumClick: (String, String, String, String) -> Unit =
        { browseId, title, artist, thumbnail ->
            showFullScreenPlayer = false
            navController.navigate(
                "playlist/${Uri.encode(browseId)}" +
                        "?catalogTitle=${Uri.encode(title)}" +
                        "&catalogArtist=${Uri.encode(artist)}" +
                        "&catalogThumbnail=${Uri.encode(thumbnail)}"
            )
        }

    val onPlaylistClick: (String) -> Unit = { playlistId ->
        navController.navigate("playlist/${Uri.encode(playlistId)}")
    }

    val onCatalogAlbumClick: (HomeItem) -> Unit = { item ->
        navController.navigate(
            "playlist/${Uri.encode(item.id)}" +
                    "?catalogTitle=${Uri.encode(item.title)}" +
                    "&catalogArtist=${Uri.encode(item.subtitle)}" +
                    "&catalogThumbnail=${Uri.encode(item.thumbnail)}"
        )
    }

    val onCatalogPlaylistClick: (HomeItem) -> Unit = { item ->
        navController.navigate(
            "playlist/${Uri.encode(item.id)}" +
                    "?catalogTitle=${Uri.encode(item.title)}" +
                    "&catalogArtist=${Uri.encode(item.subtitle)}" +
                    "&catalogThumbnail=${Uri.encode(item.thumbnail)}"
        )
    }

    val onAlbumClick: (SavedAlbum) -> Unit = { album ->
        navController.navigate(
            "playlist/${Uri.encode(album.id)}" +
                    "?catalogTitle=${Uri.encode(album.title)}" +
                    "&catalogArtist=${Uri.encode(album.artist)}" +
                    "&catalogThumbnail=${Uri.encode(album.thumbnail)}"
        )
    }

    val onArtistReleaseClick: (ArtistAlbum, String) -> Unit = { album, artistNameForRelease ->
        navController.navigate(
            "playlist/${Uri.encode(album.browseId)}" +
                    "?catalogTitle=${Uri.encode(album.title)}" +
                    "&catalogArtist=${Uri.encode(artistNameForRelease)}" +
                    "&catalogThumbnail=${Uri.encode(album.thumbnail)}"
        )
    }

    val onPodcastClick: (FollowedPodcast) -> Unit = { podcast ->
        navController.navigate("podcastdetail/${Uri.encode(podcast.browseId)}")
    }

    val onHomePodcastClick: (String) -> Unit = { browseId ->
        navController.navigate("podcastdetail/${Uri.encode(browseId)}")
    }

    val onPodcastCategoryClick: (String, String) -> Unit = { title, query ->
        val t = title.lowercase()
        val q = query.lowercase()
        if (t.contains("ranking") || q.contains("ranking") || t.contains("éxito") || q.contains("éxito")) {
            navController.navigate("podcastranking")
        } else if (t.contains("nuevo") || q.contains("nuevo") || t.contains("fresco") || q.contains("fresco")) {
            navController.navigate("podcastnew")
        } else {
            navController.navigate(
                "podcastcategory/${Uri.encode(title)}/${Uri.encode(query)}"
            )
        }
    }

    val onChannelClick: (FollowedChannel) -> Unit = {
        // Reservado para canales estándar de YouTube.
    }

    val onPodcastResultSelected: (PodcastResult) -> Unit = { podcast ->
        coroutineScope.launch {
            PodcastsStore.follow(
                context,
                FollowedPodcast(
                    browseId = podcast.browseId,
                    title = podcast.title,
                    subtitle = podcast.subtitle,
                    thumbnail = podcast.thumbnail,
                    followedAt = System.currentTimeMillis()
                )
            )
        }
        navController.navigate("podcastdetail/${Uri.encode(podcast.browseId)}")
    }

    val onRecentEpisodesClick: () -> Unit = {
        navController.navigate("recentepisodes")
    }

    val onPlayRecentEpisode: (String, String, String, String) -> Unit =
        { videoId, title, channel, thumbnail ->
            val durationSec = ((EpisodeProgressStore.get(context, videoId)?.durationMs ?: 0L) / 1000L).toInt()
            val episode = SearchResult(
                videoId = videoId,
                title = title,
                artist = channel,
                duration = durationSec,
                thumbnail = thumbnail,
                views = "",
                durationText = if (durationSec > 0) formatEpisodeDurationText(durationSec) else "",
                publishedTime = ""
            )
            onSongClick(listOf(episode), 0)
        }

    val onMoodCategoryClick: (String, String) -> Unit = { title, params ->
        val safeTitle = title.ifBlank { "Género" }
        val safeParams = params.ifBlank { "_" }
        navController.navigate("moodgenre/${Uri.encode(safeTitle)}/${Uri.encode(safeParams)}")
    }

    val onSleepTimerClick: () -> Unit = {
        showSleepTimerSheet = true
    }

    val onNavigateSettings: () -> Unit = { navController.navigate("settings") }

    val accountMenuActions = remember(navController) {
        AccountMenuActions(
            onHistory = { navController.navigate("history") },
            onLogin = { navController.navigate("login") },
            onDownloads = { navController.navigate("downloads") }
        )
    }

    fun openSearch(query: String, songsOnly: Boolean = false) {
        activeSearchQuery = query
        searchSongsOnly = songsOnly
        navController.navigate(Screen.Search.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    if (sharedSong != null) {
        key(sharedSong) {
            ContinueSharedSong(
                song = sharedSong,
                onSearch = { query ->
                    showFullScreenPlayer = false
                    showSleepTimerSheet = false
                    openSearch(query, songsOnly = true)
                    onSharedSongConsumed()
                },
                onCancel = onSharedSongConsumed
            )
        }
    }

    LaunchedEffect(controller) {
        if (controller == null) return@LaunchedEffect
        val queueRestored = PlaybackQueue.attachAndRestore(controller)
        if (!queueRestored && controller.isConnected && controller.currentMediaItem == null) {
            try {
                val lastSong = RecentsStore.getRecents(context).first()
                    .maxByOrNull { it.playedAt }

                if (lastSong != null && controller.isConnected && controller.currentMediaItem == null &&
                    PlaybackQueue.queueFlow.value.isEmpty()
                ) {
                    val mediaItem = MediaItem.Builder()
                        .setMediaId(lastSong.videoId)
                        .setUri(PlaybackQueue.playbackUri(lastSong.videoId))
                        .setMediaMetadata(
                            MediaMetadata.Builder()
                                .setTitle(lastSong.title)
                                .setArtist(lastSong.artist)
                                .setArtworkUri(songArtworkUri(context, lastSong.videoId, lastSong.thumbnail))
                                .build()
                        )
                        .build()

                    controller.setMediaItem(mediaItem)
                    controller.prepare()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    // Pre-refresco en segundo plano de portadas de podcasts seguidos al iniciar la app.
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            try {
                val followed = PodcastsStore.getFollowedPodcasts(context).first()
                val imageLoader = coil.Coil.imageLoader(context)
                for (podcast in followed) {
                    var needsRefresh = podcast.thumbnail.isBlank()
                    if (!needsRefresh) {
                        try {
                            val conn = (java.net.URL(podcast.thumbnail).openConnection() as java.net.HttpURLConnection).apply {
                                requestMethod = "HEAD"
                                connectTimeout = 3000
                                readTimeout = 3000
                                instanceFollowRedirects = true
                            }
                            val code = conn.responseCode
                            conn.disconnect()
                            if (code >= 400) {
                                needsRefresh = true
                            }
                        } catch (e: Exception) {
                            needsRefresh = true
                        }
                    }

                    var finalThumb = podcast.thumbnail
                    if (needsRefresh) {
                        try {
                            val details = com.marco.nuvox.data.YTMusicApi.getPodcastChannelDetails(podcast.browseId)
                            val newThumb = details?.thumbnail?.takeIf { it.isNotBlank() }
                            if (newThumb != null && newThumb != podcast.thumbnail) {
                                val upscaled = PodcastsStore.upscaledCover(newThumb)
                                PodcastsStore.updateThumbnail(context, podcast.browseId, upscaled)
                                finalThumb = upscaled
                            }
                        } catch (e: Exception) {
                            // ignorar error puntual de red
                        }
                    }

                    if (finalThumb.isNotBlank()) {
                        try {
                            val req = podcastCoverRequest(context, podcast.browseId, finalThumb)
                            imageLoader.enqueue(req)
                        } catch (e: Exception) {
                            // pre-calentamiento opcional
                        }
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = Color(0xFF121212),
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xCC000000))
                        .navigationBarsPadding()
                        .padding(horizontal = 8.dp)
                        .padding(top = 4.dp, bottom = 8.dp)
                ) {
                    if (controller != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(60.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF282828))
                        ) {
                            if (!showFullScreenPlayer) {
                                MiniPlayer(
                                    controller = controller,
                                    onClick = { showFullScreenPlayer = true },
                                    onSleepTimerClick = onSleepTimerClick
                                )
                            }
                        }
                    }

                    NavigationBar(
                        containerColor = Color.Transparent,
                        tonalElevation = 0.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val navBackStackEntry by navController.currentBackStackEntryAsState()
                        val currentRoute = navBackStackEntry?.destination?.route

                        items.forEach { screen ->
                            val selected = currentRoute == screen.route

                            NavigationBarItem(
                                icon = {
                                    Icon(
                                        imageVector = if (selected) screen.iconSelected else screen.icon,
                                        contentDescription = screen.title,
                                        modifier = Modifier.size(24.dp)
                                    )
                                },
                                label = {
                                    Text(
                                        text = screen.title,
                                        fontSize = 10.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    )
                                },
                                selected = selected,
                                onClick = {
                                    navController.navigate(screen.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = accentColor,
                                    selectedTextColor = accentColor,
                                    unselectedIconColor = Color.White.copy(alpha = 0.6f),
                                    unselectedTextColor = Color.White.copy(alpha = 0.6f),
                                    indicatorColor = accentColor.copy(alpha = 0.15f)
                                )
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            CompositionLocalProvider(LocalAccountMenuActions provides accountMenuActions) {
                NavHost(
                    navController = navController,
                    startDestination = Screen.Home.route,
                    modifier = Modifier.padding(
                        top = innerPadding.calculateTopPadding(),
                        bottom = innerPadding.calculateBottomPadding()
                    )
                ) {
                    composable(Screen.Home.route) {
                        HomeScreen(
                            controller = controller,
                            onSongClick = onSongClick,
                            onPlaylistClick = onPlaylistClick,
                            onQueueClick = {},
                            onArtistClick = onArtistClick,
                            onCatalogAlbumClick = onCatalogAlbumClick,
                            onCatalogPlaylistClick = onCatalogPlaylistClick,
                            onRequestSearch = { openSearch(it) },
                            onNavigateSettings = onNavigateSettings,
                            onPodcastClick = onHomePodcastClick,
                            onRecentEpisodesClick = onRecentEpisodesClick,
                            onAddToPlaylistRequest = { song -> songsForPlaylistDialog = listOf(song) },
                            onAddSongsToPlaylistRequest = { songs -> songsForPlaylistDialog = songs },
                            onMoodCategoryClick = onMoodCategoryClick,
                            onExplorePodcastsClick = { navController.navigate("podcasts") },
                            onPodcastCategoryClick = onPodcastCategoryClick
                        )
                    }

                    composable(Screen.Search.route) {
                        SearchScreen(
                            initialQuery = activeSearchQuery,
                            initialSongsOnly = searchSongsOnly,
                            onQueryConsumed = {
                                activeSearchQuery = ""
                                searchSongsOnly = false
                            },
                            onSongClick = { songs, index ->
                                onSongClick(songs, index)

                                val clickedSong = songs[index]
                                coroutineScope.launch {
                                    RecentsStore.addRecent(
                                        context,
                                        RecentSong(
                                            clickedSong.videoId,
                                            clickedSong.title,
                                            clickedSong.artist,
                                            clickedSong.thumbnail,
                                            System.currentTimeMillis()
                                        )
                                    )
                                }
                            },
                            onArtistClick = onArtistClick,
                            onMoodCategoryClick = onMoodCategoryClick,
                            onPodcastsClick = { navController.navigate("podcasts") },
                            onPodcastClick = onHomePodcastClick,
                            onNavigateSettings = onNavigateSettings,
                            onMusicHubClick = {
                                navController.navigate(Screen.Explore.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            onAudiobooksClick = { navController.navigate("audiobooks") },
                            onLiveEventsClick = { navController.navigate("liveevents") },
                            onPlaylistClick = { browseId, title ->
                                navController.navigate(
                                    "playlist/${Uri.encode(browseId)}?catalogTitle=${Uri.encode(title)}"
                                )
                            }
                        )
                    }

                    composable(Screen.Library.route) {
                        LibraryScreen(
                            controller = controller,
                            onSongClick = onSongClick,
                            onPlaylistClick = onPlaylistClick,
                            onArtistClick = onArtistClick,
                            onAlbumClick = onAlbumClick,
                            onAddPodcastClick = { showAddPodcastDialog = true },
                            onPodcastClick = onPodcastClick,
                            onChannelClick = onChannelClick,
                            onNavigateSettings = onNavigateSettings,
                            onRecentEpisodesClick = onRecentEpisodesClick,
                            onImportSpotify = { playlistImportLink = "" }
                        )
                    }

                    composable(Screen.Explore.route) {
                        ExploreScreen(
                            controller = controller,
                            onSongClick = onSongClick,
                            onAddToPlaylist = { song -> songsForPlaylistDialog = listOf(song) },
                            onMoodCategoryClick = onMoodCategoryClick,
                            onNavigateSettings = onNavigateSettings,
                            onArtistClick = onArtistClick,
                            onCatalogAlbumClick = onCatalogAlbumClick,
                            onCatalogPlaylistClick = onCatalogPlaylistClick,
                            onSearchClick = { openSearch("") },
                            onChartsClick = { shortcut ->
                                navController.navigate(
                                    "charts/${Uri.encode(shortcut.browseId)}" +
                                            "?params=${Uri.encode(shortcut.params ?: "")}" +
                                            "&title=${Uri.encode(shortcut.title)}"
                                )
                            }
                        )
                    }

                    composable(
                        route = "artist/{artistName}",
                        arguments = listOf(navArgument("artistName") { type = NavType.StringType })
                    ) { backStackEntry ->
                        val encodedName = backStackEntry.arguments?.getString("artistName") ?: ""
                        ArtistScreen(
                            artistName = Uri.decode(encodedName),
                            onBackClick = { navController.popBackStack() },
                            onSongClick = onSongClick,
                            onReleaseClick = onArtistReleaseClick
                        )
                    }

                    composable(
                        route = "playlist/{playlistId}?catalogTitle={catalogTitle}&catalogArtist={catalogArtist}&catalogThumbnail={catalogThumbnail}",
                        arguments = listOf(
                            navArgument("playlistId") { type = NavType.StringType },
                            navArgument("catalogTitle") { type = NavType.StringType; defaultValue = "" },
                            navArgument("catalogArtist") { type = NavType.StringType; defaultValue = "" },
                            navArgument("catalogThumbnail") { type = NavType.StringType; defaultValue = "" }
                        )
                    ) { backStackEntry ->
                        val encodedId = backStackEntry.arguments?.getString("playlistId") ?: ""
                        val encodedCatalogTitle = backStackEntry.arguments?.getString("catalogTitle") ?: ""
                        val encodedCatalogArtist = backStackEntry.arguments?.getString("catalogArtist") ?: ""
                        val encodedCatalogThumbnail = backStackEntry.arguments?.getString("catalogThumbnail") ?: ""

                        val decodedPlaylistId = Uri.decode(encodedId)
                        val decodedCatalogTitle = Uri.decode(encodedCatalogTitle).ifBlank { null }
                        val decodedCatalogArtist = Uri.decode(encodedCatalogArtist).ifBlank { null }
                        val decodedCatalogThumbnail = Uri.decode(encodedCatalogThumbnail).ifBlank { null }

                        PlaylistDetailScreen(
                            playlistId = decodedPlaylistId,
                            catalogTitle = decodedCatalogTitle,
                            catalogArtist = decodedCatalogArtist,
                            catalogThumbnail = decodedCatalogThumbnail,
                            onBackClick = { navController.popBackStack() },
                            onSongClick = { songs, index ->
                                PlaybackQueue.setSourcePlaylist(
                                    playlistId = decodedPlaylistId,
                                    title = decodedCatalogTitle,
                                    artist = decodedCatalogArtist,
                                    thumbnail = decodedCatalogThumbnail
                                )
                                onSongClick(songs, index)
                            },
                            onArtistClick = onArtistClick,
                            onRelatedClick = { id, title ->
                                navController.navigate(
                                    "playlist/${Uri.encode(id)}?catalogTitle=${Uri.encode(title)}"
                                )
                            }
                        )
                    }

                    composable(
                        route = "moodgenre/{title}/{params}",
                        arguments = listOf(
                            navArgument("title") { type = NavType.StringType },
                            navArgument("params") { type = NavType.StringType }
                        )
                    ) { backStackEntry ->
                        val encodedTitle = backStackEntry.arguments?.getString("title") ?: ""
                        val encodedParams = backStackEntry.arguments?.getString("params") ?: ""
                        val decodedTitle = Uri.decode(encodedTitle).ifBlank { "Género" }
                        val rawParams = Uri.decode(encodedParams)
                        val decodedParams = if (rawParams == "_") "" else rawParams
                        MoodGenreDetailScreen(
                            title = decodedTitle,
                            params = decodedParams,
                            onBackClick = { navController.popBackStack() },
                            onSongClick = onSongClick
                        )
                    }

                    composable(
                        route = "podcastdetail/{browseId}",
                        arguments = listOf(navArgument("browseId") { type = NavType.StringType })
                    ) { backStackEntry ->
                        val encodedBrowseId = backStackEntry.arguments?.getString("browseId") ?: ""
                        PodcastDetailScreen(
                            browseId = Uri.decode(encodedBrowseId),
                            onBackClick = { navController.popBackStack() },
                            onSongClick = onSongClick
                        )
                    }

                    composable("podcasts") {
                        PodcastsHomeScreen(
                            onBackClick = { navController.popBackStack() },
                            onPodcastClick = onHomePodcastClick,
                            onCategoryClick = onPodcastCategoryClick,
                            onAllCategoriesClick = { navController.navigate("podcastcategories") },
                            onSongClick = onSongClick
                        )
                    }

                    composable("podcastranking") {
                        PodcastRankingScreen(
                            onBackClick = { navController.popBackStack() },
                            onPodcastClick = onHomePodcastClick,
                            onSongClick = onSongClick
                        )
                    }

                    composable("podcastnew") {
                        PodcastNewScreen(
                            onBackClick = { navController.popBackStack() },
                            onPodcastClick = onHomePodcastClick,
                            onSongClick = onSongClick
                        )
                    }

                    composable("audiobooks") {
                        AudiobooksHomeScreen(
                            onBackClick = { navController.popBackStack() },
                            onSongClick = onSongClick,
                            onCategoryClick = onPodcastCategoryClick
                        )
                    }

                    composable("liveevents") {
                        LiveEventsHomeScreen(
                            onBackClick = { navController.popBackStack() },
                            onArtistClick = onArtistClick,
                            onSongClick = onSongClick
                        )
                    }

                    composable("podcastcategories") {
                        PodcastCategoriesScreen(
                            onBackClick = { navController.popBackStack() },
                            onCategoryClick = onPodcastCategoryClick
                        )
                    }

                    composable(
                        route = "podcastcategory/{title}/{query}",
                        arguments = listOf(
                            navArgument("title") { type = NavType.StringType },
                            navArgument("query") { type = NavType.StringType }
                        )
                    ) { backStackEntry ->
                        val encodedTitle = backStackEntry.arguments?.getString("title") ?: ""
                        val encodedQuery = backStackEntry.arguments?.getString("query") ?: ""
                        PodcastTopicScreen(
                            title = Uri.decode(encodedTitle),
                            query = Uri.decode(encodedQuery),
                            onBackClick = { navController.popBackStack() },
                            onPodcastClick = onHomePodcastClick
                        )
                    }

                    composable("recentepisodes") {
                        RecentEpisodesScreen(
                            onBackClick = { navController.popBackStack() },
                            onPlayEpisode = onPlayRecentEpisode
                        )
                    }

                    composable(
                        route = "charts/{browseId}?params={params}&title={title}",
                        arguments = listOf(
                            navArgument("browseId") { type = NavType.StringType },
                            navArgument("params") { type = NavType.StringType; defaultValue = "" },
                            navArgument("title") { type = NavType.StringType; defaultValue = "" }
                        )
                    ) { backStackEntry ->
                        val encodedBrowseId = backStackEntry.arguments?.getString("browseId") ?: ""
                        val encodedParams = backStackEntry.arguments?.getString("params") ?: ""
                        val encodedTitle = backStackEntry.arguments?.getString("title") ?: ""
                        ChartsScreen(
                            browseId = Uri.decode(encodedBrowseId),
                            params = Uri.decode(encodedParams).ifBlank { null },
                            title = Uri.decode(encodedTitle).ifBlank { "Listas de éxitos" },
                            onBackClick = { navController.popBackStack() },
                            onSongClick = onSongClick,
                            onArtistClick = onArtistClick,
                            onCatalogAlbumClick = onCatalogAlbumClick,
                            onCatalogPlaylistClick = onCatalogPlaylistClick
                        )
                    }

                    composable("settings") {
                        SettingsScreen(
                            onBackClick = { navController.popBackStack() },
                            onLoginClick = { navController.navigate("login") },
                            onClearPlaybackHistory = {
                                coroutineScope.launch { RecentsStore.clearRecents(context) }
                            },
                            onSleepTimerClick = onSleepTimerClick
                        )
                    }

                    composable("login") {
                        LoginScreen(onLoginSuccess = { navController.popBackStack() })
                    }

                    composable("history") {
                        HistoryScreen(
                            onBackClick = { navController.popBackStack() },
                            onSongClick = onSongClick
                        )
                    }

                    composable("downloads") {
                        DownloadsScreen(
                            onBackClick = { navController.popBackStack() },
                            onSongClick = onSongClick
                        )
                    }
                }
            }
        }

        if (showFullScreenPlayer) {
            BackHandler { showFullScreenPlayer = false }

            PlayerScreen(
                controller = controller,
                modifier = Modifier.zIndex(1f),
                onBackClick = { showFullScreenPlayer = false },
                onQueueClick = {},
                onArtistClick = { artist ->
                    showFullScreenPlayer = false
                    onArtistClick(artist)
                },
                onAlbumClick = onPlayerAlbumClick,
                onPlaylistClick = { playlistId, title, artist, thumbnail ->
                    showFullScreenPlayer = false
                    val route = if (!title.isNullOrBlank() || !artist.isNullOrBlank() || !thumbnail.isNullOrBlank()) {
                        "playlist/${Uri.encode(playlistId)}" +
                                "?catalogTitle=${Uri.encode(title.orEmpty())}" +
                                "&catalogArtist=${Uri.encode(artist.orEmpty())}" +
                                "&catalogThumbnail=${Uri.encode(thumbnail.orEmpty())}"
                    } else {
                        "playlist/${Uri.encode(playlistId)}"
                    }
                    navController.navigate(route)
                },
                onSleepTimerClick = onSleepTimerClick
            )
        }

        if (showSleepTimerSheet && controller != null) {
            SleepTimerSheet(
                player = controller,
                onDismiss = { showSleepTimerSheet = false }
            )
        }

        songsForPlaylistDialog?.let { songs ->
            AddToPlaylistDialog(songs = songs, onDismiss = { songsForPlaylistDialog = null })
        }

        if (showAddPodcastDialog) {
            AddPodcastDialog(
                onDismiss = { showAddPodcastDialog = false },
                onPodcastSelected = onPodcastResultSelected
            )
        }
    }
}
