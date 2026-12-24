package com.marco.nuvoxtube

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Rational
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import com.marco.nuvox.data.UpdatePlatform
import com.marco.nuvox.ui.StartupUpdateNotice
import com.marco.nuvox.ui.WelcomeCoverScreen
import com.marco.nuvox.ui.nuvoxTubeWelcomeConfig
import com.marco.nuvox.ui.shouldShowWelcomeCover
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.google.common.util.concurrent.ListenableFuture
import com.marco.nuvoxtube.ui.home.*
import com.marco.nuvoxtube.ui.player.VideoStage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.linkhandler.ListLinkHandler
import org.schabi.newpipe.extractor.stream.StreamInfo

class MainActivity : ComponentActivity() {

    private lateinit var mediaConnection: ListenableFuture<MediaController>
    private val pipMode = MutableStateFlow(false)
    private val tubeViewModel: TubeViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) acceptLink(intent)

        val app = application as TubeApp
        val token = SessionToken(this, ComponentName(this, TubePlaybackService::class.java))
        mediaConnection = MediaController.Builder(this, token).buildAsync()
        var mediaController by mutableStateOf<MediaController?>(null)
        var connectionFailed by mutableStateOf(false)
        mediaConnection.addListener({
            if (!isDestroyed) {
                runCatching { mediaConnection.get() }
                    .onSuccess { mediaController = it }
                    .onFailure {
                        android.util.Log.e("NuvoxTube", "No se pudo conectar al reproductor", it)
                        connectionFailed = true
                    }
            }
        }, ContextCompat.getMainExecutor(this))

        setContent {
            val inPip by pipMode.collectAsStateWithLifecycle()
            val playback by app.playback.collectAsStateWithLifecycle()
            MaterialTheme(
                colorScheme = darkColorScheme(background = Color.Black, surface = Color.Black)
            ) {
                StartupUpdateNotice(
                    storageContext = applicationContext,
                    platform = UpdatePlatform.NUVOXTUBE,
                    installedVersion = BuildConfig.VERSION_NAME,
                    visible = !inPip
                )
                val activePlayback = playback
                if (activePlayback != null && mediaController != null) {
                    CompositionLocalProvider(LocalTubeMediaController provides mediaController) {
                        NuvoxTubeApp(activePlayback, inPip, ::enterPip, tubeViewModel)
                    }
                } else {
                    Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
                        if (connectionFailed) Text("No se pudo conectar al reproductor.", color = Color.White)
                        else CircularProgressIndicator()
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        acceptLink(intent)
    }

    private fun acceptLink(intent: Intent) {
        intent.toTubeLinkRequest()?.let(tubeViewModel::receiveExternalLink)
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        pipMode.value = isInPictureInPictureMode
    }

    private fun enterPip(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        return runCatching {
            enterPictureInPictureMode(
                PictureInPictureParams.Builder()
                    .setAspectRatio(Rational(16, 9))
                    .build()
            )
        }.getOrDefault(false)
    }

    /**
     * Al salir con Inicio, si hay un video reproduciéndose, se entra en
     * Picture-in-Picture en vez de cortar la reproducción. Es el mismo
     * comportamiento que YouTube.
     */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val state = (application as TubeApp).playback.value?.state?.value ?: return
        if (state.video != null && state.isPlaying && !state.audioOnly) {
            enterPip()
        }
    }

    override fun onDestroy() {
        MediaController.releaseFuture(mediaConnection)
        super.onDestroy()
    }
}

private val LocalTubeMediaController = staticCompositionLocalOf<MediaController?> { null }

private fun speedLabel(speed: Float): String = when {
    speed == 1f -> "Normal (1x)"
    speed % 1f == 0f -> "${speed.toInt()}x"
    else -> "${speed}x"
}

@Composable
fun NuvoxTubeApp(
    playerController: TubePlayerController,
    isInPictureInPicture: Boolean,
    onEnterPictureInPicture: () -> Boolean,
    viewModel: TubeViewModel = viewModel()
) {
    val feed by viewModel.state.collectAsStateWithLifecycle()
    val isLoadingMoreShorts by viewModel.isLoadingMoreShorts.collectAsStateWithLifecycle()
    val playerState by playerController.state.collectAsStateWithLifecycle()
    val subscriptions by viewModel.subscriptions.collectAsStateWithLifecycle()
    val likedIds by viewModel.likedIds.collectAsStateWithLifecycle()
    val downloadedVariants by viewModel.downloadedVariants.collectAsStateWithLifecycle()
    val downloadingVariants by com.marco.nuvox.data.DownloadStatus.downloading.collectAsStateWithLifecycle()
    val externalRequest by viewModel.externalLink.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val notices = remember { SnackbarHostState() }

    var downloadTarget by remember { mutableStateOf<TubeVideo?>(null) }
    var selectedTab by remember { mutableIntStateOf(0) }
    var isMiniPlayer by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var searchText by remember { mutableStateOf("") }
    var channelTarget by remember { mutableStateOf<TubeVideo?>(null) }
    var shortsTarget by remember { mutableStateOf<TubeVideo?>(null) }
    var externalShort by remember { mutableStateOf(false) }
    val playlistTarget by playerController.playingPlaylist.collectAsStateWithLifecycle()
    var openPlaylist by remember { mutableStateOf<TubeLinkedPlaylist?>(null) }
    var showPlaylist by remember { mutableStateOf(false) }
    var linkError by remember { mutableStateOf<String?>(null) }
    var showLinkTools by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    val tubeSettings = remember(context) { TubeSettings(context) }
    var showWelcomeCover by remember {
        mutableStateOf(
            shouldShowWelcomeCover(
                hasSeen = tubeSettings.hasSeenWelcomeCover,
                showOnStartup = tubeSettings.showWelcomeOnStartup
            )
        )
    }
    var welcomeShowOnStartup by remember { mutableStateOf(tubeSettings.showWelcomeOnStartup) }
    val dismissWelcomeCover: () -> Unit = {
        tubeSettings.updateWelcomeCover(
            hasSeen = true,
            showOnStartup = welcomeShowOnStartup
        )
        showWelcomeCover = false
    }

    LaunchedEffect(externalRequest, isInPictureInPicture, playerController) {
        val request = externalRequest ?: return@LaunchedEffect
        if (isInPictureInPicture) return@LaunchedEffect
        showLinkTools = false
        linkError = null
        val current = { viewModel.isCurrentExternalLink(request) }
        when (val link = request.link) {
            null -> if (current()) linkError = "Compartí un enlace válido de un video, Short o playlist de YouTube."
            is TubeLink.Playlist -> {
                val playlist = loadExternalLink { linkedPlaylist(link) }
                if (!current()) return@LaunchedEffect
                if (playlist == null) {
                    linkError = "No se pudo abrir la playlist. Puede ser privada, estar eliminada o requerir conexión."
                } else {
                    openPlaylist = playlist
                    playerController.updatePlaylist(playlist)
                    showPlaylist = true
                    channelTarget = null
                    shortsTarget = null
                }
            }
            is TubeLink.Video -> {
                val revision = playerController.playbackRevision
                val outcome = loadExternalLink {
                    val video = request.video ?: linkedVideo(link.id)
                    val status = playerController.playExternal(video, link, revision, current)
                    status to video
                }
                if (!current()) return@LaunchedEffect
                when (outcome?.first) {
                    ExternalPlayback.OPENED -> {
                        val video = outcome.second
                        if (openPlaylist?.target?.id != link.playlist?.id) openPlaylist = null
                        else if (link.playlist != null) openPlaylist = openPlaylist?.copy(target = link.playlist)
                        openPlaylist?.let(playerController::updatePlaylist)
                        showPlaylist = false
                        channelTarget = null
                        isMiniPlayer = false
                        externalShort = link.shorts
                        shortsTarget = video.takeIf { link.shorts }
                        if (!link.shorts && viewModel.state.value.mode == FeedMode.SHORTS) {
                            selectedTab = 0
                            viewModel.setMode(FeedMode.HOME)
                        }
                    }
                    ExternalPlayback.UNAVAILABLE, null ->
                        linkError = "No se pudo abrir el video. Puede estar restringido o requerir conexión."
                    ExternalPlayback.SUPERSEDED -> Unit
                }
            }
        }
        viewModel.finishExternalLink(request)
    }
    LaunchedEffect(linkError) {
        val message = linkError ?: return@LaunchedEffect
        notices.showSnackbar(message, withDismissAction = true)
        linkError = null
    }

    val activeVideo = playerState.video
    val inShortsTab = feed.mode == FeedMode.SHORTS
    val recommendations by playerController.recommendations.collectAsStateWithLifecycle()
    val showRecommendations = shortsTarget == null && !inShortsTab
    LaunchedEffect(feed.items, showRecommendations, playerController) {
        playerController.updateFeedRecommendations(feed.items, enabled = showRecommendations)
    }

    LaunchedEffect(activeVideo?.id) {
        activeVideo?.let { viewModel.recordPlayed(it) }
    }

    LaunchedEffect(Unit) { viewModel.ensureLoaded() }

    val selectTab: (Int) -> Unit = { index ->
        if (inShortsTab && index != 1 && activeVideo != null) {
            isMiniPlayer = true
        }
        selectedTab = index
        showSearch = false
        searchText = ""
        viewModel.setMode(
            when (index) {
                1 -> FeedMode.SHORTS
                2 -> FeedMode.SUBSCRIPTIONS
                3 -> FeedMode.LIBRARY
                else -> FeedMode.HOME
            }
        )
    }

    val searchFromShorts: (String) -> Unit = { query ->
        shortsTarget = null
        selectedTab = 0
        isMiniPlayer = true
        viewModel.search(query)
    }
    val openShortInPlayer: (TubeVideo) -> Unit = { video ->
        shortsTarget = null
        if (inShortsTab) selectTab(0)
        if (activeVideo?.id != video.id) playerController.play(video)
        isMiniPlayer = false
    }

    // En Picture-in-Picture sólo se dibuja el video: nada de barras ni feed.
    if (isInPictureInPicture && activeVideo != null) {
        Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
            if (playerState.audioOnly) {
                AudioOnlyArtwork(video = activeVideo, modifier = Modifier.fillMaxSize())
            } else {
                TubePlayerSurface(
                    attach = true,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        return
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        Scaffold(
            containerColor = Color.Black,
            topBar = {
                // La top bar del Home la gestiona TubeHomeScreen;
                // las pestañas de suscripciones y biblioteca usan la barra clásica.
                if (feed.mode != FeedMode.HOME && !inShortsTab) {
                    TubeTopBar(
                        onSearchClick = { showSearch = !showSearch },
                        searchActive = showSearch,
                        onLinksClick = { showLinkTools = true },
                        onAppearanceClick = if (feed.mode == FeedMode.LIBRARY) ({ showSettings = true }) else null,
                        onNewsClick = {
                            selectedTab = 0
                            showSearch = false
                            searchText = ""
                            viewModel.loadChip("Novedades")
                        }
                    )
                }
            },
            bottomBar = {
                Column {
                    if (activeVideo != null && isMiniPlayer && !inShortsTab) {
                        TubeMiniPlayer(
                            video = activeVideo,
                            state = playerState,
                            controller = playerController,
                            onExpand = { isMiniPlayer = false },
                            onClose = {
                                playerController.stop()
                                isMiniPlayer = false
                            }
                        )
                    }
                    TubeBottomBar(selectedTab = selectedTab, onSelectTab = selectTab)
                }
            }
        ) { innerPadding ->
            if (feed.mode == FeedMode.HOME) {
                // ── Pantalla Home rediseñada ─────────────────────────────
                TubeHomeScreen(
                    feed = feed,
                    viewModel = viewModel,
                    onVideoClick = { video ->
                        openPlaylist = null
                        playerController.play(video)
                        isMiniPlayer = false
                    },
                    onChannelClick = { channelTarget = it },
                    likedIds = likedIds,
                    onDownload = { downloadTarget = it },
                    modifier = Modifier.padding(innerPadding)
                )
            } else if (inShortsTab) {
                BackHandler(enabled = shortsTarget == null && feed.items.isEmpty()) {
                    selectTab(0)
                }
                Box(
                    modifier = Modifier.fillMaxSize().padding(bottom = innerPadding.calculateBottomPadding()),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        shortsTarget != null -> Unit
                        feed.isLoading && feed.items.isEmpty() -> {
                            CircularProgressIndicator(color = Color.White)
                        }
                        feed.items.isEmpty() -> {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = feed.error ?: "No encontramos Shorts disponibles.",
                                    color = Color.White,
                                    textAlign = TextAlign.Center
                                )
                                Button(onClick = viewModel::retry) { Text("Reintentar") }
                            }
                        }
                        else -> TubeShortsScreen(
                            videos = feed.items,
                            initialIndex = 0,
                            state = playerState,
                            controller = playerController,
                            likedIds = likedIds,
                            viewModel = viewModel,
                            isLoadingMore = isLoadingMoreShorts,
                            isRefreshing = feed.isLoading && feed.items.isNotEmpty(),
                            onLoadMore = viewModel::loadMoreShorts,
                            onRefresh = viewModel::refresh,
                            onSearch = searchFromShorts,
                            onOpenPlayer = openShortInPlayer,
                            onDownload = { downloadTarget = it },
                            showCloseButton = false,
                            onClose = { selectTab(0) },
                            onOpenChannel = { video ->
                                isMiniPlayer = true
                                channelTarget = video
                            }
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (feed.mode == FeedMode.LIBRARY) {
                        val accountState by viewModel.accountState.collectAsStateWithLifecycle()
                        val accounts by viewModel.accounts.collectAsStateWithLifecycle()
                        val activeAccountId by viewModel.activeAccountId.collectAsStateWithLifecycle()
                        TubeAccountCard(
                            state = accountState,
                            accounts = accounts,
                            activeAccountId = activeAccountId,
                            onLogin = viewModel::openLogin,
                            onAddAccount = viewModel::openLogin,
                            onSwitchAccount = viewModel::switchAccount,
                            onSync = { viewModel.syncAccount() },
                            onRemoveAccount = viewModel::removeAccount,
                            onLogout = viewModel::logout
                        )
                        TubeLibraryTabs(
                            section = feed.librarySection,
                            canClearHistory = feed.librarySection == LibrarySection.HISTORY &&
                                feed.items.isNotEmpty(),
                            onSelect = viewModel::showLibrarySection,
                            onClearHistory = viewModel::clearHistory
                        )
                    }
                    if (showSearch) {
                        TubeSearchRow(
                            query = searchText,
                            onQueryChange = { searchText = it },
                            onSearch = {
                                selectedTab = 0
                                showSearch = false
                                viewModel.search(searchText)
                            }
                        )
                    }
                    val playFeedVideo: (TubeVideo) -> Unit = { video ->
                        openPlaylist = null
                        playerController.play(video)
                        isMiniPlayer = false
                    }
                    if (feed.mode == FeedMode.SUBSCRIPTIONS) {
                        TubeSubscriptionsFeed(
                            state = feed,
                            subscriptions = subscriptions,
                            likedIds = likedIds,
                            onLike = viewModel::toggleLike,
                            onDownload = { downloadTarget = it },
                            onRefresh = viewModel::refresh,
                            onVideoClick = playFeedVideo,
                            onOpenChannel = { channelTarget = it },
                            onUnsubscribe = viewModel::unsubscribe,
                            onDeleteDownload = viewModel::deleteDownload
                        )
                    } else {
                        TubeFeed(
                            state = feed,
                            likedIds = likedIds,
                            onLike = viewModel::toggleLike,
                            onDownload = { downloadTarget = it },
                            onRefresh = viewModel::refresh,
                            onVideoClick = playFeedVideo,
                            onChannelClick = { channelTarget = it },
                            onDeleteDownload = viewModel::deleteDownload,
                            onRetry = viewModel::retry
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = activeVideo != null && !isMiniPlayer && shortsTarget == null && !showPlaylist && !inShortsTab,
            enter = slideInVertically(initialOffsetY = { it }),
            exit = if (inShortsTab) ExitTransition.None else slideOutVertically(targetOffsetY = { it })
        ) {
            activeVideo?.let { current ->
                BackHandler(enabled = shortsTarget == null && !showPlaylist && !inShortsTab) {
                    isMiniPlayer = true
                }
                val isSubscribed = subscriptions.any { sub ->
                    if (current.channelUrl.isNotBlank() && sub.channelUrl.isNotBlank()) {
                        sub.channelUrl == current.channelUrl
                    } else {
                        sub.channel.equals(current.channel, ignoreCase = true)
                    }
                }
                val downloadName = tubeDownloadWorkName(
                    current.id, TubeSettings(context).downloadAudioOnly(playerState.audioOnly)
                )
                TubePlayerScreen(
                    video = current,
                    likedIds = likedIds,
                    onLike = viewModel::toggleLike,
                    onDownload = { downloadTarget = it },
                    related = recommendations,
                    state = playerState,
                    controller = playerController,
                    attachVideo = !isMiniPlayer && !inShortsTab,
                    isSubscribed = isSubscribed,
                    isLiked = current.id in likedIds,
                    isDownloaded = downloadName in downloadedVariants,
                    isDownloading = downloadName in downloadingVariants,
                    onMinimize = { isMiniPlayer = true },
                    onSelectVideo = { video ->
                        playerController.play(video)
                        isMiniPlayer = false
                    },
                    onOpenPlaylist = playlistTarget?.let { target ->
                        {
                            val loaded = playerController.loadedPlaylist(target)
                                ?: openPlaylist?.takeIf { it.target.id == target.id }?.copy(target = target)
                            if (loaded != null) {
                                openPlaylist = loaded
                                showPlaylist = true
                            } else viewModel.receiveExternalLink(TubeLinkRequest(target))
                        }
                    },
                    onToggleSubscription = {
                        viewModel.toggleSubscription(current)
                    },
                    onToggleLike = {
                        if (playerController.canLikePlayingVideo(current.id)) viewModel.toggleLike(current)
                    },
                    onOpenChannel = { channelTarget = current },
                    onChannelClick = { channelTarget = it },
                    onEnterPictureInPicture = onEnterPictureInPicture,
                    onAppSettings = { showSettings = true }
                )
            }
        }

        AnimatedVisibility(
            visible = channelTarget != null,
            enter = slideInVertically(initialOffsetY = { it }),
            exit = slideOutVertically(targetOffsetY = { it })
        ) {
            channelTarget?.let { target ->
                BackHandler { channelTarget = null }
                val isSubscribed = subscriptions.any { sub ->
                    if (target.channelUrl.isNotBlank() && sub.channelUrl.isNotBlank()) {
                        sub.channelUrl == target.channelUrl
                    } else {
                        sub.channel.equals(target.channel, ignoreCase = true)
                    }
                }
                key(target.channelUrl, target.channel) {
                    TubeChannelScreen(
                        channel = target,
                        likedIds = likedIds,
                        onLike = viewModel::toggleLike,
                        onDownload = { downloadTarget = it },
                        isSubscribed = isSubscribed,
                        onBack = { channelTarget = null },
                        onToggleSubscription = { viewModel.toggleSubscription(target) },
                        onPlaylistClick = { item ->
                            viewModel.receiveExternalLink(TubeLinkRequest(TubeLink.Playlist(item.id)))
                        },
                        onVideoClick = { video ->
                            channelTarget = null
                            showPlaylist = false
                            openPlaylist = null
                            if (inShortsTab) selectTab(0)
                            playerController.play(video)
                            isMiniPlayer = false
                        }
                    )
                }
            }
        }
        AnimatedVisibility(
            visible = shortsTarget != null && !showPlaylist,
            enter = slideInVertically(initialOffsetY = { it }),
            exit = slideOutVertically(targetOffsetY = { it })
        ) {
            shortsTarget?.let { opening ->
                val overlayScope = rememberCoroutineScope()
                val initialVideos = remember(opening.id, externalShort) {
                    if (externalShort || feed.items.none { it.id == opening.id }) listOf(opening)
                    else feed.items
                }
                var extraShorts by remember(opening.id, externalShort) { mutableStateOf(emptyList<TubeVideo>()) }
                var loadingExtraMore by remember(opening.id, externalShort) { mutableStateOf(false) }
                LaunchedEffect(opening.id, externalShort) {
                    if (externalShort) {
                        viewModel.markShortSeen(opening)
                        extraShorts = loadExternalLink {
                            viewModel.browseShorts(
                                excludeIds = setOf(opening.id),
                                previousTailChannelKey = TubeShortsFeedGenerator.channelKey(opening)
                            )
                        }.orEmpty()
                    }
                }
                val videos = remember(initialVideos, extraShorts) {
                    (initialVideos + extraShorts).distinctBy { it.id }
                }
                key(opening.id, externalShort) {
                    TubeShortsScreen(
                        videos = videos,
                        initialIndex = videos.indexOfFirst { it.id == opening.id }.coerceAtLeast(0),
                        state = playerState,
                        controller = playerController,
                        likedIds = likedIds,
                        viewModel = viewModel,
                        isLoadingMore = loadingExtraMore,
                        onLoadMore = {
                            if (!loadingExtraMore && videos.isNotEmpty()) {
                                loadingExtraMore = true
                                val currentIds = videos.mapTo(HashSet()) { it.id }
                                val tailKey = videos.lastOrNull()?.let(TubeShortsFeedGenerator::channelKey)
                                overlayScope.launch {
                                    try {
                                        val more = loadExternalLink {
                                            viewModel.browseShorts(
                                                excludeIds = currentIds,
                                                previousTailChannelKey = tailKey
                                            )
                                        }.orEmpty().filter { it.id !in currentIds }
                                        if (more.isNotEmpty()) {
                                            extraShorts = (extraShorts + more).distinctBy { it.id }
                                        }
                                    } finally {
                                        loadingExtraMore = false
                                    }
                                }
                            }
                        },
                        onSearch = searchFromShorts,
                        onOpenPlayer = openShortInPlayer,
                        onDownload = { downloadTarget = it },
                        onClose = {
                            shortsTarget = null
                            isMiniPlayer = true
                        },
                        onOpenChannel = { video ->
                            shortsTarget = null
                            isMiniPlayer = true
                            channelTarget = video
                        }
                    )
                }
            }
        }

        val playlist = openPlaylist
        if (showPlaylist && playlist != null && channelTarget == null) {
            TubeLinkedPlaylistScreen(
                playlist = playlist,
                likedIds = likedIds,
                onLike = viewModel::toggleLike,
                onDownload = { downloadTarget = it },
                onChannelClick = { channelTarget = it },
                opening = externalRequest != null,
                onBack = { showPlaylist = false },
                onPageLoaded = {
                    if (openPlaylist === playlist) {
                        openPlaylist = it
                        playerController.updatePlaylist(it)
                    }
                },
                onPlay = { index, video ->
                    val target = playlist.target.copy(index = index + 1)
                    viewModel.receiveExternalLink(TubeLinkRequest(
                        TubeLink.Video(video.id, music = target.music, playlist = target), video
                    ))
                }
            )
        }
        if (externalRequest != null) {
            LinearProgressIndicator(Modifier.align(Alignment.TopCenter).fillMaxWidth(), color = TubeRed)
        }
        SnackbarHost(notices, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
    }
    downloadTarget?.let { video ->
        TubeDownloadSheet(video, downloadedVariants, downloadingVariants) { downloadTarget = null }
    }
    if (showLinkTools) {
        TubeLinkTools(
            onDismiss = { showLinkTools = false },
            onOpen = {
                showLinkTools = false
                viewModel.receiveExternalLink(TubeLinkRequest(it))
            },
            onSettings = {
                showLinkTools = false
                context.openTubeLinkSettings()
            }
        )
    }
    if (showSettings) {
        val accountState by viewModel.accountState.collectAsStateWithLifecycle()
        val accounts by viewModel.accounts.collectAsStateWithLifecycle()
        val activeAccountId by viewModel.activeAccountId.collectAsStateWithLifecycle()
        BackHandler { showSettings = false }
        TubeSettingsScreen(
            playerState = playerState,
            onQuality = playerController::setQuality,
            onSpeed = playerController::setPlaybackSpeed,
            onAudioOnly = playerController::setAudioOnly,
            onLinksClick = { context.openTubeLinkSettings() },
            onDownloadsClick = {
                showSettings = false
                selectTab(3)
                viewModel.showLibrarySection(LibrarySection.DOWNLOADS)
            },
            onClearHistory = viewModel::clearHistory,
            accountState = accountState,
            accounts = accounts,
            activeAccountId = activeAccountId,
            onLoginClick = {
                showSettings = false
                viewModel.openLogin()
            },
            onSwitchAccount = viewModel::switchAccount,
            onSyncAccount = { viewModel.syncAccount() },
            onRemoveAccount = viewModel::removeAccount,
            onLogout = viewModel::logout,
            onShowWelcomeCover = {
                showSettings = false
                welcomeShowOnStartup = tubeSettings.showWelcomeOnStartup
                showWelcomeCover = true
            },
            onClose = { showSettings = false }
        )
    }
    val showLogin by viewModel.showLogin.collectAsStateWithLifecycle()
    if (showLogin) {
        TubeLoginScreen(
            onLoginSuccess = viewModel::onLoginCompleted,
            onClose = viewModel::closeLogin
        )
    }
    if (showWelcomeCover && !isInPictureInPicture) {
        BackHandler { dismissWelcomeCover() }
        val appIcon = remember(context) {
            context.applicationInfo.loadIcon(context.packageManager).toBitmap(192, 192).asImageBitmap()
        }
        WelcomeCoverScreen(
            config = remember { nuvoxTubeWelcomeConfig(BuildConfig.VERSION_NAME) },
            logo = {
                Image(
                    bitmap = appIcon,
                    contentDescription = "Logo de NuvoxTube",
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(16.dp))
                )
            },
            showOnStartup = welcomeShowOnStartup,
            onShowOnStartupChange = { welcomeShowOnStartup = it },
            onPrimaryAction = dismissWelcomeCover,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TubeLinkedPlaylistScreen(
    likedIds: Set<String>,
    onLike: (TubeVideo) -> Unit,
    onDownload: (TubeVideo) -> Unit,
    onChannelClick: (TubeVideo) -> Unit,
    playlist: TubeLinkedPlaylist,
    opening: Boolean,
    onBack: () -> Unit,
    onPageLoaded: (TubeLinkedPlaylist) -> Unit,
    onPlay: (Int, TubeVideo) -> Unit
) {
    val scope = rememberCoroutineScope()
    val state = rememberLazyListState()
    var loading by remember(playlist.target.id) { mutableStateOf(false) }
    var pageError by remember(playlist.target.id) { mutableStateOf(false) }
    val index = playlist.target.index?.minus(1)
    LaunchedEffect(playlist.target.id, index, playlist.videos.size) {
        if (index != null && index in playlist.videos.indices) state.scrollToItem(index)
    }
    BackHandler(onBack = onBack)
    Column(Modifier.fillMaxSize().background(Color.Black)) {
        TopAppBar(
            title = { Text(playlist.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
                }
            }
        )
        if (playlist.channel.isNotBlank()) {
            Text(playlist.channel, color = MutedText, modifier = Modifier.padding(horizontal = 16.dp))
        }
        LazyColumn(state = state, modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            itemsIndexed(playlist.videos) { position, video ->
                VideoCard(
                    video = video,
                    onClick = { if (!opening) onPlay(position, video) },
                    onChannelClick = { onChannelClick(video) },
                    liked = video.id in likedIds,
                    onLike = { onLike(video) },
                    onDownload = { onDownload(video) },
                    modifier = Modifier.padding(horizontal = 14.dp)
                )
            }
            if (playlist.videos.isEmpty() && playlist.nextPage == null) {
                item { Text("La playlist no tiene videos disponibles.", Modifier.padding(16.dp)) }
            }
            if (playlist.nextPage != null) item {
                Column(Modifier.padding(16.dp)) {
                    if (pageError) Text("No se pudo cargar la siguiente página.")
                    TextButton(enabled = !loading, onClick = {
                        loading = true
                        pageError = false
                        scope.launch {
                            val page = loadExternalLink { moreLinkedPlaylist(playlist) }
                            loading = false
                            if (page == null) pageError = true else onPageLoaded(page)
                        }
                    }) {
                        Text(if (loading) "Cargando…" else "Cargar más")
                    }
                }
            }
        }
    }
}

private enum class ShortsSheet { COMMENTS, OPTIONS, DESCRIPTION, SEARCH }

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TubeShortsScreen(
    videos: List<TubeVideo>,
    initialIndex: Int,
    state: PlayerUiState,
    controller: TubePlayerController,
    likedIds: Set<String>,
    viewModel: TubeViewModel,
    isLoadingMore: Boolean = false,
    isRefreshing: Boolean = false,
    onLoadMore: (() -> Unit)? = null,
    onRefresh: (() -> Unit)? = null,
    onSearch: (String) -> Unit,
    onOpenPlayer: (TubeVideo) -> Unit,
    onDownload: (TubeVideo) -> Unit,
    showCloseButton: Boolean = true,
    onClose: () -> Unit,
    onOpenChannel: (TubeVideo) -> Unit
) {
    if (videos.isEmpty()) return
    val context = LocalContext.current
    val subscriptions by viewModel.subscriptions.collectAsStateWithLifecycle()
    val savedIds by viewModel.watchLaterIds.collectAsStateWithLifecycle()
    val currentVideos by rememberUpdatedState(videos)

    val pagerState = rememberPagerState(
        initialPage = initialIndex.coerceIn(0, videos.lastIndex),
        pageCount = { currentVideos.size }
    )

    val headId = videos.firstOrNull()?.id
    var observedHeadId by remember { mutableStateOf(headId) }
    LaunchedEffect(headId) {
        if (headId != null && observedHeadId != null && headId != observedHeadId) {
            pagerState.scrollToPage(initialIndex.coerceIn(0, videos.lastIndex))
        }
        observedHeadId = headId
    }

    BackHandler(onBack = onClose)

    val selectedVideo = videos.getOrNull(pagerState.currentPage)
    var sheet by remember(selectedVideo?.id) { mutableStateOf<ShortsSheet?>(null) }
    LaunchedEffect(selectedVideo?.id, controller) {
        selectedVideo?.let { video ->
            viewModel.markShortSeen(video)
            controller.playShort(video)
        }
    }
    LaunchedEffect(pagerState.currentPage, videos.size, isLoadingMore) {
        val remaining = videos.size - 1 - pagerState.currentPage
        if (videos.isNotEmpty() && !isLoadingMore && remaining <= 5) {
            onLoadMore?.invoke()
        }
    }
    val nextVideo = videos.getOrNull(pagerState.settledPage + 1)
    LaunchedEffect(nextVideo?.id, state.qualityHeight, state.audioOnly, controller) {
        if (nextVideo == null) controller.cancelPrefetch() else controller.prefetch(nextVideo)
    }
    DisposableEffect(controller) {
        onDispose { controller.cancelPrefetch() }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        VerticalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
            key = { index -> currentVideos.getOrNull(index)?.id ?: index },
            flingBehavior = PagerDefaults.flingBehavior(
                state = pagerState,
                snapPositionalThreshold = 0.25f
            )
        ) { page ->
            val video = videos.getOrNull(page) ?: return@VerticalPager
        val isActive = page == pagerState.currentPage && state.video?.id == video.id

        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = null,
                    indication = null,
                    enabled = isActive && !state.isBuffering,
                    onClickLabel = if (state.isPlaying) "Pausar" else "Reproducir",
                    onClick = controller::togglePlayPause
                )
        ) {
            if (video.thumbnail.isNotBlank()) {
                AsyncImage(
                    model = video.thumbnail,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            if (isActive && !state.audioOnly) {
                TubePlayerSurface(
                    attach = true,
                    modifier = Modifier.fillMaxSize(),
                    acceptsTouch = false,
                    zoomToFill = true
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.76f),
                            0.28f to Color.Transparent,
                            0.59f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.88f)
                        )
                    )
            )

            if (isActive && state.isBuffering) {
                CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center),
                    color = Color.White
                )
            } else if (isActive && !state.isPlaying) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Reproducir",
                    tint = Color.White.copy(alpha = 0.9f),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(64.dp)
                )
            }

            if (isActive && state.error != null) {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = state.error,
                        color = Color.White,
                        fontSize = 13.sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = { controller.retry() },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = Color.Black
                        ),
                        shape = RoundedCornerShape(50)
                    ) {
                        Text("Reintentar", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }

            ShortsHeader(
                muted = state.isMuted,
                showCloseButton = showCloseButton,
                onClose = onClose,
                onMute = controller::toggleMute,
                onSearch = { sheet = ShortsSheet.SEARCH },
                onOptions = { sheet = ShortsSheet.OPTIONS }
            )

            val bottomInset = if (showCloseButton) Modifier.navigationBarsPadding() else Modifier
            ShortsInfo(
                video = video,
                subscribed = subscriptions.any { subscription ->
                    if (subscription.channelUrl.isNotBlank() && video.channelUrl.isNotBlank()) {
                        subscription.channelUrl == video.channelUrl
                    } else {
                        subscription.channel.trim().equals(video.channel.trim(), ignoreCase = true)
                    }
                },
                onSubscribe = { viewModel.toggleSubscription(video) },
                onChannel = { onOpenChannel(video) },
                onTitle = { sheet = ShortsSheet.DESCRIPTION },
                modifier = Modifier.align(Alignment.BottomStart).then(bottomInset)
                    .padding(start = 14.dp, end = 92.dp, bottom = 18.dp)
            )
            ShortsActions(
                video = video,
                liked = video.id in likedIds,
                saved = video.id in savedIds,
                onLike = { viewModel.toggleLike(video) },
                onComments = { sheet = ShortsSheet.COMMENTS },
                onSave = { viewModel.toggleWatchLater(video) },
                onShare = { context.shareVideo(video.shortUrl, video.title) },
                onChannel = { onOpenChannel(video) },
                modifier = Modifier.align(Alignment.BottomEnd).then(bottomInset)
                    .padding(end = 10.dp, bottom = 14.dp)
            )

            val duration = state.durationMs
            val progress = if (isActive && duration > 0) {
                (state.positionMs.toFloat() / duration).coerceIn(0f, 1f)
            } else 0f
            Box(
                Modifier.align(Alignment.BottomCenter).then(bottomInset)
                    .fillMaxWidth().height(2.dp).background(Color.White.copy(alpha = 0.25f))
                    .semantics { progressBarRangeInfo = ProgressBarRangeInfo(progress, 0f..1f) }
            ) {
                Box(Modifier.fillMaxWidth(progress).fillMaxHeight().background(TubeRed))
            }
        }
    }
        if (isRefreshing || (isLoadingMore && pagerState.currentPage >= (videos.lastIndex - 1).coerceAtLeast(0))) {
            LinearProgressIndicator(
                modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().height(2.dp),
                color = TubeRed,
                trackColor = Color.Transparent
            )
        }
    }

    val dismiss = { sheet = null }
    selectedVideo?.let { video ->
        when (sheet) {
            ShortsSheet.COMMENTS -> TubeCommentsSection(video.id, onDismiss = dismiss)
            ShortsSheet.OPTIONS -> ShortsOptions(
                video, state, controller,
                onOpen = { onOpenPlayer(video) },
                onDownload = { onDownload(video) },
                onRefresh = onRefresh,
                onDismiss = dismiss
            )
            ShortsSheet.DESCRIPTION -> TubeSheet("Descripción", dismiss) {
                Text(video.title, Modifier.padding(horizontal = 20.dp, vertical = 8.dp), fontWeight = FontWeight.Bold)
                TubeVideoDescription(video.id, video.description, inSheet = true)
            }
            ShortsSheet.SEARCH -> TubeSheet("Buscar", dismiss) {
                var query by remember { mutableStateOf("") }
                Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    TubeSearchRow(query, { query = it }) {
                        if (query.isNotBlank()) {
                            dismiss()
                            onSearch(query.trim())
                        }
                    }
                }
            }
            null -> Unit
        }
    }
}

@Composable
private fun TubeSearchRow(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit
) {
    val keyboard = LocalSoftwareKeyboardController.current
    val submit = {
        keyboard?.hide()
        onSearch()
    }
    TextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        placeholder = { Text("Buscar en Nuvox Tube", color = MutedText, fontSize = 14.sp) },
        singleLine = true,
        shape = RoundedCornerShape(10.dp),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = ChipBg,
            unfocusedContainerColor = ChipBg,
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
            cursorColor = TubeRed,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            focusedPlaceholderColor = MutedText,
            unfocusedPlaceholderColor = MutedText
        ),
        trailingIcon = {
            IconButton(onClick = submit) {
                Icon(Icons.Rounded.Search, contentDescription = "Buscar", tint = Color.White)
            }
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { submit() })
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TubeTopBar(
    onSearchClick: () -> Unit,
    searchActive: Boolean,
    onNewsClick: () -> Unit,
    onLinksClick: () -> Unit,
    onAppearanceClick: (() -> Unit)?
) {
    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Black),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(width = 32.dp, height = 22.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(TubeRed),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Nuvox Tube",
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 20.sp
                )
            }
        },
        actions = {
            IconButton(onClick = onLinksClick) {
                Icon(Icons.Rounded.Link, contentDescription = "Abrir o configurar enlaces", tint = Color.White)
            }
            IconButton(onClick = onNewsClick) {
                Icon(Icons.Rounded.NotificationsNone, contentDescription = "Novedades", tint = Color.White)
            }
            IconButton(onClick = onSearchClick) {
                Icon(
                    imageVector = if (searchActive) Icons.Rounded.Close else Icons.Rounded.Search,
                    contentDescription = if (searchActive) "Cerrar búsqueda" else "Buscar",
                    tint = Color.White
                )
            }
            if (onAppearanceClick != null) IconButton(onClick = onAppearanceClick) {
                Icon(Icons.Rounded.Settings, contentDescription = "Ajustes", tint = Color.White)
            }
        }
    )
}

@Composable
private fun TubePlayerScreen(
    likedIds: Set<String>,
    onLike: (TubeVideo) -> Unit,
    onDownload: (TubeVideo) -> Unit,
    video: TubeVideo,
    related: List<TubeVideo>,
    state: PlayerUiState,
    controller: TubePlayerController,
    attachVideo: Boolean,
    isSubscribed: Boolean,
    isLiked: Boolean,
    isDownloaded: Boolean,
    isDownloading: Boolean,
    onMinimize: () -> Unit,
    onSelectVideo: (TubeVideo) -> Unit,
    onOpenPlaylist: (() -> Unit)?,
    onToggleSubscription: () -> Unit,
    onToggleLike: () -> Unit,
    onOpenChannel: () -> Unit,
    onChannelClick: (TubeVideo) -> Unit,
    onEnterPictureInPicture: () -> Boolean,
    onAppSettings: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val activity = remember(view, context) { context.findActivity() }
    var fullscreen by remember { mutableStateOf(false) }

    DisposableEffect(fullscreen, activity, view) {
        val window = activity?.window
        val insets = window?.let { WindowCompat.getInsetsController(it, view) }
        if (fullscreen && activity != null && insets != null) {
            insets.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            insets.hide(WindowInsetsCompat.Type.systemBars())
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else if (activity != null && insets != null) {
            insets.show(WindowInsetsCompat.Type.systemBars())
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
        onDispose {
            if (fullscreen && activity != null && insets != null) {
                insets.show(WindowInsetsCompat.Type.systemBars())
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
    }

    BackHandler(enabled = fullscreen) { fullscreen = false }

    if (fullscreen) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            VideoStage(
                video = video,
                state = state,
                controller = controller,
                attachVideo = attachVideo,
                isFullscreen = true,
                onMinimize = onMinimize,
                onToggleFullscreen = { fullscreen = false },
                onEnterPictureInPicture = onEnterPictureInPicture,
                onAppSettings = { fullscreen = false; onAppSettings() },
                modifier = Modifier.fillMaxSize()
            )
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .statusBarsPadding()
    ) {
        VideoStage(
            video = video,
            state = state,
            controller = controller,
            attachVideo = attachVideo,
            isFullscreen = false,
            onMinimize = onMinimize,
            onToggleFullscreen = { fullscreen = true },
            onEnterPictureInPicture = onEnterPictureInPicture,
            onAppSettings = onAppSettings,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
        )

        state.error?.let { message ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = message,
                    color = TubeRed,
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f)
                )
                if (state.canRetry) {
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Reintentar",
                        color = TubeRed,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(TubeRed.copy(alpha = 0.15f))
                            .clickable { controller.retry() }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 32.dp)
        ) {
            item {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = video.title,
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 23.sp
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = listOf(video.views, video.published, "Sin anuncios (Motor Nuvox)")
                            .filter { it.isNotBlank() }
                            .joinToString(" • "),
                        color = MutedText,
                        fontSize = 12.sp
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onOpenChannel)
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (video.channelAvatar.isNotBlank()) {
                            AsyncImage(
                                model = video.channelAvatar,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(ChipBg)
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(ChipBg),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(video.channel.take(1).uppercase(), color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(video.channel, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text("YouTube · Ver canal", color = MutedText, fontSize = 12.sp)
                        }
                        Button(
                            onClick = onToggleSubscription,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isSubscribed) ChipBg else Color.White,
                                contentColor = if (isSubscribed) Color.White else Color.Black
                            ),
                            shape = RoundedCornerShape(50),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = if (isSubscribed) "Suscrito" else "Suscribirse",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (onOpenPlaylist != null) {
                            ActionPill(Icons.Rounded.PlaylistPlay, "Playlist", onClick = onOpenPlaylist)
                        }
                        if (state.error == null && !state.isBuffering) {
                            ActionPill(
                                icon = Icons.Rounded.ThumbUp,
                                text = if (isLiked) "Te gusta" else "Me gusta",
                                active = isLiked,
                                onClick = onToggleLike
                            )
                        }
                        ActionPill(
                            icon = Icons.Rounded.Headphones,
                            text = if (state.audioOnly) "Solo Audio: ON" else "Solo Audio",
                            active = state.audioOnly,
                            onClick = controller::toggleAudioOnly
                        )
                        ActionPill(
                            icon = when {
                                isDownloading -> Icons.Rounded.Sync
                                isDownloaded -> Icons.Rounded.CheckCircle
                                else -> Icons.Rounded.Download
                            },
                            text = when {
                                isDownloading -> "Descargando…"
                                isDownloaded -> "Descargado"
                                else -> "Descargar"
                            },
                            active = isDownloaded || isDownloading,
                            onClick = {
                                if (isDownloading) {
                                    Toast.makeText(context, "La descarga ya está en curso.", Toast.LENGTH_SHORT).show()
                                    return@ActionPill
                                }
                                if (isDownloaded) {
                                    Toast.makeText(context, "Este contenido ya está descargado en tu Biblioteca.", Toast.LENGTH_SHORT).show()
                                    return@ActionPill
                                }
                                enqueueTubeDownload(context, video, TubeSettings(context).downloadAudioOnly(state.audioOnly))
                            }
                        )
                        ActionPill(
                            icon = Icons.Rounded.PictureInPictureAlt,
                            text = "Ventana PiP",
                            onClick = {
                                if (!onEnterPictureInPicture()) {
                                    Toast.makeText(
                                        context,
                                        "Picture-in-Picture no está disponible en este dispositivo.",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        )
                        ActionPill(
                            icon = Icons.Rounded.Share,
                            text = "Compartir",
                            onClick = { context.shareVideo(video.watchUrl, video.title) }
                        )
                        ActionPill(
                            icon = Icons.AutoMirrored.Rounded.OpenInNew,
                            text = "Ver en YouTube",
                            onClick = { context.openInYouTube(video.watchUrl) }
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Descripción expandible (cargada lazy del video)
                    TubeVideoDescription(videoId = video.id, initialDescription = video.description)

                    key(video.id) { TubeCommentsSection(videoId = video.id) }
                }
            }

            item {
                Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)) {
                    Text("A continuación", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Autoplay", modifier = Modifier.padding(end = 8.dp))
                            Switch(
                                checked = state.autoplay,
                                onCheckedChange = controller::setAutoplay,
                                modifier = Modifier.semantics { contentDescription = "Autoplay" }
                            )
                        }
                        TextButton(
                            onClick = controller::skipNext,
                            enabled = state.hasNext && !state.advancing
                        ) {
                            Icon(Icons.Rounded.SkipNext, contentDescription = null)
                            Text("Siguiente")
                        }
                    }
                }
            }

            items(related, key = { "rel_${it.id}" }) { item ->
                VideoCard(
                    video = item,
                    onClick = { onSelectVideo(item) },
                    onChannelClick = { onChannelClick(item) },
                    liked = item.id in likedIds,
                    onLike = { onLike(item) },
                    onDownload = { onDownload(item) },
                    modifier = Modifier.padding(horizontal = 14.dp)
                )
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

private fun cleanHtmlDescription(raw: String): String {
    if (raw.isBlank()) return ""
    return raw
        .replace(Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE), "\n")
        .replace(Regex("""<p\s*/?>""", RegexOption.IGNORE_CASE), "\n")
        .replace(Regex("""</p>""", RegexOption.IGNORE_CASE), "\n")
        .replace(Regex("""<a[^>]*href="([^"]*)"[^>]*>.*?</a>""", RegexOption.IGNORE_CASE), "$1")
        .replace(Regex("""<[^>]+>"""), "")
        .replace("&amp;", "&")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&apos;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&nbsp;", " ")
        .trim()
}

/**
 * Descripción real del video dada por el artista o creador, cargada desde StreamInfo
 * de NewPipeExtractor. Se muestra colapsada por defecto con botón expandible.
 */
@Composable
private fun TubeVideoDescription(videoId: String, initialDescription: String, inSheet: Boolean = false) {
    var rawDescription by remember(videoId) { mutableStateOf(initialDescription) }
    var loading by remember(videoId) { mutableStateOf(initialDescription.isBlank()) }
    var expanded by remember { mutableStateOf(false) }

    LaunchedEffect(videoId) {
        if (rawDescription.isNotBlank()) { loading = false; return@LaunchedEffect }
        loading = true
        val result = withContext(Dispatchers.IO) {
            runCatching {
                val info = StreamInfo
                    .getInfo(NewPipe.getService(0), "https://www.youtube.com/watch?v=$videoId")
                info.description?.content?.trim().orEmpty()
            }
        }
        rawDescription = result.getOrNull().orEmpty()
        loading = false
    }

    val cleaned = remember(rawDescription) { cleanHtmlDescription(rawDescription) }

    if (inSheet) {
        Text(
            when {
                loading -> "Cargando descripción…"
                cleaned.isBlank() -> "Descripción no disponible."
                else -> cleaned
            },
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            color = Color.White.copy(alpha = 0.92f)
        )
        return
    }

    if (!loading && cleaned.isBlank()) return

    Spacer(modifier = Modifier.height(10.dp))
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(CardSurface)
            .clickable { expanded = !expanded }
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.Description,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Descripción",
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.weight(1f))
            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    color = TubeRed,
                    strokeWidth = 2.dp
                )
            } else {
                Text(
                    text = if (expanded) "Ocultar" else "Mostrar",
                    color = MutedText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        if (loading) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Cargando descripción del artista…",
                color = MutedText,
                fontSize = 12.sp
            )
        } else if (cleaned.isNotBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = cleaned,
                color = Color.White.copy(alpha = 0.92f),
                fontSize = 13.sp,
                lineHeight = 18.sp,
                maxLines = if (expanded) Int.MAX_VALUE else 3,
                overflow = if (expanded) TextOverflow.Visible else TextOverflow.Ellipsis
            )
            if (!expanded && cleaned.length > 80) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "… ver más",
                    color = TubeRed,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

/**
 * Comentarios reales del video. La extracción es bloqueante, así que corre en
 * `Dispatchers.IO` y no frena la reproducción.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TubeCommentsSection(videoId: String, onDismiss: (() -> Unit)? = null) {
    var page by remember(videoId) { mutableStateOf<TubeCommentsPage?>(null) }
    var loading by remember(videoId) { mutableStateOf(true) }
    var expanded by remember(videoId) { mutableStateOf(false) }
    var loadingMore by remember(videoId) { mutableStateOf(false) }
    var error by remember(videoId) { mutableStateOf<String?>(null) }
    var moreError by remember(videoId) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(videoId) {
        try {
            page = withContext(Dispatchers.IO) { YouTubeCommentsApi.fetchComments(videoId, limit = Int.MAX_VALUE) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.w("NuvoxComments", "No se pudieron cargar los comentarios", e)
            error = "No se pudieron cargar los comentarios."
        } finally {
            loading = false
        }
    }

    val comments = page?.comments.orEmpty()
    val message = when {
        loading -> "Cargando comentarios…"
        error != null -> error
        page?.disabled == true -> "Comentarios desactivados"
        comments.isEmpty() && page?.hasMore != true -> "Sin comentarios"
        else -> null
    }
    if (message != null && onDismiss == null) {
        Text(message, color = MutedText, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        return
    }

    val title = if (message != null) "Comentarios" else page?.totalCount?.takeIf { it >= 0 }?.let { "Comentarios ($it)" }
        ?: if (page?.hasMore == true) "Comentarios (${comments.size}+)" else "Comentarios (${comments.size})"
    val preview = comments.firstOrNull { it.pinned } ?: comments.firstOrNull()
    if (onDismiss == null) Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(CardSurface)
            .clickable(onClickLabel = "Abrir comentarios") { expanded = true }
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        if (preview != null) {
            Text(preview.text, color = MutedText, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }

    if (expanded || onDismiss != null) {
        val close = onDismiss ?: { expanded = false }
        ModalBottomSheet(onDismissRequest = close, containerColor = CardSurface) {
            Column(Modifier.fillMaxWidth().fillMaxHeight(0.8f).padding(horizontal = 16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(title, color = Color.White, fontWeight = FontWeight.Bold)
                    IconButton(onClick = close) {
                        Icon(Icons.Rounded.Close, contentDescription = "Cerrar comentarios")
                    }
                }
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentPadding = PaddingValues(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (message != null) item { Text(message, color = MutedText) }
                    items(comments) { comment -> TubeCommentRow(comment) }
                    if (page?.hasMore == true) item {
                        if (moreError) Text("No se pudieron cargar más comentarios.", color = MutedText)
                        TextButton(enabled = !loadingMore, onClick = {
                            loadingMore = true
                            moreError = false
                            scope.launch {
                                try {
                                    val more = withContext(Dispatchers.IO) {
                                        YouTubeCommentsApi.fetchMoreComments(videoId, limit = Int.MAX_VALUE)
                                    }
                                    if (more == null) {
                                        moreError = true
                                    } else {
                                        page = page?.let { current ->
                                            current.copy(
                                                comments = (current.comments + more.comments).distinctBy { it.id },
                                                hasMore = more.hasMore
                                            )
                                        }
                                    }
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    android.util.Log.w("NuvoxComments", "No se pudo cargar la página de comentarios", e)
                                    moreError = true
                                } finally {
                                    loadingMore = false
                                }
                            }
                        }) {
                            Text(if (loadingMore) "Cargando…" else "Ver más comentarios")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TubeCommentRow(comment: TubeComment) {
    Row(modifier = Modifier.fillMaxWidth()) {
        if (comment.avatar.isNotBlank()) {
            AsyncImage(
                model = comment.avatar,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(ChipBg)
            )
        } else {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(ChipBg),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = comment.author.take(1).uppercase(),
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                )
            }
        }

        Spacer(modifier = Modifier.width(10.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (comment.pinned) {
                    Text("📌 ", fontSize = 11.sp)
                }
                Text(
                    text = comment.author,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (comment.heartedByUploader) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("❤️", fontSize = 10.sp)
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = comment.published,
                    color = MutedText,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(3.dp))

            Text(
                text = comment.text,
                color = Color.White,
                fontSize = 13.sp,
                lineHeight = 18.sp
            )

            val footer = listOfNotNull(
                comment.likes.takeIf { it.isNotBlank() }?.let { "👍 $it" },
                comment.replyCount.takeIf { it > 0 }?.let {
                    if (it == 1) "1 respuesta" else "$it respuestas"
                }
            ).joinToString("  ·  ")

            if (footer.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(text = footer, color = MutedText, fontSize = 11.sp)
            }
        }
    }
}

private data class ChannelTabState(
    val content: TubeChannelPagination? = null,
    val loading: Boolean = false,
    val failed: Boolean = false
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TubeChannelScreen(
    likedIds: Set<String>,
    onLike: (TubeVideo) -> Unit,
    onDownload: (TubeVideo) -> Unit,
    channel: TubeVideo,
    isSubscribed: Boolean,
    onBack: () -> Unit,
    onToggleSubscription: () -> Unit,
    onPlaylistClick: (TubeChannelItem.Playlist) -> Unit,
    onVideoClick: (TubeVideo) -> Unit
) {
    val scope = rememberCoroutineScope()
    val states = remember { mutableStateMapOf<TubeChannelTab, ChannelTabState>() }
    val scrollStates = remember { TubeChannelTab.entries.associateWith { LazyListState() } }
    var selected by remember { mutableStateOf(TubeChannelTab.VIDEOS) }
    var tabs by remember { mutableStateOf<Map<TubeChannelTab, ListLinkHandler>?>(null) }
    var tabsFailed by remember { mutableStateOf(false) }
    var retryTabs by remember { mutableIntStateOf(0) }

    LaunchedEffect(retryTabs) {
        tabsFailed = false
        try {
            tabs = runInterruptible(Dispatchers.IO) { YouTubeSearchApi.channelTabs(channel.channelUrl) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.w("NuvoxChannel", "No se pudieron obtener las pestañas del canal", e)
            tabsFailed = true
        }
    }

    fun loadTab(tab: TubeChannelTab) {
        val handler = tabs?.get(tab) ?: return
        val current = states[tab] ?: ChannelTabState()
        val cursor = current.content?.nextPage
        if (current.loading || (current.content != null && cursor == null)) return
        states[tab] = current.copy(loading = true, failed = false)
        scope.launch {
            try {
                val page = runInterruptible(Dispatchers.IO) { YouTubeSearchApi.channelTabPage(tab, handler, cursor) }
                states[tab] = ChannelTabState(content = (current.content ?: TubeChannelPagination()).append(page))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.w("NuvoxChannel", "No se pudo cargar la pestaña ${tab.label}", e)
                states[tab] = current.copy(loading = false, failed = true)
            }
        }
    }

    val state = states[selected]
    val items = state?.content?.items.orEmpty()
    val nextPage = state?.content?.nextPage
    val scrollState = scrollStates.getValue(selected)
    LaunchedEffect(selected, tabs) {
        if (states[selected] == null) loadTab(selected)
    }
    LaunchedEffect(selected, nextPage, state?.loading, state?.failed) {
        if (nextPage == null || state.loading || state.failed) return@LaunchedEffect
        snapshotFlow {
            val lastVisible = scrollState.layoutInfo.visibleItemsInfo.lastOrNull()?.index
            lastVisible != null && lastVisible >= items.size - 4
        }.first { it }
        loadTab(selected)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Volver",
                    tint = Color.White
                )
            }
            if (channel.channelAvatar.isNotBlank()) {
                AsyncImage(
                    model = channel.channelAvatar,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(ChipBg)
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(ChipBg),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = channel.channel.take(1).uppercase(),
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = channel.channel,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text("YouTube", color = MutedText, fontSize = 12.sp)
            }
            Button(
                onClick = onToggleSubscription,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isSubscribed) ChipBg else Color.White,
                    contentColor = if (isSubscribed) Color.White else Color.Black
                ),
                shape = RoundedCornerShape(50),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Text(
                    text = if (isSubscribed) "Suscrito" else "Suscribirse",
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                )
            }
        }

        PrimaryTabRow(selectedTabIndex = selected.ordinal, containerColor = Color.Black) {
            TubeChannelTab.entries.forEach { tab ->
                Tab(
                    selected = selected == tab,
                    onClick = { selected = tab },
                    text = { Text(tab.label) }
                )
            }
        }

        when {
            channel.channelUrl.isBlank() -> ChannelTabMessage("No se pudo identificar el canal.")
            tabsFailed -> ChannelTabMessage("No se pudo cargar el canal.") { retryTabs++ }
            tabs == null || (tabs?.containsKey(selected) == true && (state == null || state.loading && state.content == null)) ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = TubeRed)
                }
            state?.failed == true && state.content == null ->
                ChannelTabMessage("No se pudo cargar la pestaña.") { loadTab(selected) }
            items.isEmpty() && nextPage == null -> ChannelTabMessage(
                when (selected) {
                    TubeChannelTab.VIDEOS -> "Este canal no tiene videos disponibles."
                    TubeChannelTab.SHORTS -> "Este canal no tiene Shorts disponibles."
                    TubeChannelTab.PLAYLISTS -> "Este canal no tiene playlists disponibles."
                }
            )
            else -> LazyColumn(
                state = scrollState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 10.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                items(items, key = { it.id }) { item ->
                    when (item) {
                        is TubeChannelItem.Video -> VideoCard(
                            video = item.video,
                            onClick = { onVideoClick(item.video) },
                            liked = item.id in likedIds,
                            onLike = { onLike(item.video) },
                            onDownload = { onDownload(item.video) },
                            modifier = Modifier.padding(horizontal = 14.dp)
                        )
                        is TubeChannelItem.Playlist -> TubeChannelPlaylistCard(item) { onPlaylistClick(item) }
                    }
                }
                if (nextPage != null) item {
                    Column(
                        Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        when {
                            state.loading -> CircularProgressIndicator(
                                Modifier.size(20.dp), color = TubeRed, strokeWidth = 2.dp
                            )
                            state.failed -> {
                                Text("No se pudo cargar la siguiente página.", color = MutedText, fontSize = 13.sp)
                                TextButton(onClick = { loadTab(selected) }) { Text("Reintentar") }
                            }
                            else -> TextButton(onClick = { loadTab(selected) }) { Text("Cargar más") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChannelTabMessage(message: String, onRetry: (() -> Unit)? = null) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(message, color = MutedText, fontSize = 13.sp)
        if (onRetry != null) TextButton(onClick = onRetry) { Text("Reintentar") }
    }
}

@Composable
private fun TubeChannelPlaylistCard(playlist: TubeChannelItem.Playlist, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp)
            .clip(RoundedCornerShape(12.dp)).background(CardSurface).clickable(onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            Modifier.width(112.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp)).background(ChipBg),
            contentAlignment = Alignment.Center
        ) {
            if (playlist.thumbnail.isNotBlank()) {
                AsyncImage(
                    model = playlist.thumbnail,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = null)
            }
        }
        Column {
            Text(playlist.title, maxLines = 2, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
            if (playlist.videoCount >= 0) {
                val unit = if (playlist.videoCount == 1L) "video" else "videos"
                Text("${playlist.videoCount} $unit", color = MutedText, fontSize = 12.sp)
            }
        }
    }
}

@Composable
internal fun AudioOnlyArtwork(video: TubeVideo, modifier: Modifier = Modifier) {
    Box(modifier = modifier.background(Color.Black), contentAlignment = Alignment.Center) {
        if (video.thumbnail.isNotBlank()) {
            AsyncImage(
                model = video.thumbnail,
                contentDescription = video.title,
                contentScale = ContentScale.Crop,
                alpha = 0.35f,
                modifier = Modifier.fillMaxSize()
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = Icons.Rounded.Headphones,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(44.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Solo Audio",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            )
        }
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
internal fun TubePlayerSurface(
    attach: Boolean,
    modifier: Modifier = Modifier,
    acceptsTouch: Boolean = true,
    zoomToFill: Boolean = false
) {
    val controller = LocalTubeMediaController.current
    AndroidView(
        factory = { context ->
            object : PlayerView(context) {
                // En Shorts, el paginador y los controles Compose poseen el gesto.
                override fun dispatchTouchEvent(event: android.view.MotionEvent): Boolean =
                    acceptsTouch && super.dispatchTouchEvent(event)
            }.apply {
                useController = false
                keepScreenOn = true
                setShutterBackgroundColor(android.graphics.Color.BLACK)
                // Android 14+ sincroniza las SurfaceView con Compose y puede
                // dejar el video clavado en el primer frame. Media3 trae este
                // workaround oficial; sin él se ve imagen fija + audio.
                setEnableComposeSurfaceSyncWorkaround(true)
            }
        },
        modifier = modifier,
        update = { view ->
            view.resizeMode = if (zoomToFill) AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            else AspectRatioFrameLayout.RESIZE_MODE_FIT
            val target = if (attach) controller else null
            if (view.player !== target) view.player = target
            view.keepScreenOn = attach
        },
        onRelease = { view -> view.player = null }
    )
}

@Composable
private fun ActionPill(
    icon: ImageVector,
    text: String,
    active: Boolean = false,
    onClick: () -> Unit = {}
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (active) Color.White else ChipBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (active) Color.Black else Color.White,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = text,
            color = if (active) Color.Black else Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun TubeMiniPlayer(
    video: TubeVideo,
    state: PlayerUiState,
    controller: TubePlayerController,
    onExpand: () -> Unit,
    onClose: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(CardSurface)
            .clickable(onClick = onExpand)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(width = 88.dp, height = 50.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            if (state.audioOnly) {
                if (video.thumbnail.isNotBlank()) {
                    AsyncImage(
                        model = video.thumbnail,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Icon(Icons.Rounded.Headphones, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
            } else {
                TubePlayerSurface(
                    attach = true,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(video.title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(video.channel, color = MutedText, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconButton(onClick = { controller.seekBy(10_000L) }) {
            Icon(Icons.Rounded.Forward10, contentDescription = "+10s", tint = Color.White)
        }
        IconButton(onClick = controller::togglePlayPause) {
            Icon(
                imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (state.isPlaying) "Pausar" else "Reproducir",
                tint = Color.White
            )
        }
        IconButton(onClick = onClose) {
            Icon(Icons.Rounded.Close, contentDescription = "Cerrar", tint = Color.White)
        }
    }
}

@Composable
private fun TubeBottomBar(selectedTab: Int, onSelectTab: (Int) -> Unit) {
    NavigationBar(containerColor = Color.Black, tonalElevation = 0.dp) {
        val tabs = listOf(
            "Inicio" to Icons.Rounded.Home,
            "Shorts" to Icons.Rounded.Bolt,
            "Suscripciones" to Icons.Rounded.Subscriptions,
            "Tú" to Icons.Rounded.VideoLibrary
        )
        tabs.forEachIndexed { index, (label, icon) ->
            NavigationBarItem(
                selected = selectedTab == index,
                onClick = { onSelectTab(index) },
                icon = { Icon(icon, contentDescription = label) },
                label = { Text(label, fontSize = 11.sp) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = Color.White,
                    unselectedIconColor = MutedText,
                    selectedTextColor = Color.White,
                    unselectedTextColor = MutedText,
                    indicatorColor = Color(0xFF272727)
                )
            )
        }
    }
}

internal fun playerProgress(state: PlayerUiState): Float {
    if (state.durationMs <= 0L) return 0f
    return (state.positionMs.toFloat() / state.durationMs.toFloat()).coerceIn(0f, 1f)
}

internal fun formatDurationMs(millis: Long): String {
    val totalSeconds = (millis / 1000L).toInt().coerceAtLeast(0)
    if (totalSeconds == 0) return "0:00"
    return formatDurationSeconds(totalSeconds)
}

internal fun Context.findActivity(): Activity? {
    var context: Context = this
    while (context is ContextWrapper) {
        if (context is Activity) return context
        context = context.baseContext
    }
    return null
}

internal fun Context.shareVideo(url: String, title: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, title)
        putExtra(Intent.EXTRA_TEXT, url)
    }
    runCatching {
        startActivity(Intent.createChooser(intent, "Compartir video"))
    }.onFailure {
        Toast.makeText(this, "No hay aplicaciones para compartir.", Toast.LENGTH_SHORT).show()
    }
}

internal fun Context.openInYouTube(url: String) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
    try {
        startActivity(Intent(intent).setPackage("com.google.android.youtube").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return
    } catch (_: ActivityNotFoundException) {
        // The browser or another external handler can still open the video.
    }
    val chooser = Intent.createChooser(intent, "Abrir fuera de Nuvox Tube")
        .putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, arrayOf(ComponentName(this, MainActivity::class.java)))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching {
        startActivity(chooser)
    }.onFailure {
        Toast.makeText(this, "No se pudo abrir YouTube.", Toast.LENGTH_SHORT).show()
    }
}

private fun Context.openTubeLinkSettings() {
    val packageUri = Uri.fromParts("package", packageName, null)
    val settings = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        listOf(Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS, Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
    } else listOf(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
    if (!settings.any { action ->
            runCatching { startActivity(Intent(action, packageUri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
        }) {
        Toast.makeText(this, "Abrí los ajustes de Nuvox Tube desde Android.", Toast.LENGTH_LONG).show()
    }
}
