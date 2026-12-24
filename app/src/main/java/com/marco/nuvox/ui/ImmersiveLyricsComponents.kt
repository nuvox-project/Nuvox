package com.marco.nuvox.ui

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.ManageSearch
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.marco.nuvox.data.AppSettings
import com.marco.nuvox.player.LyricLine
import com.marco.nuvox.player.LyricsCandidate
import com.marco.nuvox.player.LyricsDisplayMode
import com.marco.nuvox.player.LyricsRepository
import com.marco.nuvox.player.LyricsResult
import com.marco.nuvox.player.LyricsTranslationResult
import com.marco.nuvox.player.TranslatedLyrics
import com.marco.nuvox.player.androidLyricsTranslator
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs

private const val VISUAL_LOOKAHEAD_MS = 220L
private const val MANUAL_SCROLL_PAUSE_MS = 4_200L

/**
 * Vista inmersiva e interactiva de letras inspirada en ReChord:
 * - Desenfoque progresivo según distancia al verso activo + escala spring suave.
 * - Indicador vivo de progreso vocal por línea e interludio instrumental rítmico (`• • •`).
 * - Detección inteligente de scroll manual con botón flotante "Sincronizar".
 * - Interacción táctil tanto en letras sincronizadas (seek exacto al verso) como en texto plano
 *   (salto proporcional + acceso directo a buscar versión sincronizada).
 * - Selector manual de candidatos multi-proveedor ("Otra letra") integrado.
 */
@Composable
internal fun ReChordImmersiveLyricsOverlay(
    videoId: String?,
    title: String,
    artist: String,
    artworkUrl: String?,
    dominantColor: Color,
    accentColor: Color,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    lyrics: LyricsResult?,
    onPlayPause: () -> Unit,
    onSeek: (Long) -> Unit,
    onRetry: () -> Unit,
    onOpenCandidatePicker: () -> Unit,
    onClose: () -> Unit
) {
    BackHandler(onBack = onClose)

    val context = LocalContext.current
    val translator = remember(context) { androidLyricsTranslator(context) }
    val defaultOffset = AppSettings.defaultLyricsOffsetMs
    var lyricsOffsetMs by remember(videoId, defaultOffset) { mutableLongStateOf(defaultOffset) }
    val adjustedPosition = (positionMs + lyricsOffsetMs).coerceAtLeast(0L)

    val fontSizeSp = AppSettings.lyricsFontSizeSp
    val centered = AppSettings.lyricsCentered

    var showTranslationBar by remember(videoId) { mutableStateOf(false) }
    var mode by remember(videoId) { mutableStateOf(LyricsDisplayMode.ORIGINAL) }
    var source by remember(videoId) { mutableStateOf<String?>(null) }
    var target by rememberSaveable { mutableStateOf("es") }
    var retryTranslation by remember(videoId) { mutableIntStateOf(0) }

    val hasLyrics = lyrics is LyricsResult.Synced || lyrics is LyricsResult.PlainOnly
    val translationResult = rememberLyricsTranslationResult(
        translator = translator,
        trackId = videoId ?: "$title|$artist",
        lyrics = lyrics,
        source = source,
        target = target,
        requested = hasLyrics && mode != LyricsDisplayMode.ORIGINAL,
        retry = retryTranslation
    )
    val translation = (translationResult as? LyricsTranslationResult.Ready)?.translation

    val infinite = rememberInfiniteTransition(label = "lyricsAmbientGlow")
    val glowPulse by infinite.animateFloat(
        initialValue = 0.24f,
        targetValue = 0.44f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glowPulse"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0B0B0F))
    ) {
        if (!artworkUrl.isNullOrBlank()) {
            AsyncImage(
                model = artworkUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Modifier.blur(54.dp) else Modifier)
                    .alpha(0.52f)
            )
        }

        // Atmósfera radial dinámica con el color dominante de la portada
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            dominantColor.copy(alpha = glowPulse),
                            Color(0xFF0A0A0E).copy(alpha = 0.86f),
                            Color(0xFF07070A).copy(alpha = 0.96f)
                        ),
                        center = Offset(280f, 380f),
                        radius = 1350f
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Cabecera compacta con portada, metadatos y acciones rápidas
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onClose, modifier = Modifier.size(40.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Cerrar letra inmersiva",
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                }

                Spacer(modifier = Modifier.width(6.dp))

                AsyncImage(
                    model = artworkUrl.orEmpty(),
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.DarkGray)
                )

                Spacer(modifier = Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title.ifBlank { "Reproduciendo" },
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = artist.ifBlank { "Artista" },
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(onClick = onOpenCandidatePicker, modifier = Modifier.size(40.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.ManageSearch,
                        contentDescription = "Elegir otra letra",
                        tint = accentColor,
                        modifier = Modifier.size(23.dp)
                    )
                }

                IconButton(
                    onClick = { showTranslationBar = !showTranslationBar },
                    enabled = hasLyrics,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Translate,
                        contentDescription = "Traducir letra",
                        tint = if (showTranslationBar || mode != LyricsDisplayMode.ORIGINAL) {
                            accentColor
                        } else {
                            Color.White.copy(alpha = if (hasLyrics) 0.9f else 0.35f)
                        },
                        modifier = Modifier.size(21.dp)
                    )
                }

                IconButton(onClick = onPlayPause, modifier = Modifier.size(40.dp)) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Pausar" else "Reproducir",
                        tint = Color.White,
                        modifier = Modifier.size(25.dp)
                    )
                }
            }

            AnimatedVisibility(visible = showTranslationBar && hasLyrics) {
                LyricsTranslationControls(
                    languages = translator.languages,
                    mode = mode,
                    source = source,
                    target = target,
                    result = translationResult,
                    onMode = { mode = it },
                    onSource = { source = it },
                    onTarget = { target = it },
                    onRetry = { retryTranslation++ }
                )
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (lyrics) {
                    null -> {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            CircularProgressIndicator(color = accentColor)
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = "Buscando letra sincronizada…",
                                color = Color.White.copy(alpha = 0.78f),
                                fontSize = 14.sp
                            )
                        }
                    }

                    is LyricsResult.Synced -> {
                        ReChordSyncedLyricsList(
                            lines = lyrics.lines,
                            adjustedPositionMs = adjustedPosition,
                            durationMs = durationMs,
                            isPlaying = isPlaying,
                            fontSizeSp = fontSizeSp,
                            centered = centered,
                            accentColor = accentColor,
                            mode = mode,
                            translation = translation,
                            onSeekLine = { lineTimeMs ->
                                onSeek((lineTimeMs - lyricsOffsetMs).coerceAtLeast(0L))
                            }
                        )
                    }

                    is LyricsResult.PlainOnly -> {
                        ReChordInteractivePlainLyrics(
                            plainText = lyrics.text,
                            positionMs = positionMs,
                            durationMs = durationMs,
                            fontSizeSp = fontSizeSp,
                            centered = centered,
                            accentColor = accentColor,
                            mode = mode,
                            translation = translation,
                            onSeek = onSeek,
                            onOpenCandidatePicker = onOpenCandidatePicker
                        )
                    }

                    is LyricsResult.NotFound -> {
                        EmptyOrErrorLyricsState(
                            message = "No se encontró una letra automática segura para esta versión.",
                            accentColor = accentColor,
                            onRetry = onRetry,
                            onOpenCandidatePicker = onOpenCandidatePicker
                        )
                    }

                    is LyricsResult.Error -> {
                        EmptyOrErrorLyricsState(
                            message = "No se pudo consultar la letra en este momento.",
                            accentColor = accentColor,
                            onRetry = onRetry,
                            onOpenCandidatePicker = onOpenCandidatePicker
                        )
                    }
                }
            }

            // Barra inferior de herramientas: Sync Offset + Otra letra + Compartir
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.10f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                    modifier = Modifier.clickable(onClick = onOpenCandidatePicker)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ManageSearch,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Otra letra",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                if (lyrics is LyricsResult.Synced) {
                    val offsetLabel = when {
                        lyricsOffsetMs == 0L -> "Sync 0.0s"
                        lyricsOffsetMs > 0L -> String.format(Locale.ROOT, "+%.1fs", lyricsOffsetMs / 1000.0)
                        else -> String.format(Locale.ROOT, "%.1fs", lyricsOffsetMs / 1000.0)
                    }
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.50f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { lyricsOffsetMs -= 500L },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Remove,
                                    contentDescription = "Atrasar letra 0,5 s",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Text(
                                text = offsetLabel,
                                color = if (lyricsOffsetMs == 0L) accentColor else Color(0xFFFFD54F),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .widthIn(min = 68.dp)
                                    .clip(CircleShape)
                                    .clickable { lyricsOffsetMs = 0L }
                                    .padding(horizontal = 6.dp, vertical = 6.dp)
                            )
                            IconButton(
                                onClick = { lyricsOffsetMs += 500L },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = "Adelantar letra 0,5 s",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                if (hasLyrics) {
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.12f),
                        modifier = Modifier.clickable {
                            shareLyricsText(context, title, artist, lyrics)
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = "Compartir letra",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Compartir", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReChordSyncedLyricsList(
    lines: List<LyricLine>,
    adjustedPositionMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    fontSizeSp: Int,
    centered: Boolean,
    accentColor: Color,
    mode: LyricsDisplayMode,
    translation: TranslatedLyrics?,
    onSeekLine: (Long) -> Unit
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val canBlur = remember { Build.VERSION.SDK_INT >= Build.VERSION_CODES.S }

    val lookaheadPos = adjustedPositionMs + VISUAL_LOOKAHEAD_MS
    val currentIndex = remember(lines, lookaheadPos) {
        LyricsRepository.currentLineIndex(lines, lookaheadPos)
    }

    var lastUserScrollAtMs by remember { mutableLongStateOf(0L) }
    var isManualBrowse by remember { mutableStateOf(false) }

    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) {
            lastUserScrollAtMs = System.currentTimeMillis()
            isManualBrowse = true
        }
    }

    LaunchedEffect(lastUserScrollAtMs, isManualBrowse) {
        if (!isManualBrowse) return@LaunchedEffect
        delay(MANUAL_SCROLL_PAUSE_MS)
        if (!listState.isScrollInProgress &&
            System.currentTimeMillis() - lastUserScrollAtMs >= MANUAL_SCROLL_PAUSE_MS
        ) {
            isManualBrowse = false
        }
    }

    val firstLineMs = lines.firstOrNull()?.timeMs ?: 0L
    val showIntroInterlude = currentIndex < 0 && firstLineMs >= 3_500L && adjustedPositionMs < firstLineMs
    val introOffset = if (firstLineMs >= 3_500L) 1 else 0

    LaunchedEffect(lines) {
        isManualBrowse = false
        listState.scrollToItem(0)
    }

    LaunchedEffect(currentIndex, isManualBrowse, lines.size) {
        if (isManualBrowse || currentIndex < 0) return@LaunchedEffect
        val targetItemIndex = (currentIndex + introOffset).coerceAtLeast(0)
        val viewportHeight = listState.layoutInfo.viewportSize.height
        val centerOffset = if (viewportHeight > 0) -(viewportHeight * 0.27f).toInt() else 0
        runCatching {
            listState.animateScrollToItem(targetItemIndex, scrollOffset = centerOffset)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 44.dp, bottom = 220.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (introOffset == 1) {
                item(key = "intro_interlude") {
                    val introProgress = if (firstLineMs > 0L) {
                        (adjustedPositionMs.toFloat() / firstLineMs.toFloat()).coerceIn(0f, 1f)
                    } else 0f
                    MusicalInterludeDots(
                        active = showIntroInterlude && isPlaying,
                        progress = introProgress,
                        centered = centered,
                        accentColor = accentColor,
                        onClick = { onSeekLine(0L) }
                    )
                }
            }

            itemsIndexed(lines, key = { idx, line -> "${idx}_${line.timeMs}" }) { index, line ->
                val isCurrent = index == currentIndex
                val distance = if (currentIndex < 0) {
                    (index + 1).coerceAtMost(4)
                } else {
                    abs(index - currentIndex).coerceAtMost(4)
                }

                val targetAlpha = when {
                    isCurrent -> 1f
                    distance == 1 -> 0.58f
                    distance == 2 -> 0.34f
                    else -> 0.20f
                }
                val targetScale = when {
                    isCurrent -> 1.04f
                    distance == 1 -> 0.97f
                    else -> 0.94f
                }
                val targetBlur = when {
                    !canBlur || isCurrent || isManualBrowse -> 0.dp
                    distance == 1 -> 1.1.dp
                    distance == 2 -> 2.3.dp
                    else -> 3.6.dp
                }

                val animAlpha by animateFloatAsState(
                    targetValue = if (isManualBrowse) targetAlpha.coerceAtLeast(0.72f) else targetAlpha,
                    animationSpec = tween(durationMillis = 280),
                    label = "verseAlpha"
                )
                val animScale by animateFloatAsState(
                    targetValue = targetScale,
                    animationSpec = spring(
                        dampingRatio = 0.78f,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    label = "verseScale"
                )
                val animBlur by animateDpAsState(
                    targetValue = targetBlur,
                    animationSpec = tween(durationMillis = 300),
                    label = "verseBlur"
                )

                val nextTimeMs = lines.getOrNull(index + 1)?.timeMs
                    ?: durationMs.takeIf { it > line.timeMs }
                    ?: (line.timeMs + 4_500L)
                val spanMs = (nextTimeMs - line.timeMs).coerceAtLeast(1L)
                val lineProgress = if (isCurrent) {
                    ((adjustedPositionMs - line.timeMs).toFloat() / spanMs.toFloat()).coerceIn(0f, 1f)
                } else 0f

                val rawDisplay = translation?.displayLine(line.text, index, mode) ?: line.text
                val isInstrumentalLine = rawDisplay.trim().isEmpty() ||
                    rawDisplay.trim() in setOf("♪", "♫", "...", "…")

                if (isInstrumentalLine) {
                    MusicalInterludeDots(
                        active = isCurrent && isPlaying,
                        progress = lineProgress,
                        centered = centered,
                        accentColor = accentColor,
                        onClick = {
                            isManualBrowse = false
                            onSeekLine(line.timeMs)
                        }
                    )
                } else {
                    val activeFontSize = (fontSizeSp + 4).coerceIn(20, 36).sp
                    val inactiveFontSize = fontSizeSp.coerceIn(16, 30).sp

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                scaleX = animScale
                                scaleY = animScale
                                transformOrigin = if (centered) {
                                    TransformOrigin.Center
                                } else {
                                    TransformOrigin(0f, 0.5f)
                                }
                            }
                            .alpha(animAlpha)
                            .then(if (animBlur.value > 0.05f) Modifier.blur(animBlur) else Modifier)
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                if (isCurrent) Color.White.copy(alpha = 0.08f) else Color.Transparent
                            )
                            .clickable {
                                isManualBrowse = false
                                onSeekLine(line.timeMs)
                            }
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start
                    ) {
                        Text(
                            text = rawDisplay,
                            color = if (isCurrent) Color.White else Color.White.copy(alpha = 0.92f),
                            fontSize = if (isCurrent) activeFontSize else inactiveFontSize,
                            fontWeight = if (isCurrent) FontWeight.ExtraBold else FontWeight.SemiBold,
                            lineHeight = (fontSizeSp + 10).sp,
                            textAlign = if (centered) TextAlign.Center else TextAlign.Start
                        )

                        if (isCurrent) {
                            Spacer(modifier = Modifier.height(7.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(if (centered) 0.48f else 0.38f)
                                    .height(3.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.16f))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth(lineProgress)
                                        .clip(CircleShape)
                                        .background(accentColor)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Botón flotante para volver al verso actual cuando el usuario scrolleó manualmente
        AnimatedVisibility(
            visible = isManualBrowse && currentIndex >= 0,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 18.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = accentColor,
                shadowElevation = 8.dp,
                modifier = Modifier.clickable {
                    isManualBrowse = false
                    scope.launch {
                        val targetIdx = (currentIndex + introOffset).coerceAtLeast(0)
                        val vh = listState.layoutInfo.viewportSize.height
                        val offset = if (vh > 0) -(vh * 0.27f).toInt() else 0
                        runCatching { listState.animateScrollToItem(targetIdx, offset) }
                    }
                }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MyLocation,
                        contentDescription = null,
                        tint = Color.Black,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Sincronizar con la voz",
                        color = Color.Black,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun MusicalInterludeDots(
    active: Boolean,
    progress: Float,
    centered: Boolean,
    accentColor: Color,
    onClick: () -> Unit
) {
    val infinite = rememberInfiniteTransition(label = "interludeDots")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dotPulse"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = if (centered) Arrangement.Center else Arrangement.Start,
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(3) { dotIdx ->
            val lit = progress >= (dotIdx / 3f)
            val pulseScale = if (active) 0.85f + 0.30f * abs(phase - dotIdx * 0.25f).coerceIn(0f, 1f) else 0.85f
            Box(
                modifier = Modifier
                    .padding(horizontal = 5.dp)
                    .size(10.dp)
                    .graphicsLayer {
                        scaleX = pulseScale
                        scaleY = pulseScale
                    }
                    .clip(CircleShape)
                    .background(
                        if (active && lit) accentColor
                        else Color.White.copy(alpha = if (active) 0.45f else 0.22f)
                    )
            )
        }
    }
}

@Composable
private fun ReChordInteractivePlainLyrics(
    plainText: String,
    positionMs: Long,
    durationMs: Long,
    fontSizeSp: Int,
    centered: Boolean,
    accentColor: Color,
    mode: LyricsDisplayMode,
    translation: TranslatedLyrics?,
    onSeek: (Long) -> Unit,
    onOpenCandidatePicker: () -> Unit
) {
    val rawLines = remember(plainText) { plainText.lines() }
    val nonEmptyCount = remember(rawLines) { rawLines.count { it.isNotBlank() }.coerceAtLeast(1) }
    val estimatedCurrentLine = remember(positionMs, durationMs, rawLines.size) {
        if (durationMs <= 0L || rawLines.isEmpty()) -1
        else ((positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 0.999f) * rawLines.size).toInt()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 22.dp, end = 22.dp, top = 16.dp, bottom = 160.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        item(key = "plain_sync_banner") {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = accentColor.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp)
                    .clickable(onClick = onOpenCandidatePicker)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Letra sin tiempos exactos",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Tocá cualquier verso para saltar aproximado o buscá una versión sincronizada",
                            color = Color.White.copy(alpha = 0.75f),
                            fontSize = 11.sp
                        )
                    }
                    Text(
                        text = "Buscar LRC",
                        color = accentColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        itemsIndexed(rawLines) { index, line ->
            val rendered = translation?.displayLine(line, index, mode) ?: line
            if (rendered.isBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
            } else {
                val isNearEstimate = estimatedCurrentLine >= 0 && abs(index - estimatedCurrentLine) <= 1
                Text(
                    text = rendered,
                    color = if (isNearEstimate) Color.White else Color.White.copy(alpha = 0.78f),
                    fontSize = fontSizeSp.coerceIn(16, 30).sp,
                    fontWeight = if (isNearEstimate) FontWeight.ExtraBold else FontWeight.SemiBold,
                    lineHeight = (fontSizeSp + 9).sp,
                    textAlign = if (centered) TextAlign.Center else TextAlign.Start,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isNearEstimate) Color.White.copy(alpha = 0.06f) else Color.Transparent)
                        .clickable(enabled = durationMs > 0L && nonEmptyCount > 1) {
                            val ratio = (index.toFloat() / rawLines.size.coerceAtLeast(1).toFloat()).coerceIn(0f, 0.98f)
                            onSeek((durationMs * ratio).toLong())
                        }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                )
            }
        }
    }
}

@Composable
private fun EmptyOrErrorLyricsState(
    message: String,
    accentColor: Color,
    onRetry: () -> Unit,
    onOpenCandidatePicker: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = message,
            color = Color.White.copy(alpha = 0.88f),
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "En remixes, Turreo Edits o canales secundarios podés buscar la canción original y fijar su letra sincronizada.",
            color = Color.White.copy(alpha = 0.62f),
            fontSize = 12.sp,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(18.dp))
        Surface(
            shape = CircleShape,
            color = accentColor,
            modifier = Modifier.clickable(onClick = onOpenCandidatePicker)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = Color.Black,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Buscar letra manualmente",
                    color = Color.Black,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        TextButton(onClick = onRetry) {
            Icon(Icons.Rounded.Refresh, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Reintentar búsqueda automática", color = Color.White)
        }
    }
}

/**
 * Selector manual de candidatos de letras (LRCLIB + SimpMusic + KuGou + YouTube Music).
 * Permite escribir o corregir el nombre base del tema y elegir entre letra sincronizada o texto.
 */
@Composable
internal fun LyricsCandidatePickerDialog(
    videoId: String?,
    rawTitle: String,
    rawArtist: String,
    durationSeconds: Int?,
    accentColor: Color,
    onSelectCandidate: (LyricsCandidate) -> Unit,
    onDismiss: () -> Unit
) {
    val focusManager = LocalFocusManager.current
    val initialQuery = remember(rawTitle, rawArtist) {
        LyricsRepository.defaultCandidateQuery(rawTitle, rawArtist)
    }
    var query by remember(initialQuery) { mutableStateOf(initialQuery) }
    var searchTrigger by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(true) }
    var candidates by remember { mutableStateOf<List<LyricsCandidate>>(emptyList()) }

    LaunchedEffect(initialQuery, searchTrigger) {
        isLoading = true
        candidates = LyricsRepository.searchLyricsCandidates(
            query = query,
            titleHint = rawTitle,
            artistHint = rawArtist,
            durationSeconds = durationSeconds,
            videoId = videoId
        )
        isLoading = false
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.84f),
            shape = RoundedCornerShape(22.dp),
            color = Color(0xFF16161B),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Elegir versión de letra",
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "LRCLIB · SimpMusic · KuGou · YouTube Music",
                            color = Color.White.copy(alpha = 0.60f),
                            fontSize = 11.sp
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Cerrar", tint = Color.White)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    placeholder = {
                        Text("Artista y nombre de la canción…", color = Color.White.copy(alpha = 0.45f), fontSize = 13.sp)
                    },
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                focusManager.clearFocus()
                                searchTrigger++
                            }
                        ) {
                            Icon(Icons.Rounded.Search, contentDescription = "Buscar", tint = accentColor)
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            focusManager.clearFocus()
                            searchTrigger++
                        }
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = accentColor,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.22f),
                        cursorColor = accentColor
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(12.dp))

                when {
                    isLoading -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator(color = accentColor)
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "Consultando proveedores…",
                                    color = Color.White.copy(alpha = 0.70f),
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }

                    candidates.isEmpty() -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = "No aparecieron letras con esa búsqueda.\nProbá dejando solo el nombre original del tema.",
                                color = Color.White.copy(alpha = 0.70f),
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    else -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(9.dp)
                        ) {
                            items(candidates, key = { it.id }) { candidate ->
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = Color(0xFF22222A),
                                    border = BorderStroke(
                                        1.dp,
                                        if (candidate.isSynced) accentColor.copy(alpha = 0.40f)
                                        else Color.White.copy(alpha = 0.08f)
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onSelectCandidate(candidate) }
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = if (candidate.isSynced) {
                                                    accentColor.copy(alpha = 0.22f)
                                                } else {
                                                    Color.White.copy(alpha = 0.12f)
                                                }
                                            ) {
                                                Text(
                                                    text = if (candidate.isSynced) "SINCRONIZADA" else "TEXTO",
                                                    color = if (candidate.isSynced) accentColor else Color.White.copy(alpha = 0.85f),
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                                )
                                            }
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = Color.White.copy(alpha = 0.08f)
                                            ) {
                                                Text(
                                                    text = candidate.provider,
                                                    color = Color.White.copy(alpha = 0.78f),
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                                )
                                            }
                                            Spacer(modifier = Modifier.weight(1f))
                                            candidate.durationSec?.takeIf { it > 0 }?.let { sec ->
                                                Text(
                                                    text = String.format(Locale.ROOT, "%d:%02d", sec / 60, sec % 60),
                                                    color = Color.White.copy(alpha = 0.58f),
                                                    fontSize = 11.sp
                                                )
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(6.dp))

                                        Text(
                                            text = candidate.title,
                                            color = Color.White,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (candidate.artist.isNotBlank()) {
                                            Text(
                                                text = candidate.artist,
                                                color = Color.White.copy(alpha = 0.70f),
                                                fontSize = 12.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (candidate.preview.isNotBlank()) {
                                            Spacer(modifier = Modifier.height(5.dp))
                                            Text(
                                                text = candidate.preview,
                                                color = Color.White.copy(alpha = 0.55f),
                                                fontSize = 11.sp,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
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
    }
}

private fun shareLyricsText(
    context: Context,
    title: String,
    artist: String,
    lyrics: LyricsResult?
) {
    val body = when (lyrics) {
        is LyricsResult.Synced -> lyrics.lines.joinToString("\n") { it.text }.trim()
        is LyricsResult.PlainOnly -> lyrics.text.trim()
        else -> return
    }
    if (body.isBlank()) return
    val header = listOf(title.trim(), artist.trim()).filter { it.isNotEmpty() }.joinToString(" — ")
    val shareText = if (header.isNotEmpty()) "$header\n\n$body" else body
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, shareText)
    }
    context.startActivity(Intent.createChooser(sendIntent, "Compartir letra"))
}
