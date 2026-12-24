package com.marco.nuvox.desktop

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.marco.nuvox.player.LyricLine
import com.marco.nuvox.player.LyricsCandidate
import com.marco.nuvox.player.LyricsDisplayMode
import com.marco.nuvox.player.LyricsRepository
import com.marco.nuvox.player.LyricsSyncGranularity
import com.marco.nuvox.player.LyricsSyllableToken
import com.marco.nuvox.player.LyricsTranslationResult
import com.marco.nuvox.player.lyricsLanguageName
import kotlinx.coroutines.launch
import java.util.Locale

internal fun granularityLabel(granularity: LyricsSyncGranularity): String = when (granularity) {
    LyricsSyncGranularity.SYLLABLE -> "Sílaba"
    LyricsSyncGranularity.WORD -> "Palabra"
    LyricsSyncGranularity.LINE -> "Por línea"
    LyricsSyncGranularity.PLAIN -> "Sin sincronizar"
}

internal fun formatLyricsOffsetSeconds(offsetMs: Long): String {
    val sec = offsetMs / 1000.0
    val prefix = if (offsetMs > 0L) "+" else ""
    return "$prefix${String.format(Locale.US, "%.1f", sec)}s"
}

@Composable
internal fun DesktopLyricsStatusBadge(
    granularity: LyricsSyncGranularity,
    source: String?,
    modifier: Modifier = Modifier,
    darkSurface: Boolean = false
) {
    val colors = MaterialTheme.colorScheme
    val isGranular = granularity == LyricsSyncGranularity.SYLLABLE || granularity == LyricsSyncGranularity.WORD
    val containerColor = when {
        darkSurface && isGranular -> colors.primary.copy(alpha = 0.24f)
        darkSurface -> Color.White.copy(alpha = 0.12f)
        isGranular -> colors.primaryContainer.copy(alpha = 0.85f)
        else -> colors.surfaceContainerHigh
    }
    val textColor = when {
        darkSurface && isGranular -> colors.primary
        darkSurface -> Color.White.copy(alpha = 0.85f)
        isGranular -> colors.primary
        else -> colors.onSurfaceVariant
    }
    val label = buildString {
        append(granularityLabel(granularity))
        if (!source.isNullOrBlank()) {
            append(" · ")
            append(source)
        }
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = containerColor
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DesktopLyricsOffsetBar(
    offsetMs: Long,
    onAdjust: (Long) -> Unit,
    onReset: () -> Unit,
    savedNoticeVisible: Boolean,
    modifier: Modifier = Modifier,
    darkSurface: Boolean = false
) {
    val colors = MaterialTheme.colorScheme
    val pillBg = if (darkSurface) Color.White.copy(alpha = 0.10f) else colors.surfaceContainerHigh
    val borderCol = if (darkSurface) Color.White.copy(alpha = 0.18f) else colors.outlineVariant.copy(alpha = 0.45f)
    val contentCol = if (darkSurface) Color.White else colors.onSurface
    val accentCol = colors.primary

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(pillBg)
                .border(1.dp, borderCol, RoundedCornerShape(50))
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            TooltipBox(
                positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
                tooltip = {
                    PlainTooltip {
                        Text("Atrasa la letra 0,5 s (si la letra aparece antes de la voz)")
                    }
                },
                state = rememberTooltipState()
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable { onAdjust(-500L) }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "-0.5s",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = contentCol
                    )
                }
            }

            TooltipBox(
                positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
                tooltip = {
                    PlainTooltip {
                        Text("Restablecer sincronización a 0.0s para esta canción")
                    }
                },
                state = rememberTooltipState()
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (offsetMs != 0L) accentCol.copy(alpha = 0.18f) else Color.Transparent)
                        .clickable { onReset() }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        formatLyricsOffsetSeconds(offsetMs),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        color = if (offsetMs != 0L) accentCol else contentCol.copy(alpha = 0.85f)
                    )
                }
            }

            TooltipBox(
                positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
                tooltip = {
                    PlainTooltip {
                        Text("Adelanta la letra 0,5 s (si la letra aparece después de la voz)")
                    }
                },
                state = rememberTooltipState()
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable { onAdjust(500L) }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "+0.5s",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = contentCol
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = savedNoticeVisible,
            enter = fadeIn(tween(140)),
            exit = fadeOut(tween(300))
        ) {
            Text(
                "Guardado para esta canción",
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                color = accentCol
            )
        }
    }
}

@Composable
internal fun DesktopLyricsControls(
    languages: List<String>,
    mode: LyricsDisplayMode,
    source: String?,
    target: String,
    result: LyricsTranslationResult?,
    onMode: (LyricsDisplayMode) -> Unit,
    onSource: (String?) -> Unit,
    onTarget: (String) -> Unit,
    onRetry: () -> Unit
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        DesktopLyricsMenu(mode.label, LyricsDisplayMode.entries, onMode, LyricsDisplayMode::label)
        DesktopLyricsMenu("Destino: " + lyricsLanguageName(target), languages, onTarget, ::lyricsLanguageName)
    }
    if (mode == LyricsDisplayMode.ORIGINAL) return
    DesktopLyricsMenu(
        "Idioma original: " + (source?.let(::lyricsLanguageName) ?: "Automático"),
        listOf(null) + languages, onSource
    ) { it?.let(::lyricsLanguageName) ?: "Automático" }
    when (result) {
        null -> Text("Preparando la traducción…", fontSize = 12.sp)
        is LyricsTranslationResult.Ready -> Text("Traducción contextual lista", fontSize = 11.sp)
        is LyricsTranslationResult.Unavailable -> {
            Text(result.message, fontSize = 12.sp)
            Row {
                TextButton(onClick = onRetry) { Text("Reintentar") }
                val uriHandler = LocalUriHandler.current
                TextButton(onClick = { uriHandler.openUri("https://wiki.apertium.org/wiki/Installation") }) {
                    Text("Instalación de Apertium")
                }
            }
        }
    }
}

@Composable
private fun <T> DesktopLyricsMenu(current: String, choices: List<T>, onSelect: (T) -> Unit, label: (T) -> String) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { expanded = true }) { Text(current) }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            choices.forEach { choice ->
                DropdownMenuItem(text = { Text(label(choice)) }, onClick = {
                    expanded = false
                    onSelect(choice)
                })
            }
        }
    }
}

/**
 * Renderiza un verso sincronizado con relleno progresivo sílaba a sílaba (o palabra por palabra)
 * agrupando siempre las sílabas en palabras indivisibles para que Compose nunca corte una palabra.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SyllableSyncedLyricRow(
    line: LyricLine,
    displayText: String,
    secondaryTranslation: String?,
    currentPositionMs: Long,
    isActive: Boolean,
    isPast: Boolean,
    fontSize: TextUnit,
    fontFamily: FontFamily,
    activeColor: Color,
    inactiveColor: Color,
    centerAligned: Boolean = false,
    emphasizeActiveWord: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val effectiveFontSize = if (line.isBackground) (fontSize.value * 0.80f).sp else fontSize
    val lineHeight = (effectiveFontSize.value * 1.32f).sp
    val wordGroups = remember(line.syllables) {
        if (line.syllables.isNotEmpty()) LyricsRepository.groupSyllablesIntoWords(line.syllables) else emptyList()
    }
    val useSyllables = wordGroups.isNotEmpty() && displayText == line.text

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp, horizontal = 4.dp),
        horizontalAlignment = if (centerAligned) Alignment.CenterHorizontally else Alignment.Start
    ) {
        if (useSyllables && isActive) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = if (centerAligned) Arrangement.Center else Arrangement.Start,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                wordGroups.forEach { group ->
                    val wordStart = group.tokens.first().startMs
                    val wordEnd = group.tokens.last().endMs
                    val isWordActive = currentPositionMs in wordStart..wordEnd
                    val scale by animateFloatAsState(
                        targetValue = if (emphasizeActiveWord && isWordActive) 1.05f else 1.0f,
                        animationSpec = tween(120),
                        label = "wordLift"
                    )
                    val groupFontSize = if (group.isBackground && !line.isBackground) {
                        (effectiveFontSize.value * 0.82f).sp
                    } else effectiveFontSize

                    Row(
                        modifier = Modifier.graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                        },
                        verticalAlignment = Alignment.Bottom
                    ) {
                        group.tokens.forEach { token ->
                            val progress = computeTokenProgress(token, currentPositionMs)
                            val tokenDimColor = inactiveColor.copy(
                                alpha = if (group.isBackground) 0.34f else 0.42f
                            )
                            val tokenLitColor = if (group.isBackground) {
                                activeColor.copy(alpha = 0.82f)
                            } else {
                                activeColor
                            }
                            SyllableFillText(
                                text = token.text,
                                progress = progress,
                                fontSize = groupFontSize,
                                lineHeight = lineHeight,
                                fontFamily = fontFamily,
                                dimColor = tokenDimColor,
                                litColor = tokenLitColor
                            )
                        }
                    }
                }
            }
        } else {
            val baseAlpha = when {
                isActive -> if (line.isBackground) 0.84f else 1.0f
                isPast -> if (line.isBackground) 0.32f else 0.42f
                else -> if (line.isBackground) 0.38f else 0.50f
            }
            Text(
                text = displayText.ifBlank { "♪" },
                fontSize = effectiveFontSize,
                lineHeight = lineHeight,
                fontFamily = fontFamily,
                fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.SemiBold,
                textAlign = if (centerAligned) TextAlign.Center else TextAlign.Start,
                color = if (isActive) activeColor.copy(alpha = baseAlpha) else inactiveColor.copy(alpha = baseAlpha),
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (!secondaryTranslation.isNullOrBlank()) {
            Spacer(Modifier.height(3.dp))
            Text(
                text = secondaryTranslation,
                fontSize = (effectiveFontSize.value * 0.64f).coerceAtLeast(13f).sp,
                lineHeight = (effectiveFontSize.value * 0.85f).coerceAtLeast(18f).sp,
                fontFamily = fontFamily,
                fontWeight = if (isActive) FontWeight.Medium else FontWeight.Normal,
                textAlign = if (centerAligned) TextAlign.Center else TextAlign.Start,
                color = (if (isActive) activeColor else inactiveColor).copy(alpha = if (isActive) 0.78f else 0.44f),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

private fun computeTokenProgress(token: LyricsSyllableToken, positionMs: Long): Float {
    if (positionMs < token.startMs) return 0f
    if (positionMs >= token.endMs) return 1f
    val duration = (token.endMs - token.startMs).coerceAtLeast(1L)
    return ((positionMs - token.startMs).toFloat() / duration.toFloat()).coerceIn(0f, 1f)
}

@Composable
private fun SyllableFillText(
    text: String,
    progress: Float,
    fontSize: TextUnit,
    lineHeight: TextUnit,
    fontFamily: FontFamily,
    dimColor: Color,
    litColor: Color
) {
    Box {
        Text(
            text = text,
            fontSize = fontSize,
            lineHeight = lineHeight,
            fontFamily = fontFamily,
            fontWeight = FontWeight.ExtraBold,
            color = dimColor,
            maxLines = 1,
            softWrap = false
        )
        if (progress > 0f) {
            Text(
                text = text,
                fontSize = fontSize,
                lineHeight = lineHeight,
                fontFamily = fontFamily,
                fontWeight = FontWeight.ExtraBold,
                color = litColor,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.drawWithContent {
                    if (progress >= 0.999f) {
                        drawContent()
                    } else {
                        clipRect(right = size.width * progress) {
                            this@drawWithContent.drawContent()
                        }
                    }
                }
            )
        }
    }
}

@Composable
internal fun InstrumentalInterludeDots(
    progress: Float,
    activeColor: Color,
    dotSize: Dp = 10.dp,
    modifier: Modifier = Modifier
) {
    val clamped = progress.coerceIn(0f, 1f)
    Row(
        modifier = modifier.padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(dotSize),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (i in 0 until 3) {
            val segStart = i / 3f
            val segEnd = (i + 1) / 3f
            val local = ((clamped - segStart) / (segEnd - segStart)).coerceIn(0f, 1f)
            val alpha = 0.25f + 0.75f * local
            val scale = 0.85f + 0.30f * local
            Box(
                modifier = Modifier
                    .size(dotSize)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                    .clip(CircleShape)
                    .background(activeColor.copy(alpha = alpha))
            )
        }
    }
}

@Composable
internal fun DesktopLyricsCandidateDialog(
    rawTitle: String,
    rawArtist: String,
    durationSeconds: Int?,
    videoId: String?,
    onSelect: (LyricsCandidate) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var query by remember(rawTitle, rawArtist) {
        mutableStateOf(LyricsRepository.defaultCandidateQuery(rawTitle, rawArtist))
    }
    var loading by remember { mutableStateOf(true) }
    var candidates by remember { mutableStateOf<List<LyricsCandidate>>(emptyList()) }

    fun runSearch(q: String) {
        loading = true
        scope.launch {
            candidates = LyricsRepository.searchLyricsCandidates(
                query = q,
                titleHint = rawTitle,
                artistHint = rawArtist,
                durationSeconds = durationSeconds,
                videoId = videoId
            )
            loading = false
        }
    }

    LaunchedEffect(rawTitle, rawArtist, videoId) {
        runSearch(query)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .widthIn(min = 460.dp, max = 640.dp)
                .fillMaxWidth(0.88f)
                .heightIn(max = 560.dp),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Elegir otra letra", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Filled.Close, contentDescription = "Cerrar", modifier = Modifier.size(18.dp))
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        label = { Text("Buscar canción o artista") }
                    )
                    TextButton(onClick = { runSearch(query) }, enabled = !loading && query.isNotBlank()) {
                        Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Buscar")
                    }
                }
                if (loading) {
                    Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp)
                    }
                } else if (candidates.isEmpty()) {
                    Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                        Text("No se encontraron candidatos para esa búsqueda.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f, fill = false),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(vertical = 4.dp)
                    ) {
                        items(candidates, key = { it.id }) { candidate ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onSelect(candidate) },
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = listOf(candidate.title, candidate.artist)
                                                .filter { it.isNotBlank() }
                                                .joinToString(" · "),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        DesktopLyricsStatusBadge(
                                            granularity = candidate.granularity,
                                            source = candidate.provider
                                        )
                                    }
                                    Text(
                                        text = candidate.preview,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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
