package com.marco.nuvox.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OndemandVideo
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

data class WelcomeCoverHighlight(
    val icon: ImageVector,
    val title: String,
    val description: String
)

data class WelcomeCoverConfig(
    val appName: String,
    val versionName: String?,
    val subtitle: String,
    val highlights: List<WelcomeCoverHighlight>,
    val primaryActionLabel: String,
    val secondaryActionLabel: String? = null
)

fun shouldShowWelcomeCover(hasSeen: Boolean, showOnStartup: Boolean): Boolean =
    !hasSeen || showOnStartup

fun nuvoxDesktopWelcomeConfig(
    versionName: String?,
    includeSecondaryAction: Boolean = true
): WelcomeCoverConfig = WelcomeCoverConfig(
    appName = "Nuvox",
    versionName = versionName?.trim()?.takeIf { it.isNotEmpty() },
    subtitle = "Tu centro de música, podcasts y video en el escritorio, rápido y sin distracciones.",
    highlights = listOf(
        WelcomeCoverHighlight(
            icon = Icons.Rounded.MusicNote,
            title = "Audio y video sin cortes",
            description = "Motor libmpv con ecualizador, calidad elegible y reproducción continua."
        ),
        WelcomeCoverHighlight(
            icon = Icons.Rounded.Subtitles,
            title = "Letras con traducción offline",
            description = "Letras sincronizadas en tiempo real con traducción local sin depender de internet."
        ),
        WelcomeCoverHighlight(
            icon = Icons.Rounded.Link,
            title = "Importación y descargas por link",
            description = "Traé playlists y álbumes desde enlaces y descargalos directo a tu PC."
        ),
        WelcomeCoverHighlight(
            icon = Icons.Rounded.Tune,
            title = "Control y personalización",
            description = "Temas, escala adaptable, atajos de teclado y mini reproductor a tu medida."
        )
    ),
    primaryActionLabel = "Empezar a escuchar",
    secondaryActionLabel = if (includeSecondaryAction) "Importar desde link" else null
)

fun nuvoxAndroidWelcomeConfig(
    versionName: String?,
    includeSecondaryAction: Boolean = true
): WelcomeCoverConfig = WelcomeCoverConfig(
    appName = "Nuvox",
    versionName = versionName?.trim()?.takeIf { it.isNotEmpty() },
    subtitle = "Tu música, podcasts y playlists en Android con sonido limpio y control total.",
    highlights = listOf(
        WelcomeCoverHighlight(
            icon = Icons.Rounded.MusicNote,
            title = "Música sin cortes y caché inteligente",
            description = "Reproducción fluida con caché local para escuchar rápido y cuidar tus datos."
        ),
        WelcomeCoverHighlight(
            icon = Icons.Rounded.Subtitles,
            title = "Letras sincronizadas interactivas",
            description = "Seguí cada línea en tiempo real con vista inmersiva y traducción integrada."
        ),
        WelcomeCoverHighlight(
            icon = Icons.Rounded.DownloadDone,
            title = "Descargas directas en tu dispositivo",
            description = "Guardá canciones y playlists para disfrutar offline cuando quieras."
        ),
        WelcomeCoverHighlight(
            icon = Icons.Rounded.LibraryMusic,
            title = "Mixes y playlists por link",
            description = "Importá playlists desde enlaces y descubrí mixes armados a tu gusto."
        )
    ),
    primaryActionLabel = "Empezar a escuchar",
    secondaryActionLabel = if (includeSecondaryAction) "Importar desde link" else null
)

fun nuvoxTubeWelcomeConfig(versionName: String?): WelcomeCoverConfig = WelcomeCoverConfig(
    appName = "NuvoxTube",
    versionName = versionName?.trim()?.takeIf { it.isNotEmpty() },
    subtitle = "Videos, canales y shorts en una experiencia limpia, ágil y bajo tu control.",
    highlights = listOf(
        WelcomeCoverHighlight(
            icon = Icons.Rounded.OndemandVideo,
            title = "Videos y canales sin distracciones",
            description = "Explorá novedades, suscripciones y búsquedas con foco total en el contenido."
        ),
        WelcomeCoverHighlight(
            icon = Icons.Rounded.HighQuality,
            title = "Segundo plano y calidad elegible",
            description = "Elegí resolución, modo solo audio o Picture-in-Picture en cualquier momento."
        ),
        WelcomeCoverHighlight(
            icon = Icons.Rounded.DownloadDone,
            title = "Descargas visibles en tu galería",
            description = "Guardá videos o audio directo en tu dispositivo para ver sin conexión."
        ),
        WelcomeCoverHighlight(
            icon = Icons.Rounded.Bolt,
            title = "Rápido y liviano",
            description = "Inicio ágil, SponsorBlock integrado y soporte multi-cuenta sin sobrecarga."
        )
    ),
    primaryActionLabel = "Empezar a ver",
    secondaryActionLabel = null
)

@Composable
fun WelcomeCoverScreen(
    config: WelcomeCoverConfig,
    logo: @Composable () -> Unit,
    showOnStartup: Boolean,
    onShowOnStartupChange: (Boolean) -> Unit,
    onPrimaryAction: () -> Unit,
    onSecondaryAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val isDark = colorScheme.surface.luminance() < 0.5f
    val baseSurface = colorScheme.surface
    val topAccentTint = colorScheme.primary
        .copy(alpha = if (isDark) 0.20f else 0.12f)
        .compositeOver(baseSurface)
    val midTint = colorScheme.secondary
        .copy(alpha = if (isDark) 0.08f else 0.05f)
        .compositeOver(baseSurface)
    val backgroundBrush = remember(topAccentTint, midTint, baseSurface) {
        Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to topAccentTint,
                0.42f to midTint,
                1.0f to baseSurface
            )
        )
    }

    val scrollState = rememberScrollState()
    val secondaryLabel = config.secondaryActionLabel?.takeIf { it.isNotBlank() }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(backgroundBrush)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
            .safeDrawingPadding(),
        contentAlignment = Alignment.Center
    ) {
        val isWide = maxWidth >= 600.dp
        val horizontalPadding = if (isWide) 32.dp else 20.dp
        val verticalPadding = if (isWide) 28.dp else 20.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = horizontalPadding, vertical = verticalPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(if (isWide) 24.dp else 18.dp)
            ) {
                // Header: logo + nombre + versión + subtítulo
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = colorScheme.surfaceContainerHigh.copy(alpha = if (isDark) 0.88f else 0.96f),
                        border = BorderStroke(
                            1.dp,
                            colorScheme.outlineVariant.copy(alpha = if (isDark) 0.5f else 0.7f)
                        ),
                        tonalElevation = 4.dp
                    ) {
                        Box(
                            modifier = Modifier.padding(14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            logo()
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = config.appName,
                            style = if (isWide) {
                                MaterialTheme.typography.displaySmall
                            } else {
                                MaterialTheme.typography.headlineLarge
                            },
                            fontWeight = FontWeight.Bold,
                            color = colorScheme.onSurface
                        )
                        config.versionName?.takeIf { it.isNotBlank() }?.let { version ->
                            Surface(
                                shape = CircleShape,
                                color = colorScheme.primaryContainer,
                                contentColor = colorScheme.onPrimaryContainer
                            ) {
                                Text(
                                    text = if (version.startsWith("v", ignoreCase = true)) version else "v$version",
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    Text(
                        text = config.subtitle,
                        modifier = Modifier.widthIn(max = 560.dp),
                        style = MaterialTheme.typography.bodyLarge,
                        color = colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }

                // Tarjetas de destacados (grilla 2x2 en pantallas anchas, columna en pantallas angostas)
                if (isWide) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        config.highlights.chunked(2).forEach { rowItems ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Max),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                rowItems.forEach { item ->
                                    WelcomeHighlightCard(
                                        highlight = item,
                                        isDark = isDark,
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                    )
                                }
                                if (rowItems.size == 1) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        config.highlights.forEach { item ->
                            WelcomeHighlightCard(
                                highlight = item,
                                isDark = isDark,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                // Controles inferiores: toggle "Mostrar al iniciar" + acciones
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .toggleable(
                                value = showOnStartup,
                                role = Role.Checkbox,
                                onValueChange = onShowOnStartupChange
                            )
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Checkbox(
                            checked = showOnStartup,
                            onCheckedChange = null
                        )
                        Text(
                            text = "Mostrar al iniciar",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colorScheme.onSurface
                        )
                    }

                    if (isWide) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (secondaryLabel != null && onSecondaryAction != null) {
                                OutlinedButton(
                                    onClick = onSecondaryAction,
                                    modifier = Modifier.heightIn(min = 48.dp),
                                    contentPadding = PaddingValues(horizontal = 22.dp, vertical = 12.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Link,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = secondaryLabel,
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            }
                            Button(
                                onClick = onPrimaryAction,
                                modifier = Modifier.heightIn(min = 48.dp),
                                contentPadding = PaddingValues(horizontal = 28.dp, vertical = 12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = config.primaryActionLabel,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = onPrimaryAction,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp),
                                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = config.primaryActionLabel,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            if (secondaryLabel != null && onSecondaryAction != null) {
                                OutlinedButton(
                                    onClick = onSecondaryAction,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp),
                                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Link,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = secondaryLabel,
                                        style = MaterialTheme.typography.labelLarge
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

@Composable
private fun WelcomeHighlightCard(
    highlight: WelcomeCoverHighlight,
    isDark: Boolean,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = colorScheme.surfaceContainerLow.copy(alpha = if (isDark) 0.85f else 0.92f),
        border = BorderStroke(
            1.dp,
            colorScheme.outlineVariant.copy(alpha = if (isDark) 0.42f else 0.65f)
        )
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = colorScheme.primaryContainer.copy(alpha = if (isDark) 0.85f else 0.95f),
                contentColor = colorScheme.onPrimaryContainer
            ) {
                Icon(
                    imageVector = highlight.icon,
                    contentDescription = null,
                    modifier = Modifier
                        .padding(9.dp)
                        .size(20.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = highlight.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onSurface
                )
                Text(
                    text = highlight.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
