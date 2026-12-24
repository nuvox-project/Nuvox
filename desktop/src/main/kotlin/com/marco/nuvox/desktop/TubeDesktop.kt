package com.marco.nuvox.desktop
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material.icons.rounded.Refresh

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.marco.nuvox.data.KeyValueStores
import com.marco.nuvoxtube.*
import kotlinx.coroutines.*
import java.awt.Desktop
import java.awt.Toolkit
import java.awt.Window
import java.awt.datatransfer.StringSelection
import java.io.File
import java.io.IOException
import java.net.URI

internal data class TubeVideoRequest(
    val video: TubeVideo,
    val onBack: () -> Unit,
    val onAudio: (Long) -> Unit
)

internal data class TubeMiniPlayback(
    val video: TubeVideo,
    val playback: TubePlayback,
    val previous: (() -> Unit)?,
    val next: (() -> Unit)?
)

internal class DesktopTubeState(dir: File, private val scope: CoroutineScope) {
    var miniPlayback by mutableStateOf<TubeMiniPlayback?>(null)
    private val store = KeyValueStores.get(dir, "tube_library")
    val library = TubeLibrary(store::getString) { key, value ->
        store.edit { if (value == null) remove(key) else putString(key, value) }
    }
    var libraryRevision by mutableIntStateOf(0)
        private set
    var revision by mutableIntStateOf(0)
        private set
    var notice by mutableStateOf<String?>(null)
    val pending = mutableStateListOf<String>()
    val queue = mutableStateListOf<TubeVideo>()
    var videoRequest by mutableStateOf<TubeVideoRequest?>(null)

    fun download(video: TubeVideo) {
        if (video.id in pending || library.downloads().any { it.id == video.id && it.isDownloaded }) return
        val downloadDir = DesktopPreferences.videoDownloads
        pending.add(video.id)
        scope.launch {
            try {
                library.saveDownload(saveTubeVideo(video, downloadDir))
                revision++
                notice = "Video guardado para ver sin conexión."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                notice = e.message ?: "Falló la descarga."
            } finally {
                pending.remove(video.id)
            }
        }
    }

    fun delete(video: TubeVideo) {
        val download = library.downloads().find { it.id == video.id } ?: return
        val file = download.localPath?.let(::File) ?: return
        val changed = editLibrary {
            library.forgetDownload(video.id)
            if (file.exists() && !file.delete()) {
                library.saveDownload(download)
                notice = "No se pudo borrar el archivo. Cerrá el video y volvé a intentar."
            }
        }
        if (changed) revision++
    }

    private val historyDispatcher = Dispatchers.IO.limitedParallelism(1)

    fun editHistory(action: () -> Unit) {
        scope.launch {
            try {
                withContext(historyDispatcher) { action() }
            } catch (_: IOException) {
                notice = "No se pudo guardar el cambio en la biblioteca de Tube."
            } finally {
                libraryRevision++
            }
        }
    }

    fun editLibrary(action: () -> Unit): Boolean = try {
        try {
            action()
        } finally {
            libraryRevision++
        }
        true
    } catch (e: IOException) {
        notice = "No se pudo guardar el cambio en la biblioteca de Tube."
        false
    }
}

@Composable
internal fun TubeDesktop(
    state: DesktopTubeState,
    owner: Window,
    onWatching: (Boolean) -> Unit,
    onVideo: () -> Unit,
    resumePosition: suspend (String) -> Long,
    onAudio: (TubeVideo, Long, Boolean) -> Unit,
    onDownloadAudio: (TubeVideo) -> Unit,
    sidebar: DesktopSidebarState,
    pendingSearch: PendingSearch?,
    onSearchConsumed: () -> Unit,
    onQueryCleared: () -> Unit,
    isFullScreen: Boolean = false,
    onFullScreenChange: (Boolean) -> Unit = {},
    onMiniPlayer: (() -> Unit)? = null
) {
    val library = state.library
    var tab by remember { mutableStateOf("Inicio") }
    var query by remember { mutableStateOf("") }
    var channel by remember { mutableStateOf<TubeVideo?>(null) }
    var category by remember { mutableStateOf("Todo") }
    var reload by remember { mutableIntStateOf(0) }
    val sidebarInteraction = remember { MutableInteractionSource() }
    val sidebarHovered by sidebarInteraction.collectIsHoveredAsState()
    SideEffect { sidebar.hovered = sidebarHovered }
    DisposableEffect(sidebar) { onDispose { sidebar.hovered = false } }
    val sidebarOpen = sidebar.isExpanded(sidebarHovered)
    var libraryTab by remember { mutableStateOf("Ver más tarde") }
    var videos by remember { mutableStateOf(emptyList<TubeVideo>()) }
    var playing by remember { mutableStateOf<TubeVideo?>(null) }
    var playback by remember { mutableStateOf(TubePlayback()) }
    var podcastRequest by remember { mutableStateOf<TubeVideoRequest?>(null) }
    var podcastPlayback by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    var visibleCount by remember { mutableIntStateOf(TUBE_PAGE_SIZE) }
    val grid = rememberLazyGridState()
    val libraryRevision = when (tab) {
        "Suscripciones", "Me gusta", "Ver más tarde", "Historial" -> state.libraryRevision
        "Descargas" -> state.revision
        else -> 0
    }
    val subscriptions = remember(state.libraryRevision) { library.subscriptions() }
    val subscriptionFeed by produceState<List<TubeVideo>?>(null, subscriptions) {
        value = null
        value = orderSubscriptionFeed(
            tubeFeed("Suscripciones", "", "Todo", null, library),
            System.currentTimeMillis()
        )
    }
    val recentUploads = remember(subscriptionFeed) {
        filterSubscriptionFeed(subscriptionFeed.orEmpty(), null, SubscriptionFeedFilter.TODAY, System.currentTimeMillis())
    }
    val savedIds = remember(state.libraryRevision) { library.watchLater().mapTo(hashSetOf()) { it.id } }
    val watching = playing != null
    SideEffect { onWatching(watching) }
    val watchingChanged by rememberUpdatedState(onWatching)
    val fullScreenChanged by rememberUpdatedState(onFullScreenChange)
    DisposableEffect(Unit) {
        onDispose {
            watchingChanged(false)
            fullScreenChanged(false)
        }
    }
    LaunchedEffect(watching) {
        if (!watching && isFullScreen) fullScreenChanged(false)
    }

    val playScope = rememberCoroutineScope()
    var pendingPlay by remember { mutableStateOf<Job?>(null) }
    fun navigate(destination: String) {
        pendingPlay?.cancel()
        tab = destination
        query = ""
        onQueryCleared()
    }
    fun openChannel(video: TubeVideo) {
        pendingPlay?.cancel()
        if (isFullScreen) fullScreenChanged(false)
        playing = null
        podcastRequest = null
        channel = video
        tab = "Canal"
        query = ""
        onQueryCleared()
        reload++
    }
    fun play(video: TubeVideo, request: TubeVideoRequest? = null) {
        pendingPlay?.cancel()
        val isPodcast = !video.isLiveStream && (request != null || (tab == "Inicio" && category == "Podcasts"))
        val shortForm = !video.isLiveStream && (tab == "Shorts" || video.isShortForm)
        pendingPlay = playScope.launch {
            val downloaded = withContext(Dispatchers.IO) {
                library.downloads().firstOrNull { it.id == video.id && it.isDownloaded }
            }
            val resolved = downloaded ?: video.takeIf { it.isDownloaded } ?: video.copy(localPath = null)
            val isLive = !resolved.isDownloaded && resolved.isLiveStream
            val position = if (isLive) 0L else resumePosition(resolved.id)
            onVideo()
            podcastRequest = request
            podcastPlayback = isPodcast && !isLive
            playback = TubePlayback().apply {
                this.isLive = isLive
                this.position = if (isLive) 0L else position.coerceAtLeast(0)
            }
            state.queue.removeAll { it.id == video.id }
            playing = if (shortForm && !resolved.isShortForm) resolved.copy(isShortForm = true) else resolved
        }
    }
    fun listen(video: TubeVideo, isPodcast: Boolean) {
        pendingPlay?.cancel()
        pendingPlay = playScope.launch {
            val live = !video.isDownloaded && video.isLiveStream
            val startPos = if (live) 0L else resumePosition(video.id)
            onAudio(video, startPos, isPodcast && !live)
        }
    }

    fun leaveVideo() {
        pendingPlay?.cancel()
        if (isFullScreen) fullScreenChanged(false)
        playing = null
        val request = podcastRequest
        podcastRequest = null
        request?.onBack?.invoke()
    }

    LaunchedEffect(state.videoRequest) {
        val request = state.videoRequest ?: return@LaunchedEffect
        play(request.video, request)
        state.videoRequest = null
    }
    LaunchedEffect(pendingSearch) {
        val search = pendingSearch ?: return@LaunchedEffect
        pendingPlay?.cancel()
        query = search.query
        if (tab != "Shorts") tab = if (query.isBlank()) "Inicio" else "Resultados"
        reload++
        onSearchConsumed()
    }

    fun like(video: TubeVideo) {
        state.editLibrary { library.toggleLike(video) }
    }
    fun watchLater(video: TubeVideo) {
        state.editLibrary { library.toggleWatchLater(video) }
    }
    fun enqueue(video: TubeVideo) {
        if (playing?.id != video.id && state.queue.none { it.id == video.id }) {
            state.queue.add(video)
            state.notice = "Video agregado a la cola."
        }
    }
    fun copy(video: TubeVideo) {
        state.notice = try {
            Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(video.watchUrl), null)
            "Enlace copiado."
        } catch (_: IllegalStateException) {
            "No se pudo copiar el enlace."
        }
    }

    LaunchedEffect(tab, query, category, channel?.channelUrl, reload) {
        visibleCount = TUBE_PAGE_SIZE
        grid.scrollToItem(0)
    }
    val activeSubscriptionFeed = subscriptionFeed.takeIf { tab == "Suscripciones" }
    LaunchedEffect(tab, query, category, channel?.channelUrl, reload, libraryRevision, activeSubscriptionFeed) {
        loading = true
        error = null
        try {
            videos = if (tab == "Suscripciones") activeSubscriptionFeed.orEmpty()
                else withContext(Dispatchers.IO) { tubeFeed(tab, query, category, channel, library) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            videos = emptyList()
            error = "No se pudo cargar el contenido. Revisá la conexión o volvé a intentar."
        } finally {
            loading = false
        }
    }

    val video = playing
    if (video != null) {
        key(video.id, playback) {
            val watchScope = rememberCoroutineScope()
            var details by remember { mutableStateOf<TubeVideoDetails?>(null) }
            var related by remember { mutableStateOf(emptyList<TubeVideo>()) }
            var relatedLoading by remember { mutableStateOf(false) }
            var relatedFailed by remember { mutableStateOf(false) }
            var segments by remember { mutableStateOf(emptyList<com.marco.nuvox.data.SponsorSegment>()) }
            var theaterMode by remember { mutableStateOf(false) }
            var sideTab by remember { mutableStateOf(TubeSideTab.ALL) }
            val isShort = tab == "Shorts" || video.isShortForm
            var autoNextEnabled by remember { mutableStateOf(isShort || state.queue.isNotEmpty()) }
            LaunchedEffect(state.queue.size) {
                if (state.queue.isNotEmpty()) autoNextEnabled = true
            }
            LaunchedEffect(video.id) { segments = DesktopSponsorBlock.segments(video.id) }
            LaunchedEffect(video.id) {
                if (!video.id.startsWith("local:")) {
                    relatedLoading = true
                    relatedFailed = false
                    try {
                        val loaded = runInterruptible(Dispatchers.IO) { YouTubeSearchApi.videoDetails(video.id) }
                        details = loaded
                        related = loaded.related
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        relatedFailed = true
                    } finally {
                        relatedLoading = false
                    }
                }
            }
            val commentsState = rememberTubeCommentsState(video.id, watchScope)
            val index = videos.indexOfFirst { it.id == video.id }
            val previous = videos.getOrNull(index - 1)?.let { { play(it) } }
            val upcoming = state.queue.firstOrNull() ?: videos.getOrNull(index + 1)?.takeIf { index >= 0 }
                ?: if (isShort) related.firstOrNull { it.isShortForm } ?: related.firstOrNull() else related.firstOrNull()
            val next = upcoming?.let { { play(it) } }
            val miniPrevious by rememberUpdatedState(previous)
            val miniNext by rememberUpdatedState(next)
            val miniPlayback = remember(video, playback, previous != null, next != null) {
                TubeMiniPlayback(
                    video,
                    playback,
                    if (previous != null) ({ miniPrevious?.invoke() }) else null,
                    if (next != null) ({ miniNext?.invoke() }) else null
                )
            }
            SideEffect { state.miniPlayback = miniPlayback }
            DisposableEffect(playback) {
                onDispose {
                    if (state.miniPlayback?.playback === playback) state.miniPlayback = null
                }
            }
            val onStarted: () -> Unit = {
                if (!video.id.startsWith("local:")) state.editHistory { library.recordHistory(video) }
            }
            val isLiveVideo = !video.isDownloaded && (video.isLiveStream || details?.isLive == true || playback.isLive)
            val switchToAudio: () -> Unit = {
                val position = if (isLiveVideo) 0L else playback.position
                val request = podcastRequest
                leaveVideo()
                if (request != null) request.onAudio(position) else onAudio(video, position, podcastPlayback && !isLiveVideo)
            }
            val isLocal = video.id.startsWith("local:")
            val audioAction: @Composable RowScope.() -> Unit = {
                if (!isLocal) WatchAction(Icons.Filled.Headphones, "Solo audio", action = switchToAudio)
            }
            val resolvedChannel = details?.channel?.takeIf { it.isNotBlank() } ?: video.channel
            val resolvedChannelUrl = details?.channelUrl?.takeIf { it.isNotBlank() } ?: video.channelUrl
            val resolvedAvatar = details?.channelAvatar?.takeIf { it.isNotBlank() } ?: video.channelAvatar
            val resolvedViews = details?.views?.takeIf { it.isNotBlank() } ?: video.views
            val resolvedPublished = details?.published?.takeIf { it.isNotBlank() } ?: video.published
            val resolvedDescription = details?.description?.takeIf { it.isNotBlank() } ?: video.description
            val subscriberCount = details?.subscriberCount.orEmpty()
            val likeCount = details?.likeCount.orEmpty()
            val channelVideo = remember(video, resolvedChannel, resolvedChannelUrl, resolvedAvatar) {
                video.copy(channel = resolvedChannel, channelUrl = resolvedChannelUrl, channelAvatar = resolvedAvatar)
            }
            val liked = remember(video.id, state.libraryRevision) { library.isLiked(video.id) }
            val subscribed = remember(resolvedChannelUrl, resolvedChannel, state.libraryRevision) {
                library.isSubscribed(resolvedChannelUrl, resolvedChannel)
            }
            val canDownloadVideo = !isLocal && !video.isDownloaded && video.id !in state.pending
            val toggleTheater = {
                theaterMode = nextTheaterMode(theaterMode, isShort = isShort, isFullScreen = isFullScreen)
            }
            val sideTabItems = remember(related, sideTab, resolvedChannel, resolvedChannelUrl) {
                filterRelatedVideos(related, sideTab, resolvedChannel, resolvedChannelUrl)
            }
            val sideMenuActionsFor: (TubeVideo) -> List<ContextMenuItem> = { target ->
                val targetOffline = library.downloads().any { it.id == target.id && it.isDownloaded }
                val targetSaved = target.id in savedIds
                val inQueue = state.queue.any { it.id == target.id }
                buildList {
                    add(ContextMenuItem(if (inQueue) "Quitar de la cola" else "Agregar a la cola") {
                        if (inQueue) state.queue.remove(target) else enqueue(target)
                    })
                    add(ContextMenuItem(if (targetSaved) "Quitar de Ver más tarde" else "Ver más tarde") {
                        watchLater(target)
                    })
                    add(ContextMenuItem("Escuchar solo audio") {
                        listen(target, false)
                    })
                    if (!targetOffline && target.id !in state.pending) {
                        add(ContextMenuItem("Descargar video") { state.download(target) })
                    }
                }
            }
            val seekToPosition: (Long) -> Unit = { positionMs ->
                playback.seek?.invoke(positionMs)
            }
            val openRichLink: (TubeTextToken.Link) -> Unit = { link ->
                watchScope.launch(Dispatchers.IO) {
                    val opened = openExternalUrl(link.url)
                    if (!opened) {
                        withContext(Dispatchers.Main) {
                            state.notice = "No se pudo abrir el enlace en el navegador."
                        }
                    }
                }
            }
            val watchInfoContent: @Composable () -> Unit = {
                TubeWatchInfoSection(
                    title = video.title,
                    channel = resolvedChannel,
                    channelAvatar = resolvedAvatar,
                    subscriberCount = subscriberCount,
                    subscribed = subscribed,
                    canSubscribe = !isLocal,
                    onOpenChannel = { if (!isLocal) openChannel(channelVideo) },
                    onToggleSubscribe = { state.editLibrary { library.toggleSubscription(channelVideo) } },
                    isLocal = isLocal,
                    liked = liked,
                    likeCount = likeCount,
                    onToggleLike = { like(video) },
                    onAudio = switchToAudio,
                    canDownload = canDownloadVideo,
                    downloading = video.id in state.pending,
                    downloaded = video.isDownloaded,
                    onDownload = { state.download(video) },
                    onCopyLink = { copy(video) },
                    views = resolvedViews,
                    published = resolvedPublished,
                    description = resolvedDescription,
                    onSeekTo = seekToPosition,
                    onOpenLink = openRichLink
                )
            }
            val sidePanelContent: @Composable (Boolean, Modifier) -> Unit = { scrollable, panelModifier ->
                TubeWatchSidePanel(
                    channelName = resolvedChannel,
                    selectedTab = sideTab,
                    onSelectTab = { sideTab = it },
                    queue = state.queue,
                    upcoming = upcoming,
                    related = sideTabItems,
                    loading = relatedLoading,
                    failed = relatedFailed,
                    commentsState = commentsState,
                    isLocal = isLocal,
                    scrollable = scrollable,
                    onSelectVideo = { play(it) },
                    onRemoveQueue = { state.queue.remove(it) },
                    onQueue = ::enqueue,
                    actionsFor = sideMenuActionsFor,
                    onSeekTo = seekToPosition,
                    onOpenLink = openRichLink,
                    modifier = panelModifier
                )
            }

            TubeWatchLayout(
                fullScreen = isFullScreen,
                theaterMode = theaterMode,
                isShort = isShort,
                topBar = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(::leaveVideo) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Volver")
                        }
                        Spacer(Modifier.weight(1f))
                        TubeNotice(state)
                    }
                },
                player = { playerModifier, stageHeight ->
                    TubePlaybackView(
                        video = video,
                        playback = playback,
                        previous = previous,
                        next = next,
                        autoNext = autoNextEnabled,
                        onStarted = onStarted,
                        owner = owner,
                        modifier = playerModifier,
                        segments = segments,
                        isFullScreen = isFullScreen,
                        onFullScreen = fullScreenChanged,
                        isShort = isShort,
                        isLiveVideo = isLiveVideo,
                        theaterMode = theaterMode,
                        onToggleTheater = if (isShort) null else toggleTheater,
                        onAutoNextChange = { autoNextEnabled = it },
                        onMiniPlayer = onMiniPlayer,
                        showMetadata = isShort,
                        stageHeight = stageHeight
                    ) {
                        if (isShort) {
                            audioAction()
                            if (!isLocal) {
                                val icon = if (liked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder
                                WatchAction(icon, if (liked) "Quitar Me gusta" else "Me gusta", selected = liked) { like(video) }
                                WatchAction(Icons.Filled.Download, "Descargar", canDownloadVideo) { state.download(video) }
                                WatchAction(Icons.Filled.Share, "Copiar enlace") { copy(video) }
                            }
                        }
                    }
                },
                watchInfo = watchInfoContent,
                comments = {
                    if (!isLocal) {
                        TubeCommentsSection(
                            commentsState,
                            scrollable = false,
                            onSeekTo = seekToPosition,
                            onOpenLink = openRichLink
                        )
                    }
                },
                sidePanel = sidePanelContent
            )
        }
        return
    }

val colors = MaterialTheme.colorScheme
val inLibrary = tab in tubeLibraryTabs
val onChannel: (TubeSubscription) -> Unit = { sub ->
    openChannel(TubeVideo("", "", sub.channel, "", channelUrl = sub.channelUrl))
}
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(if (sidebarOpen) 24.dp else 16.dp)) {
        TubeSidebar(
            tab, sidebarOpen, subscriptions, recentUploads, channel,
            interaction = sidebarInteraction,
            onToggle = sidebar::toggle,
            onSelect = { navigate(if (it == "Biblioteca") libraryTab else it) },
            onChannel = onChannel
        )
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (inLibrary) {
                TubeHeading("Biblioteca")
                TubeChips(tubeLibraryTabs, tab) {
                    libraryTab = it
                    navigate(it)
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    TubeHeading(if (tab == "Canal") channel?.channel.orEmpty() else tab)
                    if (tab == "Shorts") {
                        FilledTonalIconButton(onClick = { reload++ }, enabled = !loading) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Recargar Shorts")
                        }
                    }
                }
            }
            if (tab == "Inicio") {
                TubeChips(
                    listOf("Todo", "Música", "Novedades", "En directo", "Videojuegos", "Infantil", "Programación", "Podcasts"),
                    category
                ) { category = it }
            }
            if (tab == "Descargas") OutlinedButton(onClick = {
                val picker = java.awt.FileDialog(owner as? java.awt.Frame, "Abrir audio o video de la PC", java.awt.FileDialog.LOAD)
                val file = try { picker.isVisible = true; picker.files.firstOrNull() } finally { picker.dispose() }
                if (file != null && file.isFile) play(TubeVideo("local:" + file.absolutePath, file.name, "Archivo local", "", localPath = file.absolutePath))
            }) { Text("Abrir archivo de la PC") }
            TubeNotice(state)
            if (state.pending.isNotEmpty()) Text("Descargas en curso: ${state.pending.size}")
            if (tab == "Historial" && videos.isNotEmpty()) TextButton(onClick = {
                state.editHistory { library.clearHistory() }
            }) { Text("Borrar historial") }
            when {
                loading || (tab == "Suscripciones" && activeSubscriptionFeed == null) -> CircularProgressIndicator()
                error != null -> { Text(error.orEmpty()); TextButton(onClick = { reload++ }) { Text("Reintentar") } }
                else -> BoxWithConstraints(Modifier.fillMaxSize()) {
                    val isShortsTab = tab == "Shorts"
                    val columns = if (isShortsTab) {
                        shortsGridColumns(maxWidth)
                    } else {
                        ((maxWidth + 20.dp) / 244.dp).toInt().coerceIn(1, 4)
                    }
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(columns), state = grid,
                        contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(if (isShortsTab) 16.dp else 20.dp),
                        verticalArrangement = Arrangement.spacedBy(if (isShortsTab) 22.dp else 24.dp)
                    ) {
                        if (subscriptions.isNotEmpty() && (tab == "Suscripciones" || tab == "Inicio" && category == "Todo")) {
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                TubeChannelShelf(subscriptions, onChannel)
                            }
                        }
                        if (videos.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                            Text(when (tab) {
                                "Suscripciones" -> if (subscriptions.isEmpty()) "Seguí un canal desde el menú de un video para ver sus novedades."
                                    else "No hay videos disponibles de tus suscripciones."
                                "Descargas" -> "Los videos que descargues aparecerán acá."
                                "Historial" -> "Los videos que reproduzcas aparecerán acá."
                                "Me gusta" -> "Marcá videos con Me gusta para guardarlos acá."
                                "Ver más tarde" -> "Guardá videos desde el marcador de cada tarjeta."
                                else -> "No se encontraron videos."
                            }, color = colors.onSurfaceVariant)
                        }
                        items(videos.take(visibleCount), key = { if (isShortsTab) "short:${it.id}" else it.id }) { item ->
                            val offline = remember(item.id, state.revision) { library.downloads().any { it.id == item.id && it.isDownloaded } }
                            val savedForLater = item.id in savedIds
                            val listen = {
                                listen(item, tab == "Inicio" && category == "Podcasts")
                            }
                            val download = { state.download(item) }
                            val canDownload = !offline && item.id !in state.pending
                            val laterLabel = if (savedForLater) "Quitar de Ver más tarde" else "Ver más tarde"
                            val availableActions = buildList {
                                add(ContextMenuItem("Reproducir") { play(item) })
                                add(ContextMenuItem(laterLabel) { watchLater(item) })
                                add(ContextMenuItem("Escuchar solo audio", listen))
                                add(ContextMenuItem("Agregar a la cola") { enqueue(item) })
                                add(ContextMenuItem(if (library.isLiked(item.id)) "Quitar Me gusta" else "Me gusta") { like(item) })
                                if (canDownload) add(ContextMenuItem("Descargar video", download))
                                add(ContextMenuItem("Ir al canal") { openChannel(item) })
                                add(ContextMenuItem("Copiar enlace") { copy(item) })
                                add(ContextMenuItem(if (library.isSubscribed(item.channelUrl, item.channel)) "Dejar de seguir" else "Seguir canal") {
                                    state.editLibrary { library.toggleSubscription(item) }
                                })
                                add(ContextMenuItem("Descargar audio") { onDownloadAudio(item) })
                                if (offline || tab == "Descargas") add(ContextMenuItem("Borrar descarga de video") { state.delete(item) })
                            }
                            if (isShortsTab) {
                                TubeShortCard(item, availableActions, onPlay = { play(item) }, onChannel = { openChannel(item) }) {
                                    TubeQuickAction(if (savedForLater) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder, laterLabel, compact = true) {
                                        watchLater(item)
                                    }
                                    TubeQuickAction(Icons.Filled.Headphones, "Reproducir solo audio", compact = true, action = listen)
                                    if (canDownload) TubeQuickAction(Icons.Filled.Download, "Descargar video", compact = true, action = download)
                                }
                            } else {
                                TubeCard(item, availableActions, onPlay = { play(item) }, onChannel = { openChannel(item) }) {
                                    TubeQuickAction(if (savedForLater) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder, laterLabel) {
                                        watchLater(item)
                                    }
                                    TubeQuickAction(Icons.Filled.Headphones, "Reproducir solo audio", action = listen)
                                    if (canDownload) TubeQuickAction(Icons.Filled.Download, "Descargar video", action = download)
                                }
                            }
                        }
                        if (visibleCount < videos.size) item(span = { GridItemSpan(maxLineSpan) }) {
                            Box(Modifier.fillMaxWidth().padding(8.dp), contentAlignment = Alignment.Center) {
                                OutlinedButton({ visibleCount += TUBE_PAGE_SIZE }) { Text("Cargar más") }
                            }
                        }
                    }
                }
            }
        }
    }
}

private val tubeDestinations = listOf(
    "Inicio" to Icons.Filled.Home,
    "Shorts" to Icons.Filled.Bolt,
    "Suscripciones" to Icons.Filled.Subscriptions,
    "Biblioteca" to Icons.Filled.VideoLibrary
)
private val tubeLibraryTabs = listOf("Ver más tarde", "Me gusta", "Historial", "Descargas")

@Composable
private fun TubeHeading(title: String, modifier: Modifier = Modifier) {
    Text(title, modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun TubeChips(labels: List<String>, selected: String, onSelect: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        labels.forEach { label ->
            FilterChip(
                selected = label == selected, onClick = { onSelect(label) }, label = { Text(label) },
                shape = CircleShape, border = null,
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = colors.surfaceContainer,
                    selectedContainerColor = colors.primaryContainer,
                    selectedLabelColor = colors.primary
                )
            )
        }
    }
}

@Composable
private fun TubeChannelShelf(subscriptions: List<TubeSubscription>, onChannel: (TubeSubscription) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Tus canales", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            items(subscriptions) { subscription ->
                Column(
                    Modifier.width(96.dp).clip(RoundedCornerShape(12.dp))
                        .clickable { onChannel(subscription) }.padding(vertical = 6.dp, horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AccountAvatar(subscription.avatar, subscription.channel.firstOrNull()?.uppercase(), Modifier.size(56.dp))
                    Text(subscription.channel, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
private fun TubeSidebar(
    tab: String,
    expanded: Boolean,
    subscriptions: List<TubeSubscription>,
    recentUploads: List<TubeVideo>,
    channel: TubeVideo?,
    interaction: MutableInteractionSource,
    onToggle: () -> Unit,
    onSelect: (String) -> Unit,
    onChannel: (TubeSubscription) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    LazyColumn(
        Modifier.width(if (expanded) 160.dp else 44.dp).fillMaxHeight()
            .hoverable(interaction)
            .background(lerp(colors.surfaceContainerLow, colors.surface, .55f), RoundedCornerShape(12.dp)),
        contentPadding = PaddingValues(horizontal = if (expanded) 6.dp else 2.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        item {
            IconButton(onToggle, Modifier.size(40.dp)) {
                Icon(Icons.Filled.Menu, if (expanded) "Contraer navegación de Tube" else "Expandir navegación de Tube",
                    Modifier.size(20.dp), tint = colors.onSurfaceVariant)
            }
        }
        items(tubeDestinations) { (label, icon) ->
            val selected = tab == label || (label == "Biblioteca" && tab in tubeLibraryTabs)
            val contentColor = if (selected) colors.primary else colors.onSurfaceVariant
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                    .background(if (selected) colors.surfaceContainer else Color.Transparent)
                    .selectable(selected, role = Role.Tab, onClick = { onSelect(label) })
                    .heightIn(min = 42.dp).padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(icon, if (expanded) null else label, Modifier.size(20.dp), tint = contentColor)
                if (expanded) Text(label, style = MaterialTheme.typography.labelLarge, color = contentColor)
            }
        }
        if (expanded && subscriptions.isNotEmpty()) {
            item {
                Text("Tus canales", Modifier.padding(start = 10.dp, top = 18.dp, bottom = 6.dp)
                    .semantics { heading() }, color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
            }
            items(subscriptions) { subscription ->
                val recent = recentUploads.any(subscription::matches)
                val selected = tab == "Canal" && channel?.let(subscription::matches) == true
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                        .selectable(selected, onClick = { onChannel(subscription) })
                        .heightIn(min = 38.dp).padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AccountAvatar(subscription.avatar, subscription.channel.firstOrNull()?.uppercase(), Modifier.size(24.dp))
                    Text(subscription.channel, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = if (selected) colors.primary else colors.onSurfaceVariant,
                        style = MaterialTheme.typography.labelMedium)
                    if (recent) Icon(Icons.Filled.FiberManualRecord, "Publicó en las últimas 24 horas",
                        Modifier.size(8.dp), tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
private fun TubeNotice(state: DesktopTubeState) {
    state.notice?.let { message ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(message, style = MaterialTheme.typography.bodySmall)
            IconButton({ state.notice = null }) { Icon(Icons.Filled.Close, "Cerrar aviso") }
        }
    }
}

internal fun shortsGridColumns(maxWidth: Dp): Int =
    ((maxWidth + 16.dp) / 184.dp).toInt().coerceIn(5, 6)

@Composable
private fun TubeShortCard(
    video: TubeVideo,
    actions: List<ContextMenuItem>,
    onPlay: () -> Unit,
    onChannel: () -> Unit,
    quickActions: @Composable RowScope.() -> Unit
) {
    var menu by remember { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    var focused by remember { mutableStateOf(false) }
    val showActions = hovered || focused || menu
    val shape = RoundedCornerShape(14.dp)
    val colors = MaterialTheme.colorScheme
    ContextMenuArea(items = { actions }) {
        Column(Modifier.hoverable(interaction).onFocusChanged { focused = it.hasFocus }.focusGroup()) {
            Box(
                Modifier.fillMaxWidth().aspectRatio(9f / 16f).clip(shape)
                    .background(colors.surfaceVariant).clickable(onClick = onPlay)
            ) {
                RemoteImage(video.thumbnail, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                Box(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.36f)
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.56f))))
                )
                if (showActions) Row(
                    Modifier.align(Alignment.TopEnd).padding(6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    content = quickActions
                )
                if (video.isShortForm) {
                    ShortsBadge(Modifier.align(Alignment.BottomStart).padding(8.dp))
                }
                val durationBadge = video.durationText.ifBlank { formatDurationSeconds(video.durationSeconds) }
                if (durationBadge.isNotBlank()) {
                    Text(
                        durationBadge,
                        Modifier.align(Alignment.BottomEnd).padding(8.dp)
                            .clip(RoundedCornerShape(6.dp)).background(Color.Black.copy(alpha = .72f))
                            .padding(horizontal = 5.dp, vertical = 2.dp),
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        video.title,
                        Modifier.clickable(onClick = onPlay),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        Modifier.padding(top = 2.dp).clickable(onClick = onChannel),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        if (video.channelAvatar.isNotBlank()) {
                            AccountAvatar(
                                video.channelAvatar,
                                video.channel.firstOrNull()?.uppercase(),
                                Modifier.size(16.dp).clip(CircleShape)
                            )
                        }
                        Text(
                            video.channel,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = colors.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    val viewsText = video.views.ifBlank { video.published }
                    if (viewsText.isNotBlank()) {
                        Text(
                            viewsText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = colors.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
                Box(Modifier.size(28.dp)) {
                    if (showActions) {
                        IconButton({ menu = true }, Modifier.fillMaxSize()) {
                            Icon(Icons.Filled.MoreVert, "Más acciones", Modifier.size(16.dp))
                        }
                        DropdownMenu(menu, { menu = false }) {
                            actions.forEach { action ->
                                DropdownMenuItem({ Text(action.label) }, { menu = false; action.onClick() })
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShortsBadge(modifier: Modifier = Modifier) {
    Row(
        modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Color.Black.copy(alpha = 0.72f))
            .padding(horizontal = 6.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(Icons.Filled.Bolt, null, Modifier.size(12.dp), tint = MaterialTheme.colorScheme.primary)
        Text("Shorts", color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun TubeCard(
    video: TubeVideo,
    actions: List<ContextMenuItem>,
    onPlay: () -> Unit,
    onChannel: () -> Unit,
    quickActions: @Composable RowScope.() -> Unit
) {
    var menu by remember { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    var focused by remember { mutableStateOf(false) }
    val showActions = hovered || focused || menu
    val shape = RoundedCornerShape(12.dp)
    ContextMenuArea(items = { actions }) {
        Column(Modifier.hoverable(interaction).onFocusChanged { focused = it.hasFocus }.focusGroup()) {
            Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(shape)
                .background(MaterialTheme.colorScheme.surfaceVariant).clickable(onClick = onPlay)) {
                RemoteImage(video.thumbnail, Modifier.fillMaxSize())
                if (showActions) Row(
                    Modifier.align(Alignment.TopEnd).padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp), content = quickActions
                )
                if (video.isShortForm) {
                    ShortsBadge(Modifier.align(Alignment.BottomStart).padding(6.dp))
                }
                val badge = if (video.isLiveStream) "EN VIVO" else video.durationText.ifBlank { formatDurationSeconds(video.durationSeconds) }
                val badgeBg = if (video.isLiveStream) Color(0xFFD32F2F) else Color.Black.copy(alpha = .72f)
                if (badge.isNotBlank()) Text(badge, Modifier.align(Alignment.BottomEnd).padding(6.dp)
                    .clip(RoundedCornerShape(4.dp)).background(badgeBg).padding(horizontal = 5.dp, vertical = 2.dp),
                    color = Color.White, style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (video.isLiveStream) FontWeight.Bold else FontWeight.Normal)
            }
            Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.Top) {
                if (video.channelAvatar.isNotBlank()) {
                    AccountAvatar(video.channelAvatar, video.channel.firstOrNull()?.uppercase(),
                        Modifier.padding(end = 8.dp).size(26.dp).clip(CircleShape).clickable(onClick = onChannel))
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(video.title, Modifier.clickable(onClick = onPlay), maxLines = 2, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(video.channel, Modifier.clickable(onClick = onChannel), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    val details = listOf(video.views, video.published).filter(String::isNotBlank).joinToString(" • ")
                    if (details.isNotBlank()) Text(details, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
                Box(Modifier.size(32.dp)) {
                    if (showActions) {
                        IconButton({ menu = true }, Modifier.fillMaxSize()) {
                            Icon(Icons.Filled.MoreVert, "Más acciones", Modifier.size(18.dp))
                        }
                        DropdownMenu(menu, { menu = false }) {
                            actions.forEach { action ->
                                DropdownMenuItem({ Text(action.label) }, { menu = false; action.onClick() })
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TubeQuickAction(icon: ImageVector, label: String, compact: Boolean = false, action: () -> Unit) {
    val size = if (compact) 30.dp else 36.dp
    val iconSize = if (compact) 16.dp else 18.dp
    IconButton(
        action,
        Modifier.size(size).clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.84f))
            .border(1.dp, Color.White.copy(alpha = 0.20f), CircleShape)
    ) {
        Icon(icon, label, Modifier.size(iconSize), tint = Color.White)
    }
}

@Composable
private fun WatchAction(icon: ImageVector, label: String, enabled: Boolean = true, selected: Boolean = false, action: () -> Unit) {
    TextButton(action, enabled = enabled) {
        Icon(icon, null, Modifier.size(17.dp), tint = if (selected) MaterialTheme.colorScheme.tertiary else LocalContentColor.current)
        Spacer(Modifier.width(4.dp))
        Text(label)
    }
}

internal enum class TubeSideTab(val label: String) {
    ALL("Todos"),
    CHANNEL("Del canal"),
    RELATED("Relacionados"),
    COMMENTS("Comentarios")
}

internal fun filterRelatedVideos(
    related: List<TubeVideo>,
    tab: TubeSideTab,
    channelName: String,
    channelUrl: String
): List<TubeVideo> = when (tab) {
    TubeSideTab.ALL, TubeSideTab.RELATED -> related
    TubeSideTab.CHANNEL -> {
        val normalizedUrl = channelUrl.trim().trimEnd('/')
        val normalizedName = channelName.trim()
        related.filter { candidate ->
            val candidateUrl = candidate.channelUrl.trim().trimEnd('/')
            when {
                normalizedUrl.isNotBlank() && candidateUrl.isNotBlank() ->
                    candidateUrl.equals(normalizedUrl, ignoreCase = true)
                normalizedName.isNotBlank() ->
                    candidate.channel.trim().equals(normalizedName, ignoreCase = true)
                else -> false
            }
        }
    }
    TubeSideTab.COMMENTS -> emptyList()
}

internal fun shouldCollapseDescription(description: String): Boolean =
    description.isNotBlank() && (description.lines().size > 3 || description.length > 180)

internal data class DescriptionTimestamp(
    val range: IntRange,
    val label: String,
    val positionMs: Long
)

internal sealed interface TubeTextToken {
    val range: IntRange
    val displayText: String

    data class Timestamp(
        override val range: IntRange,
        override val displayText: String,
        val positionMs: Long
    ) : TubeTextToken

    data class Link(
        override val range: IntRange,
        override val displayText: String,
        val url: String,
        val youtubeVideoId: String? = null
    ) : TubeTextToken
}

private val descriptionTimestampRegex = Regex("(?<!\\d)(\\d{1,2}):(\\d{2})(?::(\\d{2}))?(?!\\d)")
private val clickableUrlRegex = Regex("""(?i)(?<![\w/.@])((?:https?://|www\.)[^\s<>"']+)""")
private val youtubeVideoIdPattern = Regex("^[A-Za-z0-9_-]{11}$")

internal fun parseDescriptionTimestamps(description: String): List<DescriptionTimestamp> {
    if (description.isBlank()) return emptyList()
    return buildList {
        for (match in descriptionTimestampRegex.findAll(description)) {
            val first = match.groupValues[1].toLongOrNull() ?: continue
            val second = match.groupValues[2].toLongOrNull() ?: continue
            val third = match.groupValues[3].takeIf { it.isNotEmpty() }?.toLongOrNull()
            val totalSeconds = if (third != null) {
                if (second >= 60L || third >= 60L) continue
                first * 3_600L + second * 60L + third
            } else {
                if (second >= 60L) continue
                first * 60L + second
            }
            add(
                DescriptionTimestamp(
                    range = match.range,
                    label = match.value,
                    positionMs = totalSeconds * 1_000L
                )
            )
        }
    }
}

internal fun normalizeClickableUrl(raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.isBlank()) return null
    val startsWithWww = trimmed.startsWith("www.", ignoreCase = true)
    val candidate = if (startsWithWww) "https://$trimmed" else trimmed
    val uri = runCatching { URI(candidate) }.getOrNull() ?: return null
    val scheme = uri.scheme?.lowercase() ?: return null
    if (scheme != "http" && scheme != "https") return null
    val host = uri.host?.trim().orEmpty()
    if (host.isBlank()) return null
    if (startsWithWww && host.removePrefix("www.").none { it == '.' }) return null
    return candidate
}

internal fun extractYouTubeVideoId(url: String): String? {
    val normalized = normalizeClickableUrl(url) ?: return null
    val uri = runCatching { URI(normalized) }.getOrNull() ?: return null
    val host = uri.host?.lowercase()
        ?.removePrefix("www.")
        ?.removePrefix("m.")
        ?.removePrefix("music.")
        ?: return null
    return when (host) {
        "youtu.be" -> uri.path.orEmpty().trim('/').substringBefore('/').takeIf { youtubeVideoIdPattern.matches(it) }
        "youtube.com" -> {
            val path = uri.path.orEmpty()
            when {
                path == "/watch" -> uri.rawQuery.orEmpty()
                    .split('&')
                    .firstOrNull { it.startsWith("v=") }
                    ?.substringAfter("v=")
                    ?.substringBefore('#')
                    ?.takeIf { youtubeVideoIdPattern.matches(it) }
                path.startsWith("/shorts/") -> path.removePrefix("/shorts/").substringBefore('/').takeIf { youtubeVideoIdPattern.matches(it) }
                path.startsWith("/live/") -> path.removePrefix("/live/").substringBefore('/').takeIf { youtubeVideoIdPattern.matches(it) }
                path.startsWith("/embed/") -> path.removePrefix("/embed/").substringBefore('/').takeIf { youtubeVideoIdPattern.matches(it) }
                else -> null
            }
        }
        else -> null
    }
}

internal fun parseClickableUrls(text: String): List<TubeTextToken.Link> {
    if (text.isBlank()) return emptyList()
    return buildList {
        for (match in clickableUrlRegex.findAll(text)) {
            val start = match.range.first
            var endExclusive = match.range.last + 1
            while (endExclusive > start) {
                val ch = text[endExclusive - 1]
                val current = text.substring(start, endExclusive)
                val shouldTrim = when (ch) {
                    '.', ',', ';', ':', '!', '?', '"', '\'', '<', '>' -> true
                    ')' -> current.count { it == ')' } > current.count { it == '(' }
                    ']' -> current.count { it == ']' } > current.count { it == '[' }
                    '}' -> current.count { it == '}' } > current.count { it == '{' }
                    else -> false
                }
                if (shouldTrim) endExclusive-- else break
            }
            if (endExclusive <= start) continue
            val raw = text.substring(start, endExclusive)
            val normalized = normalizeClickableUrl(raw) ?: continue
            add(
                TubeTextToken.Link(
                    range = start until endExclusive,
                    displayText = raw,
                    url = normalized,
                    youtubeVideoId = extractYouTubeVideoId(normalized)
                )
            )
        }
    }
}

internal fun parseTubeRichTextTokens(text: String): List<TubeTextToken> {
    if (text.isBlank()) return emptyList()
    val links = parseClickableUrls(text)
    val timestamps = parseDescriptionTimestamps(text)
        .filter { ts -> links.none { link -> ts.range.first <= link.range.last && link.range.first <= ts.range.last } }
        .map { TubeTextToken.Timestamp(it.range, it.label, it.positionMs) }
    return (links + timestamps).sortedBy { it.range.first }
}

internal fun openExternalUrl(rawUrl: String): Boolean {
    val normalized = normalizeClickableUrl(rawUrl) ?: return false
    val uri = runCatching { URI(normalized) }.getOrNull() ?: return false
    return runCatching {
        if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
            Desktop.getDesktop().browse(uri)
            true
        } else {
            false
        }
    }.getOrElse { false }
}

internal fun commentAuthorInitial(author: String): String {
    val cleaned = author.trim().trimStart('@').trim()
    val ch = cleaned.firstOrNull { it.isLetterOrDigit() } ?: cleaned.firstOrNull()
    return ch?.uppercase() ?: "?"
}

internal fun normalizeAvatarUrl(url: String): String {
    val trimmed = url.trim()
    return when {
        trimmed.startsWith("//") -> "https:$trimmed"
        else -> trimmed
    }
}

private val commentAvatarPalette = listOf(
    Color(0xFF2E5A4F) to Color(0xFFA7F3D0),
    Color(0xFF314A73) to Color(0xFFBFDBFE),
    Color(0xFF563B6E) to Color(0xFFE9D5FF),
    Color(0xFF6B4232) to Color(0xFFFED7AA),
    Color(0xFF5E3A4D) to Color(0xFFFBCFE8),
    Color(0xFF3E5634) to Color(0xFFD9F99D),
    Color(0xFF2F5360) to Color(0xFFA5F3FC),
    Color(0xFF5F4E2D) to Color(0xFFFEF08A)
)

@Composable
private fun TubeCommentAvatar(avatarUrl: String, author: String, size: Dp) {
    val normalized = remember(avatarUrl) { normalizeAvatarUrl(avatarUrl) }
    val initial = remember(author) { commentAuthorInitial(author) }
    val (bgColor, fgColor) = remember(author) {
        val hash = author.trim().lowercase().hashCode()
        val idx = ((hash % commentAvatarPalette.size) + commentAvatarPalette.size) % commentAvatarPalette.size
        commentAvatarPalette[idx]
    }
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(bgColor),
        contentAlignment = Alignment.Center
    ) {
        val bitmap = if (normalized.isNotBlank()) rememberRemoteImage(normalized) else null
        if (bitmap != null) {
            Image(bitmap, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Text(
                text = initial,
                color = fgColor,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

internal fun nextTheaterMode(current: Boolean, isShort: Boolean, isFullScreen: Boolean): Boolean =
    if (isShort || isFullScreen) false else !current

@Composable
internal fun TubeWatchLayout(
    fullScreen: Boolean,
    theaterMode: Boolean,
    isShort: Boolean,
    topBar: @Composable () -> Unit,
    player: @Composable (Modifier, Dp?) -> Unit,
    watchInfo: @Composable () -> Unit,
    comments: @Composable () -> Unit,
    sidePanel: @Composable (Boolean, Modifier) -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()
    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(if (fullScreen) 0.dp else 8.dp)
    ) {
        if (!fullScreen) {
            topBar()
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val wide = maxWidth >= 900.dp
            val isShortSplit = !fullScreen && isShort
            val isNormalWide = !fullScreen && !isShort && !theaterMode && wide
            val hasRightPanel = isShortSplit || isNormalWide
            val gap = if (isShortSplit) 16.dp else 20.dp
            val rightPanelWidth = when {
                isShortSplit -> (maxWidth * 0.30f).coerceIn(180.dp, 360.dp)
                isNormalWide -> (maxWidth * 0.30f).coerceIn(270.dp, 420.dp)
                else -> 0.dp
            }
            val primaryWidth = if (hasRightPanel) {
                (maxWidth - rightPanelWidth - gap).coerceAtLeast(1.dp)
            } else {
                maxWidth
            }
            val stageHeight: Dp? = when {
                fullScreen || isShort -> null
                theaterMode -> minOf(primaryWidth * 9f / 16f, (maxHeight * 0.72f).coerceAtLeast(300.dp))
                    .coerceAtLeast(240.dp)
                wide -> (primaryWidth * 9f / 16f).coerceIn(240.dp, 560.dp)
                else -> (primaryWidth * 9f / 16f).coerceIn(220.dp, 460.dp)
            }
            val scrollEnabled = !fullScreen && !isShort

            Row(
                Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(if (hasRightPanel) gap else 0.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .then(
                            if (scrollEnabled) {
                                Modifier
                                    .verticalScroll(scrollState)
                                    .padding(end = if (isNormalWide) 4.dp else 0.dp, bottom = 24.dp)
                            } else {
                                Modifier
                            }
                        ),
                    verticalArrangement = Arrangement.spacedBy(if (scrollEnabled) 16.dp else 0.dp)
                ) {
                    player(
                        if (fullScreen || isShort) Modifier.fillMaxSize() else Modifier.fillMaxWidth(),
                        stageHeight
                    )
                    if (!fullScreen && !isShort) {
                        if (theaterMode && wide) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(20.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(Modifier.weight(0.68f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                    watchInfo()
                                    comments()
                                }
                                sidePanel(false, Modifier.weight(0.32f).widthIn(min = 270.dp, max = 420.dp))
                            }
                        } else if (isNormalWide) {
                            watchInfo()
                            comments()
                        } else {
                            watchInfo()
                            sidePanel(false, Modifier.fillMaxWidth())
                            comments()
                        }
                    }
                }
                if (hasRightPanel) {
                    sidePanel(true, Modifier.width(rightPanelWidth).fillMaxHeight())
                }
            }
        }
    }
}

@Stable
private class TubeCommentsState(
    private val videoId: String,
    private val scope: CoroutineScope
) {
    var comments by mutableStateOf<List<TubeComment>>(emptyList())
    var totalCount by mutableIntStateOf(-1)
    var disabled by mutableStateOf(false)
    var hasMore by mutableStateOf(false)
    var loading by mutableStateOf(false)
    var errorMessage by mutableStateOf("")
    var page by mutableIntStateOf(0)
    var retry by mutableIntStateOf(0)
    val replies = mutableStateMapOf<String, List<TubeComment>>()
    val expandedReplies = mutableStateMapOf<String, Boolean>()
    val loadingReplies = mutableStateMapOf<String, Boolean>()

    fun toggleReplies(commentId: String) {
        val currentlyExpanded = expandedReplies[commentId] == true
        if (currentlyExpanded) {
            expandedReplies[commentId] = false
            return
        }
        expandedReplies[commentId] = true
        if (replies.containsKey(commentId) || loadingReplies[commentId] == true) return
        loadingReplies[commentId] = true
        scope.launch {
            try {
                val loaded = withContext(Dispatchers.IO) {
                    YouTubeCommentsApi.fetchReplies(videoId, commentId)
                }
                replies[commentId] = loaded
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                replies[commentId] = emptyList()
            } finally {
                loadingReplies[commentId] = false
            }
        }
    }
}

@Composable
private fun rememberTubeCommentsState(videoId: String, scope: CoroutineScope): TubeCommentsState {
    val state = remember(videoId) { TubeCommentsState(videoId, scope) }
    LaunchedEffect(videoId, state.page, state.retry) {
        if (videoId.startsWith("local:")) return@LaunchedEffect
        state.loading = true
        state.errorMessage = ""
        try {
            val data = withContext(Dispatchers.IO) {
                if (state.page == 0) YouTubeCommentsApi.fetchComments(videoId)
                else YouTubeCommentsApi.fetchMoreComments(videoId)
            }
            if (data != null) {
                state.comments = (state.comments + data.comments).distinctBy { it.id }
                if (data.totalCount >= 0) state.totalCount = data.totalCount
                state.disabled = data.disabled
                state.hasMore = data.hasMore
            } else {
                state.hasMore = false
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            state.errorMessage = "No se pudieron cargar los comentarios."
        } finally {
            state.loading = false
        }
    }
    return state
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TubeWatchInfoSection(
    title: String,
    channel: String,
    channelAvatar: String,
    subscriberCount: String,
    subscribed: Boolean,
    canSubscribe: Boolean,
    onOpenChannel: () -> Unit,
    onToggleSubscribe: () -> Unit,
    isLocal: Boolean,
    liked: Boolean,
    likeCount: String,
    onToggleLike: () -> Unit,
    onAudio: () -> Unit,
    canDownload: Boolean,
    downloading: Boolean,
    downloaded: Boolean,
    onDownload: () -> Unit,
    onCopyLink: () -> Unit,
    views: String,
    published: String,
    description: String,
    onSeekTo: ((Long) -> Unit)? = null,
    onOpenLink: ((TubeTextToken.Link) -> Unit)? = null
) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    Modifier
                        .weight(1f, fill = false)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(enabled = canSubscribe, onClick = onOpenChannel)
                        .padding(vertical = 2.dp, horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AccountAvatar(
                        channelAvatar,
                        channel.firstOrNull()?.uppercase(),
                        Modifier.size(40.dp).clip(CircleShape)
                    )
                    Column {
                        Text(
                            channel,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (subscriberCount.isNotBlank()) {
                            Text(
                                subscriberCount,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                if (canSubscribe) {
                    Button(
                        onClick = onToggleSubscribe,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        colors = if (subscribed) {
                            ButtonDefaults.filledTonalButtonColors(
                                containerColor = colors.surfaceContainerHigh,
                                contentColor = colors.onSurface
                            )
                        } else {
                            ButtonDefaults.buttonColors(
                                containerColor = colors.primary,
                                contentColor = colors.onPrimary
                            )
                        }
                    ) {
                        Text(
                            if (subscribed) "Suscripto" else "Suscribirse",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
            if (!isLocal) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val likeLabel = buildString {
                        append(if (liked) "Te gusta" else "Me gusta")
                        if (likeCount.isNotBlank()) append(" · $likeCount")
                    }
                    TubePillAction(
                        icon = if (liked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        label = likeLabel,
                        selected = liked,
                        onClick = onToggleLike
                    )
                    TubePillAction(Icons.Filled.Headphones, "Solo audio", onClick = onAudio)
                    val downloadLabel = when {
                        downloaded -> "Descargado"
                        downloading -> "Descargando…"
                        else -> "Descargar"
                    }
                    TubePillAction(
                        icon = if (downloaded) Icons.Filled.DownloadDone else Icons.Filled.Download,
                        label = downloadLabel,
                        enabled = canDownload,
                        selected = downloaded,
                        onClick = onDownload
                    )
                    TubePillAction(Icons.Filled.Share, "Copiar enlace", onClick = onCopyLink)
                }
            }
        }
        TubeDescriptionCard(
            views = views,
            published = published,
            description = description,
            onSeekTo = onSeekTo,
            onOpenLink = onOpenLink
        )
    }
}

@Composable
private fun TubePillAction(
    icon: ImageVector,
    label: String,
    enabled: Boolean = true,
    selected: Boolean = false,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = if (selected) colors.primaryContainer else colors.surfaceContainer,
        contentColor = if (selected) colors.primary else colors.onSurface,
        border = BorderStroke(
            1.dp,
            if (selected) colors.primary.copy(alpha = 0.45f) else colors.outlineVariant.copy(alpha = 0.45f)
        )
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, null, Modifier.size(16.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

@Composable
private fun TubeRichText(
    text: String,
    style: TextStyle,
    onSeekTo: ((Long) -> Unit)? = null,
    onOpenLink: ((TubeTextToken.Link) -> Unit)? = null,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val currentSeekTo by rememberUpdatedState(onSeekTo)
    val currentOpenLink by rememberUpdatedState(onOpenLink)
    val tokens = remember(text) { parseTubeRichTextTokens(text) }
    val annotated = remember(text, tokens, colors.primary, onSeekTo != null, onOpenLink != null) {
        buildAnnotatedString {
            append(text)
            val timestampStyles = TextLinkStyles(
                style = SpanStyle(color = colors.primary, fontWeight = FontWeight.SemiBold),
                hoveredStyle = SpanStyle(
                    color = colors.primary,
                    fontWeight = FontWeight.Bold,
                    textDecoration = TextDecoration.Underline
                )
            )
            val urlStyles = TextLinkStyles(
                style = SpanStyle(
                    color = colors.primary,
                    textDecoration = TextDecoration.Underline
                ),
                hoveredStyle = SpanStyle(
                    color = colors.primary,
                    fontWeight = FontWeight.SemiBold,
                    textDecoration = TextDecoration.Underline
                )
            )
            tokens.forEach { token ->
                when (token) {
                    is TubeTextToken.Timestamp -> if (onSeekTo != null) {
                        addLink(
                            LinkAnnotation.Clickable(
                                tag = "ts:${token.positionMs}",
                                styles = timestampStyles
                            ) {
                                currentSeekTo?.invoke(token.positionMs)
                            },
                            start = token.range.first,
                            end = token.range.last + 1
                        )
                    }
                    is TubeTextToken.Link -> if (onOpenLink != null) {
                        addLink(
                            LinkAnnotation.Clickable(
                                tag = "url:${token.url}",
                                styles = urlStyles
                            ) {
                                currentOpenLink?.invoke(token)
                            },
                            start = token.range.first,
                            end = token.range.last + 1
                        )
                    }
                }
            }
        }
    }
    var layoutResult by remember(text) { mutableStateOf<TextLayoutResult?>(null) }
    var hoveringLink by remember(text) { mutableStateOf(false) }

    Text(
        text = annotated,
        style = style,
        maxLines = maxLines,
        overflow = overflow,
        onTextLayout = { layoutResult = it },
        modifier = modifier
            .pointerHoverIcon(if (hoveringLink) PointerIcon.Hand else PointerIcon.Default)
            .pointerInput(annotated) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        when (event.type) {
                            PointerEventType.Move, PointerEventType.Enter -> {
                                val pos = event.changes.firstOrNull()?.position
                                val layout = layoutResult
                                hoveringLink = if (pos != null && layout != null && annotated.isNotEmpty()) {
                                    val line = layout.getLineForVerticalPosition(pos.y)
                                    val withinLine = line in 0 until layout.lineCount &&
                                        pos.x >= layout.getLineLeft(line) &&
                                        pos.x <= layout.getLineRight(line)
                                    if (withinLine) {
                                        val offset = layout.getOffsetForPosition(pos)
                                            .coerceIn(0, annotated.length - 1)
                                        annotated.getLinkAnnotations(offset, offset + 1).isNotEmpty()
                                    } else {
                                        false
                                    }
                                } else {
                                    false
                                }
                            }
                            PointerEventType.Exit -> hoveringLink = false
                            else -> Unit
                        }
                    }
                }
            }
    )
}

@Composable
private fun TubeDescriptionCard(
    views: String,
    published: String,
    description: String,
    onSeekTo: ((Long) -> Unit)? = null,
    onOpenLink: ((TubeTextToken.Link) -> Unit)? = null
) {
    val colors = MaterialTheme.colorScheme
    val meta = listOf(views, published).filter(String::isNotBlank).joinToString("  •  ")
    if (meta.isBlank() && description.isBlank()) return
    var expanded by remember(description) { mutableStateOf(false) }
    val collapsible = shouldCollapseDescription(description)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = colors.surfaceContainerLow,
        border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.38f))
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (meta.isNotBlank()) {
                Text(meta, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            }
            if (description.isNotBlank()) {
                TubeRichText(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium.copy(color = colors.onSurface.copy(alpha = 0.90f)),
                    onSeekTo = onSeekTo,
                    onOpenLink = onOpenLink,
                    maxLines = if (expanded) Int.MAX_VALUE else 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (collapsible) {
                Text(
                    if (expanded) "Mostrar menos" else "…más",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.primary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { expanded = !expanded }
                        .padding(vertical = 2.dp, horizontal = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun TubeCommentsSection(
    state: TubeCommentsState,
    scrollable: Boolean,
    onSeekTo: ((Long) -> Unit)? = null,
    onOpenLink: ((TubeTextToken.Link) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val countText = when {
        state.totalCount > 0 -> "${YouTubeSearchApi.formatCompactCount(state.totalCount.toLong())} comentarios"
        state.comments.isNotEmpty() -> "${state.comments.size} comentarios"
        else -> "Comentarios"
    }
    if (scrollable) {
        LazyColumn(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Text(countText, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            when {
                state.disabled -> item {
                    Text("Los comentarios están desactivados para este video.", color = colors.onSurfaceVariant)
                }
                state.loading && state.comments.isEmpty() -> item {
                    Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                    }
                }
                state.errorMessage.isNotBlank() && state.comments.isEmpty() -> item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(state.errorMessage, color = colors.error)
                        TextButton({ state.retry++ }) { Text("Reintentar") }
                    }
                }
                state.comments.isEmpty() -> item {
                    Text("Todavía no hay comentarios.", color = colors.onSurfaceVariant)
                }
                else -> {
                    items(state.comments, key = { it.id }) { comment ->
                        TubeCommentItem(
                            comment = comment,
                            state = state,
                            onSeekTo = onSeekTo,
                            onOpenLink = onOpenLink
                        )
                    }
                    if (state.loading) {
                        item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                    } else if (state.hasMore) {
                        item {
                            TextButton({ state.page++ }) { Text("Ver más comentarios") }
                        }
                    }
                }
            }
        }
    } else {
        Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(countText, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            when {
                state.disabled -> Text("Los comentarios están desactivados para este video.", color = colors.onSurfaceVariant)
                state.loading && state.comments.isEmpty() -> {
                    Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                    }
                }
                state.errorMessage.isNotBlank() && state.comments.isEmpty() -> {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(state.errorMessage, color = colors.error)
                        TextButton({ state.retry++ }) { Text("Reintentar") }
                    }
                }
                state.comments.isEmpty() -> Text("Todavía no hay comentarios.", color = colors.onSurfaceVariant)
                else -> {
                    state.comments.forEach { comment ->
                        TubeCommentItem(
                            comment = comment,
                            state = state,
                            onSeekTo = onSeekTo,
                            onOpenLink = onOpenLink
                        )
                    }
                    if (state.loading) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    } else if (state.hasMore) {
                        TextButton({ state.page++ }) { Text("Ver más comentarios") }
                    }
                }
            }
        }
    }
}

@Composable
private fun TubeCommentItem(
    comment: TubeComment,
    state: TubeCommentsState,
    isReply: Boolean = false,
    onSeekTo: ((Long) -> Unit)? = null,
    onOpenLink: ((TubeTextToken.Link) -> Unit)? = null
) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top
    ) {
        TubeCommentAvatar(
            avatarUrl = comment.avatar,
            author = comment.author,
            size = if (isReply) 26.dp else 34.dp
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val handle = if (comment.author.startsWith("@")) comment.author else "@${comment.author}"
                Text(
                    handle,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (comment.published.isNotBlank()) {
                    Text(
                        comment.published,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                if (comment.pinned) {
                    Text(
                        "Fijado",
                        Modifier.clip(RoundedCornerShape(4.dp)).background(colors.surfaceContainerHigh).padding(horizontal = 5.dp, vertical = 1.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant
                    )
                }
                if (comment.heartedByUploader) {
                    Icon(Icons.Filled.Favorite, "Con corazón del canal", Modifier.size(13.dp), tint = colors.primary)
                }
            }
            TubeRichText(
                text = comment.text,
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = colors.onSurface,
                    lineHeight = 20.sp
                ),
                onSeekTo = onSeekTo,
                onOpenLink = onOpenLink
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (comment.likes.isNotBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Filled.ThumbUp, "Me gusta", Modifier.size(13.dp), tint = colors.onSurfaceVariant)
                        Text(comment.likes, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                    }
                }
                if (!isReply && comment.replyCount > 0) {
                    val expanded = state.expandedReplies[comment.id] == true
                    val replyLabel = if (expanded) {
                        "Ocultar respuestas"
                    } else {
                        val noun = if (comment.replyCount == 1) "respuesta" else "respuestas"
                        "Ver ${comment.replyCount} $noun"
                    }
                    Row(
                        Modifier
                            .clip(CircleShape)
                            .clickable { state.toggleReplies(comment.id) }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                            null,
                            Modifier.size(16.dp),
                            tint = colors.primary
                        )
                        Text(replyLabel, style = MaterialTheme.typography.labelMedium, color = colors.primary, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            if (!isReply && state.expandedReplies[comment.id] == true) {
                val loadingReplies = state.loadingReplies[comment.id] == true
                val replies = state.replies[comment.id].orEmpty()
                Column(
                    Modifier.padding(top = 6.dp, start = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    when {
                        loadingReplies -> CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        replies.isEmpty() -> Text(
                            "No se pudieron cargar las respuestas.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                        else -> replies.forEach { reply ->
                            TubeCommentItem(
                                comment = reply,
                                state = state,
                                isReply = true,
                                onSeekTo = onSeekTo,
                                onOpenLink = onOpenLink
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TubeWatchSidePanel(
    channelName: String,
    selectedTab: TubeSideTab,
    onSelectTab: (TubeSideTab) -> Unit,
    queue: List<TubeVideo>,
    upcoming: TubeVideo?,
    related: List<TubeVideo>,
    loading: Boolean,
    failed: Boolean,
    commentsState: TubeCommentsState,
    isLocal: Boolean,
    scrollable: Boolean,
    onSelectVideo: (TubeVideo) -> Unit,
    onRemoveQueue: (TubeVideo) -> Unit,
    onQueue: (TubeVideo) -> Unit,
    actionsFor: (TubeVideo) -> List<ContextMenuItem>,
    onSeekTo: ((Long) -> Unit)? = null,
    onOpenLink: ((TubeTextToken.Link) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val tabs = remember(isLocal) {
        if (isLocal) listOf(TubeSideTab.ALL, TubeSideTab.RELATED)
        else TubeSideTab.entries
    }
    val effectiveTab = if (selectedTab in tabs) selectedTab else TubeSideTab.ALL
    val queuedIds = remember(queue) { queue.map { it.id }.toSet() }

    val chipScroll = rememberScrollState()
    val chipScope = rememberCoroutineScope()
    val fadeBg = MaterialTheme.colorScheme.surface

    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.fillMaxWidth()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(chipScroll)
                    .pointerInput(chipScroll) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                if (event.type == PointerEventType.Scroll) {
                                    val delta = event.changes.firstOrNull()?.scrollDelta ?: continue
                                    val shift = if (delta.x != 0f) delta.x else delta.y
                                    if (shift != 0f) {
                                        chipScope.launch { chipScroll.animateScrollBy(shift * 56f) }
                                    }
                                }
                            }
                        }
                    }
                    .selectableGroup()
                    .padding(end = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                tabs.forEach { itemTab ->
                    val selected = itemTab == effectiveTab
                    val text = when (itemTab) {
                        TubeSideTab.CHANNEL -> if (channelName.isNotBlank()) "De $channelName" else itemTab.label
                        else -> itemTab.label
                    }
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectTab(itemTab) },
                        label = {
                            Text(
                                text,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 150.dp)
                            )
                        },
                        shape = CircleShape,
                        border = null,
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.primary
                        )
                    )
                }
            }
            if (chipScroll.canScrollBackward) {
                Box(
                    Modifier
                        .align(Alignment.CenterStart)
                        .width(22.dp)
                        .height(36.dp)
                        .background(Brush.horizontalGradient(listOf(fadeBg, Color.Transparent)))
                )
            }
            if (chipScroll.canScrollForward) {
                Box(
                    Modifier
                        .align(Alignment.CenterEnd)
                        .width(30.dp)
                        .height(36.dp)
                        .background(Brush.horizontalGradient(listOf(Color.Transparent, fadeBg)))
                )
            }
        }
        if (effectiveTab == TubeSideTab.COMMENTS) {
            TubeCommentsSection(
                commentsState,
                scrollable = scrollable,
                onSeekTo = onSeekTo,
                onOpenLink = onOpenLink,
                modifier = if (scrollable) Modifier.weight(1f).fillMaxWidth() else Modifier.fillMaxWidth()
            )
        } else if (scrollable) {
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (effectiveTab == TubeSideTab.ALL) {
                    item { Text("A continuación", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold) }
                    if (queue.isEmpty()) {
                        if (upcoming == null) {
                            item { Text("La cola está vacía.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        } else {
                            item {
                                TubeSideItem(
                                    upcoming,
                                    onSelect = { onSelectVideo(upcoming) },
                                    menuActions = actionsFor(upcoming)
                                )
                            }
                        }
                    } else {
                        items(queue, key = { "queue:${it.id}" }) { item ->
                            TubeSideItem(
                                item,
                                onSelect = { onSelectVideo(item) },
                                menuActions = actionsFor(item),
                                quickIcon = Icons.Filled.Close,
                                quickLabel = "Quitar de la cola",
                                onQuickAction = { onRemoveQueue(item) }
                            )
                        }
                    }
                    item {
                        HorizontalDivider(Modifier.padding(vertical = 4.dp))
                        Text("Relacionados", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }
                }
                when {
                    loading -> item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                    failed -> item { Text("No se pudieron cargar los videos relacionados.", style = MaterialTheme.typography.bodySmall) }
                    related.isEmpty() -> item {
                        Text(
                            if (effectiveTab == TubeSideTab.CHANNEL) "No hay otros videos de este canal en las sugerencias."
                            else "No hay videos relacionados.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    else -> items(related, key = { "${effectiveTab.name}:${it.id}" }) { item ->
                        TubeSideItem(
                            item,
                            onSelect = { onSelectVideo(item) },
                            menuActions = actionsFor(item),
                            quickIcon = Icons.AutoMirrored.Filled.PlaylistAdd,
                            quickLabel = "Agregar a la cola",
                            quickEnabled = item.id !in queuedIds,
                            onQuickAction = { onQueue(item) }
                        )
                    }
                }
            }
        } else {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (effectiveTab == TubeSideTab.ALL) {
                    Text("A continuación", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    if (queue.isEmpty()) {
                        if (upcoming == null) {
                            Text("La cola está vacía.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            TubeSideItem(
                                upcoming,
                                onSelect = { onSelectVideo(upcoming) },
                                menuActions = actionsFor(upcoming)
                            )
                        }
                    } else {
                        queue.forEach { item ->
                            TubeSideItem(
                                item,
                                onSelect = { onSelectVideo(item) },
                                menuActions = actionsFor(item),
                                quickIcon = Icons.Filled.Close,
                                quickLabel = "Quitar de la cola",
                                onQuickAction = { onRemoveQueue(item) }
                            )
                        }
                    }
                    HorizontalDivider(Modifier.padding(vertical = 4.dp))
                    Text("Relacionados", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                when {
                    loading -> LinearProgressIndicator(Modifier.fillMaxWidth())
                    failed -> Text("No se pudieron cargar los videos relacionados.", style = MaterialTheme.typography.bodySmall)
                    related.isEmpty() -> Text(
                        if (effectiveTab == TubeSideTab.CHANNEL) "No hay otros videos de este canal en las sugerencias."
                        else "No hay videos relacionados.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    else -> related.forEach { item ->
                        TubeSideItem(
                            item,
                            onSelect = { onSelectVideo(item) },
                            menuActions = actionsFor(item),
                            quickIcon = Icons.AutoMirrored.Filled.PlaylistAdd,
                            quickLabel = "Agregar a la cola",
                            quickEnabled = item.id !in queuedIds,
                            onQuickAction = { onQueue(item) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TubeSideItem(
    video: TubeVideo,
    onSelect: () -> Unit,
    menuActions: List<ContextMenuItem>,
    quickIcon: ImageVector? = null,
    quickLabel: String? = null,
    quickEnabled: Boolean = true,
    onQuickAction: (() -> Unit)? = null
) {
    var menu by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val thumbShape = RoundedCornerShape(8.dp)
    val badge = video.durationText.ifBlank { formatDurationSeconds(video.durationSeconds) }
    val details = listOf(video.views, video.published).filter(String::isNotBlank).joinToString(" • ")

    ContextMenuArea(items = { menuActions }) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onSelect)
                .padding(4.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                Modifier
                    .width(142.dp)
                    .aspectRatio(16f / 9f)
                    .clip(thumbShape)
                    .background(colors.surfaceVariant)
            ) {
                RemoteImage(video.thumbnail, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                if (badge.isNotBlank()) {
                    Text(
                        badge,
                        Modifier
                            .align(Alignment.BottomEnd)
                            .padding(5.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color.Black.copy(alpha = 0.78f))
                            .padding(horizontal = 5.dp, vertical = 2.dp),
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    video.title,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    video.channel,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
                if (details.isNotBlank()) {
                    Text(
                        details,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                }
            }
            Box(Modifier.size(30.dp)) {
                IconButton({ menu = true }, Modifier.fillMaxSize()) {
                    Icon(Icons.Filled.MoreVert, "Más acciones", Modifier.size(18.dp))
                }
                DropdownMenu(menu, { menu = false }) {
                    if (quickIcon != null && quickLabel != null && onQuickAction != null) {
                        DropdownMenuItem(
                            text = { Text(quickLabel) },
                            leadingIcon = { Icon(quickIcon, null, Modifier.size(18.dp)) },
                            enabled = quickEnabled,
                            onClick = {
                                menu = false
                                onQuickAction()
                            }
                        )
                    }
                    menuActions.forEach { action ->
                        if (action.label != quickLabel) {
                            DropdownMenuItem(
                                text = { Text(action.label) },
                                onClick = {
                                    menu = false
                                    action.onClick()
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
