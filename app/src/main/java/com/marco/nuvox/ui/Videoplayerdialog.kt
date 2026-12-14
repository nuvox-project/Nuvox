@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.marco.nuvox.ui

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.view.SurfaceView
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.marco.nuvox.data.AppSettings
import com.marco.nuvox.data.DownloadStatus
import com.marco.nuvox.data.DownloadsStore
import com.marco.nuvox.data.SearchResult
import com.marco.nuvox.data.SponsorSegment
import com.marco.nuvox.data.VideoPlaybackSources
import com.marco.nuvox.data.VIDEO_USER_AGENT
import com.marco.nuvox.data.YTMusicApi
import com.marco.nuvox.data.downloadSong
import com.marco.nuvox.data.fetchSponsorBlockSegments
import com.marco.nuvox.player.PlaybackQueue
import com.marco.nuvox.player.SleepTimer
import com.marco.nuvox.player.bindPlayerSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

// Paleta oficial de Nuvox
private val NuvoxGreen = Color(0xFF1ED760)
private val NuvoxSheetDark = Color(0xFF161616)
private val NuvoxCardDark = Color(0xFF222222)
private val NuvoxBorderDark = Color(0xFF2E2E2E)
private val NuvoxTextWhite = Color(0xFFFFFFFF)
private val NuvoxTextSecondary = Color(0xFFA7A7A7)

private enum class VideoResizeMode(val label: String) {
    FIT("Ajustar"),
    FILL("Ampliar"),
    ZOOM("Zoom")
}

private enum class SettingsSubMenu {
    MAIN,
    QUALITY,
    SPEED,
    SLEEP_TIMER,
    DOWNLOAD
}

private fun buildVideoMediaSource(
    context: Context,
    sources: VideoPlaybackSources?,
    localVideoFile: File?,
    preferAdaptive: Boolean
): MediaSource? {
    if (localVideoFile != null && localVideoFile.exists()) {
        val localFactory = ProgressiveMediaSource.Factory(DefaultDataSource.Factory(context))
        return localFactory.createMediaSource(MediaItem.fromUri(Uri.fromFile(localVideoFile)))
    }
    if (sources == null) return null

    val httpFactory = DefaultHttpDataSource.Factory()
        .setUserAgent(VIDEO_USER_AGENT)
        .setAllowCrossProtocolRedirects(true)
    val sourceFactory = ProgressiveMediaSource.Factory(httpFactory)
    fun sourceFor(url: String): MediaSource = sourceFactory.createMediaSource(MediaItem.fromUri(url))

    val videoOnlyUrl = sources.videoOnlyUrl
    val audioUrl = sources.audioUrl
    val progressiveUrl = sources.progressiveUrl

    return when {
        preferAdaptive && videoOnlyUrl != null && audioUrl != null ->
            MergingMediaSource(sourceFor(videoOnlyUrl), sourceFor(audioUrl))
        progressiveUrl != null -> sourceFor(progressiveUrl)
        else -> null
    }
}

private fun formatVideoTime(ms: Long): String {
    val totalSeconds = (ms / 1000).coerceAtLeast(0)
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds)
    else "%02d:%02d".format(minutes, seconds)
}

@Composable
private fun DialogImmersiveMode(immersive: Boolean) {
    val dialogView = LocalView.current
    DisposableEffect(dialogView, immersive) {
        val provider = (dialogView.parent as? DialogWindowProvider)
            ?: (dialogView as? DialogWindowProvider)
        val window = provider?.window
        if (window != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                window.attributes = window.attributes.apply {
                    layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
            val controller = WindowCompat.getInsetsController(window, dialogView)
            controller.isAppearanceLightStatusBars = false
            controller.isAppearanceLightNavigationBars = false
            if (immersive) {
                controller.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose { }
    }
}

private class SessionVideoView(
    context: Context,
    private val sessionPlayer: Player,
    private val lifecycle: Lifecycle
) : PlayerView(context), DefaultLifecycleObserver {
    init {
        useController = false
        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FILL
        lifecycle.addObserver(this)
    }

    override fun onResume(owner: LifecycleOwner) {
        player = sessionPlayer
        setVideoTrackDisabled(false)
    }

    override fun onPause(owner: LifecycleOwner) {
        detachSession()
    }

    override fun onDestroy(owner: LifecycleOwner) {
        dispose()
    }

    fun dispose() {
        lifecycle.removeObserver(this)
        detachSession()
    }

    private fun detachSession() {
        if (player == null) return
        setVideoTrackDisabled(true)
        player = null
    }

    private fun setVideoTrackDisabled(disabled: Boolean) {
        sessionPlayer.trackSelectionParameters = sessionPlayer.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, disabled)
            .build()
    }
}

@Composable
fun VideoPlayerDialog(
    video: SearchResult,
    startPositionMs: Long = 0L,
    onDismiss: (Long) -> Unit,
    onPlayAudioInstead: (Long) -> Unit,
    onNextTrack: () -> Unit = {},
    onPreviousTrack: () -> Unit = {},
    onShare: () -> Unit = {},
    onToggleFavorite: () -> Unit = {},
    isFavorite: Boolean = false,
    onToggleDownload: () -> Unit = {},
    isDownloaded: Boolean = false,
    isDownloading: Boolean = false,
    onAddToQueue: () -> Unit = {},
    queueSongs: List<SearchResult> = emptyList(),
    queueCurrentIndex: Int = -1,
    onQueueItemClick: (Int) -> Unit = {},
    sessionPlayer: Player? = null
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val coroutineScope = rememberCoroutineScope()

    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    val localPlayer = remember(sessionPlayer) {
        if (sessionPlayer != null) null else ExoPlayer.Builder(context)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                true
            )
            .build()
    }
    val player: Player = sessionPlayer ?: checkNotNull(localPlayer)

    var sources by remember { mutableStateOf<VideoPlaybackSources?>(null) }
    val sourcesRef = rememberUpdatedState(sources)

    var selectedQualityHeight by remember {
        mutableIntStateOf(if (AppSettings.maxVideoHeight == 0) 720 else AppSettings.maxVideoHeight)
    }
    var reloadTrigger by remember { mutableIntStateOf(0) }

    var isResolving by remember { mutableStateOf(localPlayer != null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var isBuffering by remember { mutableStateOf(player.playbackState == Player.STATE_BUFFERING) }
    var isPlaying by remember { mutableStateOf(player.isPlaying) }
    var positionMs by remember { mutableLongStateOf(startPositionMs) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var videoAspect by remember { mutableFloatStateOf(16f / 9f) }
    var controlsVisible by remember { mutableStateOf(true) }
    var isLocked by remember { mutableStateOf(false) }
    var isSeeking by remember { mutableStateOf(false) }
    var seekValue by remember { mutableFloatStateOf(0f) }

    var resizeMode by remember { mutableStateOf(VideoResizeMode.FIT) }
    var repeatModeState by remember { mutableIntStateOf(player.repeatMode) }
    var autoplayEnabled by remember { mutableStateOf(AppSettings.autoplay) }

    var showSettingsSheet by remember { mutableStateOf(false) }
    var settingsSubMenu by remember { mutableStateOf(SettingsSubMenu.MAIN) }
    var showQueuePanel by remember { mutableStateOf(false) }
    val downloadVideos = rememberVideoDownloader()
    val downloadingIds by DownloadStatus.downloading.collectAsState()
    val videoProgress by videoDownloadProgress.collectAsState()
    var hidePlayedInQueue by remember { mutableStateOf(false) }

    val sleepRemainingMs by SleepTimer.remainingMillis.collectAsState()
    val hiddenQueueIds = remember { mutableStateListOf<String>() }

    // SponsorBlock
    var sponsorSegments by remember(video.videoId) { mutableStateOf<List<SponsorSegment>>(emptyList()) }
    val autoSkipSegments = AppSettings.sponsorBlockEnabled
    var activeSegment by remember { mutableStateOf<SponsorSegment?>(null) }

    // HUD de gestos (doble tap -10s/+10s, brillo y volumen)
    var gestureHudText by remember { mutableStateOf<String?>(null) }
    var gestureHudIcon by remember { mutableStateOf<ImageVector?>(null) }
    var gestureHudJob by remember { mutableStateOf<Job?>(null) }

    fun showHud(icon: ImageVector, text: String) {
        gestureHudIcon = icon
        gestureHudText = text
        gestureHudJob?.cancel()
        gestureHudJob = coroutineScope.launch {
            delay(850L)
            gestureHudText = null
        }
    }

    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }
    var brightnessLevel by remember {
        val current = activity?.window?.attributes?.screenBrightness ?: -1f
        mutableFloatStateOf(if (current in 0.05f..1f) current else 0.6f)
    }

    var isLandscapeLocked by remember { mutableStateOf(false) }
    DisposableEffect(activity) {
        val originalOrientation = activity?.requestedOrientation
        val originalBrightness = activity?.window?.attributes?.screenBrightness
        onDispose {
            activity?.requestedOrientation =
                originalOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            if (originalBrightness != null) {
                activity.window?.attributes = activity.window?.attributes?.apply {
                    screenBrightness = originalBrightness
                }
            }
        }
    }

    fun toggleScreenRotation() {
        val targetLandscape = !isLandscape && !isLandscapeLocked
        isLandscapeLocked = targetLandscape
        activity?.requestedOrientation = if (targetLandscape) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
    }

    val density = LocalDensity.current
    val swipeThresholdPx = with(density) { 80.dp.toPx() }
    var horizontalDragAccum by remember { mutableFloatStateOf(0f) }

    DisposableEffect(player) {
        val unbindSettings = localPlayer?.let(::bindPlayerSettings)
        var triedProgressiveFallback = false

        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    durationMs = player.duration.coerceAtLeast(0L)
                    if (sessionPlayer != null) errorMessage = null
                } else if (localPlayer != null && playbackState == Player.STATE_ENDED && autoplayEnabled) {
                    onNextTrack()
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                errorMessage = null
                durationMs = player.duration.coerceAtLeast(0L)
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    videoAspect = videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                val s = sourcesRef.value
                if (localPlayer != null && s != null && !triedProgressiveFallback && s.progressiveUrl != null) {
                    triedProgressiveFallback = true
                    val fallback = buildVideoMediaSource(context, s, null, preferAdaptive = false)
                    if (fallback != null) {
                        localPlayer.setMediaSource(fallback, positionMs)
                        player.prepare()
                        player.playWhenReady = true
                        return
                    }
                }
                errorMessage = "No se pudo reproducir el video"
            }
        }
        player.addListener(listener)
        onDispose {
            unbindSettings?.invoke()
            player.removeListener(listener)
            localPlayer?.release()
        }
    }

    LaunchedEffect(video.videoId, autoSkipSegments) {
        if (autoSkipSegments && sponsorSegments.isEmpty()) {
            sponsorSegments = fetchSponsorBlockSegments(video.videoId)
        }
    }

    LaunchedEffect(video.videoId, reloadTrigger) {
        val sourcePlayer = localPlayer ?: return@LaunchedEffect
        PlaybackQueue.pausePlayback()
        val resumeAt = if (reloadTrigger > 0) positionMs else startPositionMs

        isResolving = true
        errorMessage = null

        val localDownloadedFile = withContext(Dispatchers.IO) {
            runCatching {
                val allDownloads = DownloadsStore.getDownloads(context).first()
                val found = allDownloads.find { it.videoId == video.videoId && it.isVideo }
                val file = found?.let { File(it.localPath) }
                if (file != null && file.exists() && file.name.endsWith(".mp4", ignoreCase = true)) {
                    file
                } else null
            }.getOrNull()
        }

        if (localDownloadedFile != null) {
            isResolving = false
            val localSource = buildVideoMediaSource(context, null, localDownloadedFile, preferAdaptive = false)
            if (localSource != null) {
                sourcePlayer.setMediaSource(localSource, resumeAt)
                player.prepare()
                player.playWhenReady = true
                return@LaunchedEffect
            }
        }

        val resolved = try {
            YTMusicApi.getVideoSources(video.videoId, maxHeight = selectedQualityHeight)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        sources = resolved
        isResolving = false

        val mediaSource = buildVideoMediaSource(context, resolved, null, preferAdaptive = true)
        if (mediaSource == null) {
            errorMessage = "No se pudo cargar el video"
            return@LaunchedEffect
        }
        sourcePlayer.setMediaSource(mediaSource, resumeAt)
        player.prepare()
        player.playWhenReady = true
    }

    LaunchedEffect(player, sponsorSegments, autoSkipSegments) {
        while (true) {
            if (!isSeeking) {
                val pos = player.currentPosition.coerceAtLeast(0L)
                positionMs = pos
                val d = player.duration
                if (d > 0) durationMs = d

                val currentSeg = sponsorSegments.firstOrNull { it.contains(pos) }
                activeSegment = currentSeg
                val skipTo = currentSeg?.skipTarget(pos, autoSkipSegments, player.isPlaying)
                if (currentSeg != null && skipTo != null) {
                    player.seekTo(skipTo)
                    positionMs = skipTo
                    Toast.makeText(context, "SponsorBlock: ${currentSeg.spanishLabel()}", Toast.LENGTH_SHORT).show()
                }
            }
            delay(300)
        }
    }

    LaunchedEffect(controlsVisible, isPlaying, isSeeking, showSettingsSheet, showQueuePanel) {
        if (controlsVisible && isPlaying && !isSeeking && !showSettingsSheet && !showQueuePanel) {
            delay(3200)
            controlsVisible = false
        }
    }

    Dialog(
        onDismissRequest = { onDismiss(player.currentPosition) },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = false,
            decorFitsSystemWindows = false
        )
    ) {
        val view = LocalView.current
        DisposableEffect(view) {
            view.keepScreenOn = true
            onDispose { view.keepScreenOn = false }
        }
        DialogImmersiveMode(immersive = isLandscape)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .pointerInput(isLocked, showSettingsSheet, showQueuePanel) {
                    detectTapGestures(
                        onTap = {
                            if (showSettingsSheet || showQueuePanel) {
                                showSettingsSheet = false
                                showQueuePanel = false
                            } else {
                                controlsVisible = !controlsVisible
                            }
                        },
                        onDoubleTap = { offset ->
                            if (isLocked) return@detectTapGestures
                            val isLeft = offset.x < size.width / 2f
                            val delta = if (isLeft) -10_000L else 10_000L
                            val target = (player.currentPosition + delta).coerceIn(
                                0L,
                                player.duration.coerceAtLeast(0L)
                            )
                            player.seekTo(target)
                            positionMs = target
                            showHud(
                                icon = if (isLeft) Icons.Rounded.FastRewind else Icons.Rounded.FastForward,
                                text = if (isLeft) "-10 s" else "+10 s"
                            )
                        }
                    )
                }
                .pointerInput(isLocked) {
                    var startX = 0f
                    detectVerticalDragGestures(
                        onDragStart = { offset -> startX = offset.x }
                    ) { change, dragAmount ->
                        if (isLocked) return@detectVerticalDragGestures
                        change.consume()
                        val deltaRatio = -dragAmount / size.height.toFloat()
                        if (startX < size.width / 2f) {
                            brightnessLevel = (brightnessLevel + deltaRatio * 1.2f).coerceIn(0.05f, 1f)
                            activity?.window?.let { win ->
                                win.attributes = win.attributes.apply {
                                    screenBrightness = brightnessLevel
                                }
                            }
                            showHud(
                                Icons.Rounded.BrightnessMedium,
                                "Brillo ${(brightnessLevel * 100).roundToInt()}%"
                            )
                        } else {
                            val am = audioManager ?: return@detectVerticalDragGestures
                            val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                            val curVol = am.getStreamVolume(AudioManager.STREAM_MUSIC)
                            val step = if (deltaRatio > 0.025f) 1 else if (deltaRatio < -0.025f) -1 else 0
                            if (step != 0) {
                                val nextVol = (curVol + step).coerceIn(0, maxVol)
                                am.setStreamVolume(AudioManager.STREAM_MUSIC, nextVol, 0)
                                val pct = ((nextVol.toFloat() / maxVol) * 100).roundToInt()
                                showHud(Icons.AutoMirrored.Rounded.VolumeUp, "Volumen $pct%")
                            }
                        }
                    }
                }
                .pointerInput(isLocked) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            if (!isLocked) {
                                when {
                                    horizontalDragAccum <= -swipeThresholdPx -> onNextTrack()
                                    horizontalDragAccum >= swipeThresholdPx -> onPreviousTrack()
                                }
                            }
                            horizontalDragAccum = 0f
                        },
                        onDragCancel = { horizontalDragAccum = 0f }
                    ) { change, dragAmount ->
                        change.consume()
                        horizontalDragAccum += dragAmount
                    }
                }
        ) {
            // Superficie de Video con soporte para Modo de encuadre (Ajustar / Ampliar / Zoom)
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .clipToBounds(),
                contentAlignment = Alignment.Center
            ) {
                val containerAspect = maxWidth / maxHeight
                val videoIsWider = videoAspect >= containerAspect
                val matchWidth = when (resizeMode) {
                    VideoResizeMode.FIT -> videoIsWider
                    VideoResizeMode.FILL, VideoResizeMode.ZOOM -> !videoIsWider
                }
                val scaleFactor = if (resizeMode == VideoResizeMode.ZOOM) 1.15f else 1f
                val surfaceWidth = (if (matchWidth) maxWidth else maxHeight * videoAspect) * scaleFactor
                val surfaceHeight = (if (matchWidth) maxWidth / videoAspect else maxHeight) * scaleFactor

                val surfaceModifier = Modifier.requiredSize(surfaceWidth, surfaceHeight)
                if (sessionPlayer != null) {
                    key(sessionPlayer, lifecycle) {
                        AndroidView(
                            factory = { ctx -> SessionVideoView(ctx, sessionPlayer, lifecycle) },
                            modifier = surfaceModifier,
                            onReset = null,
                            onRelease = SessionVideoView::dispose
                        )
                    }
                } else {
                    AndroidView(
                        factory = { ctx -> SurfaceView(ctx).also { player.setVideoSurfaceView(it) } },
                        modifier = surfaceModifier
                    )
                }
            }

            // Oscurecimiento suave cuando los controles o paneles están activos
            AnimatedVisibility(
                visible = controlsVisible || showSettingsSheet || showQueuePanel,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.50f))
                )
            }

            // HUD de gestos (-10s / +10s / Brillo / Volumen) con estética Nuvox
            AnimatedVisibility(
                visible = gestureHudText != null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(NuvoxSheetDark.copy(alpha = 0.90f))
                        .border(1.dp, NuvoxGreen.copy(alpha = 0.6f), RoundedCornerShape(50))
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    gestureHudIcon?.let { ic ->
                        Icon(ic, contentDescription = null, tint = NuvoxGreen, modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text(
                        text = gestureHudText.orEmpty(),
                        color = NuvoxTextWhite,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (errorMessage == null && (isResolving || isBuffering)) {
                CircularProgressIndicator(
                    color = NuvoxGreen,
                    strokeWidth = 3.dp,
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            errorMessage?.let { message ->
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(32.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(NuvoxSheetDark)
                        .border(1.dp, NuvoxBorderDark, RoundedCornerShape(24.dp))
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(message, color = NuvoxTextWhite, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    Spacer(modifier = Modifier.height(14.dp))
                    Button(
                        onClick = { onPlayAudioInstead(player.currentPosition) },
                        colors = ButtonDefaults.buttonColors(containerColor = NuvoxGreen, contentColor = Color.Black),
                        shape = RoundedCornerShape(50)
                    ) {
                        Text("Escuchar solo audio", fontWeight = FontWeight.ExtraBold)
                    }
                    TextButton(onClick = { onDismiss(player.currentPosition) }) {
                        Text("Cerrar", color = NuvoxTextSecondary)
                    }
                }
            }

            // Candado cuando la pantalla está bloqueada
            if (controlsVisible && isLocked && errorMessage == null) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(16.dp)
                        .clip(RoundedCornerShape(50))
                        .background(NuvoxSheetDark.copy(alpha = 0.85f))
                        .border(1.dp, NuvoxGreen, RoundedCornerShape(50))
                        .clickable { isLocked = false }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = "Desbloquear",
                        tint = NuvoxGreen,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Tocar para desbloquear", color = NuvoxTextWhite, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            // =========================================================================
            // VISTA PRINCIPAL ORDENADA ESTILO LIBRETUBE + COLORES NUVOX
            // =========================================================================
            if (controlsVisible && !isLocked && errorMessage == null) {
                // 1. BARRA SUPERIOR: [X] [Candado] Título ... [AutoPlay] [SponsorBlock] [Girar] [Cola] [Ajustes]
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Black.copy(alpha = 0.80f), Color.Transparent)
                            )
                        )
                        .windowInsetsPadding(
                            WindowInsets.safeDrawing.only(
                                WindowInsetsSides.Top + WindowInsetsSides.Horizontal
                            )
                        )
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { onDismiss(player.currentPosition) },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Cerrar",
                            tint = NuvoxTextWhite,
                            modifier = Modifier.size(25.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(2.dp))

                    IconButton(
                        onClick = { isLocked = true },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LockOpen,
                            contentDescription = "Bloquear controles",
                            tint = NuvoxTextWhite,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Text(
                        text = video.title,
                        color = NuvoxTextWhite,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    Spacer(modifier = Modifier.width(8.dp))

                    // Interruptor Autoplay con color Verde Nuvox
                    NuvoxAutoplaySwitch(
                        checked = autoplayEnabled,
                        onCheckedChange = {
                            autoplayEnabled = it
                            AppSettings.updateAutoplay(it)
                            PlaybackQueue.setAutoplayEnabled(it)
                        }
                    )

                    Spacer(modifier = Modifier.width(6.dp))

                    // Botón de Girar Pantalla directo en la barra superior
                    IconButton(
                        onClick = { toggleScreenRotation() },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ScreenRotation,
                            contentDescription = "Girar pantalla",
                            tint = if (isLandscape || isLandscapeLocked) NuvoxGreen else NuvoxTextWhite,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    // Escudo SponsorBlock
                    IconButton(
                        onClick = {
                            AppSettings.updateSponsorBlockEnabled(!autoSkipSegments)
                            Toast.makeText(
                                context,
                                if (AppSettings.sponsorBlockEnabled) "SponsorBlock activado" else "SponsorBlock desactivado",
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VerifiedUser,
                            contentDescription = "SponsorBlock",
                            tint = if (autoSkipSegments) NuvoxGreen else NuvoxTextSecondary,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    // Botón de Cola de reproducción
                    IconButton(
                        onClick = {
                            showQueuePanel = !showQueuePanel
                            showSettingsSheet = false
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.PlaylistPlay,
                            contentDescription = "Cola de reproducción",
                            tint = if (showQueuePanel) NuvoxGreen else NuvoxTextWhite,
                            modifier = Modifier.size(26.dp)
                        )
                    }

                    // Tuerca de Ajustes
                    IconButton(
                        onClick = {
                            settingsSubMenu = SettingsSubMenu.MAIN
                            showSettingsSheet = !showSettingsSheet
                            showQueuePanel = false
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Ajustes",
                            tint = if (showSettingsSheet) NuvoxGreen else NuvoxTextWhite,
                            modifier = Modifier.size(23.dp)
                        )
                    }
                }

                // 2. CONTROLES CENTRALES MINIMALISTAS (Play/Pausa limpio en el centro + Anterior/Siguiente)
                if (!isResolving && !isBuffering) {
                    Row(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalArrangement = Arrangement.spacedBy(42.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onPreviousTrack,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SkipPrevious,
                                contentDescription = "Anterior",
                                tint = NuvoxTextWhite.copy(alpha = 0.88f),
                                modifier = Modifier.size(34.dp)
                            )
                        }

                        IconButton(
                            onClick = { if (player.isPlaying) player.pause() else player.play() },
                            modifier = Modifier.size(68.dp)
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlaying) "Pausar" else "Reproducir",
                                tint = NuvoxTextWhite,
                                modifier = Modifier.size(56.dp)
                            )
                        }

                        IconButton(
                            onClick = onNextTrack,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SkipNext,
                                contentDescription = "Siguiente",
                                tint = NuvoxTextWhite.copy(alpha = 0.88f),
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }
                }

                // 3. BARRA INFERIOR: "01:25 • 03:47  Artista >" + Botones de Encuadre y Girar Pantalla + Barra segmentada Nuvox
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.86f))
                            )
                        )
                        .windowInsetsPadding(
                            WindowInsets.safeDrawing.only(
                                WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal
                            )
                        )
                        .padding(horizontal = 20.dp, vertical = 14.dp)
                ) {
                    val progress = when {
                        durationMs <= 0L -> 0f
                        isSeeking -> seekValue
                        else -> (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
                    }
                    val shownPosition = if (isSeeking) (seekValue * durationMs).toLong() else positionMs
                    val totalSponsorMs = remember(sponsorSegments) {
                        sponsorSegments.sumOf { (it.endMs - it.startMs).coerceAtLeast(0L) }
                    }
                    val effectiveDurationMs = (durationMs - totalSponsorMs).coerceAtLeast(0L)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val timeText = buildString {
                            append(formatVideoTime(shownPosition))
                            append("  •  ")
                            append(formatVideoTime(durationMs))
                            if (totalSponsorMs > 1000L && effectiveDurationMs > 0L) {
                                append(" (")
                                append(formatVideoTime(effectiveDurationMs))
                                append(")")
                            }
                        }

                        Text(
                            text = timeText,
                            color = NuvoxTextWhite,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold
                        )

                        if (video.artist.isNotBlank()) {
                            Spacer(modifier = Modifier.width(12.dp))
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {
                                        showQueuePanel = true
                                        showSettingsSheet = false
                                    },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = video.artist,
                                    color = NuvoxGreen,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = NuvoxGreen,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        } else {
                            Spacer(modifier = Modifier.weight(1f))
                        }

                        // Botón de encuadre rápido (Ajustar / Ampliar / Zoom)
                        IconButton(
                            onClick = {
                                resizeMode = when (resizeMode) {
                                    VideoResizeMode.FIT -> VideoResizeMode.FILL
                                    VideoResizeMode.FILL -> VideoResizeMode.ZOOM
                                    VideoResizeMode.ZOOM -> VideoResizeMode.FIT
                                }
                                Toast.makeText(context, "Encuadre: ${resizeMode.label}", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AspectRatio,
                                contentDescription = "Modo de encuadre",
                                tint = if (resizeMode != VideoResizeMode.FIT) NuvoxGreen else NuvoxTextWhite,
                                modifier = Modifier.size(21.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(4.dp))

                        // Botón de Girar Pantalla / Pantalla Completa en la esquina inferior derecha
                        IconButton(
                            onClick = { toggleScreenRotation() },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = if (isLandscape) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                                contentDescription = "Girar a pantalla completa",
                                tint = NuvoxTextWhite,
                                modifier = Modifier.size(25.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    NuvoxSegmentedSeekBar(
                        progress = progress,
                        durationMs = durationMs,
                        sponsorSegments = sponsorSegments,
                        onSeekChanged = { newFrac ->
                            isSeeking = true
                            seekValue = newFrac
                        },
                        onSeekFinished = {
                            if (durationMs > 0L) {
                                player.seekTo((seekValue * durationMs).toLong())
                            }
                            isSeeking = false
                        }
                    )
                }
            }

            // =========================================================================
            // TARJETA FLOTANTE DE AJUSTES (ESTRUCTURA LIBRETUBE + COLORES NUVOX OSCURO/VERDE)
            // =========================================================================
            AnimatedVisibility(
                visible = showSettingsSheet,
                modifier = Modifier.align(Alignment.BottomCenter),
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Column(
                        modifier = Modifier
                            .widthIn(max = 540.dp)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(28.dp))
                            .background(NuvoxSheetDark)
                            .border(1.dp, NuvoxBorderDark, RoundedCornerShape(28.dp))
                            .clickable(
                                indication = null,
                                interactionSource = remember { MutableInteractionSource() }
                            ) { /* Evita cerrar al tocar adentro */ }
                            .padding(vertical = 14.dp)
                            .verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Manija superior
                        Box(
                            modifier = Modifier
                                .width(40.dp)
                                .height(4.dp)
                                .clip(RoundedCornerShape(50))
                                .background(NuvoxGreen.copy(alpha = 0.7f))
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        when (settingsSubMenu) {
                            SettingsSubMenu.MAIN -> {
                                val repeatLabel = when (repeatModeState) {
                                    Player.REPEAT_MODE_ONE -> "Repetir actual"
                                    Player.REPEAT_MODE_ALL -> "Repetir cola"
                                    else -> "Ninguno"
                                }
                                NuvoxSettingsRow(
                                    icon = Icons.Rounded.Repeat,
                                    title = "Modo de repetición",
                                    valueLabel = repeatLabel,
                                    onClick = {
                                        repeatModeState = when (repeatModeState) {
                                            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ONE
                                            Player.REPEAT_MODE_ONE -> Player.REPEAT_MODE_ALL
                                            else -> Player.REPEAT_MODE_OFF
                                        }
                                        player.repeatMode = repeatModeState
                                    }
                                )

                                NuvoxSettingsRow(
                                    icon = Icons.Rounded.AspectRatio,
                                    title = "Modo de encuadre",
                                    valueLabel = resizeMode.label,
                                    onClick = {
                                        resizeMode = when (resizeMode) {
                                            VideoResizeMode.FIT -> VideoResizeMode.FILL
                                            VideoResizeMode.FILL -> VideoResizeMode.ZOOM
                                            VideoResizeMode.ZOOM -> VideoResizeMode.FIT
                                        }
                                    }
                                )

                                NuvoxSettingsRow(
                                    icon = Icons.Rounded.ScreenRotation,
                                    title = "Girar pantalla",
                                    valueLabel = if (isLandscape || isLandscapeLocked) "Horizontal" else "Vertical",
                                    onClick = {
                                        showSettingsSheet = false
                                        toggleScreenRotation()
                                    }
                                )

                                NuvoxSettingsRow(
                                    icon = Icons.Rounded.Speed,
                                    title = "Velocidad de reproducción",
                                    valueLabel = "${AppSettings.playbackSpeed}x",
                                    onClick = { settingsSubMenu = SettingsSubMenu.SPEED }
                                )

                                val sleepLabel = if (sleepRemainingMs != null) {
                                    val mins = ((sleepRemainingMs!! / 1000) / 60).coerceAtLeast(1)
                                    "${mins} min"
                                } else {
                                    "Desactivado"
                                }
                                NuvoxSettingsRow(
                                    icon = Icons.Rounded.Bedtime,
                                    title = "Temporizador de apagado",
                                    valueLabel = sleepLabel,
                                    onClick = { settingsSubMenu = SettingsSubMenu.SLEEP_TIMER }
                                )

                                NuvoxSettingsRow(
                                    icon = Icons.Rounded.Hd,
                                    title = "Calidad",
                                    valueLabel = "${selectedQualityHeight}p",
                                    onClick = { settingsSubMenu = SettingsSubMenu.QUALITY }
                                )

                                NuvoxSettingsRow(
                                    icon = Icons.Rounded.Headphones,
                                    title = "Pista de audio",
                                    valueLabel = "Cambiar a solo audio",
                                    onClick = {
                                        showSettingsSheet = false
                                        onPlayAudioInstead(player.currentPosition)
                                    }
                                )

                                val dlLabel = videoProgress[video.videoId] ?: when {
                                    isDownloading || video.videoId in downloadingIds -> "En cola…"
                                    isDownloaded -> "Guardado"
                                    else -> "Audio o Video MP4"
                                }
                                NuvoxSettingsRow(
                                    icon = Icons.Rounded.Download,
                                    title = "Descargar",
                                    valueLabel = dlLabel,
                                    onClick = { settingsSubMenu = SettingsSubMenu.DOWNLOAD }
                                )

                                NuvoxSettingsRow(
                                    icon = Icons.Rounded.VerifiedUser,
                                    title = "SponsorBlock",
                                    valueLabel = if (autoSkipSegments) "Activado" else "Desactivado",
                                    onClick = { AppSettings.updateSponsorBlockEnabled(!autoSkipSegments) }
                                )
                            }

                            SettingsSubMenu.QUALITY -> {
                                NuvoxSubMenuHeader(
                                    title = "Calidad de video",
                                    onBack = { settingsSubMenu = SettingsSubMenu.MAIN }
                                )
                                listOf(1080, 720, 480, 360).forEach { q ->
                                    val selected = selectedQualityHeight == q
                                    NuvoxSettingsRow(
                                        icon = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.Hd,
                                        title = "${q}p",
                                        valueLabel = if (q >= 720) "Alta definición" else "Ahorro de datos",
                                        highlighted = selected,
                                        onClick = {
                                            selectedQualityHeight = q
                                            AppSettings.updateMaxVideoHeight(q)
                                            if (sessionPlayer != null) PlaybackQueue.reloadExploreVideo(sessionPlayer, q)
                                            else reloadTrigger++
                                            showSettingsSheet = false
                                        }
                                    )
                                }
                            }

                            SettingsSubMenu.SPEED -> {
                                NuvoxSubMenuHeader(
                                    title = "Velocidad de reproducción",
                                    onBack = { settingsSubMenu = SettingsSubMenu.MAIN }
                                )
                                listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f).forEach { spd ->
                                    val selected = AppSettings.playbackSpeed == spd
                                    NuvoxSettingsRow(
                                        icon = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.Speed,
                                        title = "${spd}x",
                                        valueLabel = if (spd == 1f) "Normal" else "",
                                        highlighted = selected,
                                        onClick = {
                                            AppSettings.updatePlaybackSpeed(spd)
                                            player.setPlaybackSpeed(spd)
                                            showSettingsSheet = false
                                        }
                                    )
                                }
                            }

                            SettingsSubMenu.SLEEP_TIMER -> {
                                NuvoxSubMenuHeader(
                                    title = "Temporizador de apagado",
                                    onBack = { settingsSubMenu = SettingsSubMenu.MAIN }
                                )
                                listOf(
                                    0 to "Desactivar temporizador",
                                    15 to "15 minutos",
                                    30 to "30 minutos",
                                    60 to "60 minutos"
                                ).forEach { (mins, label) ->
                                    NuvoxSettingsRow(
                                        icon = Icons.Rounded.Bedtime,
                                        title = label,
                                        valueLabel = "",
                                        onClick = {
                                            if (mins == 0) {
                                                SleepTimer.cancel()
                                            } else {
                                                SleepTimer.start(mins, player)
                                            }
                                            showSettingsSheet = false
                                        }
                                    )
                                }
                            }

                            SettingsSubMenu.DOWNLOAD -> {
                                NuvoxSubMenuHeader(
                                    title = "Descargar contenido",
                                    onBack = { settingsSubMenu = SettingsSubMenu.MAIN }
                                )
                                NuvoxSettingsRow(
                                    icon = Icons.Rounded.Headphones,
                                    title = "Solo Audio",
                                    valueLabel = "M4A Alta Calidad",
                                    onClick = {
                                        showSettingsSheet = false
                                        Toast.makeText(context, "Descargando audio: \"${video.title}\"...", Toast.LENGTH_SHORT).show()
                                        coroutineScope.launch {
                                            downloadSong(context, video)
                                            Toast.makeText(context, "Audio guardado en Descargas", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                )
                                NuvoxSettingsRow(
                                    icon = Icons.Rounded.OndemandVideo,
                                    title = "Video Completo",
                                    valueLabel = "${selectedQualityHeight}p MP4",
                                    onClick = {
                                        showSettingsSheet = false
                                        downloadVideos(listOf(video), selectedQualityHeight)
                                    }
                                )
                                if (queueSongs.size > 1) {
                                    NuvoxSettingsRow(
                                        icon = Icons.Rounded.Download,
                                        title = "Toda la cola (Solo Audio)",
                                        valueLabel = "${queueSongs.size} temas",
                                        onClick = {
                                            val batch = queueSongs.filter { it.videoId !in hiddenQueueIds }
                                            showSettingsSheet = false
                                            Toast.makeText(context, "Descargando ${batch.size} audios...", Toast.LENGTH_SHORT).show()
                                            coroutineScope.launch {
                                                batch.forEach { s -> downloadSong(context, s) }
                                                Toast.makeText(context, "${batch.size} audios descargados", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    )
                                    NuvoxSettingsRow(
                                        icon = Icons.Rounded.VideoLibrary,
                                        title = "Toda la cola (Video MP4)",
                                        valueLabel = "${queueSongs.size} videos",
                                        onClick = {
                                            val batch = queueSongs.filter { it.videoId !in hiddenQueueIds }
                                            showSettingsSheet = false
                                            downloadVideos(batch, selectedQualityHeight)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // =========================================================================
            // TARJETA FLOTANTE DE COLA DE REPRODUCCIÓN (ESTRUCTURA LIBRETUBE + COLORES NUVOX)
            // =========================================================================
            AnimatedVisibility(
                visible = showQueuePanel,
                modifier = Modifier.align(Alignment.BottomCenter),
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Column(
                        modifier = Modifier
                            .widthIn(max = 580.dp)
                            .fillMaxWidth()
                            .heightIn(max = if (isLandscape) 330.dp else 480.dp)
                            .clip(RoundedCornerShape(28.dp))
                            .background(NuvoxSheetDark)
                            .border(1.dp, NuvoxBorderDark, RoundedCornerShape(28.dp))
                            .clickable(
                                indication = null,
                                interactionSource = remember { MutableInteractionSource() }
                            ) { /* Evita cerrar al tocar adentro */ }
                            .padding(top = 12.dp, bottom = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Manija superior
                        Box(
                            modifier = Modifier
                                .width(40.dp)
                                .height(4.dp)
                                .clip(RoundedCornerShape(50))
                                .background(NuvoxGreen.copy(alpha = 0.7f))
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        if (queueSongs.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("No hay elementos en la cola", color = NuvoxTextSecondary, fontSize = 14.sp)
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                            ) {
                                itemsIndexed(queueSongs) { index, item ->
                                    val isHiddenByFilter = hidePlayedInQueue && index < queueCurrentIndex
                                    if (item.videoId !in hiddenQueueIds && !isHiddenByFilter) {
                                        val isCurrent = index == queueCurrentIndex
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(
                                                    if (isCurrent) NuvoxGreen.copy(alpha = 0.16f)
                                                    else Color.Transparent
                                                )
                                                .clickable {
                                                    onQueueItemClick(index)
                                                    showQueuePanel = false
                                                }
                                                .padding(horizontal = 16.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            AsyncImage(
                                                model = item.thumbnail,
                                                contentDescription = item.title,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .width(86.dp)
                                                    .height(48.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(NuvoxCardDark)
                                            )

                                            Spacer(modifier = Modifier.width(14.dp))

                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = item.title,
                                                    color = if (isCurrent) NuvoxGreen else NuvoxTextWhite,
                                                    fontSize = 15.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Spacer(modifier = Modifier.height(2.dp))
                                                val meta = buildString {
                                                    append(item.artist.ifBlank { "Nuvox" })
                                                    if (item.durationText.isNotBlank()) {
                                                        append("  •  ")
                                                        append(item.durationText)
                                                    } else if (item.duration > 0) {
                                                        append("  •  ")
                                                        append(formatVideoTime(item.duration * 1000L))
                                                    }
                                                }
                                                Text(
                                                    text = meta,
                                                    color = NuvoxTextSecondary,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }

                                            // Botón para quitar canción de la cola + indicador
                                            if (!isCurrent) {
                                                IconButton(
                                                    onClick = {
                                                        hiddenQueueIds.add(item.videoId)
                                                        PlaybackQueue.removeAt(index)
                                                        Toast.makeText(context, "Quitada de la cola", Toast.LENGTH_SHORT).show()
                                                    },
                                                    modifier = Modifier.size(34.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Close,
                                                        contentDescription = "Quitar de la cola",
                                                        tint = NuvoxTextSecondary,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                            Icon(
                                                imageVector = Icons.Rounded.DragIndicator,
                                                contentDescription = null,
                                                tint = if (isCurrent) NuvoxGreen else NuvoxTextSecondary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Barra inferior de botones cuadrados estilo LibreTube con colores Nuvox
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                NuvoxQueueBottomButton(
                                    icon = Icons.Rounded.Repeat,
                                    selected = repeatModeState != Player.REPEAT_MODE_OFF,
                                    onClick = {
                                        repeatModeState = if (repeatModeState == Player.REPEAT_MODE_OFF) {
                                            Player.REPEAT_MODE_ALL
                                        } else {
                                            Player.REPEAT_MODE_OFF
                                        }
                                        player.repeatMode = repeatModeState
                                    }
                                )
                                NuvoxQueueBottomButton(
                                    icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                                    onClick = {
                                        onAddToQueue()
                                        Toast.makeText(context, "Agregado a la cola", Toast.LENGTH_SHORT).show()
                                    }
                                )
                                NuvoxQueueBottomButton(
                                    icon = Icons.Rounded.Shuffle,
                                    onClick = {
                                        PlaybackQueue.toggleShuffle()
                                        Toast.makeText(context, "Orden aleatorio alternado", Toast.LENGTH_SHORT).show()
                                    }
                                )
                                NuvoxQueueBottomButton(
                                    icon = Icons.Rounded.Visibility,
                                    selected = hidePlayedInQueue,
                                    onClick = {
                                        hidePlayedInQueue = !hidePlayedInQueue
                                    }
                                )
                                NuvoxQueueBottomButton(
                                    icon = Icons.Rounded.Close,
                                    onClick = {
                                        PlaybackQueue.clearQueue()
                                        Toast.makeText(context, "Cola limpiada", Toast.LENGTH_SHORT).show()
                                    }
                                )
                            }

                            // Botón circular verde Nuvox con flecha hacia abajo para cerrar la cola
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(NuvoxGreen)
                                    .clickable { showQueuePanel = false },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = "Cerrar cola",
                                    tint = Color.Black,
                                    modifier = Modifier.size(24.dp)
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
private fun NuvoxAutoplaySwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Box(
        modifier = Modifier
            .width(44.dp)
            .height(24.dp)
            .clip(RoundedCornerShape(50))
            .border(
                width = 1.5.dp,
                color = if (checked) NuvoxGreen else NuvoxTextWhite.copy(alpha = 0.7f),
                shape = RoundedCornerShape(50)
            )
            .background(if (checked) NuvoxGreen.copy(alpha = 0.22f) else Color.Transparent)
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 3.dp),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .size(18.dp)
                .clip(CircleShape)
                .background(if (checked) NuvoxGreen else NuvoxTextWhite),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = "Reproducción automática",
                tint = Color.Black,
                modifier = Modifier.size(12.dp)
            )
        }
    }
}

@Composable
private fun NuvoxSettingsRow(
    icon: ImageVector,
    title: String,
    valueLabel: String,
    highlighted: Boolean = false,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (highlighted) NuvoxGreen.copy(alpha = 0.14f) else Color.Transparent)
            .clickable { onClick() }
            .padding(horizontal = 22.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = NuvoxGreen,
            modifier = Modifier.size(23.dp)
        )
        Spacer(modifier = Modifier.width(20.dp))
        Text(
            text = title,
            color = if (highlighted) NuvoxGreen else NuvoxTextWhite,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (valueLabel.isNotBlank()) {
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "($valueLabel)",
                color = NuvoxGreen,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun NuvoxSubMenuHeader(
    title: String,
    onBack: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onBack() }
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = "Volver",
            tint = NuvoxGreen,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = title,
            color = NuvoxTextWhite,
            fontSize = 16.sp,
            fontWeight = FontWeight.ExtraBold
        )
    }
}

@Composable
private fun NuvoxQueueBottomButton(
    icon: ImageVector,
    selected: Boolean = false,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(42.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) NuvoxGreen.copy(alpha = 0.22f) else NuvoxCardDark)
            .border(
                width = 1.2.dp,
                color = if (selected) NuvoxGreen else NuvoxBorderDark,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) NuvoxGreen else NuvoxTextWhite,
            modifier = Modifier.size(20.dp)
        )
    }
}

/**
 * Barra de progreso dividida en segmentos estilo LibreTube pero con colores Nuvox (#1ED760).
 */
@Composable
private fun NuvoxSegmentedSeekBar(
    progress: Float,
    durationMs: Long,
    sponsorSegments: List<SponsorSegment>,
    onSeekChanged: (Float) -> Unit,
    onSeekFinished: () -> Unit
) {
    val clamped = progress.coerceIn(0f, 1f)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(24.dp)
            .pointerInput(durationMs) {
                if (durationMs <= 0L) return@pointerInput
                detectTapGestures { offset ->
                    val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                    onSeekChanged(frac)
                    onSeekFinished()
                }
            }
            .pointerInput(durationMs) {
                if (durationMs <= 0L) return@pointerInput
                detectDragGestures(
                    onDragStart = { offset ->
                        val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        onSeekChanged(frac)
                    },
                    onDragEnd = { onSeekFinished() },
                    onDragCancel = { onSeekFinished() }
                ) { change, _ ->
                    change.consume()
                    val frac = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                    onSeekChanged(frac)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(16.dp)
        ) {
            val trackHeight = 3.5.dp.toPx()
            val centerY = size.height / 2f
            val topY = centerY - trackHeight / 2f
            val gapPx = 4.dp.toPx()
            val segmentsCount = 9
            val totalGapWidth = gapPx * (segmentsCount - 1)
            val segWidth = (size.width - totalGapWidth) / segmentsCount
            val activeX = clamped * size.width

            for (i in 0 until segmentsCount) {
                val segStart = i * (segWidth + gapPx)

                drawRoundRect(
                    color = Color.White.copy(alpha = 0.26f),
                    topLeft = Offset(segStart, topY),
                    size = Size(segWidth, trackHeight),
                    cornerRadius = CornerRadius(trackHeight / 2f, trackHeight / 2f)
                )

                if (activeX > segStart) {
                    val filledWidth = (activeX - segStart).coerceAtMost(segWidth)
                    drawRoundRect(
                        color = NuvoxGreen,
                        topLeft = Offset(segStart, topY),
                        size = Size(filledWidth, trackHeight),
                        cornerRadius = CornerRadius(trackHeight / 2f, trackHeight / 2f)
                    )
                }
            }

            if (durationMs > 0L && sponsorSegments.isNotEmpty()) {
                sponsorSegments.forEach { seg ->
                    val startFrac = (seg.startMs.toFloat() / durationMs).coerceIn(0f, 1f)
                    val endFrac = (seg.endMs.toFloat() / durationMs).coerceIn(0f, 1f)
                    val w = ((endFrac - startFrac) * size.width).coerceAtLeast(4f)
                    drawRoundRect(
                        color = Color(0xFFF59E0B),
                        topLeft = Offset(startFrac * size.width, topY),
                        size = Size(w, trackHeight),
                        cornerRadius = CornerRadius(trackHeight / 2f, trackHeight / 2f)
                    )
                }
            }

            val thumbRadius = 7.dp.toPx()
            val thumbX = activeX.coerceIn(thumbRadius, size.width - thumbRadius)
            drawCircle(
                color = NuvoxGreen,
                radius = thumbRadius,
                center = Offset(thumbX, centerY)
            )
            drawCircle(
                color = Color.White,
                radius = thumbRadius * 0.40f,
                center = Offset(thumbX, centerY)
            )
        }
    }
}
