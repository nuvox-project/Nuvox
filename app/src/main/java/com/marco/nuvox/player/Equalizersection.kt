package com.marco.nuvox.player

import android.app.Application
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.marco.nuvox.data.AppSettings
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID

/** Colores de ListItem para el tema oscuro fijo de la app (fondo transparente). */
@Composable
internal fun nuvoxListItemColors() = ListItemDefaults.colors(
    containerColor = Color.Transparent,
    headlineColor = Color.White,
    supportingColor = Color(0xFFB3B3B3),
)

class EqualizerViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = EqualizerSettingsRepository.get(app)

    val settings: StateFlow<EqualizerSettings> = repo.flow.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5_000), EqualizerSettings()
    )
    val info: StateFlow<EqualizerInfo?> = EqualizerInfoHolder.flow

    fun setEnabled(value: Boolean) {
        viewModelScope.launch { repo.update { it.copy(enabled = value) } }
    }

    fun setLimiterEnabled(value: Boolean) {
        viewModelScope.launch { repo.update { it.copy(limiterEnabled = value) } }
    }

    fun applyBuiltInPreset(preset: BuiltInEqualizerPreset, device: EqualizerInfo) {
        val mapped = mapEqualizerBands(preset.bandLevelsMb, ISO_10_BAND_FREQUENCIES_HZ, device.centerFreqsHz)
            .map { it.coerceIn(device.minLevel, device.maxLevel) }
        viewModelScope.launch {
            repo.update { s ->
                s.copy(
                    presetIndex = EQ_PRESET_CUSTOM,
                    presetName = null,
                    builtInPresetId = preset.id,
                    customProfileId = null,
                    bandLevels = mapped,
                    bandFrequencies = device.centerFreqsHz,
                    preampMb = preset.preampMb.coerceIn(-1200, 1200)
                )
            }
        }
    }

    fun setSystemPreset(index: Int, device: EqualizerInfo) {
        viewModelScope.launch {
            repo.update {
                it.copy(
                    presetIndex = index,
                    presetName = device.presetNames.getOrNull(index),
                    builtInPresetId = null,
                    customProfileId = null,
                    bandLevels = device.presetLevels.getOrNull(index) ?: it.levelsFor(device),
                    bandFrequencies = device.centerFreqsHz
                )
            }
        }
    }

    fun setBand(band: Int, level: Int, device: EqualizerInfo) {
        viewModelScope.launch {
            repo.update { s ->
                val updated = s.levelsFor(device).toMutableList()
                if (band in updated.indices) {
                    updated[band] = level.coerceIn(device.minLevel, device.maxLevel)
                }
                s.copy(
                    presetIndex = EQ_PRESET_CUSTOM,
                    presetName = null,
                    builtInPresetId = null,
                    customProfileId = null,
                    bandLevels = updated,
                    bandFrequencies = device.centerFreqsHz
                )
            }
        }
    }

    fun setPreampMb(valueMb: Int) {
        viewModelScope.launch {
            repo.update {
                it.copy(
                    preampMb = valueMb.coerceIn(-1200, 1200),
                    builtInPresetId = null,
                    customProfileId = null
                )
            }
        }
    }

    fun setBassBoost(value: Int) {
        viewModelScope.launch {
            repo.update {
                it.copy(
                    bassBoost = value.coerceIn(0, 1000),
                    customProfileId = null
                )
            }
        }
    }

    fun setVirtualizerStrength(value: Int) {
        viewModelScope.launch {
            repo.update {
                it.copy(
                    virtualizerStrength = value.coerceIn(0, 1000),
                    customProfileId = null
                )
            }
        }
    }

    fun resetFlat(device: EqualizerInfo) {
        viewModelScope.launch {
            repo.update { s ->
                s.copy(
                    presetIndex = EQ_PRESET_CUSTOM,
                    presetName = null,
                    builtInPresetId = "flat",
                    customProfileId = null,
                    bandLevels = List(device.bandCount) { 0 },
                    bandFrequencies = device.centerFreqsHz,
                    preampMb = 0,
                    bassBoost = 0,
                    virtualizerStrength = 0
                )
            }
        }
    }

    fun saveCustomProfile(name: String, device: EqualizerInfo, currentDraft: EqualizerSettings) {
        val cleanName = name.trim().take(32)
        if (cleanName.isEmpty()) return
        val newId = UUID.randomUUID().toString()
        val profile = CustomEqualizerProfile(
            id = newId,
            name = cleanName,
            bandLevels = currentDraft.levelsFor(device),
            bandFrequencies = device.centerFreqsHz,
            preampMb = currentDraft.preampMb,
            bassBoost = currentDraft.bassBoost,
            virtualizerStrength = currentDraft.virtualizerStrength
        )
        viewModelScope.launch {
            repo.update { s ->
                val filtered = s.customProfiles.filterNot { it.name.equals(cleanName, ignoreCase = true) }
                s.copy(
                    presetIndex = EQ_PRESET_CUSTOM,
                    presetName = null,
                    builtInPresetId = null,
                    customProfileId = newId,
                    bandLevels = profile.bandLevels,
                    bandFrequencies = profile.bandFrequencies,
                    preampMb = profile.preampMb,
                    bassBoost = profile.bassBoost,
                    virtualizerStrength = profile.virtualizerStrength,
                    customProfiles = listOf(profile) + filtered
                )
            }
        }
    }

    fun applyCustomProfile(profile: CustomEqualizerProfile, device: EqualizerInfo) {
        val mapped = mapEqualizerBands(profile.bandLevels, profile.bandFrequencies, device.centerFreqsHz)
            .map { it.coerceIn(device.minLevel, device.maxLevel) }
        viewModelScope.launch {
            repo.update { s ->
                s.copy(
                    presetIndex = EQ_PRESET_CUSTOM,
                    presetName = null,
                    builtInPresetId = null,
                    customProfileId = profile.id,
                    bandLevels = mapped,
                    bandFrequencies = device.centerFreqsHz,
                    preampMb = profile.preampMb,
                    bassBoost = profile.bassBoost,
                    virtualizerStrength = profile.virtualizerStrength
                )
            }
        }
    }

    fun deleteCustomProfile(profileId: String) {
        viewModelScope.launch {
            repo.update { s ->
                s.copy(
                    customProfileId = s.customProfileId.takeUnless { it == profileId },
                    customProfiles = s.customProfiles.filterNot { it.id == profileId }
                )
            }
        }
    }
}

/** Sección completa del Ecualizador Avanzado en Ajustes. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EqualizerSettingsSection(vm: EqualizerViewModel = viewModel()) {
    val settings by vm.settings.collectAsState()
    val liveDeviceInfo by vm.info.collectAsState()
    val accent = Color(AppSettings.accentColorHex)

    val effectiveInfo = liveDeviceInfo ?: remember { EqualizerInfo.defaultOfflinePreview() }
    var showSaveDialog by remember { mutableStateOf(false) }

    Column {
        ListItem(
            modifier = Modifier.clickable { vm.setEnabled(!settings.enabled) },
            colors = nuvoxListItemColors(),
            headlineContent = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Ecualizador Avanzado", fontWeight = FontWeight.SemiBold)
                    if (effectiveInfo?.isTenBandDsp == true) {
                        Text(
                            text = "10 BANDAS DSP",
                            color = accent,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(accent.copy(alpha = 0.14f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            },
            supportingContent = {
                Text("Curva de 10 bandas, preamplificador, limitador, sub-graves y sonido espacial")
            },
            trailingContent = {
                Switch(
                    checked = settings.enabled,
                    onCheckedChange = vm::setEnabled,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.Black,
                        checkedTrackColor = accent
                    )
                )
            }
        )

        if (!settings.enabled) return@Column

        val i = effectiveInfo
        if (i == null) {
            Text(
                text = "Reproducí una canción para que el sistema informe las bandas disponibles. " +
                    "Si ya está sonando y no aparecen, este dispositivo no trae ecualizador.",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFFB3B3B3),
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp)
            )
            return@Column
        }

        val committedLevels = remember(settings, i) { settings.levelsFor(i) }
        val liveLevels = remember(i.bandCount) {
            mutableStateListOf<Int>().apply { addAll(committedLevels) }
        }
        var livePreampMb by remember { mutableIntStateOf(settings.preampMb) }
        var liveBass by remember { mutableIntStateOf(settings.bassBoost) }
        var liveVirtualizer by remember { mutableIntStateOf(settings.virtualizerStrength) }

        LaunchedEffect(committedLevels, settings.preampMb, settings.bassBoost, settings.virtualizerStrength) {
            if (liveLevels.size != committedLevels.size) {
                liveLevels.clear()
                liveLevels.addAll(committedLevels)
            } else {
                committedLevels.forEachIndexed { idx, v -> liveLevels[idx] = v }
            }
            livePreampMb = settings.preampMb
            liveBass = settings.bassBoost
            liveVirtualizer = settings.virtualizerStrength
        }

        fun pushLiveAudioPreview() {
            EqualizerInfoHolder.previewLive(
                settings.copy(
                    bandLevels = liveLevels.toList(),
                    bandFrequencies = i.centerFreqsHz,
                    preampMb = livePreampMb,
                    bassBoost = liveBass,
                    virtualizerStrength = liveVirtualizer
                )
            )
        }

        if (i.bandCount > 0) {
            EqualizerResponseCurveCard(
                levelsMb = liveLevels,
                frequenciesHz = i.centerFreqsHz,
                minMb = i.minLevel,
                maxMb = i.maxLevel,
                preampMb = livePreampMb,
                accent = accent
            )
        }

        // Barra rápida: Guardar perfil propio + Auto-Headroom + Restablecer a Plano
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AssistChip(
                onClick = { showSaveDialog = true },
                label = { Text("Guardar perfil", color = Color.White, fontSize = 12.sp) },
                leadingIcon = {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                },
                colors = AssistChipDefaults.assistChipColors(containerColor = Color.White.copy(alpha = 0.06f))
            )
            if (i.preampSupported && i.bandCount > 0) {
                AssistChip(
                    onClick = {
                        val suggested = recommendedHeadroomPreampMb(liveLevels)
                        livePreampMb = suggested
                        pushLiveAudioPreview()
                        vm.setPreampMb(suggested)
                    },
                    label = { Text("Auto ganancia", color = Color.White, fontSize = 12.sp) },
                    leadingIcon = {
                        Icon(Icons.Rounded.Tune, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                    },
                    colors = AssistChipDefaults.assistChipColors(containerColor = Color.White.copy(alpha = 0.06f))
                )
            }
            AssistChip(
                onClick = { vm.resetFlat(i) },
                label = { Text("Plano (0 dB)", color = Color.White, fontSize = 12.sp) },
                leadingIcon = {
                    Icon(Icons.Rounded.RestartAlt, contentDescription = null, tint = Color(0xFFB3B3B3), modifier = Modifier.size(16.dp))
                },
                colors = AssistChipDefaults.assistChipColors(containerColor = Color.White.copy(alpha = 0.06f))
            )
        }

        // Perfiles guardados por el usuario (si existen)
        if (settings.customProfiles.isNotEmpty()) {
            Text(
                text = "Tus perfiles guardados",
                color = Color(0xFFB3B3B3),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp)
            )
            Row(
                modifier = Modifier
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                settings.customProfiles.forEach { profile ->
                    val isSelected = settings.customProfileId == profile.id
                    FilterChip(
                        selected = isSelected,
                        onClick = { vm.applyCustomProfile(profile, i) },
                        label = { Text(profile.name) },
                        trailingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Eliminar perfil ${profile.name}",
                                modifier = Modifier
                                    .size(15.dp)
                                    .clickable { vm.deleteCustomProfile(profile.id) }
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accent.copy(alpha = 0.22f),
                            selectedLabelColor = accent
                        )
                    )
                }
            }
        }

        // Presets curados de 10 bandas + presets nativos del dispositivo (si existen)
        PresetChips(settings = settings, info = i, accent = accent, vm = vm)

        // Preamplificador
        if (i.preampSupported) {
            HorizontalDivider(
                color = Color.White.copy(alpha = 0.07f),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )
            DspGainSlider(
                label = "Preamp",
                levelMb = livePreampMb,
                minMb = if (i.isTenBandDsp) -1200 else 0,
                maxMb = 1200,
                accent = accent,
                onLiveChange = { nextMb ->
                    livePreampMb = nextMb
                    pushLiveAudioPreview()
                },
                onCommit = vm::setPreampMb
            )
        }

        if (i.bandCount > 0) {
            HorizontalDivider(
                color = Color.White.copy(alpha = 0.07f),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )
            i.centerFreqsHz.forEachIndexed { band, freqHz ->
                val bandLevel = liveLevels.getOrElse(band) { 0 }
                DspGainSlider(
                    label = formatFreq(freqHz),
                    levelMb = bandLevel,
                    minMb = i.minLevel,
                    maxMb = i.maxLevel,
                    accent = accent,
                    onLiveChange = { nextMb ->
                        if (band in liveLevels.indices) {
                            liveLevels[band] = nextMb
                            pushLiveAudioPreview()
                        }
                    },
                    onCommit = { committedMb -> vm.setBand(band, committedMb, i) }
                )
            }
        }

        if (i.bassBoostSupported || i.virtualizerSupported || i.limiterSupported) {
            HorizontalDivider(
                color = Color.White.copy(alpha = 0.07f),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )
        }

        if (i.bassBoostSupported) {
            EffectPercentSlider(
                label = "Sub-Graves",
                strength = liveBass,
                accent = accent,
                onLiveChange = { next ->
                    liveBass = next
                    pushLiveAudioPreview()
                },
                onCommit = vm::setBassBoost
            )
        }

        if (i.virtualizerSupported) {
            EffectPercentSlider(
                label = "Espacial 3D",
                strength = liveVirtualizer,
                accent = accent,
                onLiveChange = { next ->
                    liveVirtualizer = next
                    pushLiveAudioPreview()
                },
                onCommit = vm::setVirtualizerStrength
            )
        }

        if (i.limiterSupported) {
            ListItem(
                modifier = Modifier.clickable { vm.setLimiterEnabled(!settings.limiterEnabled) },
                colors = nuvoxListItemColors(),
                headlineContent = { Text("Limitador Anti-Clipping", fontSize = 14.sp) },
                supportingContent = {
                    Text(
                        "Evita distorsión o saturación al subir graves y preamplificador",
                        fontSize = 12.sp
                    )
                },
                trailingContent = {
                    Switch(
                        checked = settings.limiterEnabled,
                        onCheckedChange = vm::setLimiterEnabled,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.Black,
                            checkedTrackColor = accent
                        )
                    )
                }
            )
        }

        Spacer(Modifier.height(10.dp))
    }

    if (showSaveDialog && effectiveInfo != null) {
        var profileName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            containerColor = Color(0xFF18181B),
            titleContentColor = Color.White,
            textContentColor = Color(0xFFD4D4D8),
            title = { Text("Guardar perfil de ecualización") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Guardá tu curva actual, preamplificador y efectos para activarlos con un toque.")
                    OutlinedTextField(
                        value = profileName,
                        onValueChange = { profileName = it.take(32) },
                        singleLine = true,
                        placeholder = { Text("Ej. Auriculares, Auto, Graves...") }
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = profileName.isNotBlank(),
                    onClick = {
                        vm.saveCustomProfile(profileName, effectiveInfo, settings)
                        showSaveDialog = false
                    }
                ) {
                    Text("Guardar", color = accent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) {
                    Text("Cancelar", color = Color(0xFFB3B3B3))
                }
            }
        )
    }
}

@Composable
private fun EqualizerResponseCurveCard(
    levelsMb: List<Int>,
    frequenciesHz: List<Int>,
    minMb: Int,
    maxMb: Int,
    preampMb: Int,
    accent: Color
) {
    val span = (maxMb - minMb).coerceAtLeast(200).toFloat()
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.04f))
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Respuesta de frecuencia",
                    color = Color(0xFFB3B3B3),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
                val preampText = String.format(Locale.US, "Preamp %+.1f dB", preampMb / 100f)
                Text(
                    text = preampText,
                    color = if (preampMb != 0) accent else Color(0xFF8E8E93),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(Modifier.height(6.dp))
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(104.dp)
            ) {
                val w = size.width
                val h = size.height
                val padX = 10.dp.toPx()
                val padY = 10.dp.toPx()
                val usableW = (w - padX * 2f).coerceAtLeast(1f)
                val usableH = (h - padY * 2f).coerceAtLeast(1f)

                fun yForMb(mb: Int): Float {
                    val clamped = mb.coerceIn(minMb, maxMb)
                    val norm = (maxMb - clamped) / span
                    return padY + norm * usableH
                }

                val zeroY = yForMb(0)
                // Eje de referencia 0 dB
                drawLine(
                    color = Color.White.copy(alpha = 0.16f),
                    start = Offset(padX, zeroY),
                    end = Offset(w - padX, zeroY),
                    strokeWidth = 1.dp.toPx()
                )

                if (levelsMb.isEmpty()) return@Canvas
                val count = levelsMb.size
                val points = List(count) { idx ->
                    val x = if (count == 1) w / 2f else padX + (idx.toFloat() / (count - 1)) * usableW
                    val y = yForMb(levelsMb[idx])
                    Offset(x, y)
                }

                val strokePath = Path().apply {
                    moveTo(points.first().x, points.first().y)
                    for (i in 0 until points.lastIndex) {
                        val p0 = points[i]
                        val p1 = points[i + 1]
                        val midX = (p0.x + p1.x) / 2f
                        cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
                    }
                }

                val fillPath = Path().apply {
                    addPath(strokePath)
                    lineTo(points.last().x, h - padY / 2f)
                    lineTo(points.first().x, h - padY / 2f)
                    close()
                }

                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(accent.copy(alpha = 0.30f), accent.copy(alpha = 0.0f)),
                        startY = padY,
                        endY = h
                    )
                )

                drawPath(
                    path = strokePath,
                    color = accent,
                    style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round)
                )

                points.forEach { pt ->
                    drawCircle(color = accent.copy(alpha = 0.28f), radius = 6.dp.toPx(), center = pt)
                    drawCircle(color = accent, radius = 3.2.dp.toPx(), center = pt)
                }
            }
            if (frequenciesHz.size >= 2) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(formatFreq(frequenciesHz.first()), color = Color(0xFF8E8E93), fontSize = 10.sp)
                    Text(formatFreq(frequenciesHz[frequenciesHz.size / 2]), color = Color(0xFF8E8E93), fontSize = 10.sp)
                    Text(formatFreq(frequenciesHz.last()), color = Color(0xFF8E8E93), fontSize = 10.sp)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PresetChips(
    settings: EqualizerSettings,
    info: EqualizerInfo,
    accent: Color,
    vm: EqualizerViewModel
) {
    if (info.bandCount == 0) return
    val isCustomActive = settings.builtInPresetId == null &&
        settings.customProfileId == null &&
        settings.presetName == null &&
        settings.presetIndex == EQ_PRESET_CUSTOM

    Row(
        modifier = Modifier
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FilterChip(
            selected = isCustomActive,
            onClick = { /* ya está en modo manual */ },
            label = { Text("Manual") },
            colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = accent.copy(alpha = 0.22f),
                selectedLabelColor = accent
            )
        )
        BUILT_IN_10_BAND_PRESETS.forEach { preset ->
            FilterChip(
                selected = settings.builtInPresetId == preset.id && settings.customProfileId == null,
                onClick = { vm.applyBuiltInPreset(preset, info) },
                label = { Text(preset.name) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = accent.copy(alpha = 0.22f),
                    selectedLabelColor = accent
                )
            )
        }
        info.presetNames.forEachIndexed { idx, name ->
            val selectedSystem = settings.builtInPresetId == null &&
                settings.customProfileId == null &&
                (settings.presetName == name || (settings.presetName == null && settings.presetIndex == idx))
            FilterChip(
                selected = selectedSystem,
                onClick = { vm.setSystemPreset(idx, info) },
                label = { Text(name) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = accent.copy(alpha = 0.22f),
                    selectedLabelColor = accent
                )
            )
        }
    }
}

@Composable
private fun DspGainSlider(
    label: String,
    levelMb: Int,
    minMb: Int,
    maxMb: Int,
    accent: Color,
    onLiveChange: (Int) -> Unit,
    onCommit: (Int) -> Unit
) {
    Row(
        modifier = Modifier.padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            modifier = Modifier.width(64.dp),
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFFE4E4E7)
        )
        Slider(
            value = levelMb.toFloat().coerceIn(minMb.toFloat(), maxMb.toFloat()),
            onValueChange = { onLiveChange(it.toInt()) },
            onValueChangeFinished = { onCommit(levelMb) },
            valueRange = minMb.toFloat()..maxMb.toFloat(),
            modifier = Modifier.weight(1f),
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = Color.White.copy(alpha = 0.14f)
            )
        )
        Text(
            text = String.format(Locale.US, "%+.1f dB", levelMb / 100f),
            modifier = Modifier.width(66.dp),
            textAlign = TextAlign.End,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (levelMb != 0) FontWeight.SemiBold else FontWeight.Normal,
            color = if (levelMb != 0) accent else Color(0xFFB3B3B3)
        )
    }
}

@Composable
private fun EffectPercentSlider(
    label: String,
    strength: Int,
    accent: Color,
    onLiveChange: (Int) -> Unit,
    onCommit: (Int) -> Unit
) {
    Row(
        modifier = Modifier.padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            modifier = Modifier.width(74.dp),
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFFE4E4E7)
        )
        Slider(
            value = strength.toFloat().coerceIn(0f, 1000f),
            onValueChange = { onLiveChange(it.toInt()) },
            onValueChangeFinished = { onCommit(strength) },
            valueRange = 0f..1000f,
            modifier = Modifier.weight(1f),
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = Color.White.copy(alpha = 0.14f)
            )
        )
        Text(
            text = "${(strength / 10f).toInt()}%",
            modifier = Modifier.width(56.dp),
            textAlign = TextAlign.End,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (strength > 0) FontWeight.SemiBold else FontWeight.Normal,
            color = if (strength > 0) accent else Color(0xFFB3B3B3)
        )
    }
}

private fun formatFreq(hz: Int): String =
    if (hz >= 1000) {
        val k = hz / 1000f
        if (k % 1f == 0f) "${k.toInt()} kHz" else String.format(Locale.US, "%.1f kHz", k)
    } else "$hz Hz"
