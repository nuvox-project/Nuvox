package com.marco.nuvox.desktop

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.marco.nuvox.player.LyricsDisplayMode
import com.marco.nuvox.player.LyricsRepository
import com.marco.nuvox.player.LyricsResult
import com.marco.nuvox.player.LyricsTranslationResult
import com.marco.nuvox.player.sourceLabel
import com.marco.nuvox.player.syncGranularity
import kotlinx.coroutines.delay

internal enum class KaraokeFontSize(val label: String, val size: TextUnit) {
    S("S", 28.sp),
    M("M", 36.sp),
    L("L", 46.sp),
    XL("XL", 56.sp)
}

@Composable
internal fun DesktopKaraokeScreen(
    player: PlayerController,
    artwork: ImageBitmap?,
    onExit: () -> Unit
) {
    val song = player.current
    val focusRequester = remember { FocusRequester() }
    var fontSize by remember { mutableStateOf(KaraokeFontSize.L) }
    var hudVisible by remember { mutableStateOf(true) }
    var lastInteractionMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var showCandidateDialog by remember { mutableStateOf(false) }
    var lyricsVersion by remember(song?.videoId) { mutableIntStateOf(0) }

    var mode by remember(song?.videoId) { mutableStateOf(LyricsDisplayMode.ORIGINAL) }
    var sourceLang by remember(song?.videoId) { mutableStateOf<String?>(null) }
    var retryTranslation by remember(song?.videoId) { mutableIntStateOf(0) }
    val targetLang = DesktopLayoutPreferences.lyricsLanguage

    var offsetMs by remember(player, song?.videoId, DesktopPreferences.lyricsOffsetMs) {
        mutableLongStateOf(song?.let { player.lyricsOffsetMs(it.videoId) } ?: 0L)
    }
    var savedOffsetTick by remember { mutableIntStateOf(0) }
    var savedOffsetNotice by remember { mutableStateOf(false) }

    LaunchedEffect(savedOffsetTick) {
        if (savedOffsetTick > 0) {
            savedOffsetNotice = true
            delay(2_000L)
            savedOffsetNotice = false
        }
    }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    // Ocultar HUD automáticamente tras ~3 s de inactividad del mouse
    LaunchedEffect(lastInteractionMs, showCandidateDialog) {
        hudVisible = true
        if (!showCandidateDialog) {
            delay(3_200L)
            hudVisible = false
        }
    }

    // Reloj fluido a 60 fps para sincronización sílaba a sílaba
    var smoothPosMs by remember(song?.videoId) { mutableLongStateOf(player.smoothPositionMs()) }
    DisposableEffect(player) {
        player.syncedLyricsVisible = true
        onDispose { player.syncedLyricsVisible = false }
    }
    LaunchedEffect(player, song?.videoId, player.isPlaying) {
        if (!player.isPlaying) {
            smoothPosMs = player.smoothPositionMs()
        } else {
            while (true) {
                withFrameNanos {
                    smoothPosMs = player.smoothPositionMs()
                }
            }
        }
    }
    LaunchedEffect(player.positionMs) {
        if (!player.isPlaying) smoothPosMs = player.positionMs
    }

    val seconds = (player.lengthMs / 1_000).toInt().takeIf { it > 0 } ?: song?.durationSec?.takeIf { it > 0 }
    var lyricsResult by remember(song?.videoId, lyricsVersion) {
        mutableStateOf<LyricsResult?>(
            song?.let { LyricsRepository.cached(it.title, it.artist, null, seconds, it.videoId) }
        )
    }
    var loadingLyrics by remember(song?.videoId, lyricsVersion) { mutableStateOf(lyricsResult == null) }

    LaunchedEffect(song?.videoId, seconds, lyricsVersion) {
        if (song == null) {
            lyricsResult = null
            loadingLyrics = false
            return@LaunchedEffect
        }
        val cached = LyricsRepository.cached(song.title, song.artist, null, seconds, song.videoId)
        if (cached != null) {
            lyricsResult = cached
            loadingLyrics = false
        } else {
            loadingLyrics = true
            lyricsResult = LyricsRepository.fetchLyrics(
                title = song.title,
                artist = song.artist,
                album = null,
                durationSeconds = seconds,
                videoId = song.videoId
            )
            loadingLyrics = false
        }
    }

    val hasLyrics = lyricsResult is LyricsResult.Synced || lyricsResult is LyricsResult.PlainOnly
    val translationRequested = hasLyrics && mode != LyricsDisplayMode.ORIGINAL
    var translatedResult by remember(song?.videoId, lyricsResult, sourceLang, targetLang, translationRequested, retryTranslation) {
        mutableStateOf<LyricsTranslationResult?>(null)
    }
    LaunchedEffect(song?.videoId, lyricsResult, sourceLang, targetLang, translationRequested, retryTranslation) {
        val currentLyrics = lyricsResult
        if (translationRequested && currentLyrics != null) {
            translatedResult = desktopLyricsTranslator.translate(currentLyrics, sourceLang, targetLang)
        }
    }
    val translation = (translatedResult as? LyricsTranslationResult.Ready)?.translation

    if (showCandidateDialog && song != null) {
        DesktopLyricsCandidateDialog(
            rawTitle = song.title,
            rawArtist = song.artist,
            durationSeconds = seconds,
            videoId = song.videoId,
            onSelect = { candidate ->
                LyricsRepository.selectManualLyrics(
                    videoId = song.videoId,
                    title = song.title,
                    artist = song.artist,
                    durationSeconds = seconds,
                    chosen = candidate.result
                )
                lyricsResult = candidate.result
                lyricsVersion++
                showCandidateDialog = false
            },
            onDismiss = { showCandidateDialog = false }
        )
    }

    val accentColor = MaterialTheme.colorScheme.primary
    val vocalAttenuationOn = DesktopPreferences.equalizerVocalAttenuation

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0B10))
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.Escape -> {
                        onExit()
                        true
                    }
                    Key.Spacebar -> {
                        player.togglePlay()
                        lastInteractionMs = System.currentTimeMillis()
                        true
                    }
                    else -> false
                }
            }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.type == PointerEventType.Move || event.type == PointerEventType.Press) {
                            lastInteractionMs = System.currentTimeMillis()
                        }
                    }
                }
            }
    ) {
        // Fondo atmosférico con portada desenfocada + alto contraste
        if (artwork != null) {
            Image(
                bitmap = artwork,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(48.dp)
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xD907080D),
                            Color(0xC2090B12),
                            Color(0xE806070B)
                        )
                    )
                )
        )

        // Cuerpo principal de letras en modo escenario
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 48.dp, vertical = 88.dp),
            contentAlignment = Alignment.Center
        ) {
            if (song == null) {
                Text(
                    "Poné una canción para comenzar el Modo Karaoke",
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 22.sp,
                    textAlign = TextAlign.Center
                )
            } else if (loadingLyrics) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(color = accentColor)
                    Text("Cargando letras sincronizadas…", color = Color.White.copy(alpha = 0.75f))
                }
            } else {
                when (val res = lyricsResult) {
                    is LyricsResult.Synced -> {
                        val effectivePosMs = smoothPosMs + offsetMs
                        val activeIndex = LyricsRepository.currentLineIndex(res.lines, effectivePosMs)
                        val gaps = remember(res.lines) { LyricsRepository.detectInstrumentalGaps(res.lines) }
                        val activeGap = LyricsRepository.activeInstrumentalGap(gaps, effectivePosMs)
                        val listState = rememberLazyListState()
                        val reducedMotion = DesktopLayoutPreferences.reduceMotion

                        LaunchedEffect(res.lines, activeIndex) {
                            val targetIdx = (activeIndex - 1).coerceAtLeast(0)
                            if (reducedMotion) {
                                listState.scrollToItem(targetIdx)
                            } else {
                                listState.animateScrollToItem(targetIdx)
                            }
                        }

                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .widthIn(max = 1040.dp)
                                .fillMaxSize(),
                            contentPadding = PaddingValues(top = 110.dp, bottom = 180.dp),
                            verticalArrangement = Arrangement.spacedBy(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            if (activeGap != null && activeGap.afterLineIndex == -1) {
                                item(key = "intro-gap") {
                                    val prog = ((effectivePosMs - activeGap.startMs).toFloat() /
                                        (activeGap.endMs - activeGap.startMs).coerceAtLeast(1L)).coerceIn(0f, 1f)
                                    InstrumentalInterludeDots(
                                        progress = prog,
                                        activeColor = accentColor,
                                        dotSize = 14.dp
                                    )
                                }
                            }

                            itemsIndexed(res.lines) { index, line ->
                                val isActive = index == activeIndex
                                val isPast = activeIndex >= 0 && index < activeIndex
                                val translatedLine = translation?.displayLine(line.text, index, LyricsDisplayMode.TRANSLATED)
                                val primaryText = when (mode) {
                                    LyricsDisplayMode.TRANSLATED -> translatedLine?.takeIf { it.isNotBlank() } ?: line.text
                                    else -> line.text
                                }
                                val secondaryText = if (mode == LyricsDisplayMode.BILINGUAL) {
                                    translatedLine?.takeIf { it.isNotBlank() && it != line.text }
                                } else null

                                SyllableSyncedLyricRow(
                                    line = line,
                                    displayText = primaryText,
                                    secondaryTranslation = secondaryText,
                                    currentPositionMs = effectivePosMs,
                                    isActive = isActive,
                                    isPast = isPast,
                                    fontSize = fontSize.size,
                                    fontFamily = FontFamily.Default,
                                    activeColor = Color.White,
                                    inactiveColor = Color.White,
                                    centerAligned = true,
                                    emphasizeActiveWord = true,
                                    onClick = {
                                        val target = (line.timeMs - offsetMs).coerceAtLeast(0L)
                                        player.seekTo(if (player.lengthMs > 0L) target.coerceAtMost(player.lengthMs) else target)
                                    }
                                )

                                if (activeGap != null && activeGap.afterLineIndex == index) {
                                    val prog = ((effectivePosMs - activeGap.startMs).toFloat() /
                                        (activeGap.endMs - activeGap.startMs).coerceAtLeast(1L)).coerceIn(0f, 1f)
                                    Spacer(Modifier.height(10.dp))
                                    InstrumentalInterludeDots(
                                        progress = prog,
                                        activeColor = accentColor,
                                        dotSize = 14.dp
                                    )
                                }
                            }
                        }
                    }

                    is LyricsResult.PlainOnly -> {
                        val plainState = rememberLazyListState()
                        val displayPlain = remember(res, translation, mode) {
                            translation?.displayPlain(res.text, mode) ?: res.text
                        }
                        LazyColumn(
                            state = plainState,
                            modifier = Modifier.widthIn(max = 920.dp).fillMaxSize(),
                            contentPadding = PaddingValues(vertical = 48.dp)
                        ) {
                            item {
                                Text(
                                    text = displayPlain,
                                    color = Color.White.copy(alpha = 0.92f),
                                    fontSize = (fontSize.size.value * 0.72f).sp,
                                    lineHeight = (fontSize.size.value * 1.05f).sp,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }

                    is LyricsResult.NotFound -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                "No se encontró letra sincronizada para esta canción.",
                                color = Color.White.copy(alpha = 0.80f),
                                fontSize = 20.sp
                            )
                            TextButton(onClick = { showCandidateDialog = true }) {
                                Text("Buscar otra letra", color = accentColor)
                            }
                        }
                    }

                    is LyricsResult.Error -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(res.message, color = ErrorRed, fontSize = 18.sp)
                            TextButton(onClick = { lyricsVersion++ }) {
                                Text("Reintentar", color = accentColor)
                            }
                        }
                    }

                    null -> Unit
                }
            }
        }

        // Barra superior minimalista (se oculta al dejar quieto el mouse)
        AnimatedVisibility(
            visible = hudVisible,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(300)),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(listOf(Color(0xCC06070B), Color.Transparent))
                    )
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    if (artwork != null) {
                        Image(
                            bitmap = artwork,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(44.dp).clip(RoundedCornerShape(8.dp))
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = song?.title ?: "Modo Karaoke",
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (!song?.artist.isNullOrBlank()) {
                                Text(
                                    text = song?.artist.orEmpty(),
                                    color = Color.White.copy(alpha = 0.72f),
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            lyricsResult?.takeIf { it is LyricsResult.Synced || it is LyricsResult.PlainOnly }?.let { res ->
                                DesktopLyricsStatusBadge(
                                    granularity = res.syncGranularity(),
                                    source = res.sourceLabel(),
                                    darkSurface = true
                                )
                            }
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Selector de tamaño S / M / L / XL
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.10f))
                            .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(50))
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        KaraokeFontSize.entries.forEach { preset ->
                            val selected = fontSize == preset
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(if (selected) accentColor else Color.Transparent)
                                    .clickable { fontSize = preset }
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    preset.label,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary else Color.White
                                )
                            }
                        }
                    }

                    if (song != null) {
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable { showCandidateDialog = true },
                            color = Color.White.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(50)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Filled.SwapHoriz, null, tint = Color.White, modifier = Modifier.size(16.dp))
                                Text("Otra letra", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }

                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable(onClick = onExit),
                        color = Color.White.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(50)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "Salir de Modo Karaoke", tint = Color.White, modifier = Modifier.size(16.dp))
                            Text("Salir (Esc)", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        // Barra inferior minimalista (se oculta al dejar quieto el mouse)
        AnimatedVisibility(
            visible = hudVisible,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(300)),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(listOf(Color.Transparent, Color(0xE006070B)))
                    )
                    .padding(horizontal = 28.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Barra de progreso
                val totalMs = player.lengthMs.coerceAtLeast(0L)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        formatKaraokeDuration(smoothPosMs),
                        color = Color.White.copy(alpha = 0.78f),
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace
                    )
                    SlimSlider(
                        value = if (totalMs > 0L) (smoothPosMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f) else 0f,
                        onValueChange = { frac ->
                            if (totalMs > 0L) {
                                val target = (frac * totalMs).toLong()
                                smoothPosMs = target
                                player.seekTo(target)
                            }
                        },
                        valueRange = 0f..1f,
                        trackHeight = 4.dp,
                        thumbRadius = 6.dp,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        formatKaraokeDuration(totalMs),
                        color = Color.White.copy(alpha = 0.78f),
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }

                // Controles: Atenuar voz | Transporte | Traducción + Offset
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    // Izquierda: Atenuar voz (Karaoke local libmpv) + Traducción
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (player.equalizerAvailable) {
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable { player.setVocalAttenuation(!vocalAttenuationOn) },
                                color = if (vocalAttenuationOn) accentColor.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(50)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .border(
                                            1.dp,
                                            if (vocalAttenuationOn) accentColor else Color.White.copy(alpha = 0.18f),
                                            RoundedCornerShape(50)
                                        )
                                        .padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.MicOff,
                                        contentDescription = null,
                                        tint = if (vocalAttenuationOn) accentColor else Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        if (vocalAttenuationOn) "Voz atenuada" else "Atenuar voz",
                                        color = if (vocalAttenuationOn) accentColor else Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }

                        var translateMenu by remember { mutableStateOf(false) }
                        Box {
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable { translateMenu = true },
                                color = if (mode != LyricsDisplayMode.ORIGINAL) accentColor.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(50)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.Translate,
                                        contentDescription = null,
                                        tint = if (mode != LyricsDisplayMode.ORIGINAL) accentColor else Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        if (mode == LyricsDisplayMode.ORIGINAL) "Traducción" else mode.label,
                                        color = if (mode != LyricsDisplayMode.ORIGINAL) accentColor else Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                            DropdownMenu(expanded = translateMenu, onDismissRequest = { translateMenu = false }) {
                                LyricsDisplayMode.entries.forEach { option ->
                                    DropdownMenuItem(
                                        text = { Text(option.label) },
                                        onClick = {
                                            mode = option
                                            translateMenu = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // Centro: Transporte
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        IconButton(onClick = player::previous) {
                            Icon(Icons.Filled.SkipPrevious, "Anterior", tint = Color.White, modifier = Modifier.size(28.dp))
                        }
                        IconButton(
                            onClick = player::togglePlay,
                            modifier = Modifier
                                .size(50.dp)
                                .clip(CircleShape)
                                .background(accentColor)
                        ) {
                            Icon(
                                if (player.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                if (player.isPlaying) "Pausar" else "Reproducir",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        IconButton(onClick = { player.next() }) {
                            Icon(Icons.Filled.SkipNext, "Siguiente", tint = Color.White, modifier = Modifier.size(28.dp))
                        }
                    }

                    // Derecha: Offset fino (-0.5s / 0.0s / +0.5s)
                    if (song != null) {
                        DesktopLyricsOffsetBar(
                            offsetMs = offsetMs,
                            onAdjust = { delta ->
                                val next = (offsetMs + delta).coerceIn(
                                    DesktopPreferences.LYRICS_OFFSET_MIN_MS,
                                    DesktopPreferences.LYRICS_OFFSET_MAX_MS
                                )
                                if (player.saveLyricsOffset(song.videoId, next)) {
                                    offsetMs = next
                                    savedOffsetTick++
                                }
                            },
                            onReset = {
                                if (player.saveLyricsOffset(song.videoId, 0L)) {
                                    offsetMs = 0L
                                    savedOffsetTick++
                                }
                            },
                            savedNoticeVisible = savedOffsetNotice,
                            darkSurface = true
                        )
                    } else {
                        Spacer(Modifier.width(120.dp))
                    }
                }
            }
        }
    }
}

private fun formatKaraokeDuration(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return String.format("%d:%02d", min, sec)
}
