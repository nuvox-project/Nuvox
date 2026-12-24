package com.marco.nuvox.ui

import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.outlined.*
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import com.marco.nuvox.data.ArtistDetails
import com.marco.nuvox.data.MoodPlaylist
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.marco.nuvox.player.PreviewFlacSource
import androidx.media3.session.MediaController
import coil.compose.AsyncImage
import com.marco.nuvox.data.AppSettings
import com.marco.nuvox.data.ArtistsStore
import com.marco.nuvox.data.DownloadStatus
import com.marco.nuvox.data.DownloadsStore
import com.marco.nuvox.data.FavoritesStore
import com.marco.nuvox.data.FollowedArtist
import com.marco.nuvox.data.MAX_PINNED_ITEMS
import com.marco.nuvox.data.PinResult
import com.marco.nuvox.data.PinnedItem
import com.marco.nuvox.data.PinnedItemType
import com.marco.nuvox.data.PinsStore
import com.marco.nuvox.data.PlaylistsStore
import com.marco.nuvox.data.RecentSong
import com.marco.nuvox.data.RecentsStore
import com.marco.nuvox.data.SearchResult
import com.marco.nuvox.data.YTMusicApi
import com.marco.nuvox.data.deleteDownload
import com.marco.nuvox.data.downloadSong
import com.marco.nuvox.player.LyricLine
import com.marco.nuvox.player.LyricsRepository
import com.marco.nuvox.player.LyricsResult
import com.marco.nuvox.player.LyricsDisplayMode
import com.marco.nuvox.player.LyricsTranslationResult
import com.marco.nuvox.player.TranslatedLyrics
import com.marco.nuvox.player.androidLyricsTranslator
import com.marco.nuvox.player.PlaybackQueue
import com.marco.nuvox.player.SimilarSongsEngine
import com.marco.nuvox.player.SleepTimer
import com.marco.nuvox.ui.util.rememberDominantColorFromArtwork
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI

private const val SEEK_STEP_MS = 15_000L

// Frecuencia del ticker de posición (solo con la app visible y reproduciendo).
// Barra de progreso: 1 px ≈ 240 ms en una canción de 4 min, así que 250 ms es visualmente idéntico a 100 ms.
private const val PROGRESS_TICK_MS = 250L
// Letras sincronizadas: solo cuando la pestaña Letra está realmente a la vista.
private const val LYRICS_TICK_MS = 100L

private data class SongCreditsInfo(
    val title: String,
    val artist: String,
    val albumBrowseId: String?,
    val albumTitle: String?,
    val albumArtist: String?,
    val albumThumbnail: String?,
    val releaseDate: String?,
    val viewCountText: String?,
    val labelOrDistributor: String?,
    val copyright: String?,
    val roleCredits: List<Pair<String, String>>,
    val rawDescription: String?
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(
    controller: MediaController?,
    onBackClick: () -> Unit,
    onQueueClick: () -> Unit = {},
    onArtistClick: (String) -> Unit = {},
    onAlbumClick: (String, String, String, String) -> Unit = { _, _, _, _ -> },
    onPlaylistClick: (String, String?, String?, String?) -> Unit = { _, _, _, _ -> },
    onSleepTimerClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val sourcePlaylist by PlaybackQueue.sourcePlaylistFlow.collectAsState()
    val context = LocalContext.current
    AppSettings.init(context)
    val accentColor = Color(AppSettings.accentColorHex)
    val baseBgColor = if (AppSettings.pureBlackAmoled) Color.Black else Color(0xFF121212)
    val artworkCornerShape = RoundedCornerShape(AppSettings.artworkCornerRadiusDp.dp)
    // La capa de fondo recibe los toques fuera de los controles sin competir con sus gestos.
    val backgroundInput = Modifier.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                awaitPointerEvent().changes.forEach { it.consume() }
            }
        }
    }

    if (controller == null) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(baseBgColor)
                .then(backgroundInput),
            contentAlignment = Alignment.Center
        ) {
            Text("Cargando reproductor...", color = Color.White)
        }
        return
    }

    var isPlaying by remember { mutableStateOf(controller.isPlaying) }
    var currentMediaItem by remember { mutableStateOf(controller.currentMediaItem) }
    var inputCodec by remember(controller) { mutableStateOf(PreviewFlacSource.inputCodec(controller.currentTracks)) }
    var currentPosition by remember { mutableLongStateOf(controller.currentPosition) }
    var duration by remember { mutableLongStateOf(if (controller.duration > 0) controller.duration else 0L) }

    // -1 = presionando izquierda (retroceder), 0 = oculto, 1 = presionando derecha (adelantar)
    var seekOverlaySide by remember { mutableIntStateOf(0) }
    var seekOverlayText by remember { mutableStateOf("") }
    var seekOverlayResetJob by remember { mutableStateOf<Job?>(null) }

    var isVideoMode by rememberSaveable { mutableStateOf(false) }
    var videoStartPositionMs by rememberSaveable { mutableLongStateOf(0L) }
    var videoStartMediaId by rememberSaveable { mutableStateOf<String?>(null) }

    val coroutineScope = rememberCoroutineScope()

    val isFullscreenStyle = AppSettings.playerLayoutStyle == AppSettings.PlayerLayoutStyle.FULLSCREEN_SPOTIFY

    fun seekByDelta(deltaMs: Long, labelOverride: String? = null) {
        val maxDur = if (controller.duration > 0) controller.duration else duration
        val target = if (maxDur > 0) {
            (controller.currentPosition + deltaMs).coerceIn(0L, maxDur)
        } else {
            (controller.currentPosition + deltaMs).coerceAtLeast(0L)
        }
        currentPosition = target
        controller.seekTo(target)

        seekOverlaySide = if (deltaMs < 0) -1 else 1
        seekOverlayText = labelOverride ?: if (deltaMs < 0) "-15 s" else "+15 s"
        seekOverlayResetJob?.cancel()
        seekOverlayResetJob = coroutineScope.launch {
            delay(600L)
            seekOverlaySide = 0
        }
    }

    val sleepTimerRemaining by SleepTimer.remainingMillis.collectAsStateWithLifecycle()

    // remember(context): evita crear un Flow nuevo (y re-suscribirse a DataStore) en cada recomposición
    val followedArtistsFlow = remember(context) { ArtistsStore.getFollowedArtists(context) }
    val followedArtists by followedArtistsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val currentArtistName = currentMediaItem?.mediaMetadata?.artist?.toString()
    val isFollowingArtist = remember(followedArtists, currentArtistName) {
        currentArtistName != null && followedArtists.any { it.name.equals(currentArtistName, ignoreCase = true) }
    }

    val currentVideoId = currentMediaItem?.mediaId
    val flacDecisions by PreviewFlacSource.playbackDecisions.collectAsStateWithLifecycle()
    val favoritesFlow = remember(context) { FavoritesStore.getFavorites(context) }
    val favorites by favoritesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val isFavorite = remember(favorites, currentVideoId) {
        currentVideoId != null && favorites.any { it.videoId == currentVideoId }
    }
    val pinsFlow = remember(context) { PinsStore.getPins(context) }
    val pins by pinsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val isPinned = remember(pins, currentVideoId) {
        currentVideoId != null && PinsStore.isPinned(pins, currentVideoId, PinnedItemType.SONG)
    }
    val downloadsFlow = remember(context) { DownloadsStore.getDownloads(context) }
    val downloads by downloadsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val downloadingIds by DownloadStatus.downloading.collectAsStateWithLifecycle()
    val currentDownload = remember(downloads, currentVideoId) {
        downloads.find { it.videoId == currentVideoId }
    }
    val isDownloading = currentVideoId != null && downloadingIds.contains(currentVideoId)
    var songForPlaylist by remember { mutableStateOf<SearchResult?>(null) }
    var showOverflowSheet by remember { mutableStateOf(false) }
    val overflowSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var showCreditsSheet by remember { mutableStateOf(false) }
    val creditsSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var creditsInfo by remember { mutableStateOf<SongCreditsInfo?>(null) }
    var creditsLoadedForVideoId by remember { mutableStateOf<String?>(null) }
    var isLoadingCredits by remember { mutableStateOf(false) }

    val currentSongLink = remember(currentVideoId) {
        currentVideoId?.let { "https://music.youtube.com/watch?v=$it" }
    }

    fun shareCurrentSong() {
        val link = currentSongLink ?: return
        val item = currentMediaItem
        val title = item?.mediaMetadata?.title?.toString() ?: "Canción"
        val artist = item?.mediaMetadata?.artist?.toString()
        val shareText = if (!artist.isNullOrBlank()) "$title - $artist\n$link" else "$title\n$link"
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        context.startActivity(Intent.createChooser(intent, "Compartir canción"))
    }

    @Suppress("unused")
    fun copyCurrentSongLink() {
        val link = currentSongLink ?: return
        (context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager)
            .setPrimaryClip(android.content.ClipData.newPlainText("link", link))
        Toast.makeText(context, "Enlace copiado", Toast.LENGTH_SHORT).show()
    }

    fun showUnavailable(feature: String) {
        Toast.makeText(context, "$feature no está disponible todavía en Nuvox", Toast.LENGTH_SHORT).show()
    }

    val queueSongs by PlaybackQueue.queueFlow.collectAsStateWithLifecycle()
    val queueCurrentIndex by PlaybackQueue.currentIndexFlow.collectAsStateWithLifecycle()

    fun currentSongForPlaylist(): SearchResult? {
        val item = currentMediaItem ?: return null
        return queueSongs.getOrNull(queueCurrentIndex)
            ?.takeIf { it.videoId == item.mediaId }
            ?: SearchResult(
                videoId = item.mediaId,
                title = item.mediaMetadata.title?.toString() ?: "Desconocido",
                artist = item.mediaMetadata.artist?.toString() ?: "Desconocido",
                thumbnail = item.mediaMetadata.artworkUri?.toString().orEmpty(),
                duration = 0,
                durationText = "",
                publishedTime = "",
                views = ""
            )
    }

    val shuffleEnabled by PlaybackQueue.shuffleEnabledFlow.collectAsStateWithLifecycle()
    val repeatMode by PlaybackQueue.repeatModeFlow.collectAsStateWithLifecycle()

    val autoplayEnabled by PlaybackQueue.autoplayEnabledFlow.collectAsStateWithLifecycle()

    fun startOriginalMix(seed: MediaItem) {
        coroutineScope.launch {
            val seedResult = SearchResult(
                videoId = seed.mediaId,
                title = seed.mediaMetadata.title?.toString() ?: "Desconocido",
                artist = seed.mediaMetadata.artist?.toString() ?: "Desconocido",
                thumbnail = seed.mediaMetadata.artworkUri?.toString() ?: "",
                duration = 0,
                durationText = "",
                publishedTime = "",
                views = ""
            )
            Toast.makeText(context, "Armando mix con ${seedResult.title}...", Toast.LENGTH_SHORT).show()
            val generated = withContext(Dispatchers.IO) {
                val related = SimilarSongsEngine.generate(context, seedResult, limit = 22,
                    useHistory = !AppSettings.incognitoMode)
                SimilarSongsEngine.smartMixQueue(seedResult, related)
            }
            if (generated.isEmpty()) {
                Toast.makeText(context, "No se pudo armar el mix ahora", Toast.LENGTH_SHORT).show()
                return@launch
            }
            PlaybackQueue.playFrom(generated, 0, controller, coroutineScope)
        }
    }

    fun saveCurrentQueueAsPlaylist() {
        if (queueSongs.isEmpty()) {
            Toast.makeText(context, "La cola está vacía", Toast.LENGTH_SHORT).show()
            return
        }
        coroutineScope.launch {
            val seedSong = queueSongs.getOrNull(queueCurrentIndex) ?: queueSongs.first()
            val relatedSongs = queueSongs.filter { it.videoId != seedSong.videoId }
            withContext(Dispatchers.IO) {
                PlaylistsStore.generatePlaylistFromSong(context, seedSong, relatedSongs)
            }
            Toast.makeText(
                context,
                "Cola guardada en tus playlists (${queueSongs.size} canciones)",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    var sheetProgress by remember { mutableFloatStateOf(0f) }
    var sheetAnimationJob by remember { mutableStateOf<Job?>(null) }

    LaunchedEffect(showCreditsSheet, sheetProgress, currentVideoId) {
        val item = currentMediaItem
        if ((!showCreditsSheet && sheetProgress <= 0.02f) || item == null) return@LaunchedEffect
        if (creditsLoadedForVideoId == item.mediaId && creditsInfo != null) return@LaunchedEffect

        isLoadingCredits = true
        val videoId = item.mediaId
        val fallbackTitle = item.mediaMetadata.title?.toString() ?: "Sin título"
        val fallbackArtist = item.mediaMetadata.artist?.toString() ?: "Artista desconocido"
        creditsInfo = withContext(Dispatchers.IO) {
            fetchSongCreditsInfo(videoId, fallbackTitle, fallbackArtist)
        }
        creditsLoadedForVideoId = videoId
        isLoadingCredits = false
    }

    val artworkUrl = currentMediaItem?.mediaMetadata?.artworkUri?.toString()
    // Palette corre en Dispatchers.Default y cachea por URL (ver DominantColor.kt).
    // Con el ajuste apagado no se hace ningún cálculo.
    val dominantColor = rememberDominantColorFromArtwork(
        artworkUrl = artworkUrl,
        enabled = AppSettings.dynamicArtworkColor
    )
    val targetBgColor = if (AppSettings.dynamicArtworkColor) {
        dominantColor
    } else {
        accentColor.copy(alpha = 0.28f)
    }
    val animatedBackgroundColor by animateColorAsState(
        targetValue = targetBgColor,
        animationSpec = tween(durationMillis = 600),
        label = "playerBackgroundColor"
    )

    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    val screenHeightPx = with(density) { configuration.screenHeightDp.dp.toPx() }.coerceAtLeast(1f)
    val dismissThresholdPx = screenHeightPx * 0.25f
    val dismissPlayer by rememberUpdatedState(onBackClick)
    var dragOffsetY by remember(screenHeightPx) { mutableFloatStateOf(0f) }
    var dragResetJob by remember { mutableStateOf<Job?>(null) }

    fun resetPlayerDrag() {
        dragResetJob?.cancel()
        dragResetJob = coroutineScope.launch {
            animate(dragOffsetY, 0f, animationSpec = spring()) { value, _ ->
                dragOffsetY = value
            }
        }
    }

    val artworkSwipeThresholdPx = with(density) { 80.dp.toPx() }
    var artworkDragAccum by remember { mutableFloatStateOf(0f) }

    val sheetMaxHeightPx = screenHeightPx * 0.92f
    val sheetMaxHeightDp = with(density) { sheetMaxHeightPx.toDp() }

    var showImmersiveLyrics by rememberSaveable { mutableStateOf(false) }
    var showLyricsCandidatePicker by remember { mutableStateOf(false) }

    val lyricsVisible by remember {
        derivedStateOf { sheetProgress > 0.02f || showImmersiveLyrics }
    }
    // Plegar la hoja la desplaza fuera de pantalla sin quitarla de la composición.
    if (lyricsVisible && AppSettings.keepScreenOnLyrics) {
        val view = LocalView.current
        DisposableEffect(view) {
            view.keepScreenOn = true
            onDispose { view.keepScreenOn = false }
        }
    }


    var similarSongs by remember { mutableStateOf<List<SearchResult>>(emptyList()) }
    var isLoadingSimilar by remember { mutableStateOf(false) }
    var similarLoadedForVideoId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(currentVideoId, sheetProgress) {
        val item = currentMediaItem
        if (sheetProgress <= 0.02f || item == null) return@LaunchedEffect
        if (similarLoadedForVideoId == item.mediaId) return@LaunchedEffect

        isLoadingSimilar = true
        val seed = SearchResult(
            videoId = item.mediaId,
            title = item.mediaMetadata.title?.toString() ?: "Desconocido",
            artist = item.mediaMetadata.artist?.toString() ?: "Desconocido",
            thumbnail = item.mediaMetadata.artworkUri?.toString() ?: "",
            duration = 0,
            durationText = "",
            publishedTime = "",
            views = ""
        )
        similarSongs = withContext(Dispatchers.IO) {
            SimilarSongsEngine.generate(context, seed, limit = 22, useHistory = !AppSettings.incognitoMode)
        }
        similarLoadedForVideoId = item.mediaId
        isLoadingSimilar = false
    }

    var similarArtistDetails by remember { mutableStateOf<com.marco.nuvox.data.ArtistDetails?>(null) }
    var isLoadingSimilarArtist by remember { mutableStateOf(false) }
    var similarArtistLoadedFor by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(currentArtistName, sheetProgress) {
        val artist = currentArtistName
        if (sheetProgress <= 0.02f || artist == null) return@LaunchedEffect
        if (similarArtistLoadedFor == artist) return@LaunchedEffect

        isLoadingSimilarArtist = true
        similarArtistDetails = withContext(Dispatchers.IO) {
            YTMusicApi.getArtistDetails(artist)
        }
        similarArtistLoadedFor = artist
        isLoadingSimilarArtist = false
    }

    var lyricsResult by remember { mutableStateOf<LyricsResult?>(null) }
    var lyricsLoadedFor by remember { mutableStateOf<Pair<String?, Int?>?>(null) }
    var lyricsRetryKey by remember { mutableIntStateOf(0) }
    val lyricsDuration = (duration / 1_000).toInt().takeIf { it > 0 }
    val lyricsTrack = currentVideoId to lyricsDuration

    LaunchedEffect(lyricsTrack, lyricsRetryKey) {
        val item = currentMediaItem ?: return@LaunchedEffect

        if (lyricsLoadedFor != lyricsTrack || lyricsResult is LyricsResult.Error) lyricsResult = null
        lyricsResult = LyricsRepository.fetchLyrics(
            title = item.mediaMetadata.title?.toString().orEmpty(),
            artist = item.mediaMetadata.artist?.toString().orEmpty(),
            album = item.mediaMetadata.albumTitle?.toString(),
            durationSeconds = lyricsDuration,
            videoId = item.mediaId
        )
        lyricsLoadedFor = lyricsTrack
    }
    val lyricsForCurrentSong = if (lyricsLoadedFor == lyricsTrack) lyricsResult else null

    fun snapSheet(target: Float) {
        sheetAnimationJob?.cancel()
        sheetAnimationJob = coroutineScope.launch {
            animate(
                initialValue = sheetProgress,
                targetValue = target,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            ) { value, _ ->
                sheetProgress = value.coerceIn(0f, 1f)
            }
        }
    }

    val sheetDragModifier = Modifier.pointerInput(sheetMaxHeightPx) {
        detectVerticalDragGestures(
            onDragStart = { sheetAnimationJob?.cancel() },
            onDragEnd = { snapSheet(if (sheetProgress > 0.3f) 1f else 0f) },
            onDragCancel = { snapSheet(if (sheetProgress > 0.3f) 1f else 0f) }
        ) { change, dragAmount ->
            change.consume()
            sheetProgress = (sheetProgress - dragAmount / sheetMaxHeightPx).coerceIn(0f, 1f)
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        dragResetJob?.cancel()
        dragOffsetY = 0f
        sheetAnimationJob?.cancel()
        sheetProgress = if (sheetProgress > 0.3f) 1f else 0f
    }

    BackHandler(enabled = sheetProgress > 0.01f) {
        snapSheet(0f)
    }

    DisposableEffect(controller) {
        val listener = object : Player.Listener {
            override fun onTracksChanged(tracks: androidx.media3.common.Tracks) {
                inputCodec = PreviewFlacSource.inputCodec(tracks)
            }
            override fun onIsPlayingChanged(isPlayingState: Boolean) {
                isPlaying = isPlayingState
            }
            // Como en pausa ya no hay polling, estos eventos mantienen posición y duración al día
            // (seek desde la notificación, cambio de canción en pausa, etc.).
            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int
            ) {
                currentPosition = newPosition.positionMs
            }
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    controller.duration.takeIf { it > 0 }?.let { duration = it }
                    currentPosition = controller.currentPosition
                }
            }
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                currentMediaItem = mediaItem
                inputCodec = PreviewFlacSource.inputCodec(controller.currentTracks)
                duration = controller.duration.coerceAtLeast(0L)
                // Registrar en historial de recientes al cambiar de canción (salvo en Modo Incógnito)
                if (AppSettings.incognitoMode) return
                val item = mediaItem ?: return
                val videoId = item.mediaId.takeIf { it.isNotBlank() } ?: return
                val title = item.mediaMetadata.title?.toString()?.takeIf { it.isNotBlank() } ?: return
                val artist = item.mediaMetadata.artist?.toString().orEmpty()
                val thumb = item.mediaMetadata.artworkUri?.toString().orEmpty()
                coroutineScope.launch {
                    RecentsStore.addRecent(
                        context,
                        RecentSong(
                            videoId = videoId,
                            title = title,
                            artist = artist,
                            thumbnail = thumb,
                            playedAt = System.currentTimeMillis()
                        )
                    )
                }
            }
        }
        controller.addListener(listener)
        onDispose {
            controller.removeListener(listener)
        }
    }

    // Ticker de posición con ahorro de batería:
    //  - repeatOnLifecycle(STARTED): se cancela al apagar pantalla / ir a segundo plano y se
    //    reanuda (con resincronización inmediata) al volver. Antes corría 10 veces/seg siempre.
    //  - En pausa no hace polling: duerme hasta que isPlaying vuelva a ser true.
    //  - 100 ms solo si la pestaña Letra está a la vista; 250 ms en el resto de los casos.
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(controller, lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (isActive) {
                currentPosition = controller.currentPosition
                val d = controller.duration
                if (d > 0) duration = d

                if (isPlaying) {
                    val fastTick = lyricsVisible || lyricsForCurrentSong is LyricsResult.Synced
                    delay(if (fastTick) LYRICS_TICK_MS else PROGRESS_TICK_MS)
                } else {
                    snapshotFlow { isPlaying }.first { it }
                }
            }
        }
    }

    Box(modifier = modifier.fillMaxSize().background(baseBgColor)) {
        Box(modifier = Modifier.matchParentSize().then(backgroundInput))

        // --- FONDO DINÁMICO: En modo Pantalla Completa Spotify usa la carátula a pantalla entera con degradados ---
        if (isFullscreenStyle && !artworkUrl.isNullOrBlank()) {
            AsyncImage(
                model = artworkUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to Color.Black.copy(alpha = 0.55f),
                                0.35f to Color.Transparent,
                                0.65f to Color.Black.copy(alpha = 0.72f),
                                1.0f to baseBgColor
                            )
                        )
                    )
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(animatedBackgroundColor, baseBgColor)))
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationY = dragOffsetY
                }
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 18.dp)
                .pointerInput(screenHeightPx) {
                    detectVerticalDragGestures(
                        onDragStart = { dragResetJob?.cancel() },
                        onDragEnd = {
                            if (dragOffsetY > dismissThresholdPx) {
                                dismissPlayer()
                            } else {
                                resetPlayerDrag()
                            }
                        },
                        onDragCancel = { resetPlayerDrag() }
                    ) { change, dragAmount ->
                        change.consume()
                        dragOffsetY = (dragOffsetY + dragAmount).coerceIn(0f, screenHeightPx)
                    }
                },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // --- CABECERA ---
            Box(modifier = Modifier.fillMaxWidth()) {
                IconButton(
                    onClick = onBackClick,
                    modifier = Modifier.align(Alignment.CenterStart)
                ) {
                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Cerrar", tint = Color.White, modifier = Modifier.size(28.dp))
                }

                PlayerModeToggle(
                    modifier = Modifier.align(Alignment.Center),
                    isVideoMode = isVideoMode,
                    videoAvailable = currentMediaItem != null,
                    onSongModeClick = {
                        if (isVideoMode) {
                            isVideoMode = false
                            controller.play()
                        }
                    },
                    onVideoModeClick = {
                        val item = currentMediaItem
                        if (!isVideoMode && item != null) {
                            videoStartPositionMs = controller.currentPosition
                            videoStartMediaId = item.mediaId
                            PlaybackQueue.pausePlayback()
                            isVideoMode = true
                        }
                    }
                )

                // Solo el menú de 3 puntos queda a la derecha: así el selector Canción | Video
                // nunca se superpone. El temporizador vive en ese menú; el estilo de reproductor
                // (clásico / pantalla completa) se cambia solo desde la configuración global.
                Box(modifier = Modifier.align(Alignment.CenterEnd)) {
                    IconButton(
                        onClick = { showOverflowSheet = true },
                        enabled = currentMediaItem != null
                    ) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "Más opciones", tint = Color.White)
                    }
                    if (sleepTimerRemaining != null) {
                        // Puntito de acento: avisa que hay un temporizador de apagado activo
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 10.dp, end = 10.dp)
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(accentColor)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // --- ZONA CENTRAL (Carátula cuadrada en modo Clásico / Lienzo táctil transparente en modo Pantalla Completa Spotify) ---
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (isFullscreenStyle) {
                            Modifier.weight(1f)
                        } else {
                            Modifier
                                .aspectRatio(1f)
                                .clip(artworkCornerShape)
                                .background(Color.DarkGray)
                        }
                    )
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onPress = { offset ->
                                val isLeft = offset.x < size.width / 2f
                                val stepDelta = if (isLeft) -SEEK_STEP_MS else SEEK_STEP_MS
                                var holdSteps = 0

                                val holdJob = coroutineScope.launch {
                                    delay(300L)
                                    while (true) {
                                        holdSteps++
                                        val totalSec = holdSteps * 15
                                        val label = if (isLeft) "-$totalSec s" else "+$totalSec s"
                                        seekByDelta(stepDelta, labelOverride = label)
                                        delay(240L)
                                    }
                                }

                                val releasedWithoutCancel = tryAwaitRelease()
                                holdJob.cancel()

                                if (releasedWithoutCancel && holdSteps == 0) {
                                    seekByDelta(stepDelta)
                                }
                            }
                        )
                    }
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures(
                            onDragStart = { artworkDragAccum = 0f },
                            onDragEnd = { artworkDragAccum = 0f },
                            onDragCancel = { artworkDragAccum = 0f }
                        ) { change, dragAmount ->
                            change.consume()
                            artworkDragAccum += dragAmount
                            if (artworkDragAccum > artworkSwipeThresholdPx) {
                                PlaybackQueue.playPrevious(controller, coroutineScope)
                                artworkDragAccum = 0f
                            } else if (artworkDragAccum < -artworkSwipeThresholdPx) {
                                PlaybackQueue.playNext(controller, coroutineScope)
                                artworkDragAccum = 0f
                            }
                        }
                    }
            ) {
                if (!isFullscreenStyle) {
                    AsyncImage(
                        model = currentMediaItem?.mediaMetadata?.artworkUri?.toString() ?: "",
                        contentDescription = "Carátula del álbum",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                ArtworkSeekFeedbackOverlay(
                    seekOverlaySide = seekOverlaySide,
                    seekOverlayText = seekOverlayText
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            // --- INFORMACIÓN ---
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Start,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = currentMediaItem?.mediaMetadata?.title?.toString() ?: "Sin título",
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = currentArtistName ?: "Artista desconocido",
                        color = Color(0xFFB3B3B3),
                        fontSize = 16.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable(enabled = currentArtistName != null) {
                            onArtistClick(currentArtistName!!)
                        }
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    if (PreviewFlacSource.enabled) {
                        Text(
                            text = inputCodec ?: "Códec por detectar",
                            color = Color(0xFFB3B3B3),
                            fontSize = 12.sp
                        )
                        flacDecisions[currentVideoId]?.let { decision ->
                            Text(decision, color = Color(0xFFB3B3B3), fontSize = 12.sp)
                        }
                    }
                    Row(
                        modifier = Modifier.clickable(enabled = currentArtistName != null) {
                            coroutineScope.launch {
                                ArtistsStore.toggleFollow(
                                    context,
                                    FollowedArtist(
                                        name = currentArtistName!!,
                                        thumbnail = currentMediaItem?.mediaMetadata?.artworkUri?.toString() ?: "",
                                        followedAt = System.currentTimeMillis()
                                    )
                                )
                            }
                        },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isFollowingArtist) Icons.Rounded.Check else Icons.Rounded.Add,
                            contentDescription = null,
                            tint = if (isFollowingArtist) accentColor else Color(0xFFB3B3B3),
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isFollowingArtist) "Siguiendo" else "Seguir",
                            color = if (isFollowingArtist) accentColor else Color(0xFFB3B3B3),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // --- ACCIONES PRINCIPALES: compartir y guardar la canción en una playlist ---
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                PlayerActionIcon(
                    icon = Icons.Rounded.Share,
                    label = "Compartir",
                    tint = Color.White,
                    enabled = currentSongLink != null,
                    onClick = { shareCurrentSong() }
                )
                Spacer(modifier = Modifier.width(8.dp))
                PlayerActionIcon(
                    icon = Icons.Rounded.AddCircleOutline,
                    label = "Agregar a playlist",
                    tint = Color.White,
                    enabled = currentMediaItem != null,
                    onClick = { currentSongForPlaylist()?.let { songForPlaylist = it } }
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // --- BARRA DE PROGRESO ---
            var isDraggingProgress by remember { mutableStateOf(false) }
            val trackHeight by animateDpAsState(
                targetValue = if (isDraggingProgress) 10.dp else 5.dp,
                label = "progressTrackHeight"
            )

            Column(modifier = Modifier.fillMaxWidth()) {
                val fraction = if (duration > 0) (currentPosition.toFloat() / duration.toFloat()).coerceIn(0f, 1f) else 0f

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(28.dp)
                        .pointerInput(duration) {
                            detectHorizontalDragGestures(
                                onDragStart = { isDraggingProgress = true },
                                onDragEnd = { isDraggingProgress = false },
                                onDragCancel = { isDraggingProgress = false }
                            ) { change, _ ->
                                change.consume()
                                if (duration > 0) {
                                    val newFraction = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                                    val newPosition = (newFraction * duration).toLong()
                                    currentPosition = newPosition
                                    controller.seekTo(newPosition)
                                }
                            }
                        },
                    contentAlignment = Alignment.CenterStart
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(trackHeight)
                            .clip(RoundedCornerShape(50))
                            .background(Color(0xFF404040))
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fraction)
                            .height(trackHeight)
                            .clip(RoundedCornerShape(50))
                            .background(accentColor)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(text = formatTime(currentPosition), color = Color(0xFFB3B3B3), fontSize = 12.sp)
                    Text(text = formatTime(duration), color = Color(0xFFB3B3B3), fontSize = 12.sp)
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // --- CONTROLES MULTIMEDIA ---
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { PlaybackQueue.toggleShuffle() },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        Icons.Rounded.Shuffle,
                        contentDescription = "Aleatorio",
                        tint = if (shuffleEnabled) accentColor else Color(0xFFB3B3B3),
                        modifier = Modifier.size(24.dp)
                    )
                }

                IconButton(
                    onClick = {
                        PlaybackQueue.playPrevious(controller, coroutineScope)
                    },
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        Icons.Rounded.SkipPrevious,
                        contentDescription = "Anterior",
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                }

                SeekStepButton(
                    icon = Icons.Rounded.FastRewind,
                    label = "-15s",
                    contentDescription = "Retroceder 15 segundos",
                    onClick = { seekByDelta(-SEEK_STEP_MS) }
                )

                Box(
                    modifier = Modifier
                        .size(62.dp)
                        .clip(CircleShape)
                        .background(if (isFullscreenStyle) accentColor else Color.White)
                        .clickable {
                            if (isPlaying) controller.pause() else controller.play()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = "Play/Pause",
                        tint = Color.Black,
                        modifier = Modifier.size(34.dp)
                    )
                }

                SeekStepButton(
                    icon = Icons.Rounded.FastForward,
                    label = "+15s",
                    contentDescription = "Adelantar 15 segundos",
                    onClick = { seekByDelta(SEEK_STEP_MS) }
                )

                IconButton(
                    onClick = {
                        PlaybackQueue.playNext(controller, coroutineScope)
                    },
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        Icons.Rounded.SkipNext,
                        contentDescription = "Siguiente",
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                }

                IconButton(
                    onClick = { PlaybackQueue.cycleRepeatMode() },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = if (repeatMode == com.marco.nuvox.player.RepeatMode.REPEAT_ONE) {
                            Icons.Rounded.RepeatOne
                        } else {
                            Icons.Rounded.Repeat
                        },
                        contentDescription = "Repetir",
                        tint = if (repeatMode == com.marco.nuvox.player.RepeatMode.OFF) {
                            Color(0xFFB3B3B3)
                        } else {
                            accentColor
                        },
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            PlayerLyricsPeekCard(
                lyrics = lyricsForCurrentSong,
                positionMs = currentPosition,
                cardTint = if (AppSettings.dynamicArtworkColor) dominantColor else Color(0xFF4A171B),
                onOpenImmersive = { showImmersiveLyrics = true },
                onOpenSheet = { snapSheet(1f) }
            )
        }

        // --- HOJA "A CONTINUACIÓN / LETRA / SIMILARES" ---
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(sheetMaxHeightDp)
                .graphicsLayer {
                    translationY = sheetMaxHeightPx * (1f - sheetProgress)
                }
                .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                .background(Color(0xFF181818))
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .width(64.dp)
                        .height(28.dp)
                        .then(sheetDragModifier),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        Modifier
                            .width(36.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.4f))
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))

                SheetMiniPlayer(
                    mediaItem = currentMediaItem,
                    isPlaying = isPlaying,
                    onPlayPauseClick = {
                        if (isPlaying) controller.pause() else controller.play()
                    }
                )

                HorizontalDivider(color = Color.White.copy(alpha = 0.1f))

                PlayerScrollSections(
                    modifier = Modifier.weight(1f),
                    mediaItem = currentMediaItem,
                    lyrics = lyricsForCurrentSong,
                    positionMs = currentPosition,
                    similarSongs = similarSongs,
                    isLoadingSimilar = isLoadingSimilar,
                    artistDetails = similarArtistDetails,
                    isLoadingArtist = isLoadingSimilarArtist,
                    onSeek = { ms ->
                        controller.seekTo(ms)
                        currentPosition = ms
                    },
                    onRetryLyrics = { lyricsRetryKey++ },
                    onOpenLyrics = { showImmersiveLyrics = true },
                    onOpenLyricsPicker = { showLyricsCandidatePicker = true },
                    lyricsCardTint = if (AppSettings.dynamicArtworkColor) dominantColor else Color(0xFF4A171B),
                    onArtistClick = { artist ->
                        snapSheet(0f)
                        onArtistClick(artist)
                    },
                    onAlbumClick = { bId, title, artist, thumb ->
                        snapSheet(0f)
                        onAlbumClick(bId, title, artist, thumb)
                    },
                    onPlaySimilar = { list, index -> PlaybackQueue.playFrom(list, index, controller, coroutineScope) },
                    onAddToPlaylist = { songForPlaylist = it }
                )
            }
        }

        // --- VISTA INMERSIVA DE LETRA ESTILO RECHORD + SELECTOR DE CANDIDATOS ---
        AnimatedVisibility(
            visible = showImmersiveLyrics,
            enter = fadeIn(animationSpec = tween(220)),
            exit = fadeOut(animationSpec = tween(180))
        ) {
            ReChordImmersiveLyricsOverlay(
                videoId = currentVideoId,
                title = currentMediaItem?.mediaMetadata?.title?.toString().orEmpty(),
                artist = currentMediaItem?.mediaMetadata?.artist?.toString().orEmpty(),
                artworkUrl = artworkUrl,
                dominantColor = dominantColor,
                accentColor = accentColor,
                isPlaying = isPlaying,
                positionMs = currentPosition,
                durationMs = duration,
                lyrics = lyricsForCurrentSong,
                onPlayPause = {
                    if (isPlaying) controller.pause() else controller.play()
                },
                onSeek = { ms ->
                    controller.seekTo(ms)
                    currentPosition = ms
                },
                onRetry = { lyricsRetryKey++ },
                onOpenCandidatePicker = { showLyricsCandidatePicker = true },
                onClose = { showImmersiveLyrics = false }
            )
        }

        if (showLyricsCandidatePicker && currentMediaItem != null) {
            val item = currentMediaItem!!
            val itemTitle = item.mediaMetadata.title?.toString().orEmpty()
            val itemArtist = item.mediaMetadata.artist?.toString().orEmpty()
            val itemAlbum = item.mediaMetadata.albumTitle?.toString()
            LyricsCandidatePickerDialog(
                videoId = item.mediaId,
                rawTitle = itemTitle,
                rawArtist = itemArtist,
                durationSeconds = lyricsDuration,
                accentColor = accentColor,
                onSelectCandidate = { candidate ->
                    LyricsRepository.selectManualLyrics(
                        videoId = item.mediaId,
                        title = itemTitle,
                        artist = itemArtist,
                        album = itemAlbum,
                        durationSeconds = lyricsDuration,
                        chosen = candidate.result
                    )
                    lyricsResult = candidate.result
                    lyricsLoadedFor = lyricsTrack
                    showLyricsCandidatePicker = false
                },
                onDismiss = { showLyricsCandidatePicker = false }
            )
        }

        // --- MENÚ DE 3 PUNTOS DEL REPRODUCTOR ---
        songForPlaylist?.let { song ->
            AddToPlaylistDialog(songs = listOf(song), onDismiss = { songForPlaylist = null })
        }

        if (showOverflowSheet && currentMediaItem != null) {
            ModalBottomSheet(
                onDismissRequest = { showOverflowSheet = false },
                sheetState = overflowSheetState,
                containerColor = Color(0xFF212121)
            ) {
                SongOverflowSheetContent(
                    song = currentMediaItem!!,
                    artistName = currentArtistName,
                    durationMs = duration,
                    isFavorite = isFavorite,
                    isPinned = isPinned,
                    isDownloaded = currentDownload != null,
                    isDownloading = isDownloading,
                    onDismiss = { showOverflowSheet = false },
                    onPlayNext = {
                        val item = currentMediaItem ?: return@SongOverflowSheetContent
                        val added = PlaybackQueue.insertNext(
                            SearchResult(
                                videoId = item.mediaId,
                                title = item.mediaMetadata.title?.toString() ?: "Desconocido",
                                artist = item.mediaMetadata.artist?.toString() ?: "Desconocido",
                                thumbnail = item.mediaMetadata.artworkUri?.toString() ?: "",
                                duration = 0,
                                durationText = "",
                                publishedTime = "",
                                views = ""
                            )
                        )
                        val message = if (added) "Se reproducirá a continuación" else "Ya está en la cola"
                        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                    },
                    onAddToQueue = {
                        val item = currentMediaItem ?: return@SongOverflowSheetContent
                        val added = PlaybackQueue.appendToQueue(
                            SearchResult(
                                videoId = item.mediaId,
                                title = item.mediaMetadata.title?.toString() ?: "Desconocido",
                                artist = item.mediaMetadata.artist?.toString() ?: "Desconocido",
                                thumbnail = item.mediaMetadata.artworkUri?.toString() ?: "",
                                duration = 0,
                                durationText = "",
                                publishedTime = "",
                                views = ""
                            )
                        )
                        val message = if (added) "Se agregó al final de la fila" else "Ya está en la fila"
                        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                    },
                    onAddToPlaylist = {
                        currentSongForPlaylist()?.let { songForPlaylist = it }
                    },
                    onShare = { shareCurrentSong() },
                    onStartMix = {
                        currentMediaItem?.let { startOriginalMix(it) }
                        snapSheet(1f)
                    },
                    onToggleFavorite = {
                        val item = currentMediaItem ?: return@SongOverflowSheetContent
                        coroutineScope.launch {
                            FavoritesStore.toggleFavorite(
                                context,
                                com.marco.nuvox.data.FavoriteSong(
                                    videoId = item.mediaId,
                                    title = item.mediaMetadata.title?.toString() ?: "Desconocido",
                                    artist = item.mediaMetadata.artist?.toString() ?: "Desconocido",
                                    thumbnail = item.mediaMetadata.artworkUri?.toString() ?: "",
                                    addedAt = System.currentTimeMillis()
                                )
                            )
                        }
                    },
                    onToggleDownload = {
                        val item = currentMediaItem ?: return@SongOverflowSheetContent
                        coroutineScope.launch {
                            val existing = currentDownload
                            if (existing != null) {
                                deleteDownload(context, existing)
                            } else {
                                downloadSong(
                                    context,
                                    SearchResult(
                                        videoId = item.mediaId,
                                        title = item.mediaMetadata.title?.toString() ?: "Desconocido",
                                        artist = item.mediaMetadata.artist?.toString() ?: "Desconocido",
                                        duration = 0,
                                        thumbnail = item.mediaMetadata.artworkUri?.toString() ?: "",
                                        views = "",
                                        durationText = "",
                                        publishedTime = ""
                                    )
                                )
                            }
                        }
                    },
                    hasSourcePlaylist = sourcePlaylist != null,
                    onGoToPlaylist = {
                        sourcePlaylist?.let { src ->
                            onPlaylistClick(src.playlistId, src.title, src.artist, src.thumbnail)
                        }
                    },
                    onGoToArtist = { currentArtistName?.let { onArtistClick(it) } },
                    onGoToAlbum = {
                        val songId = currentMediaItem?.mediaId
                        if (songId != null) {
                            coroutineScope.launch {
                                val album = withContext(Dispatchers.IO) {
                                    YTMusicApi.getSongAlbum(songId)
                                }
                                if (album == null) {
                                    Toast.makeText(context, "No se encontró el álbum de esta canción", Toast.LENGTH_SHORT).show()
                                } else {
                                    onAlbumClick(album.browseId, album.title, album.artist, album.thumbnail)
                                }
                            }
                        }
                    },
                    onShowCredits = {
                        showCreditsSheet = true
                    },
                    onTogglePinShortcut = {
                        val item = currentMediaItem ?: return@SongOverflowSheetContent
                        val songResult = SearchResult(
                            videoId = item.mediaId,
                            title = item.mediaMetadata.title?.toString() ?: "Canción",
                            artist = item.mediaMetadata.artist?.toString() ?: "",
                            duration = 0,
                            thumbnail = item.mediaMetadata.artworkUri?.toString() ?: "",
                            views = "",
                            durationText = "",
                            publishedTime = ""
                        )
                        coroutineScope.launch {
                            val result = PinsStore.togglePin(
                                context,
                                PinnedItem(
                                    id = songResult.videoId,
                                    type = PinnedItemType.SONG,
                                    title = songResult.title,
                                    subtitle = songResult.artist,
                                    thumbnail = songResult.thumbnail,
                                    pinnedAt = System.currentTimeMillis()
                                )
                            )
                            when (result) {
                                PinResult.PINNED -> {
                                    runCatching { pinSongShortcut(context, songResult) }
                                    Toast.makeText(context, "Fijada en Accesos directos", Toast.LENGTH_SHORT).show()
                                }
                                PinResult.UNPINNED -> {
                                    Toast.makeText(context, "Quitada de Accesos directos", Toast.LENGTH_SHORT).show()
                                }
                                PinResult.LIMIT_REACHED -> {
                                    Toast.makeText(
                                        context,
                                        "Máximo $MAX_PINNED_ITEMS elementos pineados",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        }
                    },
                    onReportOrHideSong = {
                        val item = currentMediaItem ?: return@SongOverflowSheetContent
                        val title = item.mediaMetadata.title?.toString() ?: "Canción"
                        PlaybackQueue.playNext(controller, coroutineScope)
                        Toast.makeText(
                            context,
                            "Se ocultó \"$title\" de tus recomendaciones",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    onClearQueue = {
                        PlaybackQueue.clearQueue()
                        Toast.makeText(context, "Se descartó la fila", Toast.LENGTH_SHORT).show()
                    },
                    onSleepTimer = onSleepTimerClick
                )
            }
        }

        // --- HOJA DE CRÉDITOS Y DETALLES DE LA CANCIÓN ---
        if (showCreditsSheet && currentMediaItem != null) {
            ModalBottomSheet(
                onDismissRequest = { showCreditsSheet = false },
                sheetState = creditsSheetState,
                containerColor = Color(0xFF212121)
            ) {
                val item = currentMediaItem!!
                SongCreditsSheetContent(
                    song = item,
                    durationMs = duration,
                    credits = creditsInfo,
                    isLoading = isLoadingCredits,
                    onArtistClick = { artist ->
                        showCreditsSheet = false
                        onArtistClick(artist)
                    },
                    onAlbumClick = { bId, aTitle, aArtist, aThumb ->
                        showCreditsSheet = false
                        onAlbumClick(bId, aTitle, aArtist, aThumb)
                    },
                    onDismiss = { showCreditsSheet = false }
                )
            }
        }

        if (isVideoMode && currentMediaItem != null) {
            val item = currentMediaItem!!
            val startPositionMs = if (item.mediaId == videoStartMediaId) videoStartPositionMs else 0L
            VideoPlayerDialog(
                video = SearchResult(
                    videoId = item.mediaId,
                    title = item.mediaMetadata.title?.toString() ?: "Desconocido",
                    artist = item.mediaMetadata.artist?.toString() ?: "Desconocido",
                    thumbnail = item.mediaMetadata.artworkUri?.toString() ?: "",
                    duration = 0,
                    durationText = "",
                    publishedTime = "",
                    views = ""
                ),
                startPositionMs = startPositionMs,
                onDismiss = { videoPositionMs ->
                    isVideoMode = false
                    controller.seekTo(videoPositionMs)
                    controller.play()
                },
                onPlayAudioInstead = { videoPositionMs ->
                    isVideoMode = false
                    controller.seekTo(videoPositionMs)
                    controller.play()
                },
                onNextTrack = { PlaybackQueue.playNext(controller, coroutineScope) },
                onPreviousTrack = { PlaybackQueue.playPrevious(controller, coroutineScope) },
                onShare = { shareCurrentSong() },
                onToggleFavorite = {
                    coroutineScope.launch {
                        FavoritesStore.toggleFavorite(
                            context,
                            com.marco.nuvox.data.FavoriteSong(
                                videoId = item.mediaId,
                                title = item.mediaMetadata.title?.toString() ?: "Desconocido",
                                artist = item.mediaMetadata.artist?.toString() ?: "Desconocido",
                                thumbnail = item.mediaMetadata.artworkUri?.toString() ?: "",
                                addedAt = System.currentTimeMillis()
                            )
                        )
                    }
                },
                isFavorite = isFavorite,
                onToggleDownload = {
                    coroutineScope.launch {
                        val existing = currentDownload
                        if (existing != null) {
                            deleteDownload(context, existing)
                        } else {
                            downloadSong(
                                context,
                                SearchResult(
                                    videoId = item.mediaId,
                                    title = item.mediaMetadata.title?.toString() ?: "Desconocido",
                                    artist = item.mediaMetadata.artist?.toString() ?: "Desconocido",
                                    duration = 0,
                                    thumbnail = item.mediaMetadata.artworkUri?.toString() ?: "",
                                    views = "",
                                    durationText = "",
                                    publishedTime = ""
                                )
                            )
                        }
                    }
                },
                isDownloaded = currentDownload != null,
                isDownloading = isDownloading,
                onAddToQueue = {
                    val added = PlaybackQueue.appendToQueue(
                        SearchResult(
                            videoId = item.mediaId,
                            title = item.mediaMetadata.title?.toString() ?: "Desconocido",
                            artist = item.mediaMetadata.artist?.toString() ?: "Desconocido",
                            thumbnail = item.mediaMetadata.artworkUri?.toString() ?: "",
                            duration = 0,
                            durationText = "",
                            publishedTime = "",
                            views = ""
                        )
                    )
                    val message = if (added) "Se agregó al final de la fila" else "Ya está en la fila"
                    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                },
                queueSongs = queueSongs,
                queueCurrentIndex = queueCurrentIndex,
                onQueueItemClick = { index -> PlaybackQueue.playAt(index, controller, coroutineScope) }
            )
        }
    }
}

@Composable
private fun ArtworkSeekFeedbackOverlay(
    seekOverlaySide: Int,
    seekOverlayText: String
) {
    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = seekOverlaySide == -1,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(220)),
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(0.5f)
                .align(Alignment.CenterStart)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color.Black.copy(alpha = 0.65f), Color.Transparent)
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Rounded.FastRewind,
                        contentDescription = "Retroceder",
                        tint = Color.White,
                        modifier = Modifier.size(42.dp)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = seekOverlayText,
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = seekOverlaySide == 1,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(220)),
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(0.5f)
                .align(Alignment.CenterEnd)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Rounded.FastForward,
                        contentDescription = "Adelantar",
                        tint = Color.White,
                        modifier = Modifier.size(42.dp)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = seekOverlayText,
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }
    }
}

@Composable
private fun SeekStepButton(
    icon: ImageVector,
    label: String,
    contentDescription: String,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = Color.White,
            modifier = Modifier.size(24.dp)
        )
        Text(
            text = label,
            color = Color(0xFFB3B3B3),
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

private suspend fun fetchSongCreditsInfo(
    videoId: String,
    fallbackTitle: String,
    fallbackArtist: String
): SongCreditsInfo {
    var albumBrowseId: String? = null
    var albumTitle: String? = null
    var albumArtist: String? = null
    var albumThumbnail: String? = null

    try {
        val album = YTMusicApi.getSongAlbum(videoId)
        if (album != null) {
            albumBrowseId = album.browseId
            albumTitle = album.title
            albumArtist = album.artist
            albumThumbnail = album.thumbnail
        }
    } catch (_: Exception) {
    }

    var title = fallbackTitle
    var artist = fallbackArtist
    var releaseDate: String? = null
    var viewCountText: String? = null
    var labelOrDistributor: String? = null
    var copyright: String? = null
    val roleCredits = mutableListOf<Pair<String, String>>()
    var rawDescription: String? = null

    try {
        val url = URI.create("https://music.youtube.com/youtubei/v1/player?prettyPrint=false").toURL()
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 8_000
            readTimeout = 8_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Origin", "https://music.youtube.com")
            setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)")
        }

        val payload = JSONObject().apply {
            put("videoId", videoId)
            put("context", JSONObject().apply {
                put("client", JSONObject().apply {
                    put("clientName", "WEB_REMIX")
                    put("clientVersion", "1.20240724.00.00")
                    put("hl", "es")
                    put("gl", AppSettings.catalogCountry)
                })
            })
        }

        conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }

        if (conn.responseCode in 200..299) {
            val responseText = conn.inputStream.bufferedReader().use { it.readText() }
            val root = JSONObject(responseText)
            val videoDetails = root.optJSONObject("videoDetails")
            if (videoDetails != null) {
                videoDetails.optString("title").takeIf { it.isNotBlank() }?.let { title = it }
                videoDetails.optString("author").takeIf { it.isNotBlank() }?.let { rawAuthor ->
                    artist = rawAuthor.removeSuffix(" - Topic").trim()
                }
                val views = videoDetails.optString("viewCount").toLongOrNull()
                if (views != null && views > 0) {
                    viewCountText = formatPlayCount(views)
                }
                val shortDesc = videoDetails.optString("shortDescription").trim()
                if (shortDesc.isNotBlank()) {
                    rawDescription = shortDesc
                    val lines = shortDesc.lines().map { it.trim() }.filter { it.isNotBlank() }
                    lines.forEach { line ->
                        when {
                            line.startsWith("Provided to YouTube by ", ignoreCase = true) -> {
                                labelOrDistributor = line.substringAfter("Provided to YouTube by ").trim()
                            }
                            line.startsWith("℗") || line.startsWith("(P)") || line.startsWith("©") -> {
                                if (copyright == null) copyright = line
                            }
                            line.startsWith("Released on:", ignoreCase = true) -> {
                                releaseDate = line.substringAfter(":").trim()
                            }
                            line.contains(":") && !line.startsWith("http", ignoreCase = true) -> {
                                val role = line.substringBefore(":").trim()
                                val names = line.substringAfter(":").trim()
                                if (role.length in 2..45 && names.isNotBlank() && !names.startsWith("//")) {
                                    roleCredits.add(translateCreditRole(role) to names)
                                }
                            }
                        }
                    }
                }
            }

            val microformat = root.optJSONObject("microformat")
                ?.optJSONObject("playerMicroformatRenderer")
            if (releaseDate == null && microformat != null) {
                releaseDate = microformat.optString("publishDate").takeIf { it.isNotBlank() }
                    ?: microformat.optString("uploadDate").takeIf { it.isNotBlank() }
            }
        }
        conn.disconnect()
    } catch (_: Exception) {
    }

    return SongCreditsInfo(
        title = title,
        artist = artist,
        albumBrowseId = albumBrowseId,
        albumTitle = albumTitle,
        albumArtist = albumArtist,
        albumThumbnail = albumThumbnail,
        releaseDate = releaseDate,
        viewCountText = viewCountText,
        labelOrDistributor = labelOrDistributor,
        copyright = copyright,
        roleCredits = roleCredits.distinct(),
        rawDescription = rawDescription
    )
}

private fun translateCreditRole(role: String): String {
    return when (role.lowercase().trim()) {
        "composer" -> "Compositor"
        "lyricist", "author" -> "Letrista"
        "composer, lyricist", "lyricist, composer" -> "Compositor y letrista"
        "producer" -> "Productor"
        "associated performer", "performer" -> "Intérprete"
        "vocal", "vocals", "lead vocals" -> "Voz"
        "background vocal", "background vocals" -> "Coros"
        "mixing engineer", "mixer" -> "Ingeniero de mezcla"
        "mastering engineer" -> "Ingeniero de masterización"
        "recording engineer", "engineer" -> "Ingeniero de grabación"
        "arranger" -> "Arreglista"
        "music publisher" -> "Editorial musical"
        else -> role
    }
}

private fun formatPlayCount(count: Long): String {
    return when {
        count >= 1_000_000_000L -> String.format(java.util.Locale.ROOT, "%.1f B reproducciones", count / 1_000_000_000.0)
        count >= 1_000_000L -> String.format(java.util.Locale.ROOT, "%.1f M reproducciones", count / 1_000_000.0)
        count >= 1_000L -> String.format(java.util.Locale.ROOT, "%.1f K reproducciones", count / 1_000.0)
        else -> "$count reproducciones"
    }
}

@Composable
private fun SongCreditsSheetContent(
    song: MediaItem,
    durationMs: Long,
    credits: SongCreditsInfo?,
    isLoading: Boolean,
    onArtistClick: (String) -> Unit,
    onAlbumClick: (String, String, String, String) -> Unit,
    onDismiss: () -> Unit
) {
    val displayTitle = credits?.title ?: song.mediaMetadata.title?.toString() ?: "Sin título"
    val displayArtist = credits?.artist ?: song.mediaMetadata.artist?.toString() ?: "Artista desconocido"

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AsyncImage(
                model = song.mediaMetadata.artworkUri?.toString() ?: "",
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.DarkGray)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Créditos de la canción",
                    color = Color(0xFF1ED760),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = displayTitle,
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = displayArtist,
                    color = Color(0xFFB3B3B3),
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onDismiss) {
                Icon(Icons.Rounded.Close, contentDescription = "Cerrar", tint = Color.White)
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        HorizontalDivider(color = Color.White.copy(alpha = 0.1f))
        Spacer(modifier = Modifier.height(12.dp))

        if (isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 32.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = Color(0xFF1ED760))
            }
        } else {
            CreditRowItem(
                label = "Intérprete principal",
                value = displayArtist,
                actionLabel = "Ver artista",
                onClick = { onArtistClick(displayArtist) }
            )

            val bId = credits?.albumBrowseId
            val aTitle = credits?.albumTitle
            if (!bId.isNullOrBlank() && !aTitle.isNullOrBlank()) {
                CreditRowItem(
                    label = "Álbum",
                    value = aTitle,
                    actionLabel = "Ir al álbum",
                    onClick = {
                        onAlbumClick(
                            bId,
                            aTitle,
                            credits.albumArtist ?: displayArtist,
                            credits.albumThumbnail ?: (song.mediaMetadata.artworkUri?.toString() ?: "")
                        )
                    }
                )
            }

            credits?.roleCredits?.forEach { (role, names) ->
                CreditRowItem(label = role, value = names)
            }

            credits?.labelOrDistributor?.let { label ->
                CreditRowItem(label = "Sello / Distribución", value = label)
            }

            credits?.copyright?.let { copy ->
                CreditRowItem(label = "Derechos fonográficos", value = copy)
            }

            val metaParts = buildList {
                credits?.releaseDate?.let { add("Lanzamiento: $it") }
                if (durationMs > 0) add("Duración: ${formatTime(durationMs)}")
                credits?.viewCountText?.let { add(it) }
            }
            if (metaParts.isNotEmpty()) {
                CreditRowItem(
                    label = "Detalles de la pista",
                    value = metaParts.joinToString("\n")
                )
            }

            if (credits?.roleCredits.isNullOrEmpty() && !credits?.rawDescription.isNullOrBlank()) {
                CreditRowItem(
                    label = "Descripción / Notas",
                    value = credits!!.rawDescription!!
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun CreditRowItem(
    label: String,
    value: String,
    actionLabel: String? = null,
    onClick: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                color = Color(0xFFB3B3B3),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 20.sp
            )
        }
        if (actionLabel != null && onClick != null) {
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = actionLabel,
                color = Color(0xFF1ED760),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

private fun cleanLyricsTitle(raw: String): String =
    raw.replace(Regex("""\s*[\(\[][^\)\]]*[\)\]]"""), "").trim().ifBlank { raw.trim() }

private fun cleanLyricsArtist(raw: String): String =
    raw.split(",").first().trim().ifBlank { raw.trim() }

@Composable
private fun SheetMiniPlayer(
    mediaItem: MediaItem?,
    isPlaying: Boolean,
    onPlayPauseClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AsyncImage(
            model = mediaItem?.mediaMetadata?.artworkUri?.toString() ?: "",
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color.DarkGray)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = mediaItem?.mediaMetadata?.title?.toString() ?: "Sin título",
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = mediaItem?.mediaMetadata?.artist?.toString() ?: "Artista desconocido",
                color = Color(0xFFB3B3B3),
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(onClick = onPlayPauseClick, enabled = mediaItem != null) {
            Icon(
                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (isPlaying) "Pausar" else "Reproducir",
                tint = Color.White
            )
        }
    }
}

@Composable
private fun SongOverflowSheetContent(
    song: MediaItem,
    artistName: String?,
    durationMs: Long,
    isFavorite: Boolean,
    isPinned: Boolean,
    isDownloaded: Boolean,
    isDownloading: Boolean,
    onDismiss: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onShare: () -> Unit,
    onStartMix: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleDownload: () -> Unit,
    hasSourcePlaylist: Boolean = false,
    onGoToPlaylist: () -> Unit = {},
    onGoToArtist: () -> Unit,
    onGoToAlbum: () -> Unit,
    onShowCredits: () -> Unit,
    onTogglePinShortcut: () -> Unit,
    onReportOrHideSong: () -> Unit,
    onClearQueue: () -> Unit,
    onSleepTimer: () -> Unit
) {
    var isLiked by remember(song.mediaId) { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AsyncImage(
                model = song.mediaMetadata.artworkUri?.toString() ?: "",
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
                    text = song.mediaMetadata.title?.toString() ?: "Sin título",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${artistName ?: "Artista desconocido"} • ${formatTime(durationMs)}",
                    color = Color(0xFFB3B3B3),
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = { isLiked = !isLiked }) {
                Icon(
                    imageVector = if (isLiked) Icons.Rounded.ThumbUp else Icons.Rounded.ThumbUpOffAlt,
                    contentDescription = "Me gusta",
                    tint = if (isLiked) Color(0xFF1ED760) else Color.White
                )
            }
            IconButton(onClick = onDismiss) {
                Icon(Icons.Rounded.Close, contentDescription = "Cerrar", tint = Color.White)
            }
        }

        HorizontalDivider(color = Color.White.copy(alpha = 0.1f))

        // --- PÍLDORAS SUPERIORES ---
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OverflowQuickPill(
                icon = Icons.AutoMirrored.Rounded.PlaylistPlay,
                label = "A continuación",
                onClick = { onPlayNext(); onDismiss() }
            )
            OverflowQuickPill(
                icon = Icons.AutoMirrored.Rounded.Send,
                label = "Compartir",
                onClick = { onShare(); onDismiss() }
            )
        }

        OverflowGroupDivider()

        Column(modifier = Modifier.padding(vertical = 4.dp)) {
            // Grupo 1: reproducción
            OverflowMenuItem(
                icon = Icons.Rounded.AutoAwesome,
                label = "Mix inteligente",
                onClick = { onStartMix(); onDismiss() }
            )
            OverflowMenuItem(
                icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                label = "Agregar a la fila",
                onClick = { onAddToQueue(); onDismiss() }
            )
            OverflowMenuItem(
                icon = Icons.Rounded.Bedtime,
                label = "Temporizador de apagado",
                onClick = { onSleepTimer(); onDismiss() }
            )

            OverflowGroupDivider()

            // Grupo 2: biblioteca
            OverflowMenuItem(
                icon = if (isFavorite) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                label = if (isFavorite) "Quitar de la biblioteca" else "Guardar en la biblioteca",
                onClick = { onToggleFavorite(); onDismiss() }
            )
            OverflowMenuItem(
                icon = if (isDownloaded) Icons.Rounded.DownloadDone else Icons.Rounded.Download,
                label = if (isDownloaded) "Eliminar descarga" else "Descargar",
                enabled = !isDownloading,
                onClick = { onToggleDownload(); onDismiss() }
            )
            OverflowMenuItem(
                icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                label = "Agregar a playlist",
                onClick = { onAddToPlaylist(); onDismiss() }
            )
            OverflowMenuItem(
                icon = Icons.Rounded.PushPin,
                label = if (isPinned) "Quitar de Accesos directos" else "Fijar en Accesos directos",
                onClick = { onTogglePinShortcut(); onDismiss() }
            )

            OverflowGroupDivider()

            // Grupo 3: navegación e info
            if (hasSourcePlaylist) {
                OverflowMenuItem(
                    icon = Icons.AutoMirrored.Rounded.QueueMusic,
                    label = "Ir a la playlist",
                    onClick = { onGoToPlaylist(); onDismiss() }
                )
            }
            OverflowMenuItem(
                icon = Icons.Rounded.Album,
                label = "Ir al álbum",
                onClick = { onGoToAlbum(); onDismiss() }
            )
            OverflowMenuItem(
                icon = Icons.Rounded.Person,
                label = "Ir al artista",
                enabled = artistName != null,
                onClick = { onGoToArtist(); onDismiss() }
            )
            OverflowMenuItem(
                icon = Icons.Rounded.Groups,
                label = "Ver créditos de la canción",
                onClick = { onDismiss(); onShowCredits() }
            )

            OverflowGroupDivider()

            // Grupo 4: destructivas / secundarias
            OverflowMenuItem(
                icon = Icons.Rounded.Flag,
                label = "No recomendar / Ocultar canción",
                onClick = { onReportOrHideSong(); onDismiss() }
            )
            OverflowMenuItem(
                icon = Icons.Rounded.PlaylistRemove,
                label = "Descartar fila",
                onClick = { onClearQueue(); onDismiss() }
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun OverflowQuickPill(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true
) {
    val contentColor = if (enabled) Color.White else Color.White.copy(alpha = 0.4f)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.08f))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = label,
            color = contentColor,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun OverflowGroupDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(vertical = 4.dp),
        color = Color.White.copy(alpha = 0.08f)
    )
}

@Composable
private fun OverflowMenuItem(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (enabled) Color.White else Color.White.copy(alpha = 0.4f),
            modifier = Modifier.size(24.dp)
        )
        Spacer(modifier = Modifier.width(20.dp))
        Text(
            text = label,
            color = if (enabled) Color.White else Color.White.copy(alpha = 0.4f),
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun UpNextTabContent(
    queueSongs: List<SearchResult>,
    queueCurrentIndex: Int,
    isPlaying: Boolean,
    onSongClick: (Int) -> Unit,
    onSaveQueueClick: () -> Unit,
    onMoveItem: (from: Int, to: Int) -> Unit,
    autoplayEnabled: Boolean,
    onAutoplayToggle: (Boolean) -> Unit,
    sourceTitle: String? = null,
    onSourceClick: (() -> Unit)? = null
) {
    if (queueSongs.isEmpty()) {
        Text(
            text = "No hay canciones en la cola.",
            color = Color.Gray,
            modifier = Modifier.padding(horizontal = 20.dp)
        )
        return
    }

    val currentSong = queueSongs.getOrNull(queueCurrentIndex)

    var draggingIndex by remember { mutableStateOf<Int?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    val density = LocalDensity.current
    val rowHeightPx = with(density) { 60.dp.toPx() }
    val lowerBound = queueCurrentIndex + 1

    // La misma canción puede figurar varias veces. La clave de las demás se
    // mantiene estable cuando se reordena la cola arrastrando una fila.
    val rowKeys = remember(queueSongs) {
        val occurrences = mutableMapOf<String, Int>()
        queueSongs.map { song ->
            val occurrence = occurrences.getOrDefault(song.videoId, 0)
            occurrences[song.videoId] = occurrence + 1
            "${song.videoId}:$occurrence"
        }
    }
    val playedIndices = remember(queueCurrentIndex, queueSongs.size) {
        (0 until queueCurrentIndex.coerceAtMost(queueSongs.size)).toList()
    }
    val upcomingIndices = remember(lowerBound, queueSongs.size) {
        (lowerBound until queueSongs.size).toList()
    }

    LazyColumn(modifier = Modifier.fillMaxSize()) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .then(if (onSourceClick != null) Modifier.clickable(onClick = onSourceClick) else Modifier)
                ) {
                    Text(
                        text = "Reproduciendo desde",
                        color = Color(0xFFB3B3B3),
                        fontSize = 12.sp
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (onSourceClick != null) {
                                sourceTitle?.takeIf { it.isNotBlank() } ?: "Playlist"
                            } else {
                                "Tu cola"
                            },
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (onSourceClick != null) {
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = "Ir a la playlist",
                                tint = Color(0xFFB3B3B3),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.1f))
                        .clickable(onClick = onSaveQueueClick)
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = "Guardar", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
            }
        }

        items(playedIndices, key = { idx -> "played-${rowKeys[idx]}" }) { idx ->
            val song = queueSongs[idx]
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSongClick(idx) }
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AsyncImage(
                    model = song.thumbnail,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.DarkGray)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = song.title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(text = song.artist, color = Color(0xFFB3B3B3), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        if (currentSong != null) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 6.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF1ED760).copy(alpha = 0.16f))
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AsyncImage(
                        model = currentSong.thumbnail,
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
                            text = currentSong.title,
                            color = Color(0xFF1ED760),
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = currentSong.artist,
                            color = Color(0xFF1ED760).copy(alpha = 0.8f),
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    AudioWaveIndicator(isPlaying = isPlaying)
                }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(text = "Reproducir automáticamente", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text(
                        text = "Agrega contenido similar para escucharlo sin límites",
                        color = Color(0xFFB3B3B3),
                        fontSize = 12.sp,
                        lineHeight = 16.sp
                    )
                }
                Switch(
                    checked = autoplayEnabled,
                    onCheckedChange = {
                        onAutoplayToggle(it)
                        AppSettings.updateAutoplay(it)
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = Color(0xFF1ED760)
                    )
                )
            }
        }

        item { Spacer(modifier = Modifier.height(4.dp)) }

        item { Spacer(modifier = Modifier.height(8.dp)) }
        item { HorizontalDivider(color = Color.White.copy(alpha = 0.08f)) }
        item { Spacer(modifier = Modifier.height(4.dp)) }

        items(upcomingIndices, key = { idx -> "upcoming-${rowKeys[idx]}" }) { index ->
            val song = queueSongs[index]
            val isDragging = draggingIndex == index

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .zIndex(if (isDragging) 1f else 0f)
                    .graphicsLayer { translationY = if (isDragging) dragOffset else 0f }
                    .background(if (isDragging) Color.White.copy(alpha = 0.08f) else Color.Transparent)
                    .clickable { onSongClick(index) }
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AsyncImage(
                    model = song.thumbnail,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.DarkGray)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = song.title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(text = song.artist, color = Color(0xFFB3B3B3), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Icon(
                    imageVector = Icons.Rounded.DragHandle,
                    contentDescription = "Reordenar",
                    tint = Color(0xFFB3B3B3),
                    modifier = Modifier
                        .pointerInput(index, lowerBound, queueSongs.size) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = {
                                    draggingIndex = index
                                    dragOffset = 0f
                                },
                                onDragEnd = {
                                    draggingIndex = null
                                    dragOffset = 0f
                                },
                                onDragCancel = {
                                    draggingIndex = null
                                    dragOffset = 0f
                                }
                            ) { change, dragAmount ->
                                change.consume()
                                val from = draggingIndex ?: return@detectDragGesturesAfterLongPress
                                dragOffset += dragAmount.y

                                if (dragOffset > rowHeightPx / 2) {
                                    val target = reorderTarget(from, lowerBound, queueSongs.size, forward = true)
                                    if (target != null) {
                                        onMoveItem(from, target)
                                        draggingIndex = target
                                        dragOffset -= rowHeightPx
                                    }
                                } else if (dragOffset < -rowHeightPx / 2) {
                                    val target = reorderTarget(from, lowerBound, queueSongs.size, forward = false)
                                    if (target != null) {
                                        onMoveItem(from, target)
                                        draggingIndex = target
                                        dragOffset += rowHeightPx
                                    }
                                }
                            }
                        }
                )
            }
        }

        item { Spacer(modifier = Modifier.height(24.dp)) }
    }
}

private fun reorderTarget(from: Int, lowerBound: Int, size: Int, forward: Boolean): Int? {
    val target = if (forward) from + 1 else from - 1
    if (target < lowerBound || target >= size) return null
    return target
}

@Composable
private fun AudioWaveIndicator(
    isPlaying: Boolean,
    tint: Color = Color(0xFF1ED760),
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "audioWave")
    val bar1 by transition.animateFloat(
        initialValue = 0.3f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(420, easing = LinearEasing), RepeatMode.Reverse),
        label = "bar1"
    )
    val bar2 by transition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(500, delayMillis = 120, easing = LinearEasing), RepeatMode.Reverse),
        label = "bar2"
    )
    val bar3 by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(tween(360, delayMillis = 200, easing = LinearEasing), RepeatMode.Reverse),
        label = "bar3"
    )

    val heights = if (isPlaying) listOf(bar1, bar2, bar3) else listOf(0.4f, 0.7f, 0.4f)

    Row(
        modifier = modifier.height(16.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        heights.forEach { h ->
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .fillMaxHeight(h)
                    .clip(RoundedCornerShape(2.dp))
                    .background(tint)
            )
        }
    }
}

@Composable
private fun PlayerLyricsPeekCard(
    lyrics: LyricsResult?,
    positionMs: Long,
    cardTint: Color,
    onOpenImmersive: () -> Unit,
    onOpenSheet: () -> Unit
) {
    val preview = when (lyrics) {
        is LyricsResult.Synced -> {
            val idx = LyricsRepository.currentLineIndex(lyrics.lines, positionMs + 220L)
            when {
                idx >= 0 -> lyrics.lines.getOrNull(idx)?.text?.takeIf { it.isNotBlank() } ?: "♪ • • •"
                else -> lyrics.lines.firstOrNull { it.text.isNotBlank() }?.text
            }
        }
        is LyricsResult.PlainOnly -> lyrics.text.lineSequence().firstOrNull { it.isNotBlank() }
        is LyricsResult.NotFound -> "Tocar para buscar letra manualmente"
        else -> null
    }
    val blendedBg = Color(
        red = (cardTint.red * 0.42f + 0.08f).coerceIn(0f, 1f),
        green = (cardTint.green * 0.42f + 0.06f).coerceIn(0f, 1f),
        blue = (cardTint.blue * 0.42f + 0.08f).coerceIn(0f, 1f),
        alpha = 0.94f
    )
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .clickable(onClick = onOpenImmersive),
        shape = RoundedCornerShape(18.dp),
        color = blendedBg
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (lyrics is LyricsResult.Synced) "Letra sincronizada" else "Letra",
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (lyrics is LyricsResult.Synced) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color.White.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = "EN VIVO",
                                color = Color.White,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                if (!preview.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(5.dp))
                    Text(
                        preview,
                        color = Color.White.copy(alpha = 0.86f),
                        fontSize = 14.sp,
                        fontWeight = if (lyrics is LyricsResult.Synced) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(onClick = onOpenSheet, modifier = Modifier.size(38.dp)) {
                Icon(Icons.Rounded.Translate, contentDescription = "Abrir hoja de letra y similares", tint = Color.White)
            }
            IconButton(onClick = onOpenImmersive, modifier = Modifier.size(38.dp)) {
                Icon(Icons.Rounded.OpenInFull, contentDescription = "Abrir letra inmersiva", tint = Color.White)
            }
        }
    }
}

@Composable
private fun PlayerScrollSections(
    modifier: Modifier = Modifier,
    mediaItem: MediaItem?,
    lyrics: LyricsResult?,
    positionMs: Long,
    similarSongs: List<SearchResult>,
    isLoadingSimilar: Boolean,
    artistDetails: ArtistDetails?,
    isLoadingArtist: Boolean,
    onSeek: (Long) -> Unit,
    onRetryLyrics: () -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenLyricsPicker: () -> Unit,
    lyricsCardTint: Color,
    onArtistClick: (String) -> Unit,
    onAlbumClick: (String, String, String, String) -> Unit,
    onPlaySimilar: (List<SearchResult>, Int) -> Unit,
    onAddToPlaylist: (SearchResult) -> Unit
) {
    val artistName = mediaItem?.mediaMetadata?.artist?.toString().orEmpty()
    val title = mediaItem?.mediaMetadata?.title?.toString().orEmpty()
    val accent = Color(AppSettings.accentColorHex)

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        item(key = "lyrics_$title") {
            PlayerLyricsScrollSection(
                title = title,
                artist = artistName,
                lyrics = lyrics,
                positionMs = positionMs,
                cardTint = lyricsCardTint,
                onSeek = onSeek,
                onRetry = onRetryLyrics,
                onOpenLyrics = onOpenLyrics,
                onOpenLyricsPicker = onOpenLyricsPicker
            )
        }

        item(key = "artist_$artistName") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Explorar artista", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF242424))
                        .clickable(enabled = artistName.isNotBlank()) { onArtistClick(artistName) }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AsyncImage(
                        model = artistDetails?.thumbnail
                            ?: mediaItem?.mediaMetadata?.artworkUri?.toString().orEmpty(),
                        contentDescription = artistName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(52.dp).clip(CircleShape).background(Color.DarkGray)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(artistName.ifBlank { "Artista" }, color = Color.White, fontWeight = FontWeight.Bold)
                        Text(
                            when {
                                isLoadingArtist -> "Cargando información del artista…"
                                !artistDetails?.subscriberCount.isNullOrBlank() -> "${artistDetails?.subscriberCount} suscriptores"
                                !artistDetails?.bio.isNullOrBlank() -> artistDetails?.bio.orEmpty().take(110)
                                else -> "Ver perfil del artista"
                            },
                            color = Color(0xFFB3B3B3),
                            fontSize = 12.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(Icons.Rounded.ChevronRight, contentDescription = "Abrir artista", tint = Color.White)
                }
                artistDetails?.albums?.takeIf { it.isNotEmpty() }?.let { albums ->
                    Text("Álbumes", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(albums.take(8), key = { it.browseId }) { album ->
                            Column(
                                modifier = Modifier
                                    .width(126.dp)
                                    .clickable { onAlbumClick(album.browseId, album.title, artistName, album.thumbnail) }
                            ) {
                                AsyncImage(
                                    model = album.thumbnail,
                                    contentDescription = album.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(126.dp).clip(RoundedCornerShape(9.dp)).background(Color.DarkGray)
                                )
                                Spacer(modifier = Modifier.height(5.dp))
                                Text(album.title, color = Color.White, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }

        item(key = "similar_songs_$title") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Similares", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    if (isLoadingSimilar && similarSongs.isEmpty()) {
                        CircularProgressIndicator(color = accent, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    }
                }
                if (similarSongs.isEmpty() && !isLoadingSimilar) {
                    Text("Todavía no hay recomendaciones para mostrar.", color = Color(0xFFB3B3B3), fontSize = 13.sp)
                } else {
                    similarSongs.take(10).forEachIndexed { index, song ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onPlaySimilar(similarSongs, index) }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AsyncImage(
                                model = song.thumbnail,
                                contentDescription = song.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(46.dp).clip(RoundedCornerShape(6.dp)).background(Color.DarkGray)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(song.title, color = Color.White, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(song.artist, color = Color(0xFFB3B3B3), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            IconButton(onClick = { onAddToPlaylist(song) }, modifier = Modifier.size(40.dp)) {
                                Icon(Icons.Rounded.AddCircleOutline, contentDescription = "Agregar ${song.title} a playlist", tint = Color.White)
                            }
                        }
                    }
                }
            }
        }

    }
}

@Composable
private fun PlayerLyricsScrollSection(
    title: String,
    artist: String,
    lyrics: LyricsResult?,
    positionMs: Long,
    cardTint: Color,
    onSeek: (Long) -> Unit,
    onRetry: () -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenLyricsPicker: () -> Unit
) {
    val context = LocalContext.current
    val translator = remember(context) { androidLyricsTranslator(context) }
    var controlsVisible by remember(title, artist) { mutableStateOf(false) }
    var mode by remember(title, artist) { mutableStateOf(LyricsDisplayMode.ORIGINAL) }
    var source by remember(title, artist) { mutableStateOf<String?>(null) }
    var target by rememberSaveable { mutableStateOf("es") }
    var retry by remember(title, artist) { mutableIntStateOf(0) }
    val hasLyrics = lyrics is LyricsResult.Synced || lyrics is LyricsResult.PlainOnly
    val translationResult = rememberLyricsTranslationResult(
        translator, "$title|$artist", lyrics, source, target, hasLyrics && mode != LyricsDisplayMode.ORIGINAL, retry
    )
    val translation = (translationResult as? LyricsTranslationResult.Ready)?.translation

    val cardBg = Color(
        red = (cardTint.red * 0.42f + 0.08f).coerceIn(0f, 1f),
        green = (cardTint.green * 0.42f + 0.06f).coerceIn(0f, 1f),
        blue = (cardTint.blue * 0.42f + 0.08f).coerceIn(0f, 1f),
        alpha = 0.96f
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(cardBg)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Letra", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                Text("$title · $artist", color = Color.White.copy(alpha = 0.68f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = onOpenLyricsPicker, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Rounded.ManageSearch, contentDescription = "Elegir otra letra", tint = Color.White, modifier = Modifier.size(20.dp))
            }
            TextButton(onClick = { controlsVisible = !controlsVisible }, enabled = hasLyrics) {
                Icon(Icons.Rounded.Translate, contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
                Spacer(modifier = Modifier.width(5.dp))
                Text("Traducir", color = Color.White, fontSize = 12.sp)
            }
        }
        if (controlsVisible && hasLyrics) {
            LyricsTranslationControls(
                translator.languages, mode, source, target, translationResult,
                onMode = { mode = it },
                onSource = { source = it },
                onTarget = { target = it },
                onRetry = { retry++ }
            )
        }

        when (lyrics) {
            null -> Text("Cargando letra…", color = Color.White.copy(alpha = 0.75f), fontSize = 14.sp)
            is LyricsResult.NotFound -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("No se encontró una letra automática para esta versión.", color = Color.White.copy(alpha = 0.75f), fontSize = 14.sp)
                TextButton(onClick = onOpenLyricsPicker) {
                    Icon(Icons.Rounded.Search, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Buscar letra manualmente", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
            is LyricsResult.Error -> Row(verticalAlignment = Alignment.CenterVertically) {
                Text("No se pudo cargar la letra.", color = Color.White.copy(alpha = 0.75f), fontSize = 14.sp, modifier = Modifier.weight(1f))
                TextButton(onClick = onRetry) { Text("Reintentar", color = Color.White) }
            }
            is LyricsResult.PlainOnly -> {
                val lines = lyrics.text.lines().filter { it.isNotBlank() }
                val shown = lines.indices.take(5)
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.clickable(onClick = onOpenLyrics)
                ) {
                    shown.forEach { index ->
                        Text(
                            translation?.displayLine(lines[index], index, mode) ?: lines[index],
                            color = Color.White.copy(alpha = 0.90f),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = 22.sp
                        )
                    }
                }
            }
            is LyricsResult.Synced -> {
                val currentIndex = if (lyrics.lines.isEmpty()) -1 else
                    LyricsRepository.currentLineIndex(lyrics.lines, positionMs + 220L).coerceIn(0, lyrics.lines.lastIndex)
                val indexes = if (currentIndex < 0) emptyList() else
                    ((currentIndex - 1).coerceAtLeast(0)..(currentIndex + 3).coerceAtMost(lyrics.lines.lastIndex)).toList()
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (indexes.isEmpty()) {
                        Text("♪ • • •", color = Color.White.copy(alpha = 0.75f), fontSize = 16.sp)
                    }
                    indexes.forEach { index ->
                        val isCurrent = index == currentIndex
                        Text(
                            (translation?.displayLine(lyrics.lines[index].text, index, mode) ?: lyrics.lines[index].text).ifBlank { "♪ • • •" },
                            color = if (isCurrent) Color.White else Color.White.copy(alpha = 0.55f),
                            fontSize = if (isCurrent) 18.sp else 15.sp,
                            fontWeight = if (isCurrent) FontWeight.ExtraBold else FontWeight.Medium,
                            lineHeight = 24.sp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onSeek(lyrics.lines[index].timeMs) }
                                .padding(vertical = 2.dp)
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (hasLyrics) {
                TextButton(onClick = onOpenLyrics) {
                    Icon(Icons.Rounded.OpenInFull, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Abrir letra interactiva", color = Color.White, fontWeight = FontWeight.Bold)
                }
            } else if (lyrics == null) {
                TextButton(onClick = onRetry) { Text("Reintentar", color = Color.White) }
            }
            TextButton(onClick = onOpenLyricsPicker) {
                Text("Otra letra", color = Color.White.copy(alpha = 0.88f), fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun LyricsTabContent(
    mediaItem: MediaItem?,
    result: LyricsResult?,
    positionMs: Long,
    onSeek: (Long) -> Unit,
    onRetry: () -> Unit,
    onShare: () -> Unit
) {
    val defaultOffset = AppSettings.defaultLyricsOffsetMs
    var lyricsOffsetMs by remember(mediaItem?.mediaId, defaultOffset) {
        mutableLongStateOf(defaultOffset)
    }
    val adjustedPosition = positionMs + lyricsOffsetMs
    val fontSizeSp = AppSettings.lyricsFontSizeSp
    val centered = AppSettings.lyricsCentered
    val accentColor = Color(AppSettings.accentColorHex)

    val context = LocalContext.current
    val translator = remember(context) { androidLyricsTranslator(context) }
    val trackId = mediaItem?.mediaId
    var mode by remember(trackId) { mutableStateOf(LyricsDisplayMode.ORIGINAL) }
    var source by remember(trackId) { mutableStateOf<String?>(null) }
    var target by rememberSaveable { mutableStateOf("es") }
    var retryTranslation by remember(trackId) { mutableIntStateOf(0) }
    val hasLyrics = result is LyricsResult.Synced || result is LyricsResult.PlainOnly
    val requested = hasLyrics && mode != LyricsDisplayMode.ORIGINAL
    val translationResult =
        rememberLyricsTranslationResult(translator, trackId, result, source, target, requested, retryTranslation)
    val translation = (translationResult as? LyricsTranslationResult.Ready)?.translation

    Box(modifier = Modifier.fillMaxSize()) {
        AsyncImage(
            model = mediaItem?.mediaMetadata?.artworkUri?.toString() ?: "",
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .blur(40.dp)
                .background(Color.DarkGray)
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.55f))
        )

        Column(Modifier.fillMaxSize()) {
            if (hasLyrics) {
                LyricsTranslationControls(
                    translator.languages, mode, source, target, translationResult,
                    onMode = { mode = it }, onSource = { source = it }, onTarget = { target = it },
                    onRetry = { retryTranslation++ }
                )
            }
            Box(Modifier.weight(1f)) {
                LyricsBody(result, adjustedPosition, fontSizeSp, centered, mode, translation, onSeek, onRetry)
            }
        }

        // Control de sincronización manual (solo para letras sincronizadas): píldora sólida,
        // centrada y por encima del nivel del FAB de compartir (20 dp de margen + 56 dp de alto)
        // para que no se solape con él ni deje pasar la letra por detrás.
        if (result is LyricsResult.Synced) {
            val offsetLabel = when {
                lyricsOffsetMs == 0L -> "Sync"
                lyricsOffsetMs > 0 -> "Sync +${lyricsOffsetMs / 1000.0}s"
                else -> "Sync ${lyricsOffsetMs / 1000.0}s"
            }
            Surface(
                shape = CircleShape,
                color = Color.Black,
                border = BorderStroke(1.dp, accentColor.copy(alpha = 0.55f)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 88.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { lyricsOffsetMs -= 500L },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Remove,
                            contentDescription = "Restar 0,5 segundos",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    // Tocar el estado vuelve el desfase a cero
                    Text(
                        text = offsetLabel,
                        color = if (lyricsOffsetMs == 0L) accentColor else Color(0xFFFFCC00),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        modifier = Modifier
                            .widthIn(min = 84.dp)
                            .clip(CircleShape)
                            .clickable { lyricsOffsetMs = 0L }
                            .padding(horizontal = 8.dp, vertical = 8.dp)
                    )
                    IconButton(
                        onClick = { lyricsOffsetMs += 500L },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Sumar 0,5 segundos",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = onShare,
            containerColor = Color.White,
            contentColor = Color.Black,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
        ) {
            Icon(Icons.Rounded.Share, contentDescription = "Compartir")
        }
    }
}

@Composable
private fun LyricsBody(
    result: LyricsResult?,
    positionMs: Long,
    fontSizeSp: Int,
    centered: Boolean,
    mode: LyricsDisplayMode,
    translation: TranslatedLyrics?,
    onSeek: (Long) -> Unit,
    onRetry: () -> Unit
) {
    when (result) {
        null -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Color(0xFF1ED760))
            }
        }
        is LyricsResult.Synced -> {
            SyncedLyrics(
                lines = result.lines,
                positionMs = positionMs,
                fontSizeSp = fontSizeSp,
                centered = centered,
                onSeek = onSeek, mode = mode, translation = translation
            )
        }
        is LyricsResult.PlainOnly -> {
            val text = remember(result, translation, mode) { translation?.displayPlain(result.text, mode) ?: result.text }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 28.dp, end = 28.dp, top = 24.dp, bottom = 120.dp),
                horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start
            ) {
                Text(
                    text = text,
                    color = Color.White,
                    fontSize = fontSizeSp.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = (fontSizeSp + 8).sp,
                    textAlign = if (centered) TextAlign.Center else TextAlign.Start
                )
            }
        }
        is LyricsResult.NotFound -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 32.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No se encontró letra para esta canción.",
                    color = Color.White,
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center
                )
            }
        }
        is LyricsResult.Error -> {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "No se pudo cargar la letra. Revisá tu conexión.",
                    color = Color.White,
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(12.dp))
                TextButton(onClick = onRetry) {
                    Text(text = "Reintentar", color = Color(0xFF1ED760), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun SyncedLyrics(
    lines: List<LyricLine>,
    positionMs: Long,
    fontSizeSp: Int,
    centered: Boolean,
    onSeek: (Long) -> Unit,
    mode: LyricsDisplayMode,
    translation: TranslatedLyrics?
) {
    val listState = rememberLazyListState()
    // Modifier.blur usa RenderEffect: solo funciona en Android 12 (API 31) o superior.
    // En versiones anteriores se omite y el foco queda solo con la opacidad reducida.
    val canBlur = remember { Build.VERSION.SDK_INT >= Build.VERSION_CODES.S }
    // Look-ahead de 350ms para compensar la latencia visual del scroll
    val currentIndex = LyricsRepository.currentLineIndex(lines, positionMs)

    LaunchedEffect(lines) {
        listState.scrollToItem(0)
    }
    LaunchedEffect(lines, currentIndex) {
        if (currentIndex >= 0) listState.animateScrollToItem(currentIndex)
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 28.dp, end = 28.dp, top = 40.dp, bottom = 220.dp)
    ) {
        itemsIndexed(lines) { index, line ->
            val isCurrent = index == currentIndex
            // Efecto foco (estilo Apple Music): la línea activa va nítida y opaca; las demás
            // (pasadas y futuras) quedan al 35% de opacidad y con un desenfoque sutil.
            val lineAlpha by animateFloatAsState(
                targetValue = if (isCurrent) 1f else 0.35f,
                animationSpec = tween(durationMillis = 300),
                label = "lyricLineAlpha"
            )
            val lineBlur by animateDpAsState(
                targetValue = if (isCurrent || !canBlur) 0.dp else 2.5.dp,
                animationSpec = tween(durationMillis = 300),
                label = "lyricLineBlur"
            )
            val activeSize = (fontSizeSp + 2).coerceIn(18, 34).sp
            val inactiveSize = (fontSizeSp - 2).coerceIn(14, 28).sp
            Text(
                text = (translation?.displayLine(line.text, index, mode) ?: line.text).ifBlank { "♪" },
                color = Color.White,
                fontSize = if (isCurrent) activeSize else inactiveSize,
                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold,
                lineHeight = (fontSizeSp + 8).sp,
                textAlign = if (centered) TextAlign.Center else TextAlign.Start,
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(lineAlpha)
                    .then(if (lineBlur.value > 0.01f) Modifier.blur(lineBlur) else Modifier)
                    .clickable { onSeek(line.timeMs) }
                    .padding(vertical = 10.dp)
            )
        }
    }
}

@Composable
private fun SimilarTabContent(
    currentMediaItem: MediaItem?,
    isLoading: Boolean,
    songs: List<SearchResult>,
    artistDetails: ArtistDetails?,
    isLoadingArtistDetails: Boolean,
    creditsInfo: SongCreditsInfo?,
    onOpenSongDetails: () -> Unit,
    onArtistClick: (String) -> Unit,
    onAlbumClick: (String, String, String, String) -> Unit,
    onSongClick: (List<SearchResult>, Int) -> Unit
) {
    val context = LocalContext.current
    val currentId = currentMediaItem?.mediaId.orEmpty()
    val rawTitle = currentMediaItem?.mediaMetadata?.title?.toString().orEmpty()
    val rawArtist = currentMediaItem?.mediaMetadata?.artist?.toString().orEmpty()
    val cleanTitle = remember(rawTitle) { cleanLyricsTitle(rawTitle) }
    val cleanArtist = remember(rawArtist) { cleanLyricsArtist(rawArtist) }

    var relatedPlaylists by remember(currentId) { mutableStateOf<List<MoodPlaylist>>(emptyList()) }
    var otherVersions by remember(currentId) { mutableStateOf<List<SearchResult>>(emptyList()) }
    var similarArtists by remember(currentId) { mutableStateOf<List<ArtistDetails>>(emptyList()) }
    var bioExpanded by remember(artistDetails?.name) { mutableStateOf(false) }

    LaunchedEffect(currentId) {
        if (currentId.isBlank()) return@LaunchedEffect
        withContext(Dispatchers.IO) {
            val playlistsDeferred = async {
                YTMusicApi.searchPlaylists("$cleanArtist mix").ifEmpty {
                    YTMusicApi.searchPlaylists(cleanTitle)
                }
            }
            val versionsDeferred = async {
                YTMusicApi.searchSongs("$cleanTitle $cleanArtist live remix")
                    .filter { it.videoId != currentId }
                    .take(8)
            }
            relatedPlaylists = playlistsDeferred.await()
            otherVersions = versionsDeferred.await()
        }
    }

    LaunchedEffect(songs, cleanArtist) {
        if (songs.isEmpty()) return@LaunchedEffect
        val candidateNames = songs
            .map { it.artist.split(",", "&", "•").first().trim() }
            .filter { it.isNotBlank() && !it.equals(cleanArtist, ignoreCase = true) }
            .distinctBy { it.lowercase() }
            .take(6)

        similarArtists = withContext(Dispatchers.IO) {
            coroutineScope {
                candidateNames.map { name ->
                    async { YTMusicApi.getArtistDetails(name) }
                }.awaitAll().filterNotNull()
            }
        }
    }

    if (isLoading && songs.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = Color(0xFF1ED760))
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        // 1. "Esto también te va a gustar"
        if (songs.isNotEmpty()) {
            item {
                Column {
                    Text(
                        text = "Esto también te va a gustar",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                    )
                    val chunkedSongs = remember(songs) { songs.chunked(4) }
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        items(chunkedSongs) { columnSongs ->
                            Column(
                                modifier = Modifier.width(305.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                columnSongs.forEach { song ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable {
                                                onSongClick(songs, songs.indexOf(song).coerceAtLeast(0))
                                            },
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
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = song.artist,
                                                color = Color(0xFFB3B3B3),
                                                fontSize = 12.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                PlaybackQueue.insertNext(song)
                                                Toast.makeText(
                                                    context,
                                                    "La canción se reproducirá a continuación",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.PlaylistPlay,
                                                contentDescription = "Reproducir a continuación",
                                                tint = Color.White
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. "Playlists para ti"
        if (relatedPlaylists.isNotEmpty()) {
            item {
                Column {
                    Text(
                        text = "Playlists para ti",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        items(relatedPlaylists, key = { it.browseId }) { pl ->
                            Column(
                                modifier = Modifier
                                    .width(150.dp)
                                    .clickable {
                                        onAlbumClick(pl.browseId, pl.title, pl.subtitle, pl.thumbnail)
                                    }
                            ) {
                                AsyncImage(
                                    model = pl.thumbnail,
                                    contentDescription = pl.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(150.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color.DarkGray)
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = pl.title,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Playlist • ${pl.subtitle}",
                                    color = Color(0xFFB3B3B3),
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. "Otras versiones"
        if (otherVersions.isNotEmpty()) {
            item {
                Column {
                    Text(
                        text = "Otras versiones",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                    )
                    otherVersions.forEach { song ->
                        val lower = song.title.lowercase()
                        val badge = when {
                            lower.contains("remix") -> "REMIX"
                            lower.contains("acústic") || lower.contains("acustic") || lower.contains("acoustic") || lower.contains("unplugged") -> "ACÚSTICO"
                            else -> "EN VIVO"
                        }
                        val secondaryText = listOfNotNull(
                            song.artist.takeIf { it.isNotBlank() },
                            song.views.takeIf { it.isNotBlank() } ?: song.durationText.takeIf { it.isNotBlank() }
                        ).joinToString(" • ")

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSongClick(otherVersions, otherVersions.indexOf(song).coerceAtLeast(0))
                                }
                                .padding(horizontal = 20.dp, vertical = 6.dp),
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
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(Color.White.copy(alpha = 0.14f))
                                            .padding(horizontal = 5.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = badge,
                                            color = Color.White,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = secondaryText,
                                        color = Color(0xFFB3B3B3),
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            IconButton(
                                onClick = {
                                    PlaybackQueue.insertNext(song)
                                    Toast.makeText(
                                        context,
                                        "La canción se reproducirá a continuación",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.PlaylistPlay,
                                    contentDescription = "Reproducir a continuación",
                                    tint = Color.White
                                )
                            }
                        }
                    }
                }
            }
        }

        // 4. "Artistas similares"
        if (similarArtists.isNotEmpty()) {
            item {
                Column {
                    Text(
                        text = "Artistas similares",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        items(similarArtists, key = { it.name }) { artist ->
                            Column(
                                modifier = Modifier
                                    .width(136.dp)
                                    .clickable { onArtistClick(artist.name) },
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                AsyncImage(
                                    model = artist.thumbnail,
                                    contentDescription = artist.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(136.dp)
                                        .clip(CircleShape)
                                        .background(Color.DarkGray)
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = artist.name,
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                                artist.subscriberCount?.let { subs ->
                                    Text(
                                        text = "$subs suscriptores",
                                        color = Color(0xFFB3B3B3),
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 5. "MÁS DE [Nombre del Artista]"
        val albums = artistDetails?.albums.orEmpty()
        if (albums.isNotEmpty() && artistDetails != null) {
            item {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AsyncImage(
                            model = artistDetails.thumbnail,
                            contentDescription = artistDetails.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(Color.DarkGray)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "MÁS DE",
                                color = Color(0xFFB3B3B3),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = artistDetails.name,
                                color = Color.White,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        items(albums, key = { it.browseId }) { album ->
                            Column(
                                modifier = Modifier
                                    .width(150.dp)
                                    .clickable {
                                        onAlbumClick(
                                            album.browseId,
                                            album.title,
                                            artistDetails.name,
                                            album.thumbnail
                                        )
                                    }
                            ) {
                                AsyncImage(
                                    model = album.thumbnail,
                                    contentDescription = album.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(150.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color.DarkGray)
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = album.title,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Álbum • ${album.subtitle}",
                                    color = Color(0xFFB3B3B3),
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // 6. "Detalles de la canción"
        item {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                Text(
                    text = "Detalles de la canción",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
                Spacer(modifier = Modifier.height(10.dp))
                val cover = creditsInfo?.albumThumbnail?.takeIf { it.isNotBlank() }
                    ?: currentMediaItem?.mediaMetadata?.artworkUri?.toString().orEmpty()
                val albumTitle = creditsInfo?.albumTitle?.takeIf { it.isNotBlank() } ?: rawTitle
                val releaseAndViews = listOfNotNull(
                    creditsInfo?.viewCountText,
                    creditsInfo?.releaseDate
                ).joinToString(" • ").ifBlank { "Tocar para ver créditos completos" }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                        .clickable { onOpenSongDetails() }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AsyncImage(
                        model = cover,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(72.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.DarkGray)
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = albumTitle,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "$rawArtist - $rawTitle",
                            color = Color(0xFFD0D0D0),
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = releaseAndViews,
                            color = Color(0xFFA7A7A7),
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // 7. "Acerca del artista"
        item {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                Text(
                    text = "Acerca del artista",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
                Spacer(modifier = Modifier.height(10.dp))
                when {
                    isLoadingArtistDetails -> {
                        CircularProgressIndicator(
                            color = Color(0xFF1ED760),
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    artistDetails?.bio.isNullOrBlank() -> {
                        Text(
                            text = "No hay biografía disponible para este artista.",
                            color = Color.Gray,
                            fontSize = 13.sp
                        )
                    }
                    else -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { bioExpanded = !bioExpanded }
                        ) {
                            Text(
                                text = artistDetails!!.bio!!,
                                color = Color(0xFFDDDDDD),
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                maxLines = if (bioExpanded) Int.MAX_VALUE else 5,
                                overflow = TextOverflow.Ellipsis
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (bioExpanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = if (bioExpanded) "Contraer" else "Expandir",
                                    tint = Color.White,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerActionIcon(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
    enabled: Boolean = true,
    loading: Boolean = false
) {
    // Minimalista: solo el ícono (sin caja de fondo ni texto). `label` queda como
    // contentDescription para accesibilidad. Área táctil de 48 dp.
    IconButton(
        onClick = onClick,
        enabled = enabled && !loading,
        modifier = Modifier.size(48.dp)
    ) {
        if (loading) {
            CircularProgressIndicator(
                color = Color(0xFF1ED760),
                modifier = Modifier.size(24.dp),
                strokeWidth = 2.dp
            )
        } else {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (enabled) tint else tint.copy(alpha = 0.4f),
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

@Composable
private fun PlayerModeToggle(
    isVideoMode: Boolean,
    videoAvailable: Boolean,
    onSongModeClick: () -> Unit,
    onVideoModeClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(Color.Black.copy(alpha = 0.30f))
            .padding(2.dp)
    ) {
        Text(
            text = "Canción",
            color = if (isVideoMode) Color.White.copy(alpha = 0.8f) else Color.Black,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(if (isVideoMode) Color.Transparent else Color.White)
                .clickable(onClick = onSongModeClick)
                .padding(horizontal = 14.dp, vertical = 6.dp)
        )
        Text(
            text = "Video",
            color = if (isVideoMode) Color.Black else Color.White.copy(alpha = 0.8f),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(if (isVideoMode) Color.White else Color.Transparent)
                .clickable(enabled = videoAvailable, onClick = onVideoModeClick)
                .padding(horizontal = 14.dp, vertical = 6.dp)
        )
    }
}

private fun formatTime(ms: Long): String {
    val safeMs = ms.coerceAtLeast(0L)
    val totalSeconds = safeMs / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format(java.util.Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(java.util.Locale.ROOT, "%02d:%02d", minutes, seconds)
    }
}
