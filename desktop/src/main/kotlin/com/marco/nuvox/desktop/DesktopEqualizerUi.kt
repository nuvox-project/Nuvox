package com.marco.nuvox.desktop

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.marco.nuvox.player.EQUALIZER_GAIN_STEP_DB
import com.marco.nuvox.player.EQUALIZER_MAX_GAIN_DB
import com.marco.nuvox.player.EQUALIZER_MIN_GAIN_DB
import com.marco.nuvox.player.formatEqualizerFrequency
import com.marco.nuvox.player.snapEqualizerGainDb
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DesktopEqualizerConsole(
    state: DesktopEqualizerState,
    customProfiles: List<DesktopEqualizerProfile>,
    onEnabledChange: (Boolean) -> Unit,
    onSelectPreset: (String) -> Unit,
    onBandChange: (Int, Float) -> Unit,
    onPreampChange: (Float) -> Unit,
    onAutoPreampChange: (Boolean) -> Unit,
    onBassBoostChange: (Float) -> Unit,
    onStereoWidthChange: (Float) -> Unit,
    onVocalAttenuationChange: (Boolean) -> Unit = {},
    onSaveProfile: (String) -> Unit,
    onRenameProfile: (String, String) -> Unit,
    onDeleteProfile: (String) -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
    compactHeader: Boolean = false
) {
    val colors = MaterialTheme.colorScheme
    var presetMenuExpanded by remember { mutableStateOf(false) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var renamingProfile by remember { mutableStateOf<DesktopEqualizerProfile?>(null) }
    var deletingProfile by remember { mutableStateOf<DesktopEqualizerProfile?>(null) }
    var activeBandIndex by remember { mutableIntStateOf(-1) }

    val selectedPresetName = remember(state.presetId, customProfiles) {
        desktopEqualizerBuiltInPresets.firstOrNull { it.id == state.presetId }?.name
            ?: customProfiles.firstOrNull { it.id == state.presetId }?.name
            ?: "Personalizado"
    }
    val autoCompDb = remember(state) { autoPreampCompensationDb(state) }
    val effectivePreampDb = remember(state) { effectiveDesktopPreampDb(state) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surfaceContainer)
            .border(1.dp, colors.outlineVariant.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
            .padding(if (compactHeader) 14.dp else 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Cabecera: título, interruptor maestro A/B, selector de preset, guardar perfil y restablecer
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(end = 4.dp)
            ) {
                Icon(
                    Icons.Filled.GraphicEq,
                    contentDescription = null,
                    tint = if (state.enabled) colors.primary else colors.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    "Ecualizador de 10 bandas",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (state.enabled) colors.primaryContainer else colors.surfaceContainerHigh
                ) {
                    Text(
                        if (state.enabled) "Activo" else "Bypass",
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (state.enabled) colors.primary else colors.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Switch(
                    checked = state.enabled,
                    onCheckedChange = onEnabledChange,
                    modifier = Modifier.semantics {
                        contentDescription = if (state.enabled) "Desactivar ecualizador (Bypass)" else "Activar ecualizador"
                    }
                )
            }

            Box {
                FilledTonalButton(
                    onClick = { presetMenuExpanded = true },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(selectedPresetName, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.Filled.ArrowDropDown, null, Modifier.size(18.dp))
                }
                DropdownMenu(
                    expanded = presetMenuExpanded,
                    onDismissRequest = { presetMenuExpanded = false }
                ) {
                    desktopEqualizerBuiltInPresets.forEach { preset ->
                        val isSelected = state.presetId == preset.id
                        DropdownMenuItem(
                            text = { Text(preset.name, fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal) },
                            trailingIcon = if (isSelected) {
                                { Icon(Icons.Filled.Check, null, tint = colors.primary) }
                            } else null,
                            onClick = {
                                presetMenuExpanded = false
                                onSelectPreset(preset.id)
                            }
                        )
                    }
                    if (customProfiles.isNotEmpty()) {
                        HorizontalDivider(Modifier.padding(vertical = 4.dp))
                        Text(
                            "Mis perfiles",
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant
                        )
                        customProfiles.forEach { profile ->
                            val isSelected = state.presetId == profile.id
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            profile.name,
                                            modifier = Modifier.weight(1f, fill = false),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                        )
                                        if (isSelected) {
                                            Icon(Icons.Filled.Check, null, Modifier.size(16.dp), tint = colors.primary)
                                        }
                                    }
                                },
                                trailingIcon = {
                                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                        IconButton(
                                            onClick = {
                                                presetMenuExpanded = false
                                                renamingProfile = profile
                                            },
                                            modifier = Modifier.size(26.dp)
                                        ) {
                                            Icon(Icons.Filled.Edit, "Renombrar ${profile.name}", Modifier.size(15.dp))
                                        }
                                        IconButton(
                                            onClick = {
                                                presetMenuExpanded = false
                                                deletingProfile = profile
                                            },
                                            modifier = Modifier.size(26.dp)
                                        ) {
                                            Icon(Icons.Filled.Delete, "Eliminar ${profile.name}", Modifier.size(15.dp))
                                        }
                                    }
                                },
                                onClick = {
                                    presetMenuExpanded = false
                                    onSelectPreset(profile.id)
                                }
                            )
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = { showSaveDialog = true },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Icon(Icons.Filled.BookmarkAdd, null, Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Guardar perfil")
            }

            TextButton(
                onClick = onReset,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Icon(Icons.Filled.Refresh, null, Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Restablecer")
            }
        }

        // Gráfico interactivo de curva Bézier + 10 faders verticales (atenuados en Bypass)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .alpha(if (state.enabled) 1f else 0.42f),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            EqualizerResponseCurveCanvas(
                bands = state.bands,
                enabled = state.enabled,
                activeBandIndex = activeBandIndex,
                onActiveBandChange = { activeBandIndex = it },
                onBandChange = onBandChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(108.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                desktopEqualizerFrequencies.forEachIndexed { index, frequency ->
                    val gain = state.bands.getOrElse(index) { 0f }
                    EqualizerVerticalFader(
                        frequencyHz = frequency,
                        gainDb = gain,
                        enabled = state.enabled,
                        highlighted = activeBandIndex == index,
                        onHighlightChange = { isActive ->
                            if (isActive) activeBandIndex = index
                            else if (activeBandIndex == index) activeBandIndex = -1
                        },
                        onGainChange = { next -> onBandChange(index, next) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.35f))

        // Barra inferior: Preamp + Auto anti-clipping + Bass Boost + Amplitud estéreo / Crossfeed
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Preamp", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium)
                        val detail = if (state.autoPreamp && autoCompDb < 0f && state.enabled) {
                            "${formatGainDb(state.preampDb)} dB · Auto ${formatGainDb(autoCompDb)} dB (efectivo ${formatGainDb(effectivePreampDb)} dB)"
                        } else {
                            "${formatGainDb(state.preampDb)} dB"
                        }
                        Text(
                            detail,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = if (autoCompDb < 0f && state.enabled) colors.primary else colors.onSurfaceVariant
                        )
                    }
                    SlimSlider(
                        value = state.preampDb,
                        onValueChange = { onPreampChange(snapEqualizerGainDb(it)) },
                        enabled = state.enabled,
                        valueRange = EQUALIZER_MIN_GAIN_DB..EQUALIZER_MAX_GAIN_DB,
                        scrollStep = EQUALIZER_GAIN_STEP_DB,
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { contentDescription = "Preamp del ecualizador" }
                    )
                }

                FilterChip(
                    selected = state.autoPreamp,
                    onClick = { onAutoPreampChange(!state.autoPreamp) },
                    label = { Text("Auto anti-clipping") },
                    leadingIcon = {
                        Icon(
                            Icons.Filled.Shield,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                )

                FilterChip(
                    selected = state.vocalAttenuation,
                    onClick = { onVocalAttenuationChange(!state.vocalAttenuation) },
                    label = { Text("Atenuar voz") },
                    leadingIcon = {
                        Icon(
                            Icons.Filled.MicOff,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Refuerzo de graves (Bass Boost)
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Refuerzo de graves", style = MaterialTheme.typography.labelMedium)
                        Text(
                            if (state.bassBoostDb <= 0f) "Apagado" else "${formatGainDb(state.bassBoostDb)} dB",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = if (state.bassBoostDb > 0f && state.enabled) colors.primary else colors.onSurfaceVariant
                        )
                    }
                    SlimSlider(
                        value = state.bassBoostDb,
                        onValueChange = {
                            onBassBoostChange(snapEqualizerGainDb(it, minDb = 0f, maxDb = DESKTOP_BASS_BOOST_MAX_DB))
                        },
                        enabled = state.enabled,
                        valueRange = 0f..DESKTOP_BASS_BOOST_MAX_DB,
                        scrollStep = EQUALIZER_GAIN_STEP_DB,
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { contentDescription = "Refuerzo de graves" }
                    )
                }

                // Amplitud estéreo / Crossfeed suave
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Estéreo / Crossfeed", style = MaterialTheme.typography.labelMedium)
                        val pct = (state.stereoWidth * 100f).roundToInt()
                        val stereoLabel = when {
                            pct == 0 -> "Natural"
                            pct < 0 -> "Crossfeed ${abs(pct)}%"
                            else -> "Amplio +$pct%"
                        }
                        Text(
                            stereoLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = if (pct != 0 && state.enabled) colors.primary else colors.onSurfaceVariant
                        )
                    }
                    SlimSlider(
                        value = state.stereoWidth,
                        onValueChange = { onStereoWidthChange(snapStereoWidth(it)) },
                        enabled = state.enabled,
                        valueRange = DESKTOP_STEREO_WIDTH_MIN..DESKTOP_STEREO_WIDTH_MAX,
                        scrollStep = DESKTOP_STEREO_WIDTH_STEP,
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { contentDescription = "Amplitud estéreo y crossfeed" }
                    )
                }
            }

            Text(
                "Tip: arrastrá los puntos de la curva o los faders, usá la rueda del mouse para ±0.5 dB y doble clic en un fader para volver a 0.0 dB.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )
        }
    }

    if (showSaveDialog) {
        var profileName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text("Guardar perfil de ecualizador") },
            text = {
                OutlinedTextField(
                    value = profileName,
                    onValueChange = { profileName = it.take(48) },
                    singleLine = true,
                    label = { Text("Nombre del perfil") },
                    placeholder = { Text("Ej. Mis auriculares") }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onSaveProfile(profileName.trim())
                        showSaveDialog = false
                    },
                    enabled = profileName.trim().isNotEmpty()
                ) { Text("Guardar") }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) { Text("Cancelar") }
            }
        )
    }

    renamingProfile?.let { target ->
        var newName by remember(target.id) { mutableStateOf(target.name) }
        AlertDialog(
            onDismissRequest = { renamingProfile = null },
            title = { Text("Renombrar perfil") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it.take(48) },
                    singleLine = true,
                    label = { Text("Nuevo nombre") }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRenameProfile(target.id, newName.trim())
                        renamingProfile = null
                    },
                    enabled = newName.trim().isNotEmpty()
                ) { Text("Guardar") }
            },
            dismissButton = {
                TextButton(onClick = { renamingProfile = null }) { Text("Cancelar") }
            }
        )
    }

    deletingProfile?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingProfile = null },
            title = { Text("Eliminar perfil") },
            text = { Text("¿Eliminar «${target.name}»? La curva actual seguirá aplicada hasta que la cambies.") },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteProfile(target.id)
                    deletingProfile = null
                }) { Text("Eliminar") }
            },
            dismissButton = {
                TextButton(onClick = { deletingProfile = null }) { Text("Cancelar") }
            }
        )
    }
}

@Composable
internal fun DesktopEqualizerDialog(
    state: DesktopEqualizerState,
    customProfiles: List<DesktopEqualizerProfile>,
    onEnabledChange: (Boolean) -> Unit,
    onSelectPreset: (String) -> Unit,
    onBandChange: (Int, Float) -> Unit,
    onPreampChange: (Float) -> Unit,
    onAutoPreampChange: (Boolean) -> Unit,
    onBassBoostChange: (Float) -> Unit,
    onStereoWidthChange: (Float) -> Unit,
    onVocalAttenuationChange: (Boolean) -> Unit = {},
    onSaveProfile: (String) -> Unit,
    onRenameProfile: (String, String) -> Unit,
    onDeleteProfile: (String) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .widthIn(min = 540.dp, max = 760.dp)
                .fillMaxWidth(0.92f),
            shape = RoundedCornerShape(18.dp),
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
                    Text(
                        "Ecualizador en vivo",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Filled.Close, contentDescription = "Cerrar ecualizador", modifier = Modifier.size(18.dp))
                    }
                }
                DesktopEqualizerConsole(
                    state = state,
                    customProfiles = customProfiles,
                    onEnabledChange = onEnabledChange,
                    onSelectPreset = onSelectPreset,
                    onBandChange = onBandChange,
                    onPreampChange = onPreampChange,
                    onAutoPreampChange = onAutoPreampChange,
                    onBassBoostChange = onBassBoostChange,
                    onStereoWidthChange = onStereoWidthChange,
                    onVocalAttenuationChange = onVocalAttenuationChange,
                    onSaveProfile = onSaveProfile,
                    onRenameProfile = onRenameProfile,
                    onDeleteProfile = onDeleteProfile,
                    onReset = onReset,
                    compactHeader = true
                )
            }
        }
    }
}

@Composable
private fun EqualizerResponseCurveCanvas(
    bands: List<Float>,
    enabled: Boolean,
    activeBandIndex: Int,
    onActiveBandChange: (Int) -> Unit,
    onBandChange: (Int, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val accent = colors.primary
    val gridColor = colors.outlineVariant.copy(alpha = 0.45f)
    val zeroLineColor = colors.onSurfaceVariant.copy(alpha = 0.42f)
    val bgColor = colors.surfaceContainerLow
    val currentBands by rememberUpdatedState(bands)
    val currentEnabled by rememberUpdatedState(enabled)
    val currentOnBandChange by rememberUpdatedState(onBandChange)
    val currentOnActiveBandChange by rememberUpdatedState(onActiveBandChange)

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(bgColor)
            .border(1.dp, colors.outlineVariant.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
            .pointerHoverIcon(if (enabled) PointerIcon.Hand else PointerIcon.Default)
            .pointerInput(Unit) {
                val padX = 16.dp.toPx()
                val padY = 12.dp.toPx()
                fun bandForX(x: Float): Int {
                    val count = desktopEqualizerFrequencies.size
                    val usableW = (size.width - 2f * padX).coerceAtLeast(1f)
                    val fraction = ((x - padX) / usableW).coerceIn(0f, 1f)
                    return (fraction * (count - 1)).roundToInt().coerceIn(0, count - 1)
                }
                fun gainForY(y: Float): Float {
                    val usableH = (size.height - 2f * padY).coerceAtLeast(1f)
                    val fraction = ((y - padY) / usableH).coerceIn(0f, 1f)
                    val raw = EQUALIZER_MAX_GAIN_DB - fraction * (EQUALIZER_MAX_GAIN_DB - EQUALIZER_MIN_GAIN_DB)
                    return snapEqualizerGainDb(raw)
                }
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val isMouse = down.type == PointerType.Mouse
                    if (!currentEnabled || (isMouse && !currentEvent.buttons.isPrimaryPressed)) {
                        return@awaitEachGesture
                    }
                    down.consume()
                    val lockedBand = bandForX(down.position.x)
                    currentOnActiveBandChange(lockedBand)
                    currentOnBandChange(lockedBand, gainForY(down.position.y))
                    try {
                        var pointerId = down.id
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == pointerId }
                                ?: event.changes.firstOrNull()
                                ?: break
                            pointerId = change.id
                            if (!change.pressed || (isMouse && !event.buttons.isPrimaryPressed)) {
                                change.consume()
                                break
                            }
                            change.consume()
                            if (currentEnabled) {
                                currentOnBandChange(lockedBand, gainForY(change.position.y))
                            }
                        }
                    } finally {
                        currentOnActiveBandChange(-1)
                    }
                }
            }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val count = desktopEqualizerFrequencies.size
            val padX = 16.dp.toPx()
            val padY = 12.dp.toPx()
            val usableW = (size.width - 2f * padX).coerceAtLeast(1f)
            val usableH = (size.height - 2f * padY).coerceAtLeast(1f)
            val centerY = padY + usableH / 2f
            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f), 0f)

            // Grilla horizontal (+12, +6, 0, -6, -12 dB)
            for (step in listOf(0f, 0.25f, 0.5f, 0.75f, 1f)) {
                val y = padY + usableH * step
                val isZero = step == 0.5f
                drawLine(
                    color = if (isZero) zeroLineColor else gridColor,
                    start = Offset(padX, y),
                    end = Offset(size.width - padX, y),
                    strokeWidth = if (isZero) 1.2.dp.toPx() else 0.8.dp.toPx(),
                    pathEffect = if (isZero) null else dashEffect
                )
            }

            val points = List(count) { index ->
                val x = padX + usableW * index / (count - 1).coerceAtLeast(1)
                val gain = currentBands.getOrElse(index) { 0f }
                    .coerceIn(EQUALIZER_MIN_GAIN_DB, EQUALIZER_MAX_GAIN_DB)
                val norm = (EQUALIZER_MAX_GAIN_DB - gain) / (EQUALIZER_MAX_GAIN_DB - EQUALIZER_MIN_GAIN_DB)
                val y = padY + usableH * norm
                Offset(x, y)
            }

            // Guías verticales discretas por banda
            points.forEachIndexed { index, pt ->
                drawLine(
                    color = if (index == activeBandIndex) accent.copy(alpha = 0.35f) else gridColor.copy(alpha = 0.35f),
                    start = Offset(pt.x, padY),
                    end = Offset(pt.x, size.height - padY),
                    strokeWidth = if (index == activeBandIndex) 1.2.dp.toPx() else 0.7.dp.toPx()
                )
            }

            // Curva Bézier suave
            val curvePath = Path().apply {
                moveTo(points.first().x, points.first().y)
                for (i in 0 until points.lastIndex) {
                    val p0 = points[i]
                    val p1 = points[i + 1]
                    val midX = (p0.x + p1.x) / 2f
                    cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
                }
            }

            val fillPath = Path().apply {
                addPath(curvePath)
                lineTo(points.last().x, centerY)
                lineTo(points.first().x, centerY)
                close()
            }

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        accent.copy(alpha = if (enabled) 0.28f else 0.12f),
                        accent.copy(alpha = 0.04f),
                        accent.copy(alpha = if (enabled) 0.20f else 0.08f)
                    ),
                    startY = padY,
                    endY = size.height - padY
                )
            )

            drawPath(
                path = curvePath,
                color = if (enabled) accent else colors.onSurfaceVariant,
                style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
            )

            // Puntos arrastrables
            points.forEachIndexed { index, pt ->
                val isSelected = index == activeBandIndex
                val radius = if (isSelected) 5.5.dp.toPx() else 3.8.dp.toPx()
                if (isSelected) {
                    drawCircle(
                        color = accent.copy(alpha = 0.25f),
                        radius = radius + 4.dp.toPx(),
                        center = pt
                    )
                }
                drawCircle(
                    color = bgColor,
                    radius = radius + 1.2.dp.toPx(),
                    center = pt
                )
                drawCircle(
                    color = if (enabled) accent else colors.onSurfaceVariant,
                    radius = radius,
                    center = pt
                )
            }
        }

        // Etiquetas discretas +12 / 0 / -12 dB a la izquierda
        Column(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 5.dp, top = 4.dp, bottom = 4.dp)
                .height(100.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Text("+12", fontSize = 9.sp, color = colors.onSurfaceVariant.copy(alpha = 0.75f), fontFamily = FontFamily.Monospace)
            Text("0", fontSize = 9.sp, color = colors.onSurfaceVariant.copy(alpha = 0.75f), fontFamily = FontFamily.Monospace)
            Text("-12", fontSize = 9.sp, color = colors.onSurfaceVariant.copy(alpha = 0.75f), fontFamily = FontFamily.Monospace)
        }
    }
}

@Composable
private fun EqualizerVerticalFader(
    frequencyHz: Int,
    gainDb: Float,
    enabled: Boolean,
    highlighted: Boolean,
    onHighlightChange: (Boolean) -> Unit,
    onGainChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val accent = colors.primary
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()
    var dragging by remember { mutableStateOf(false) }
    var lastTapMs by remember { mutableLongStateOf(0L) }
    val currentEnabled by rememberUpdatedState(enabled)
    val currentGain by rememberUpdatedState(gainDb)
    val currentOnGainChange by rememberUpdatedState(onGainChange)
    val currentOnHighlight by rememberUpdatedState(onHighlightChange)
    val freqLabel = remember(frequencyHz) { formatEqualizerFrequency(frequencyHz) }
    val active = enabled && (hovered || dragging || highlighted)

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = formatGainDb(gainDb),
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
            color = when {
                !enabled -> colors.onSurfaceVariant
                abs(gainDb) >= 0.05f || active -> accent
                else -> colors.onSurfaceVariant
            },
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            textAlign = TextAlign.Center
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(132.dp)
                .hoverable(interactionSource, enabled = enabled)
                .pointerHoverIcon(if (enabled) PointerIcon.Hand else PointerIcon.Default)
                .semantics(mergeDescendants = true) {
                    contentDescription = "Banda $freqLabel Hz"
                    progressBarRangeInfo = ProgressBarRangeInfo(
                        current = gainDb.coerceIn(EQUALIZER_MIN_GAIN_DB, EQUALIZER_MAX_GAIN_DB),
                        range = EQUALIZER_MIN_GAIN_DB..EQUALIZER_MAX_GAIN_DB
                    )
                    if (enabled) {
                        setProgress { target ->
                            currentOnGainChange(snapEqualizerGainDb(target))
                            true
                        }
                    }
                }
                .pointerInput(Unit) {
                    val padY = 10.dp.toPx()
                    fun gainFromY(y: Float): Float {
                        val usableH = (size.height - 2f * padY).coerceAtLeast(1f)
                        val fraction = ((y - padY) / usableH).coerceIn(0f, 1f)
                        val raw = EQUALIZER_MAX_GAIN_DB - fraction * (EQUALIZER_MAX_GAIN_DB - EQUALIZER_MIN_GAIN_DB)
                        return snapEqualizerGainDb(raw)
                    }
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val isMouse = down.type == PointerType.Mouse
                        if (!currentEnabled || (isMouse && !currentEvent.buttons.isPrimaryPressed)) {
                            return@awaitEachGesture
                        }
                        down.consume()
                        val now = System.currentTimeMillis()
                        val isDoubleTap = now - lastTapMs <= 320L
                        lastTapMs = if (isDoubleTap) 0L else now
                        if (isDoubleTap) {
                            currentOnGainChange(0f)
                            return@awaitEachGesture
                        }
                        dragging = true
                        currentOnHighlight(true)
                        currentOnGainChange(gainFromY(down.position.y))
                        try {
                            var pointerId = down.id
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == pointerId }
                                    ?: event.changes.firstOrNull()
                                    ?: break
                                pointerId = change.id
                                if (!change.pressed || (isMouse && !event.buttons.isPrimaryPressed)) {
                                    change.consume()
                                    break
                                }
                                change.consume()
                                if (currentEnabled) {
                                    currentOnGainChange(gainFromY(change.position.y))
                                }
                            }
                        } finally {
                            dragging = false
                            currentOnHighlight(false)
                        }
                    }
                }
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.type == PointerEventType.Scroll && currentEnabled) {
                                val deltaY = event.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                                if (deltaY != 0f) {
                                    event.changes.forEach { it.consume() }
                                    val step = if (deltaY < 0f) EQUALIZER_GAIN_STEP_DB else -EQUALIZER_GAIN_STEP_DB
                                    currentOnGainChange(snapEqualizerGainDb(currentGain + step))
                                }
                            }
                        }
                    }
                }
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val padY = 10.dp.toPx()
                val usableH = (size.height - 2f * padY).coerceAtLeast(1f)
                val centerX = size.width / 2f
                val centerY = padY + usableH / 2f
                val norm = (EQUALIZER_MAX_GAIN_DB - gainDb.coerceIn(EQUALIZER_MIN_GAIN_DB, EQUALIZER_MAX_GAIN_DB)) /
                    (EQUALIZER_MAX_GAIN_DB - EQUALIZER_MIN_GAIN_DB)
                val thumbY = padY + usableH * norm
                val trackStroke = 4.dp.toPx()

                // Track de fondo
                drawLine(
                    color = colors.onSurface.copy(alpha = 0.14f),
                    start = Offset(centerX, padY),
                    end = Offset(centerX, size.height - padY),
                    strokeWidth = trackStroke,
                    cap = StrokeCap.Round
                )

                // Marca central en 0 dB
                drawLine(
                    color = colors.onSurfaceVariant.copy(alpha = 0.45f),
                    start = Offset(centerX - 6.dp.toPx(), centerY),
                    end = Offset(centerX + 6.dp.toPx(), centerY),
                    strokeWidth = 1.2.dp.toPx(),
                    cap = StrokeCap.Round
                )

                // Relleno activo desde 0 dB hasta el valor actual
                if (abs(gainDb) >= 0.05f) {
                    drawLine(
                        color = if (enabled) accent else colors.onSurfaceVariant,
                        start = Offset(centerX, centerY),
                        end = Offset(centerX, thumbY),
                        strokeWidth = trackStroke,
                        cap = StrokeCap.Round
                    )
                }

                // Thumb
                val thumbRadius = if (active) 6.5.dp.toPx() else 5.dp.toPx()
                if (active) {
                    drawCircle(
                        color = accent.copy(alpha = 0.24f),
                        radius = thumbRadius + 3.5.dp.toPx(),
                        center = Offset(centerX, thumbY)
                    )
                }
                drawCircle(
                    color = if (enabled) colors.onSurface else colors.onSurfaceVariant,
                    radius = thumbRadius,
                    center = Offset(centerX, thumbY)
                )
                drawCircle(
                    color = if (enabled) accent else colors.surface,
                    radius = thumbRadius * 0.46f,
                    center = Offset(centerX, thumbY)
                )
            }
        }

        Text(
            text = freqLabel,
            fontSize = 10.sp,
            color = if (active) colors.onSurface else colors.onSurfaceVariant,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            textAlign = TextAlign.Center
        )
    }
}
