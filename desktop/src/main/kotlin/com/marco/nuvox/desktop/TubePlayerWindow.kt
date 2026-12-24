package com.marco.nuvox.desktop

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeDialog
import androidx.compose.ui.awt.SwingPanel
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.marco.nuvox.data.SponsorSegment
import com.marco.nuvox.data.SubtitlePlaybackTrack
import com.marco.nuvox.data.VideoPlaybackCandidate
import com.marco.nuvox.data.YTMusicApi
import com.marco.nuvoxtube.*
import kotlinx.coroutines.*
import java.awt.BorderLayout
import java.awt.Canvas as AwtCanvas
import java.awt.Color
import java.awt.Dialog
import java.awt.KeyEventDispatcher
import java.awt.KeyboardFocusManager
import java.io.File
import java.awt.Window
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.awt.event.HierarchyBoundsAdapter
import java.awt.event.KeyEvent
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.awt.event.MouseMotionAdapter
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import javax.swing.JComponent
import javax.swing.JPanel
import java.awt.EventQueue
import java.awt.event.HierarchyEvent
import java.awt.event.HierarchyListener
import com.sun.jna.Native
import kotlin.math.roundToInt

private const val MAX_LIVE_RECONNECT_ATTEMPTS = 3
private const val TUBE_CONTROLS_AUTO_HIDE_MS = 3_000L

private data class PreparedTubeMedia(
    val candidates: List<VideoPlaybackCandidate>,
    val subtitles: List<SubtitlePlaybackTrack>,
    val isLive: Boolean = false
)

internal enum class TubeLoadPhase { LOADING, READY, ENDED, FAILED }

internal class TubePlayback {
    var position by mutableLongStateOf(0L)
    var paused by mutableStateOf(false)
    var quality by mutableIntStateOf(DesktopPreferences.maxVideoHeight)
    var appliedHeight by mutableIntStateOf(0)
    var speed by mutableFloatStateOf(1f)
    var volume by mutableFloatStateOf(80f)
    var mute by mutableStateOf(false)
    var recorded = false
    var duration by mutableLongStateOf(0L)
    var isLive by mutableStateOf(false)
    var phase by mutableStateOf(TubeLoadPhase.LOADING)
    var buffering by mutableStateOf(false)
    var hasStarted by mutableStateOf(false)
    val loading: Boolean
        get() = phase == TubeLoadPhase.LOADING ||
            (phase == TubeLoadPhase.READY && !paused && buffering && !hasStarted)
    val playing: Boolean get() = phase == TubeLoadPhase.READY && !paused && !loading
    var toggle: (() -> Unit)? = null
    var seek: ((Long) -> Unit)? = null
}

internal fun fallbackTubeHeights(requestedHeight: Int): List<Int> {
    val effective = requestedHeight.takeIf { it > 0 } ?: 1080
    return listOf(720, 480, 360).filter { it < effective }.ifEmpty { listOf(480, 360).filter { it != effective } }
}

internal fun friendlyTubePlaybackError(raw: String?): String {
    val clean = raw?.trim().orEmpty()
    val lower = clean.lowercase()
    return when {
        clean.isBlank() || lower.contains("libmpv") || lower.contains("loading failed") ->
            "No pudimos cargar el stream de video en este momento. Probá reintentar o cambiar la calidad."
        lower.contains("superficie de video") ->
            "No se pudo inicializar el reproductor de video."
        lower.contains("no tiene una pista de video") ->
            clean
        lower.contains("no pudo iniciarse") ->
            "El formato seleccionado no pudo iniciarse. Probá reintentar con otra calidad."
        else -> clean
    }
}

internal fun isTubeLivePlayback(
    video: TubeVideo,
    explicitLive: Boolean = false,
    streamLive: Boolean = false
): Boolean = explicitLive || streamLive || video.isLiveStream

internal fun parseTubeDurationTextMs(durationText: String): Long {
    val clean = durationText.trim()
    if (clean.isBlank()) return 0L
    val parts = clean.split(":")
    if (parts.size !in 2..3) return 0L
    val values = parts.map { it.toLongOrNull() ?: return 0L }
    if (values.any { it < 0L }) return 0L
    val totalSeconds = if (values.size == 3) {
        if (values[1] >= 60L || values[2] >= 60L) return 0L
        values[0] * 3_600L + values[1] * 60L + values[2]
    } else {
        if (values[1] >= 60L) return 0L
        values[0] * 60L + values[1]
    }
    return totalSeconds * 1_000L
}

internal fun tubeMetadataDurationMs(video: TubeVideo): Long {
    if (video.isLiveStream) return 0L
    if (video.durationSeconds > 0) return video.durationSeconds * 1_000L
    return parseTubeDurationTextMs(video.durationText)
}

internal fun effectiveTubeDurationMs(
    reportedDurationMs: Long,
    metadataDurationMs: Long,
    isLive: Boolean
): Long = when {
    isLive -> 0L
    reportedDurationMs > 0L -> reportedDurationMs
    else -> metadataDurationMs.coerceAtLeast(0L)
}

internal fun shouldSeekTubePlayback(
    ready: Boolean,
    isLive: Boolean,
    durationMs: Long
): Boolean = ready && !isLive && durationMs > 0L

internal fun tubeDisplayedProgress(
    canSeek: Boolean,
    scrubbing: Float?,
    positionMs: Long,
    durationMs: Long
): Float = if (canSeek && durationMs > 0L) {
    (scrubbing ?: (positionMs.toFloat() / durationMs)).coerceIn(0f, 1f)
} else 0f

internal data class ShortStageBounds(val stageWidth: Dp, val stageHeight: Dp, val showSideNav: Boolean)

internal fun calculateShortStageBounds(
    maxWidth: Dp,
    maxHeight: Dp,
    hasNavigation: Boolean
): ShortStageBounds {
    val navReserve = if (hasNavigation && maxWidth >= 260.dp) 128.dp else 0.dp
    val availableWidth = (maxWidth - navReserve).coerceAtLeast(120.dp)
    val stageHeight = minOf(maxHeight, availableWidth * 16f / 9f).coerceAtLeast(120.dp)
    val stageWidth = (stageHeight * 9f / 16f).coerceAtMost(availableWidth)
    return ShortStageBounds(stageWidth, stageHeight, navReserve > 0.dp)
}

internal fun createTubeVideoCanvas(): AwtCanvas = object : AwtCanvas() {
    init {
        background = Color.BLACK
    }

    override fun isOpaque(): Boolean = true

    override fun update(g: java.awt.Graphics) {
        paint(g)
    }

    override fun paint(g: java.awt.Graphics) {
        g.color = Color.BLACK
        g.fillRect(0, 0, width, height)
    }
}

internal fun applyDarkSwingHost(panel: JPanel) {
    panel.background = Color.BLACK
    panel.isOpaque = true
    panel.parent?.let { parent ->
        parent.background = Color.BLACK
        (parent as? javax.swing.JComponent)?.isOpaque = true
    }
}

internal fun createTubeVideoHostPanel(canvas: AwtCanvas): JPanel = object : JPanel(BorderLayout()) {
    init {
        background = Color.BLACK
        isOpaque = true
        add(canvas, BorderLayout.CENTER)
    }

    override fun addNotify() {
        super.addNotify()
        applyDarkSwingHost(this)
        syncCanvasBounds()
    }

    @Suppress("OVERRIDE_DEPRECATION")
    override fun reshape(x: Int, y: Int, w: Int, h: Int) {
        super.reshape(x, y, w, h)
        syncCanvasBounds()
    }

    override fun doLayout() {
        super.doLayout()
        syncCanvasBounds()
    }

    private fun syncCanvasBounds() {
        val w = width.coerceAtLeast(0)
        val h = height.coerceAtLeast(0)
        if (canvas.x != 0 || canvas.y != 0 || canvas.width != w || canvas.height != h) {
            canvas.setBounds(0, 0, w, h)
        }
    }
}

internal fun syncTubeVideoSurface(
    owner: Window?,
    panel: JPanel,
    canvas: AwtCanvas,
    onWindowId: ((Long) -> Unit)? = null
) {
    val task = Runnable {
        applyDarkSwingHost(panel)
        canvas.background = Color.BLACK
        val w = panel.width.coerceAtLeast(0)
        val h = panel.height.coerceAtLeast(0)
        if (canvas.x != 0 || canvas.y != 0 || canvas.width != w || canvas.height != h) {
            canvas.setBounds(0, 0, w, h)
        }
        panel.parent?.let { interopGroup ->
            (interopGroup as? JComponent)?.revalidate() ?: interopGroup.invalidate()
            interopGroup.validate()
            interopGroup.repaint()
            interopGroup.parent?.let { composeHost ->
                (composeHost as? JComponent)?.revalidate() ?: composeHost.invalidate()
                composeHost.validate()
                for (sibling in composeHost.components) {
                    sibling.repaint()
                }
                composeHost.repaint()
            }
        }
        panel.revalidate()
        panel.doLayout()
        panel.repaint()
        canvas.revalidate()
        canvas.repaint()
        if (canvas.isDisplayable) {
            val id = runCatching { Native.getComponentID(canvas) }.getOrNull()
            if (id != null && id != 0L) {
                onWindowId?.invoke(id)
                invalidateNativeVideoHwnd(id)
            }
        }
        owner?.repaint()
    }
    if (EventQueue.isDispatchThread()) task.run() else EventQueue.invokeLater(task)
}

@Composable
internal fun TubePlaybackView(
    video: TubeVideo,
    playback: TubePlayback,
    previous: (() -> Unit)?,
    next: (() -> Unit)?,
    autoNext: Boolean,
    onStarted: () -> Unit,
    owner: Window,
    modifier: Modifier = Modifier,
    segments: List<SponsorSegment>? = null,
    isFullScreen: Boolean = false,
    onFullScreen: (Boolean) -> Unit = {},
    isShort: Boolean = video.isShortForm,
    isLiveVideo: Boolean = video.isLiveStream,
    theaterMode: Boolean = false,
    onToggleTheater: (() -> Unit)? = null,
    onAutoNextChange: ((Boolean) -> Unit)? = null,
    onMiniPlayer: (() -> Unit)? = null,
    showMetadata: Boolean = true,
    stageHeight: Dp? = null,
    actions: @Composable RowScope.() -> Unit = {}
) {
    val canvas = remember { createTubeVideoCanvas() }
    val panel = remember { createTubeVideoHostPanel(canvas) }
    val mpvDispatcher = remember { Dispatchers.IO.limitedParallelism(1) }
    val scope = rememberCoroutineScope()
    val currentStart by rememberUpdatedState(onStarted)
    val currentNext by rememberUpdatedState(next)
    val currentAutoNext by rememberUpdatedState(autoNext)
    val currentToggleTheater by rememberUpdatedState(onToggleTheater)
    val currentFullScreen by rememberUpdatedState(isFullScreen)
    val currentTheaterMode by rememberUpdatedState(theaterMode)
    val currentIsLiveVideo by rememberUpdatedState(isLiveVideo)
    val fullScreenChanged by rememberUpdatedState(onFullScreen)
    var player by remember { mutableStateOf<MpvPlayer?>(null) }
    val ready by remember(playback) { derivedStateOf { playback.phase == TubeLoadPhase.READY } }
    val ended by remember(playback) { derivedStateOf { playback.phase == TubeLoadPhase.ENDED } }
    val failed by remember(playback) { derivedStateOf { playback.phase == TubeLoadPhase.FAILED } }
    var retry by remember { mutableIntStateOf(0) }
    var attachedWindowId by remember { mutableStateOf<Long?>(null) }
    var windowId by remember { mutableStateOf<Long?>(null) }
    val metadataDurationMs = remember(video.id, video.durationSeconds, video.durationText, video.isLive) {
        tubeMetadataDurationMs(video)
    }
    val isLive = isTubeLivePlayback(video, explicitLive = isLiveVideo, streamLive = playback.isLive)
    val duration = effectiveTubeDurationMs(playback.duration, metadataDurationMs, isLive)
    var message by remember { mutableStateOf("Cargando video…") }
    var selector by remember { mutableStateOf<String?>(null) }
    var tooltip by remember { mutableStateOf("") }
    val showTooltip: (String) -> Unit = { tooltip = it }
    var subtitles by remember { mutableStateOf(emptyList<SubtitlePlaybackTrack>()) }
    var loadedSegments by remember(video.id) { mutableStateOf(emptyList<SponsorSegment>()) }
    LaunchedEffect(video.id, isLiveVideo, metadataDurationMs) {
        if (video.isLiveStream || isLiveVideo) {
            playback.isLive = true
            playback.position = 0L
            playback.duration = 0L
        } else if (playback.duration <= 0L && metadataDurationMs > 0L) {
            playback.duration = metadataDurationMs
        }
    }
    LaunchedEffect(video.id, segments == null, isLive) {
        if (segments == null && !isLive) loadedSegments = DesktopSponsorBlock.segments(video.id)
    }
    val activeSegments by rememberUpdatedState(
        if (isLive) emptyList() else DesktopSponsorBlock.selectedSegments(segments ?: loadedSegments)
    )

    fun controlPlayer(action: MpvPlayer.() -> Unit) {
        val engine = player ?: return
        scope.launch(mpvDispatcher) { engine.action() }
    }

    fun seek(position: Long) {
        val liveNow = isTubeLivePlayback(video, explicitLive = isLiveVideo, streamLive = playback.isLive)
        if (liveNow) return
        val effectiveDuration = effectiveTubeDurationMs(playback.duration, metadataDurationMs, liveNow)
        val target = if (effectiveDuration > 0L) {
            position.coerceIn(0L, effectiveDuration)
        } else {
            position.coerceAtLeast(0L)
        }
        if (ended) {
            playback.position = target
            playback.paused = false
            retry++
            return
        }
        if (playback.phase == TubeLoadPhase.LOADING) {
            playback.position = target
            return
        }
        if (!shouldSeekTubePlayback(ready = ready, isLive = liveNow, durationMs = effectiveDuration)) return
        val engine = player ?: return
        scope.launch {
            if (withContext(mpvDispatcher) { engine.seek(target) }) playback.position = target
        }
    }

    fun togglePlay() {
        if (failed || ended) {
            if (ended || isLive) playback.position = 0L
            playback.paused = false
            retry++
        } else if (ready) {
            val paused = !playback.paused
            playback.paused = paused
            controlPlayer { setPaused(paused) }
        }
    }

    fun toggleMute() {
        val muted = !playback.mute
        playback.mute = muted
        controlPlayer { setMute(muted) }
    }

    fun toggleFull() {
        fullScreenChanged(!currentFullScreen)
    }

    val keyboardAction by rememberUpdatedState<(KeyEvent) -> Boolean>({ event ->
        when (event.keyCode) {
            KeyEvent.VK_SPACE -> { togglePlay(); true }
            KeyEvent.VK_LEFT -> if (!isLive) { seek(playback.position - 5_000); true } else false
            KeyEvent.VK_RIGHT -> if (!isLive) { seek(playback.position + 5_000); true } else false
            KeyEvent.VK_UP -> if (isShort) { previous?.invoke(); true } else false
            KeyEvent.VK_DOWN -> if (isShort) { next?.invoke(); true } else false
            KeyEvent.VK_M -> { toggleMute(); true }
            KeyEvent.VK_T -> if (!isShort && !currentFullScreen && currentToggleTheater != null) {
                currentToggleTheater?.invoke()
                true
            } else false
            KeyEvent.VK_F -> { toggleFull(); true }
            KeyEvent.VK_ESCAPE -> if (currentFullScreen) { fullScreenChanged(false); true } else false
            else -> false
        }
    })
    DisposableEffect(owner) {
        val keyboard = KeyboardFocusManager.getCurrentKeyboardFocusManager()
        val dispatcher = KeyEventDispatcher { event ->
            event.id == KeyEvent.KEY_PRESSED &&
                (keyboard.activeWindow == owner || keyboard.focusedWindow == owner) &&
                !event.isControlDown && !event.isAltDown && !event.isMetaDown && !event.isShiftDown && keyboardAction(event)
        }
        keyboard.addKeyEventDispatcher(dispatcher)
        onDispose { keyboard.removeKeyEventDispatcher(dispatcher) }
    }

    val currentToggle by rememberUpdatedState(::togglePlay)
    val currentSeek by rememberUpdatedState(::seek)
    DisposableEffect(playback) {
        val toggle = { currentToggle() }
        val seekHandler: (Long) -> Unit = { pos -> currentSeek(pos) }
        playback.toggle = toggle
        playback.seek = seekHandler
        onDispose {
            if (playback.toggle === toggle) playback.toggle = null
            if (playback.seek === seekHandler) playback.seek = null
        }
    }
    var surfaceDisposed by remember { mutableStateOf(false) }
    var surfaceSyncQueued by remember { mutableStateOf(false) }
    val requestVideoSurfaceSync = remember(owner, panel, canvas) {
        {
            if (!surfaceDisposed && !surfaceSyncQueued) {
                surfaceSyncQueued = true
                EventQueue.invokeLater {
                    surfaceSyncQueued = false
                    if (!surfaceDisposed) {
                        syncTubeVideoSurface(owner, panel, canvas) { id ->
                            if (windowId != id) windowId = id
                        }
                    }
                }
            }
        }
    }

    DisposableEffect(canvas, owner) {
        surfaceDisposed = false
        val hierarchyListener = HierarchyListener { event ->
            val mask = (HierarchyEvent.DISPLAYABILITY_CHANGED or HierarchyEvent.SHOWING_CHANGED).toLong()
            if ((event.changeFlags and mask) != 0L) {
                requestVideoSurfaceSync()
            }
        }
        val hierarchyBoundsListener = object : HierarchyBoundsAdapter() {
            override fun ancestorMoved(e: HierarchyEvent?) = requestVideoSurfaceSync()
            override fun ancestorResized(e: HierarchyEvent?) = requestVideoSurfaceSync()
        }
        val ownerComponentListener = object : ComponentAdapter() {
            override fun componentResized(e: ComponentEvent?) = requestVideoSurfaceSync()
            override fun componentMoved(e: ComponentEvent?) = requestVideoSurfaceSync()
            override fun componentShown(e: ComponentEvent?) = requestVideoSurfaceSync()
        }
        canvas.addHierarchyListener(hierarchyListener)
        canvas.addHierarchyBoundsListener(hierarchyBoundsListener)
        owner.addComponentListener(ownerComponentListener)
        requestVideoSurfaceSync()
        onDispose {
            surfaceDisposed = true
            canvas.removeHierarchyListener(hierarchyListener)
            canvas.removeHierarchyBoundsListener(hierarchyBoundsListener)
            owner.removeComponentListener(ownerComponentListener)
        }
    }
    LaunchedEffect(isFullScreen, theaterMode) {
        requestVideoSurfaceSync()
        withFrameNanos { }
        requestVideoSurfaceSync()
        delay(50)
        requestVideoSurfaceSync()
        delay(120)
        requestVideoSurfaceSync()
    }
    DisposableEffect(panel) {
        onDispose {
            player?.let { engine -> CoroutineScope(mpvDispatcher).launch { engine.close() } }
        }
    }
    val quality = playback.quality
    var preparedMedia by remember(playback, quality, retry) { mutableStateOf<PreparedTubeMedia?>(null) }
    LaunchedEffect(playback, retry, quality, windowId) {
        val targetWindowId = windowId
        if (targetWindowId == null) {
            playback.phase = TubeLoadPhase.LOADING
            message = "Cargando video…"
            delay(10_000)
            playback.phase = TubeLoadPhase.FAILED
            message = "No se pudo abrir la superficie de video."
            return@LaunchedEffect
        }
        try {
            val previousEngine = player
            if (previousEngine != null && attachedWindowId != targetWindowId) {
                val wasReady = ready
                if (!playback.isLive && !video.isLiveStream && !isLiveVideo) {
                    val position = withContext(mpvDispatcher) {
                        previousEngine.positionMs().takeIf { wasReady && it > 0 }
                    }
                    if (position != null) playback.position = position
                } else {
                    playback.position = 0L
                    playback.duration = 0L
                }
                player = null
                withContext(NonCancellable + mpvDispatcher) { previousEngine.close() }
                if (ended) return@LaunchedEffect
            }
            message = "Cargando video…"
            playback.phase = TubeLoadPhase.LOADING
            playback.buffering = false
            playback.hasStarted = false
            selector = null
            playback.appliedHeight = 0
            val engine = player ?: run {
                var created: MpvPlayer? = null
                try {
                    withContext(mpvDispatcher) {
                        MpvPlayer(
                            windowId = targetWindowId,
                            pollDispatcher = mpvDispatcher,
                            hardwareDecoding = DesktopPreferences.hardwareDecoding
                        ).also { created = it }
                    }.also {
                        player = it
                        attachedWindowId = targetWindowId
                    }
                } catch (e: CancellationException) {
                    withContext(NonCancellable + mpvDispatcher) { created?.close() }
                    throw e
                }
            }
            withContext(mpvDispatcher) { engine.stop() }
            val isLocalMedia = video.id.startsWith("local:") || video.isDownloaded
            val media = preparedMedia ?: withContext(Dispatchers.IO) {
                val local = video.localPath?.takeUnless { video.downloadedAudioOnly == true }
                    ?.let(::File)?.takeIf { it.isFile }
                val maxHeight = quality.takeIf { it != 0 } ?: 1080
                val sources = if (local == null) YTMusicApi.getVideoSources(video.id, maxHeight) else null
                val candidates = if (local != null) listOf(VideoPlaybackCandidate(local.absolutePath, 0))
                    else preferredVideoCandidates(sources?.candidates.orEmpty(), maxHeight)
                val detectedLive = local == null && (
                    video.isLiveStream ||
                        isLiveVideo ||
                        sources?.isLive == true ||
                        candidates.any { it.isLive || YTMusicApi.isLiveStreamUrl(it.url) }
                )
                PreparedTubeMedia(candidates, sources?.subtitles.orEmpty(), isLive = detectedLive)
            }.also { preparedMedia = it }
            if (media.isLive || video.isLiveStream || isLiveVideo) {
                playback.isLive = true
                playback.position = 0L
                playback.duration = 0L
            }
            subtitles = media.subtitles
            val initialMaxHeight = quality.takeIf { it != 0 } ?: 1080
            val candidates = media.candidates.toMutableList()
            if (candidates.isEmpty()) error("Este episodio o video no tiene una pista de video reproducible.")
            val volume = playback.volume
            val speed = if (playback.isLive) 1f else playback.speed
            val muted = playback.mute
            withContext(mpvDispatcher) {
                engine.setVolume(volume)
                engine.setSpeed(speed)
                engine.setMute(muted)
            }
            val triedUrls = HashSet<String>()
            val fallbackHeights = if (isLocalMedia) ArrayDeque() else ArrayDeque(fallbackTubeHeights(initialMaxHeight))
            var candidateIndex = 0
            while (candidateIndex < candidates.size) {
                val candidate = candidates[candidateIndex]
                candidateIndex++
                val candidateKey = "${candidate.url}|${candidate.audioUrl.orEmpty()}"
                if (!triedUrls.add(candidateKey)) continue
                try {
                    val candidateLive = media.isLive || playback.isLive || video.isLiveStream ||
                        isLiveVideo || candidate.isLive || (!isLocalMedia && YTMusicApi.isLiveStreamUrl(candidate.url))
                    if (candidateLive) {
                        playback.isLive = true
                        playback.position = 0L
                        playback.duration = 0L
                    }
                    var currentCandidate = candidate
                    var liveReconnects = 0
                    var healthyLivePolls = 0

                    suspend fun loadCurrentCandidate(): Boolean {
                        val liveNow = candidateLive || playback.isLive
                        val startMs = if (liveNow) 0L else playback.position
                        val paused = playback.paused
                        withContext(mpvDispatcher) {
                            if (liveNow) engine.setSpeed(1f)
                            engine.load(
                                currentCandidate.url,
                                currentCandidate.audioUrl,
                                startMs = startMs,
                                paused = paused,
                                live = liveNow
                            )
                        }
                        return withTimeoutOrNull(if (liveNow) 18_000L else 12_000L) {
                            while (isActive) {
                                when (engine.pollPlayback().event) {
                                    MpvPlayer.Event.READY -> return@withTimeoutOrNull true
                                    MpvPlayer.Event.FINISHED -> return@withTimeoutOrNull false
                                    null -> delay(MPV_POLL_INTERVAL_MS)
                                }
                            }
                            false
                        } == true
                    }

                    check(loadCurrentCandidate()) { "La pista de video no pudo iniciarse." }
                    playback.appliedHeight = currentCandidate.height.coerceAtLeast(0)
                    var measuredHeight = false
                    while (isActive) {
                        val streamIsLive = candidateLive || playback.isLive
                        val poll = engine.pollPlayback(
                            ready = true,
                            segments = if (streamIsLive) emptyList() else activeSegments,
                            sponsorBlockEnabled = !streamIsLive && DesktopSponsorBlock.enabled,
                            measureHeight = !measuredHeight
                        )
                        if (poll.event == MpvPlayer.Event.FINISHED) {
                            if (streamIsLive) {
                                if (liveReconnects < MAX_LIVE_RECONNECT_ATTEMPTS) {
                                    liveReconnects++
                                    healthyLivePolls = 0
                                    playback.buffering = true
                                    playback.position = 0L
                                    playback.duration = 0L
                                    message = "Reconectando transmisión en vivo…"
                                    delay(liveReconnects * 1_200L)
                                    if (liveReconnects >= 2 && !isLocalMedia) {
                                        val refreshed = runCatching {
                                            withContext(Dispatchers.IO) {
                                                val maxHeight = quality.takeIf { it != 0 } ?: 1080
                                                val freshSources = YTMusicApi.getVideoSources(video.id, maxHeight)
                                                preferredVideoCandidates(freshSources?.candidates.orEmpty(), maxHeight)
                                                    .firstOrNull()
                                            }
                                        }.getOrNull()
                                        if (refreshed != null) currentCandidate = refreshed
                                    }
                                    if (runCatching { loadCurrentCandidate() }.getOrDefault(false)) {
                                        measuredHeight = false
                                        message = ""
                                        continue
                                    }
                                }
                                preparedMedia = null
                                playback.buffering = false
                                playback.phase = TubeLoadPhase.ENDED
                                message = "Transmisión en vivo interrumpida. Pulsá Reproducir para reconectar."
                                return@LaunchedEffect
                            }
                            playback.phase = TubeLoadPhase.ENDED
                            message = "Reproducción finalizada"
                            if (currentAutoNext) currentNext?.invoke()
                            return@LaunchedEffect
                        }
                        val status = poll.status ?: break
                        status.height?.let {
                            playback.appliedHeight = it
                            measuredHeight = true
                        }
                        val runtimeLive = streamIsLive || (!isLocalMedia && (
                            status.isLive ||
                                status.partiallySeekable ||
                                (!status.seekable && status.durationMs <= 0L)
                            ))
                        if (runtimeLive && !playback.isLive) {
                            playback.isLive = true
                        }
                        playback.buffering = status.buffering && !status.paused
                        if (!status.paused && !status.buffering) {
                            playback.hasStarted = true
                            if (runtimeLive) {
                                healthyLivePolls++
                                if (healthyLivePolls >= 10) liveReconnects = 0
                            }
                        }
                        playback.phase = TubeLoadPhase.READY
                        message = ""
                        if (runtimeLive) {
                            playback.position = 0L
                            playback.duration = 0L
                        } else {
                            val time = status.positionMs
                            playback.position = time
                            if (status.durationMs > 0L) {
                                playback.duration = status.durationMs
                            } else if (playback.duration <= 0L && metadataDurationMs > 0L) {
                                playback.duration = metadataDurationMs
                            }
                        }
                        if (!status.paused && !status.buffering && (runtimeLive || status.positionMs > 0) && !playback.recorded) {
                            playback.recorded = true
                            currentStart()
                        }
                        delay(MPV_POLL_INTERVAL_MS)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    com.marco.nuvox.util.PlatformLog.w("TubeDesktop", "Falló la pista de ${candidate.height}p", e)
                    if (candidateIndex >= candidates.size && fallbackHeights.isNotEmpty()) {
                        val fallbackHeight = fallbackHeights.removeFirst()
                        playback.phase = TubeLoadPhase.LOADING
                        message = "Probando otro formato (${fallbackHeight}p)…"
                        playback.appliedHeight = 0
                        val extra = runCatching {
                            withContext(Dispatchers.IO) {
                                val fresh = YTMusicApi.getVideoSources(video.id, fallbackHeight)
                                preferredVideoCandidates(fresh?.candidates.orEmpty(), fallbackHeight)
                            }
                        }.getOrDefault(emptyList())
                        val freshUnseen = extra.filter { "${it.url}|${it.audioUrl.orEmpty()}" !in triedUrls }
                        if (freshUnseen.isNotEmpty()) {
                            candidates.addAll(freshUnseen)
                            continue
                        }
                    }
                    if (candidateIndex >= candidates.size) throw e
                    playback.phase = TubeLoadPhase.LOADING
                    message = "Probando otra pista de video…"
                    playback.appliedHeight = 0
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val engine = player
            withContext(mpvDispatcher) { engine?.stop() }
            playback.phase = TubeLoadPhase.FAILED
            message = friendlyTubePlaybackError(e.message)
            com.marco.nuvox.util.PlatformLog.w("TubeDesktop", "Falló la reproducción", e)
        }
    }

    val swingDensity = LocalDesktopWindowDensity.current ?: LocalDensity.current
    val compositionContext = currentCompositionLocalContext
    var lastStageRootBounds by remember { mutableStateOf<IntRect?>(null) }
    var pointerActivityTick by remember { mutableIntStateOf(0) }
    var pointerOverVideo by remember { mutableStateOf(false) }
    var controlsHovered by remember { mutableStateOf(false) }
    var scrubbing by remember(video.id) { mutableStateOf<Float?>(null) }
    var ownerIconified by remember { mutableStateOf(false) }
    var controlsVisible by remember { mutableStateOf(true) }

    val showLiveIndicator = isLive ||
        (ready && duration <= 0L && !video.isDownloaded && !video.id.startsWith("local:"))
    val canSeek = shouldSeekTubePlayback(ready = ready, isLive = showLiveIndicator, durationMs = duration)
    val keepControlsOpen = !ready || playback.paused || ended || selector != null || scrubbing != null || controlsHovered
    LaunchedEffect(pointerActivityTick, keepControlsOpen, pointerOverVideo) {
        controlsVisible = true
        if (!keepControlsOpen) {
            delay(if (pointerOverVideo) TUBE_CONTROLS_AUTO_HIDE_MS else 550L)
            controlsVisible = false
        }
    }

    val currentToggleFull by rememberUpdatedState(::toggleFull)
    DisposableEffect(canvas) {
        val motion = object : MouseMotionAdapter() {
            override fun mouseMoved(e: MouseEvent?) {
                pointerOverVideo = true
                pointerActivityTick++
            }
        }
        val mouse = object : MouseAdapter() {
            override fun mouseEntered(e: MouseEvent?) {
                pointerOverVideo = true
                pointerActivityTick++
            }

            override fun mouseExited(e: MouseEvent?) {
                pointerOverVideo = false
            }

            override fun mouseClicked(e: MouseEvent?) {
                if (e == null || e.button != MouseEvent.BUTTON1) return
                pointerActivityTick++
                if (e.clickCount >= 2) currentToggleFull() else currentToggle()
            }
        }
        canvas.addMouseMotionListener(motion)
        canvas.addMouseListener(mouse)
        onDispose {
            canvas.removeMouseMotionListener(motion)
            canvas.removeMouseListener(mouse)
        }
    }

    val overlayDialog = remember(owner) {
        runCatching {
            ComposeDialog(owner, Dialog.ModalityType.MODELESS).apply {
                isUndecorated = true
                isTransparent = true
                isResizable = false
                focusableWindowState = false
                background = Color(0, 0, 0, 0)
            }
        }.getOrNull()
    }
    SideEffect {
        overlayDialog?.compositionLocalContext = compositionContext
    }

    val shouldShowOverlay = !failed && controlsVisible && !ownerIconified
    val overlayHeightDp = when {
        selector != null -> 148.dp
        else -> 112.dp
    }
    val overlayHeightPx = with(swingDensity) { overlayHeightDp.roundToPx() }
    val currentShowOverlay by rememberUpdatedState(shouldShowOverlay)
    val currentOverlayHeightPx by rememberUpdatedState(overlayHeightPx)

    val syncOverlayBounds = remember(owner, panel, overlayDialog) {
        {
            val dialog = overlayDialog
            if (dialog != null) {
                val task = Runnable {
                    val canDisplay = currentShowOverlay && owner.isShowing && panel.isShowing &&
                        panel.width > 120 && panel.height > 48
                    if (!canDisplay) {
                        if (dialog.isVisible) dialog.isVisible = false
                    } else {
                        val panelLoc = runCatching { panel.locationOnScreen }.getOrNull()
                        val ownerLoc = runCatching { owner.locationOnScreen }.getOrNull()
                        if (panelLoc == null || ownerLoc == null) {
                            if (dialog.isVisible) dialog.isVisible = false
                        } else {
                            val targetH = currentOverlayHeightPx.coerceAtMost(panel.height)
                            val desiredX = panelLoc.x
                            val desiredY = panelLoc.y + panel.height - targetH
                            val desiredW = panel.width
                            val clippedLeft = maxOf(desiredX, ownerLoc.x)
                            val clippedTop = maxOf(desiredY, ownerLoc.y)
                            val clippedRight = minOf(desiredX + desiredW, ownerLoc.x + owner.width)
                            val clippedBottom = minOf(desiredY + targetH, ownerLoc.y + owner.height)
                            val visibleW = clippedRight - clippedLeft
                            val visibleH = clippedBottom - clippedTop
                            if (visibleW < 120 || visibleH < 44) {
                                if (dialog.isVisible) dialog.isVisible = false
                            } else {
                                if (dialog.x != clippedLeft || dialog.y != clippedTop ||
                                    dialog.width != visibleW || dialog.height != visibleH
                                ) {
                                    dialog.setBounds(clippedLeft, clippedTop, visibleW, visibleH)
                                }
                                if (!dialog.isVisible) {
                                    dialog.isVisible = true
                                }
                            }
                        }
                    }
                }
                if (EventQueue.isDispatchThread()) task.run() else EventQueue.invokeLater(task)
            }
        }
    }

    DisposableEffect(owner, overlayDialog) {
        val windowListener = object : WindowAdapter() {
            override fun windowIconified(e: WindowEvent?) {
                ownerIconified = true
                syncOverlayBounds()
            }

            override fun windowDeiconified(e: WindowEvent?) {
                ownerIconified = false
                syncOverlayBounds()
            }
        }
        val moveListener = object : ComponentAdapter() {
            override fun componentMoved(e: ComponentEvent?) = syncOverlayBounds()
            override fun componentResized(e: ComponentEvent?) = syncOverlayBounds()
            override fun componentHidden(e: ComponentEvent?) = syncOverlayBounds()
            override fun componentShown(e: ComponentEvent?) = syncOverlayBounds()
        }
        owner.addWindowListener(windowListener)
        owner.addComponentListener(moveListener)
        onDispose {
            owner.removeWindowListener(windowListener)
            owner.removeComponentListener(moveListener)
            overlayDialog?.let { dlg ->
                EventQueue.invokeLater {
                    dlg.isVisible = false
                    dlg.dispose()
                }
            }
        }
    }

    LaunchedEffect(shouldShowOverlay, overlayHeightPx, isFullScreen, theaterMode, lastStageRootBounds) {
        syncOverlayBounds()
        if (shouldShowOverlay) {
            delay(40)
            syncOverlayBounds()
        }
    }

    val currentOnMiniPlayer by rememberUpdatedState(onMiniPlayer)
    val currentOnAutoNextChange by rememberUpdatedState(onAutoNextChange)
    val currentPrevious by rememberUpdatedState(previous)
    val currentToggleMute by rememberUpdatedState(::toggleMute)

    DisposableEffect(overlayDialog) {
        overlayDialog?.setContent {
            val accent = MaterialTheme.colorScheme.primary
            val overlayMarkerColor = if (DesktopSponsorBlock.enabled) {
                MaterialTheme.colorScheme.tertiary
            } else {
                MaterialTheme.colorScheme.outline
            }
            val overlayIsLive = isTubeLivePlayback(
                video,
                explicitLive = currentIsLiveVideo,
                streamLive = playback.isLive
            )
            val overlayDurationMs = effectiveTubeDurationMs(
                reportedDurationMs = playback.duration,
                metadataDurationMs = metadataDurationMs,
                isLive = overlayIsLive
            )
            val overlayShowLiveIndicator = overlayIsLive ||
                (ready && overlayDurationMs <= 0L && !video.isDownloaded && !video.id.startsWith("local:"))
            val overlayCanSeek = shouldSeekTubePlayback(
                ready = ready,
                isLive = overlayShowLiveIndicator,
                durationMs = overlayDurationMs
            )
            val overlayProgress = tubeDisplayedProgress(
                overlayCanSeek,
                scrubbing,
                playback.position,
                overlayDurationMs
            )
            val overlayDisplayedPositionMs = if (overlayShowLiveIndicator) {
                0L
            } else {
                scrubbing?.takeIf { overlayCanSeek }?.let { (it * overlayDurationMs).toLong() }
                    ?: playback.position.coerceAtLeast(0L)
            }
            val playing = ready && !playback.paused
            val fullScreenNow = currentFullScreen
            val theaterNow = currentTheaterMode
            val autoNextNow = currentAutoNext
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(androidx.compose.ui.graphics.Color.Transparent)
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val ev = awaitPointerEvent(PointerEventPass.Initial)
                                when (ev.type) {
                                    PointerEventType.Enter, PointerEventType.Move, PointerEventType.Press -> {
                                        controlsHovered = true
                                        pointerActivityTick++
                                    }
                                    PointerEventType.Exit -> {
                                        controlsHovered = false
                                    }
                                    else -> Unit
                                }
                            }
                        }
                    },
                contentAlignment = Alignment.BottomCenter
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(
                            if (fullScreenNow) RoundedCornerShape(0.dp)
                            else RoundedCornerShape(bottomStart = 14.dp, bottomEnd = 14.dp)
                        )
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    androidx.compose.ui.graphics.Color.Transparent,
                                    androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.62f),
                                    androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.88f)
                                )
                            )
                        )
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    // Tooltip flotante y avisos sutiles dentro del viewport
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        if (message.isNotBlank() && !failed) {
                            Surface(
                                shape = CircleShape,
                                color = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.62f)
                            ) {
                                Text(
                                    message,
                                    color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.90f),
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                )
                            }
                        } else {
                            Spacer(Modifier.width(1.dp))
                        }
                        AnimatedVisibility(
                            visible = tooltip.isNotBlank(),
                            enter = fadeIn(tween(120)),
                            exit = fadeOut(tween(120))
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.78f),
                                border = BorderStroke(1.dp, androidx.compose.ui.graphics.Color.White.copy(alpha = 0.14f))
                            ) {
                                Text(
                                    tooltip,
                                    color = androidx.compose.ui.graphics.Color.White,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }

                    // Selectores inline de calidad / velocidad / subtítulos
                    when (selector) {
                        "quality" -> Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (playback.appliedHeight > 0) {
                                Text(
                                    "Actual: ${playback.appliedHeight}p",
                                    color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.70f),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                            TubeOverlayChoices(
                                options = DesktopPreferences.videoHeights,
                                selected = playback.quality,
                                label = { if (it == 0) "Auto" else "${it}p" }
                            ) {
                                playback.quality = it
                                selector = null
                            }
                        }
                        "speed" -> TubeOverlayChoices(
                            options = listOf(.5f, .75f, 1f, 1.25f, 1.5f, 1.75f, 2f),
                            selected = playback.speed,
                            label = { "${it}×" }
                        ) {
                            playback.speed = it
                            controlPlayer { setSpeed(it) }
                            selector = null
                        }
                        "subtitles" -> Row(
                            Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            TubeOverlayPill("Desactivar", selected = false) {
                                controlPlayer { disableSubtitles() }
                                selector = null
                            }
                            subtitles.forEach { track ->
                                TubeOverlayPill(track.label, selected = false) {
                                    controlPlayer { addSubtitles(track.url) }
                                    selector = null
                                }
                            }
                        }
                    }

                    // Barra de progreso fina y precisa
                    if (!overlayShowLiveIndicator) {
                        SlimSlider(
                            value = overlayProgress,
                            onValueChange = {
                                scrubbing = it
                                pointerActivityTick++
                            },
                            onValueChangeFinished = {
                                if (overlayCanSeek) scrubbing?.let { currentSeek((it * overlayDurationMs).toLong()) }
                                scrubbing = null
                            },
                            enabled = overlayCanSeek,
                            trackHeight = 3.dp,
                            thumbRadius = 5.5.dp,
                            activeColor = accent,
                            inactiveColor = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.28f),
                            thumbColor = androidx.compose.ui.graphics.Color.White,
                            showThumbAlways = false,
                            trackOverlay = { startX, endX, centerY, trackStroke ->
                                val usable = (endX - startX).coerceAtLeast(0f)
                                if (overlayDurationMs > 0 && usable > 0f && activeSegments.isNotEmpty()) {
                                    activeSegments.forEach { segment ->
                                        val s = startX + (segment.startMs.toFloat() / overlayDurationMs).coerceIn(0f, 1f) * usable
                                        val e = startX + (segment.endMs.toFloat() / overlayDurationMs).coerceIn(0f, 1f) * usable
                                        if (e > s) {
                                            drawRect(
                                                color = overlayMarkerColor,
                                                topLeft = Offset(s, centerY - trackStroke / 2f),
                                                size = Size((e - s).coerceAtLeast(1.dp.toPx()), trackStroke)
                                            )
                                        }
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Posición de reproducción" }
                        )
                    }

                    // Acciones limpias y alineadas
                    val leftOverlayControls: @Composable () -> Unit = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            currentPrevious?.let { prev ->
                                TubeOverlayIcon(Icons.Filled.SkipPrevious, "Anterior", showTooltip, onClick = prev)
                            }
                            TubeOverlayIcon(
                                icon = if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                label = if (playing) "Pausar (Espacio)" else "Reproducir (Espacio)",
                                tooltip = showTooltip,
                                enabled = ready || ended,
                                onClick = { currentToggle() }
                            )
                            if (!overlayShowLiveIndicator) {
                                TubeOverlayIcon(
                                    icon = Icons.Filled.Replay10,
                                    label = "Retroceder 10 s",
                                    tooltip = showTooltip,
                                    enabled = overlayCanSeek,
                                    onClick = { currentSeek(playback.position - 10_000L) }
                                )
                                TubeOverlayIcon(
                                    icon = Icons.Filled.Forward10,
                                    label = "Avanzar 10 s",
                                    tooltip = showTooltip,
                                    enabled = overlayCanSeek,
                                    onClick = { currentSeek(playback.position + 10_000L) }
                                )
                            }
                            currentNext?.let { nxt ->
                                TubeOverlayIcon(Icons.Filled.SkipNext, "Siguiente", showTooltip, onClick = nxt)
                            }
                            TubeOverlayIcon(
                                icon = if (playback.mute) Icons.AutoMirrored.Filled.VolumeOff
                                else Icons.AutoMirrored.Filled.VolumeUp,
                                label = if (playback.mute) "Activar sonido (M)" else "Silenciar (M)",
                                tooltip = showTooltip,
                                onClick = { currentToggleMute() }
                            )
                            SlimSlider(
                                value = playback.volume,
                                onValueChange = { volume ->
                                    playback.volume = volume
                                    controlPlayer { setVolume(volume) }
                                    pointerActivityTick++
                                },
                                valueRange = 0f..100f,
                                trackHeight = 3.dp,
                                thumbRadius = 4.5.dp,
                                scrollStep = 5f,
                                activeColor = androidx.compose.ui.graphics.Color.White,
                                inactiveColor = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.28f),
                                thumbColor = androidx.compose.ui.graphics.Color.White,
                                modifier = Modifier.width(72.dp).semantics { contentDescription = "Volumen" }
                            )
                            Spacer(Modifier.width(6.dp))
                            if (overlayShowLiveIndicator) {
                                TubeLiveBadge(active = ready && !playback.paused && !failed && !ended)
                            } else {
                                Text(
                                    "${tubeTime(overlayDisplayedPositionMs)} / ${tubeTime(overlayDurationMs)}",
                                    color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.90f),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontFamily = FontFamily.Monospace,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    val rightOverlayControls: @Composable () -> Unit = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            if (!video.isDownloaded || video.downloadedAudioOnly == true) {
                                val applied = playback.appliedHeight.takeIf { it > 0 }?.let { "${it}p" }
                                val requested = playback.quality.takeIf { it > 0 }?.let { "${it}p" } ?: "Auto"
                                TubeOverlayPill(
                                    text = applied ?: requested,
                                    selected = selector == "quality",
                                    tooltipLabel = "Calidad de video",
                                    onTooltip = showTooltip
                                ) {
                                    selector = if (selector == "quality") null else "quality"
                                }
                            }
                            if (!overlayShowLiveIndicator) {
                                TubeOverlayPill(
                                    text = "${playback.speed}×",
                                    selected = selector == "speed" || playback.speed != 1f,
                                    tooltipLabel = "Velocidad · ${playback.speed}×",
                                    onTooltip = showTooltip
                                ) {
                                    selector = if (selector == "speed") null else "speed"
                                }
                            }
                            if (subtitles.isNotEmpty()) {
                                TubeOverlayIcon(
                                    Icons.Filled.ClosedCaption,
                                    "Subtítulos",
                                    showTooltip,
                                    enabled = ready,
                                    selected = selector == "subtitles",
                                    onClick = { selector = if (selector == "subtitles") null else "subtitles" }
                                )
                            }
                            currentOnAutoNextChange?.let { onAuto ->
                                TubeOverlayIcon(
                                    Icons.Filled.Autorenew,
                                    if (autoNextNow) "Desactivar reproducción automática" else "Activar reproducción automática",
                                    showTooltip,
                                    selected = autoNextNow,
                                    onClick = { onAuto(!autoNextNow) }
                                )
                            }
                            if (!video.id.startsWith("local:") && !overlayShowLiveIndicator) {
                                TubeOverlayIcon(
                                    Icons.Filled.Shield,
                                    if (DesktopSponsorBlock.enabled) "Desactivar SponsorBlock" else "Activar SponsorBlock",
                                    showTooltip,
                                    selected = DesktopSponsorBlock.enabled,
                                    onClick = {
                                        try {
                                            DesktopSponsorBlock.updateEnabled(!DesktopSponsorBlock.enabled)
                                        } catch (_: java.io.IOException) {
                                            message = "No se pudo guardar el ajuste de SponsorBlock."
                                        }
                                    }
                                )
                            }
                            currentOnMiniPlayer?.let { openMini ->
                                TubeOverlayIcon(
                                    Icons.Filled.PictureInPictureAlt,
                                    "Mini-reproductor flotante",
                                    showTooltip,
                                    onClick = openMini
                                )
                            }
                            if (!fullScreenNow && !isShort && currentToggleTheater != null) {
                                TubeOverlayIcon(
                                    Icons.Filled.Crop169,
                                    if (theaterNow) "Salir de Modo Teatro (T)" else "Modo Teatro (T)",
                                    showTooltip,
                                    selected = theaterNow,
                                    onClick = { currentToggleTheater?.invoke() }
                                )
                            }
                            TubeOverlayIcon(
                                if (fullScreenNow) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                                if (fullScreenNow) "Salir de pantalla completa (F)" else "Pantalla completa (F)",
                                showTooltip,
                                onClick = { currentToggleFull() }
                            )
                        }
                    }

                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        if (maxWidth >= 660.dp) {
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                leftOverlayControls()
                                Spacer(Modifier.weight(1f))
                                rightOverlayControls()
                            }
                        } else {
                            Row(
                                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                leftOverlayControls()
                                Spacer(Modifier.width(8.dp))
                                rightOverlayControls()
                            }
                        }
                    }
                }
            }
        }
        onDispose {}
    }

    val trackStageBoundsModifier = Modifier.onGloballyPositioned { coords ->
        if (!coords.isAttached) return@onGloballyPositioned
        val rect = coords.boundsInRoot()
        val intRect = IntRect(
            left = rect.left.roundToInt(),
            top = rect.top.roundToInt(),
            right = rect.right.roundToInt(),
            bottom = rect.bottom.roundToInt()
        )
        if (lastStageRootBounds != intRect) {
            lastStageRootBounds = intRect
            requestVideoSurfaceSync()
            syncOverlayBounds()
        }
    }

    val retryPlayback: (Int?) -> Unit = { forcedHeight ->
        preparedMedia = null
        playback.paused = false
        if (forcedHeight != null) {
            playback.quality = forcedHeight
        }
        playback.phase = TubeLoadPhase.LOADING
        message = "Reintentando reproducción…"
        retry++
    }

    Column(
        modifier = modifier.then(
            if (isFullScreen) Modifier.background(androidx.compose.ui.graphics.Color.Black) else Modifier
        ),
        verticalArrangement = Arrangement.spacedBy(if (!isFullScreen && showMetadata) 8.dp else 0.dp)
    ) {
        val stageSizeModifier = if (stageHeight != null && !isFullScreen && !isShort) {
            Modifier.height(stageHeight).fillMaxWidth()
        } else {
            Modifier.weight(1f).fillMaxWidth()
        }
        if (isShort) {
            val hasNav = previous != null || next != null
            BoxWithConstraints(
                stageSizeModifier
                    .then(
                        if (isFullScreen) Modifier
                        else Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                                RoundedCornerShape(14.dp)
                            )
                    )
                    .background(androidx.compose.ui.graphics.Color.Black),
                contentAlignment = Alignment.Center
            ) {
                val bounds = calculateShortStageBounds(maxWidth, maxHeight, hasNav)
                Row(
                    Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (bounds.showSideNav) Spacer(Modifier.width(64.dp))
                    Box(
                        Modifier
                            .size(bounds.stageWidth, bounds.stageHeight)
                            .then(trackStageBoundsModifier)
                    ) {
                        if (failed) {
                            TubePlaybackErrorOverlay(
                                thumbnail = video.thumbnail,
                                message = message,
                                canLowerQuality = !video.isDownloaded && !video.id.startsWith("local:") &&
                                    (playback.quality == 0 || playback.quality > 480),
                                onRetry = { retryPlayback(null) },
                                onRetryLowerQuality = { retryPlayback(480) }
                            )
                        } else {
                            CompositionLocalProvider(LocalDensity provides swingDensity) {
                                SwingPanel(
                                    factory = { panel },
                                    modifier = Modifier.fillMaxSize(),
                                    background = androidx.compose.ui.graphics.Color.Black,
                                    update = { host ->
                                        applyDarkSwingHost(host)
                                        canvas.background = Color.BLACK
                                        requestVideoSurfaceSync()
                                        syncOverlayBounds()
                                    }
                                )
                            }
                        }
                    }
                    if (bounds.showSideNav) {
                        Spacer(Modifier.width(16.dp))
                        Column(
                            Modifier.width(48.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            ShortNavButton(
                                icon = Icons.Filled.KeyboardArrowUp,
                                label = "Short anterior (↑)",
                                enabled = previous != null,
                                tooltip = showTooltip,
                                onClick = { previous?.invoke() }
                            )
                            ShortNavButton(
                                icon = Icons.Filled.KeyboardArrowDown,
                                label = "Siguiente Short (↓)",
                                enabled = next != null,
                                tooltip = showTooltip,
                                onClick = { next?.invoke() }
                            )
                        }
                    }
                }
            }
        } else {
            val stageShape = RoundedCornerShape(14.dp)
            Box(
                stageSizeModifier
                    .then(
                        if (isFullScreen) Modifier
                        else Modifier
                            .clip(stageShape)
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                                stageShape
                            )
                    )
                    .background(androidx.compose.ui.graphics.Color.Black)
                    .then(trackStageBoundsModifier)
            ) {
                if (failed) {
                    TubePlaybackErrorOverlay(
                        thumbnail = video.thumbnail,
                        message = message,
                        canLowerQuality = !video.isDownloaded && !video.id.startsWith("local:") &&
                            (playback.quality == 0 || playback.quality > 480),
                        onRetry = { retryPlayback(null) },
                        onRetryLowerQuality = { retryPlayback(480) }
                    )
                } else {
                    CompositionLocalProvider(LocalDensity provides swingDensity) {
                        SwingPanel(
                            factory = { panel },
                            modifier = Modifier.fillMaxSize(),
                            background = androidx.compose.ui.graphics.Color.Black,
                            update = { host ->
                                applyDarkSwingHost(host)
                                canvas.background = Color.BLACK
                                requestVideoSurfaceSync()
                                syncOverlayBounds()
                            }
                        )
                    }
                }
            }
        }

        if (!isFullScreen && showMetadata) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(video.title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(video.metaLine, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    actions()
                }
            }
        }
    }
}

@Composable
private fun TubePlaybackErrorOverlay(
    thumbnail: String,
    message: String,
    canLowerQuality: Boolean,
    onRetry: () -> Unit,
    onRetryLowerQuality: () -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(androidx.compose.ui.graphics.Color(0xFF0A0B10)),
        contentAlignment = Alignment.Center
    ) {
        if (thumbnail.isNotBlank()) {
            RemoteImage(
                thumbnail,
                Modifier.fillMaxSize().blur(26.dp),
                contentScale = ContentScale.Crop
            )
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.62f),
                            androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.76f)
                        )
                    )
                )
        )
        Surface(
            modifier = Modifier.padding(24.dp).widthIn(max = 420.dp),
            shape = RoundedCornerShape(20.dp),
            color = androidx.compose.ui.graphics.Color(0xCC12141C),
            border = BorderStroke(1.dp, androidx.compose.ui.graphics.Color.White.copy(alpha = 0.14f))
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Filled.ErrorOutline,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Text(
                    "No se pudo reproducir el video",
                    color = androidx.compose.ui.graphics.Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Text(
                    message.ifBlank { friendlyTubePlaybackError(null) },
                    color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.78f),
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center
                )
                Row(
                    modifier = Modifier.padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = onRetry,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp)
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Reintentar", fontWeight = FontWeight.SemiBold)
                    }
                    if (canLowerQuality) {
                        OutlinedButton(
                            onClick = onRetryLowerQuality,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, androidx.compose.ui.graphics.Color.White.copy(alpha = 0.28f)),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Text("Probar en 480p", color = androidx.compose.ui.graphics.Color.White)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TubeOverlayIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tooltip: (String) -> Unit,
    enabled: Boolean = true,
    selected: Boolean = false,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val currentTooltip by rememberUpdatedState(tooltip)
    DisposableEffect(hovered, label) {
        if (hovered) currentTooltip(label)
        onDispose { if (hovered) currentTooltip("") }
    }
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(34.dp).hoverable(interaction),
        enabled = enabled
    ) {
        Icon(
            icon,
            contentDescription = label,
            modifier = Modifier.size(19.dp),
            tint = when {
                !enabled -> androidx.compose.ui.graphics.Color.White.copy(alpha = 0.34f)
                selected -> MaterialTheme.colorScheme.primary
                else -> androidx.compose.ui.graphics.Color.White
            }
        )
    }
}

@Composable
private fun TubeOverlayPill(
    text: String,
    selected: Boolean,
    tooltipLabel: String? = null,
    onTooltip: ((String) -> Unit)? = null,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val currentTooltip by rememberUpdatedState(onTooltip)
    DisposableEffect(hovered, tooltipLabel) {
        if (hovered && !tooltipLabel.isNullOrBlank()) currentTooltip?.invoke(tooltipLabel)
        onDispose { if (hovered && !tooltipLabel.isNullOrBlank()) currentTooltip?.invoke("") }
    }
    val accent = MaterialTheme.colorScheme.primary
    Surface(
        onClick = onClick,
        modifier = Modifier.hoverable(interaction),
        shape = CircleShape,
        color = if (selected) accent.copy(alpha = 0.24f) else androidx.compose.ui.graphics.Color.White.copy(alpha = 0.14f),
        border = BorderStroke(
            1.dp,
            if (selected) accent.copy(alpha = 0.65f) else androidx.compose.ui.graphics.Color.White.copy(alpha = 0.18f)
        )
    ) {
        Text(
            text = text,
            color = if (selected) accent else androidx.compose.ui.graphics.Color.White,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun <T> TubeOverlayChoices(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    select: (T) -> Unit
) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        options.forEach { value ->
            TubeOverlayPill(text = label(value), selected = value == selected) { select(value) }
        }
    }
}

@Composable
internal fun TubeVideoLayout(
    modifier: Modifier,
    fullScreen: Boolean,
    stageHeight: Dp? = null,
    stage: @Composable (Modifier) -> Unit,
    controls: @Composable () -> Unit
) {
    Column(
        modifier.then(if (fullScreen) Modifier.background(androidx.compose.ui.graphics.Color.Black) else Modifier),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        val stageSize = if (stageHeight != null && !fullScreen) Modifier.height(stageHeight) else Modifier.weight(1f)
        stage(stageSize.fillMaxWidth())
        Box(if (fullScreen) Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)
            else Modifier.fillMaxWidth()) {
            controls()
        }
    }
}

@Composable
private fun ShortNavButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    enabled: Boolean,
    tooltip: (String) -> Unit,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val currentTooltip by rememberUpdatedState(tooltip)
    DisposableEffect(hovered, label) {
        if (hovered) currentTooltip(label)
        onDispose { if (hovered) currentTooltip("") }
    }
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .hoverable(interaction)
            .background(
                MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (enabled) 0.92f else 0.45f)
            )
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
    ) {
        Icon(
            icon,
            contentDescription = label,
            tint = LocalContentColor.current.copy(alpha = if (enabled) 1f else 0.34f)
        )
    }
}

@Composable
private fun TubeIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector, label: String,
    tooltip: (String) -> Unit, enabled: Boolean = true, onClick: () -> Unit, selected: Boolean = false
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val currentTooltip by rememberUpdatedState(tooltip)
    DisposableEffect(hovered, label) {
        if (hovered) currentTooltip(label)
        onDispose { if (hovered) currentTooltip("") }
    }
    IconButton(onClick, Modifier.hoverable(interaction), enabled = enabled) {
        Icon(icon, label, tint = if (selected) MaterialTheme.colorScheme.primary else LocalContentColor.current)
    }
}

@Composable
private fun <T> TubeChoices(options: List<T>, selected: T, label: (T) -> String, select: (T) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { value -> FilterChip(value == selected, { select(value) }, label = { Text(label(value)) }) }
    }
}

@Composable
internal fun TubeLiveBadge(active: Boolean, modifier: Modifier = Modifier) {
    val liveRed = androidx.compose.ui.graphics.Color(0xFFFF4E45)
    val dotColor = if (active) liveRed else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(
                if (active) liveRed.copy(alpha = 0.16f)
                else MaterialTheme.colorScheme.surfaceContainerHigh
            )
            .padding(horizontal = 8.dp, vertical = 3.dp)
            .semantics { contentDescription = "EN VIVO" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Text(
            text = "EN VIVO",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = if (active) androidx.compose.ui.graphics.Color(0xFFFF6B63)
                else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun tubeTime(ms: Long): String {
    val seconds = ms / 1_000
    val hours = seconds / 3_600
    val minutes = (seconds / 60) % 60
    val rest = (seconds % 60).toString().padStart(2, '0')
    return if (hours > 0) "$hours:${minutes.toString().padStart(2, '0')}:$rest" else "$minutes:$rest"
}
