package com.marco.nuvox.desktop

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Skins visuales preparados para el reproductor expandido ("Reproduciendo ahora").
 * Actualmente se usa [COVER]; preparado para alternar más adelante con Cassette, Fonola o Vinilo.
 */
internal enum class ExpandedPlayerSkin {
    COVER
}

internal enum class ExpandedPlayerSideTab(val label: String) {
    QUEUE("Cola"),
    LYRICS("Letras")
}

private enum class ExpandedCompactTab(val label: String) {
    NOW_PLAYING("Reproduciendo"),
    QUEUE("Cola"),
    LYRICS("Letras")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DesktopExpandedPlayer(
    player: PlayerController,
    favs: FavoritesController,
    artwork: PlaybackArtwork,
    initialSideTab: ExpandedPlayerSideTab = ExpandedPlayerSideTab.LYRICS,
    onCollapse: () -> Unit,
    onOpenKaraoke: () -> Unit,
    onOpenRoute: (Route) -> Unit,
    onSourceClick: (PlaySource) -> Unit,
    modifier: Modifier = Modifier
) {
    val song = player.current ?: return
    val focusRequester = remember { FocusRequester() }
    var sideTab by remember { mutableStateOf(initialSideTab) }
    var compactTab by remember { mutableStateOf(ExpandedCompactTab.NOW_PLAYING) }
    val skin = ExpandedPlayerSkin.COVER
    var showPipelineOverlay by remember { mutableStateOf(false) }
    var showEqualizerDialog by remember { mutableStateOf(false) }
    var showAddToPlaylist by remember { mutableStateOf(false) }

    val isFav = favs.isFav(song.videoId)
    val toggleFavorite = favs.toggleOf(song)
    val vocalAttenuationOn = DesktopPreferences.equalizerVocalAttenuation
    val eqActive = DesktopPreferences.equalizerState.isProcessingActive
    val tint = rememberCoverTint(artwork.bitmap)
    val accent = Green

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    if (showAddToPlaylist) {
        AddToPlaylistDialog(song) { showAddToPlaylist = false }
    }
    if (showPipelineOverlay) {
        DesktopAudioPipelineOverlay(
            songTitle = song.title,
            songArtist = song.artist,
            quality = player.audioQualityInfo,
            telemetry = player.liveAudioTelemetry,
            equalizerState = DesktopPreferences.equalizerState,
            customProfiles = DesktopPreferences.equalizerCustomProfiles,
            normalizeVolume = DesktopLayoutPreferences.normalizeVolume,
            onDismiss = { showPipelineOverlay = false }
        )
    }
    if (showEqualizerDialog && player.equalizerAvailable) {
        DesktopEqualizerDialog(
            state = DesktopPreferences.equalizerState,
            customProfiles = DesktopPreferences.equalizerCustomProfiles,
            onEnabledChange = player::setEqualizerEnabled,
            onSelectPreset = player::selectEqualizerPreset,
            onBandChange = player::setEqualizerBand,
            onPreampChange = player::setEqualizerPreamp,
            onAutoPreampChange = player::setEqualizerAutoPreamp,
            onBassBoostChange = player::setEqualizerBassBoost,
            onStereoWidthChange = player::setEqualizerStereoWidth,
            onVocalAttenuationChange = player::setVocalAttenuation,
            onSaveProfile = player::saveEqualizerProfile,
            onRenameProfile = player::renameEqualizerProfile,
            onDeleteProfile = player::deleteEqualizerProfile,
            onReset = player::resetEqualizer,
            onDismiss = { showEqualizerDialog = false }
        )
    }

    val route = remember(song) {
        song.podcastBrowseId?.let { Route.Podcast(it, song.artist, "", song.thumbnail) }
            ?: song.artist.takeIf(String::isNotBlank)?.let { Route.Artist(it) }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Bg)
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.Escape) {
                    onCollapse()
                    true
                } else {
                    false
                }
            }
    ) {
        // Fondo atmosférico translúcido y desenfocado derivado de la portada actual
        if (artwork.bitmap != null) {
            Image(
                bitmap = artwork.bitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(58.dp)
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            tint.copy(alpha = 0.52f),
                            Color(0xD80A0C12),
                            Color(0xEE08090E)
                        )
                    )
                )
        )

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 28.dp, vertical = 18.dp)
        ) {
            val wide = maxWidth >= 900.dp
            val coverMaxSize = if (wide) {
                minOf(maxHeight * 0.44f, maxWidth * 0.30f).coerceIn(200.dp, 360.dp)
            } else {
                minOf(maxHeight * 0.36f, maxWidth * 0.66f).coerceIn(170.dp, 300.dp)
            }

            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Barra superior limpia
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        onClick = onCollapse,
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.10f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                Icons.Filled.KeyboardArrowDown,
                                contentDescription = "Contraer reproductor",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                "Reproduciendo ahora",
                                color = Color.White,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    player.source?.let { source ->
                        val clickableSource = source.route != null || source.section != null
                        Text(
                            text = source.label,
                            color = Color.White.copy(alpha = 0.66f),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .clip(CircleShape)
                                .then(
                                    if (clickableSource) {
                                        Modifier
                                            .pointerHoverIcon(PointerIcon.Hand)
                                            .clickable {
                                                onCollapse()
                                                onSourceClick(source)
                                            }
                                    } else {
                                        Modifier
                                    }
                                )
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }

                    Spacer(Modifier.weight(1f))

                    if (!wide) {
                        ExpandedSegmentedTabs(
                            items = ExpandedCompactTab.entries,
                            selected = compactTab,
                            label = { it.label },
                            onSelect = { compactTab = it }
                        )
                    }

                    if (player.equalizerAvailable) {
                        Surface(
                            onClick = { showEqualizerDialog = true },
                            shape = CircleShape,
                            color = if (eqActive) accent.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.08f),
                            border = BorderStroke(
                                1.dp,
                                if (eqActive) accent.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.14f)
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    Icons.Filled.GraphicEq,
                                    contentDescription = "Ecualizador",
                                    tint = if (eqActive) accent else Color.White.copy(alpha = 0.85f),
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    "EQ",
                                    color = if (eqActive) accent else Color.White.copy(alpha = 0.88f),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                // Contenido principal
                val stageContent: @Composable (Modifier) -> Unit = { stageMod ->
                    Column(
                        modifier = stageMod.verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterVertically)
                    ) {
                        ExpandedPlayerVisualStage(
                            artwork = artwork,
                            skin = skin,
                            maxSize = coverMaxSize
                        )

                        // Título, artista y badge de Audio Pipeline
                        Column(
                            modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = song.title,
                                color = Color.White,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = player.message ?: song.artist,
                                color = if (player.message != null) ErrorRed else Color.White.copy(alpha = 0.72f),
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .then(
                                        if (route != null && player.message == null) {
                                            Modifier
                                                .pointerHoverIcon(PointerIcon.Hand)
                                                .clickable {
                                                    onCollapse()
                                                    onOpenRoute(route)
                                                }
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                            AudioQualitySummaryBadge(
                                quality = player.audioQualityInfo,
                                onClick = { showPipelineOverlay = true },
                                compact = false
                            )
                        }

                        // Barra de progreso interactiva
                        ExpandedProgressBar(
                            player = player,
                            modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth()
                        )

                        // Controles principales grandes y limpios
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            ExpandedTransportIcon(
                                icon = Icons.Filled.Shuffle,
                                label = "Aleatorio",
                                active = player.shuffle,
                                onClick = player::toggleShuffle
                            )
                            ExpandedTransportIcon(
                                icon = Icons.Filled.SkipPrevious,
                                label = "Anterior",
                                size = 44.dp,
                                iconSize = 28.dp,
                                onClick = player::previous
                            )
                            IconButton(
                                onClick = player::togglePlay,
                                enabled = !player.loading,
                                modifier = Modifier
                                    .size(60.dp)
                                    .shadow(14.dp, CircleShape, ambientColor = accent.copy(alpha = 0.4f))
                                    .clip(CircleShape)
                                    .background(accent)
                            ) {
                                if (player.loading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(22.dp),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = 2.5.dp
                                    )
                                } else {
                                    Icon(
                                        imageVector = if (player.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                        contentDescription = if (player.isPlaying) "Pausar" else "Reproducir",
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(32.dp)
                                    )
                                }
                            }
                            ExpandedTransportIcon(
                                icon = Icons.Filled.SkipNext,
                                label = "Siguiente",
                                size = 44.dp,
                                iconSize = 28.dp,
                                onClick = { player.next() }
                            )
                            ExpandedTransportIcon(
                                icon = if (player.loop == Loop.ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                                label = "Repetir",
                                active = player.loop != Loop.OFF,
                                onClick = player::cycleLoop
                            )
                        }

                        // Acciones directas en un toque
                        FlowRow(
                            modifier = Modifier.widthIn(max = 540.dp).fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ExpandedQuickPill(
                                icon = if (isFav) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                label = if (isFav) "En favoritos" else "Favorito",
                                active = isFav,
                                enabled = toggleFavorite != null,
                                onClick = { toggleFavorite?.invoke() }
                            )
                            ExpandedQuickPill(
                                icon = Icons.AutoMirrored.Filled.PlaylistAdd,
                                label = "Playlist",
                                onClick = { showAddToPlaylist = true }
                            )
                            ExpandedQuickPill(
                                icon = Icons.Filled.Fullscreen,
                                label = "Modo Karaoke",
                                onClick = onOpenKaraoke
                            )
                            if (player.equalizerAvailable) {
                                ExpandedQuickPill(
                                    icon = Icons.Filled.MicOff,
                                    label = "Atenuar voz",
                                    active = vocalAttenuationOn,
                                    onClick = { player.setVocalAttenuation(!vocalAttenuationOn) }
                                )
                            }
                        }

                        // Volumen integrado y discreto
                        Row(
                            modifier = Modifier.widthIn(max = 260.dp).fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            IconButton(
                                onClick = player::toggleMute,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = if (player.muted) Icons.AutoMirrored.Filled.VolumeOff
                                    else Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = if (player.muted) "Activar sonido" else "Silenciar",
                                    tint = if (player.muted) accent else Color.White.copy(alpha = 0.78f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            SlimSlider(
                                value = player.volume,
                                onValueChange = player::setVolumeLevel,
                                valueRange = 0f..100f,
                                trackHeight = 3.dp,
                                thumbRadius = 5.dp,
                                scrollStep = 5f,
                                activeColor = accent,
                                inactiveColor = Color.White.copy(alpha = 0.22f),
                                thumbColor = Color.White,
                                modifier = Modifier
                                    .weight(1f)
                                    .semantics { contentDescription = "Volumen" }
                            )
                        }
                    }
                }

                val sidePanelContent: @Composable (ExpandedPlayerSideTab, Modifier) -> Unit = { activeTab, panelMod ->
                    Surface(
                        modifier = panelMod,
                        shape = RoundedCornerShape(22.dp),
                        color = Color.Black.copy(alpha = 0.34f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))
                    ) {
                        Column(Modifier.fillMaxSize()) {
                            if (wide) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    ExpandedSideTabChip(
                                        icon = Icons.AutoMirrored.Filled.QueueMusic,
                                        label = ExpandedPlayerSideTab.QUEUE.label,
                                        selected = sideTab == ExpandedPlayerSideTab.QUEUE,
                                        onClick = { sideTab = ExpandedPlayerSideTab.QUEUE },
                                        modifier = Modifier.weight(1f)
                                    )
                                    ExpandedSideTabChip(
                                        icon = Icons.Filled.Mic,
                                        label = ExpandedPlayerSideTab.LYRICS.label,
                                        selected = sideTab == ExpandedPlayerSideTab.LYRICS,
                                        onClick = { sideTab = ExpandedPlayerSideTab.LYRICS },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                            Box(Modifier.weight(1f).fillMaxWidth()) {
                                when (activeTab) {
                                    ExpandedPlayerSideTab.QUEUE -> QueuePanel(
                                        player = player,
                                        modifier = Modifier.fillMaxSize(),
                                        showHeader = false,
                                        transparentBackground = true,
                                        fadeBottom = true
                                    )
                                    ExpandedPlayerSideTab.LYRICS -> LyricsPanel(
                                        player = player,
                                        modifier = Modifier.fillMaxSize(),
                                        showHeader = false,
                                        transparentBackground = true,
                                        fadeBottom = true,
                                        onOpenKaraoke = onOpenKaraoke
                                    )
                                }
                            }
                        }
                    }
                }

                if (wide) {
                    Row(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(28.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        stageContent(Modifier.weight(1.08f).fillMaxHeight())
                        sidePanelContent(sideTab, Modifier.weight(0.92f).fillMaxHeight().widthIn(min = 320.dp, max = 500.dp))
                    }
                } else {
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        when (compactTab) {
                            ExpandedCompactTab.NOW_PLAYING -> stageContent(Modifier.fillMaxSize())
                            ExpandedCompactTab.QUEUE -> sidePanelContent(ExpandedPlayerSideTab.QUEUE, Modifier.fillMaxSize())
                            ExpandedCompactTab.LYRICS -> sidePanelContent(ExpandedPlayerSideTab.LYRICS, Modifier.fillMaxSize())
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExpandedPlayerVisualStage(
    artwork: PlaybackArtwork,
    skin: ExpandedPlayerSkin,
    maxSize: Dp
) {
    val reducedMotion = DesktopLayoutPreferences.reduceMotion
    val shape = RoundedCornerShape(22.dp)
    when (skin) {
        ExpandedPlayerSkin.COVER -> {
            Box(
                modifier = Modifier
                    .size(maxSize)
                    .shadow(
                        elevation = 28.dp,
                        shape = shape,
                        ambientColor = Color.Black.copy(alpha = 0.65f),
                        spotColor = Color.Black.copy(alpha = 0.72f)
                    )
                    .clip(shape)
                    .background(Color(0xFF12141C))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), shape),
                contentAlignment = Alignment.Center
            ) {
                AnimatedContent(
                    targetState = artwork,
                    transitionSpec = {
                        if (reducedMotion) {
                            fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                        } else {
                            (scaleIn(tween(300), initialScale = 0.94f) + fadeIn(tween(280))) togetherWith
                                fadeOut(tween(220))
                        }
                    },
                    label = "Portada expandida"
                ) { frame ->
                    val bitmap = frame.bitmap
                    if (bitmap == null) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Filled.MusicNote,
                                contentDescription = null,
                                tint = Green.copy(alpha = 0.85f),
                                modifier = Modifier.size(72.dp)
                            )
                        }
                    } else {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            // Fondo suave detrás de portadas no cuadradas para evitar barras negras duras
                            Image(
                                bitmap = bitmap,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                alpha = 0.28f,
                                modifier = Modifier.fillMaxSize().blur(22.dp)
                            )
                            Image(
                                bitmap = bitmap,
                                contentDescription = frame.title?.let { "Portada de $it" },
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize().aspectRatio(1f, matchHeightConstraintsFirst = false)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExpandedProgressBar(player: PlayerController, modifier: Modifier = Modifier) {
    val duration = player.lengthMs
    val canSeek = duration > 0L && !player.loading
    var drag by remember(player.current, player.index) { mutableStateOf<Float?>(null) }
    val fraction = if (canSeek) drag ?: (player.positionMs.toFloat() / duration).coerceIn(0f, 1f) else 0f
    val displayedMs = drag?.let { (it * duration).toLong() } ?: player.positionMs

    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        SlimSlider(
            value = fraction,
            onValueChange = { drag = it },
            onValueChangeFinished = {
                if (canSeek) drag?.let { player.seekTo((it * duration).toLong()) }
                drag = null
            },
            enabled = canSeek,
            trackHeight = 4.dp,
            thumbRadius = 6.dp,
            activeColor = Green,
            inactiveColor = Color.White.copy(alpha = 0.22f),
            thumbColor = Color.White,
            showThumbAlways = true,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = "Posición de reproducción" }
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                fmt(displayedMs),
                color = Color.White.copy(alpha = 0.72f),
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace
            )
            Text(
                if (duration > 0L) fmt(duration) else "–:––",
                color = Color.White.copy(alpha = 0.72f),
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

@Composable
private fun ExpandedTransportIcon(
    icon: ImageVector,
    label: String,
    active: Boolean = false,
    size: Dp = 40.dp,
    iconSize: Dp = 22.dp,
    onClick: () -> Unit
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(size)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (active) Green else Color.White.copy(alpha = 0.88f),
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
private fun ExpandedQuickPill(
    icon: ImageVector,
    label: String,
    active: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val accent = Green
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = if (active) accent.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.09f),
        contentColor = if (active) accent else Color.White.copy(alpha = 0.90f),
        border = BorderStroke(
            1.dp,
            if (active) accent.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.16f)
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ExpandedSideTabChip(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = Green
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) accent.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.05f),
        border = BorderStroke(
            1.dp,
            if (selected) accent.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.08f)
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (selected) accent else Color.White.copy(alpha = 0.72f),
                modifier = Modifier.size(16.dp)
            )
            Text(
                label,
                color = if (selected) Color.White else Color.White.copy(alpha = 0.72f),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun <T> ExpandedSegmentedTabs(
    items: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit
) {
    Row(
        modifier = Modifier
            .horizontalScroll(rememberScrollState())
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.08f))
            .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        items.forEach { item ->
            val active = item == selected
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (active) Green.copy(alpha = 0.25f) else Color.Transparent)
                    .clickable(role = Role.Tab) { onSelect(item) }
                    .padding(horizontal = 12.dp, vertical = 5.dp)
            ) {
                Text(
                    label(item),
                    color = if (active) Color.White else Color.White.copy(alpha = 0.72f),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1
                )
            }
        }
    }
}
