package com.marco.nuvox.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Speaker
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.marco.nuvox.player.AudioQualityInfo
import com.marco.nuvox.player.AudioQualityTier
import java.util.Locale
import kotlin.math.abs

internal data class LiveAudioTelemetry(
    val audioCodecName: String? = null,
    val audioFormat: String? = null,
    val audioSampleRateHz: Int? = null,
    val audioChannels: String? = null,
    val audioChannelCount: Int? = null,
    val audioBitrateKbps: Int? = null,
    val currentAo: String? = null,
    val audioDevice: String? = null,
    val audioDeviceLabel: String? = null,
    val audioOutFormat: String? = null,
    val audioOutSampleRateHz: Int? = null,
    val audioOutChannels: String? = null
) {
    companion object {
        fun fromMpvStatus(status: MpvPlayer.Status): LiveAudioTelemetry = LiveAudioTelemetry(
            audioCodecName = status.audioCodecName,
            audioFormat = status.audioFormat,
            audioSampleRateHz = status.audioSampleRateHz,
            audioChannels = status.audioChannels,
            audioChannelCount = status.audioChannelCount,
            audioBitrateKbps = status.audioBitrateBps?.let { (it / 1000L).toInt().takeIf { k -> k > 0 } },
            currentAo = status.currentAo,
            audioDevice = status.audioDevice,
            audioDeviceLabel = status.audioDeviceLabel,
            audioOutFormat = status.audioOutFormat,
            audioOutSampleRateHz = status.audioOutSampleRateHz,
            audioOutChannels = status.audioOutChannels
        )
    }
}

internal fun formatMpvSampleFormat(raw: String?): String {
    val clean = raw?.trim()?.lowercase(Locale.ROOT).orEmpty()
    return when {
        clean.isEmpty() -> "—"
        clean.startsWith("float") -> "Float32"
        clean.startsWith("double") -> "Float64"
        clean.startsWith("s32") -> "PCM 32-bit"
        clean.startsWith("s24") -> "PCM 24-bit"
        clean.startsWith("s16") -> "PCM 16-bit"
        clean.startsWith("u8") -> "PCM 8-bit"
        else -> clean.uppercase(Locale.ROOT)
    }
}

internal fun inferBitDepthFromMpvFormat(raw: String?): Int? {
    val clean = raw?.trim()?.lowercase(Locale.ROOT).orEmpty()
    return when {
        clean.startsWith("s16") -> 16
        clean.startsWith("s24") -> 24
        clean.startsWith("s32") -> 32
        else -> null
    }
}

internal fun formatAudioOutputDriver(raw: String?): String {
    val clean = raw?.trim()?.lowercase(Locale.ROOT).orEmpty()
    return when {
        clean.isEmpty() -> "Predeterminado"
        clean == "wasapi" -> "WASAPI"
        clean == "openal" -> "OpenAL"
        clean == "sdl" -> "SDL Audio"
        clean == "coreaudio" -> "CoreAudio"
        clean == "pipewire" -> "PipeWire"
        clean == "pulse" -> "PulseAudio"
        clean == "alsa" -> "ALSA"
        else -> clean.uppercase(Locale.ROOT)
    }
}

internal fun formatChannelsLabel(channelsStr: String?, channelCount: Int?): String {
    val clean = channelsStr?.trim()?.lowercase(Locale.ROOT).orEmpty()
    return when {
        clean == "stereo" || channelCount == 2 -> "Stereo"
        clean == "mono" || channelCount == 1 -> "Mono"
        clean.startsWith("5.1") || channelCount == 6 -> "5.1"
        clean.startsWith("7.1") || channelCount == 8 -> "7.1"
        clean.isNotEmpty() -> clean.replaceFirstChar { it.uppercase(Locale.ROOT) }
        channelCount != null && channelCount > 0 -> "${channelCount}ch"
        else -> "Stereo"
    }
}

internal fun formatSampleRateKhz(sampleRateHz: Int?): String =
    if (sampleRateHz != null && sampleRateHz > 0) {
        String.format(Locale.US, "%.1f kHz", sampleRateHz / 1000.0)
    } else {
        "—"
    }

internal fun resolveActiveEqPresetLabel(
    state: DesktopEqualizerState,
    customProfiles: List<DesktopEqualizerProfile>
): String {
    if (!state.enabled) return "Flat / Bypass"
    val clean = state.normalized()
    val hasEqCurve = clean.bands.any { abs(it) >= 0.05f } ||
        abs(clean.preampDb) >= 0.05f ||
        clean.bassBoostDb >= 0.05f
    if (!hasEqCurve) return "Flat / Bypass"
    val presetId = clean.presetId
    if (presetId != null) {
        desktopEqualizerBuiltInPresets.firstOrNull { it.id == presetId }?.let { return it.name }
        customProfiles.firstOrNull { it.id == presetId }?.let { return it.name }
    }
    return "Personalizado"
}

internal fun evaluateOutputPathStatus(
    quality: AudioQualityInfo?,
    telemetry: LiveAudioTelemetry,
    eqState: DesktopEqualizerState,
    normalizeVolume: Boolean
): String {
    val dspActive = eqState.isProcessingActive || normalizeVolume
    val inRate = telemetry.audioSampleRateHz ?: quality?.sampleRateHz
    val outRate = telemetry.audioOutSampleRateHz
    val resampled = inRate != null && outRate != null && inRate > 0 && outRate > 0 && inRate != outRate

    return when {
        resampled && dspActive ->
            "Procesado por DSP · Resampleado (${formatSampleRateKhz(inRate)} → ${formatSampleRateKhz(outRate)})"
        resampled ->
            "Resampleado por salida (${formatSampleRateKhz(inRate)} → ${formatSampleRateKhz(outRate)})"
        dspActive ->
            "Procesado por DSP (no bit-exact)"
        quality?.isVerifiedLossless == true && telemetry.currentAo.equals("wasapi", ignoreCase = true) ->
            "Sin resampleo · WASAPI compartido (sin bit-exact exclusivo)"
        inRate != null && outRate != null && inRate == outRate ->
            "Sin resampleo (${formatSampleRateKhz(outRate)})"
        else ->
            "Salida directa del motor libmpv"
    }
}

private fun tierAccentColor(tier: AudioQualityTier, fallbackPrimary: Color): Color = when (tier) {
    AudioQualityTier.HI_RES_FLAC -> Color(0xFFE8B949)
    AudioQualityTier.LOSSLESS_FLAC -> Color(0xFF2ED573)
    AudioQualityTier.HIGH_OPUS_AAC -> fallbackPrimary
    AudioQualityTier.STANDARD -> Color(0xFF8E99A4)
}

/**
 * Muestra la línea técnica compacta y el badge clickeable de calidad real de la canción en reproducción.
 * Al hacer clic abre el overlay de Audio Pipeline.
 */
@Composable
internal fun AudioQualitySummaryBadge(
    quality: AudioQualityInfo?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    if (quality == null) return
    val colors = MaterialTheme.colorScheme
    val accent = tierAccentColor(quality.tier, colors.primary)
    val summary = quality.formatTechnicalSummary()
    val badgeLabel = quality.badgeLabel()
    val badgeShape = RoundedCornerShape(999.dp)

    if (compact) {
        Row(
            modifier = modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(role = Role.Button, onClick = onClick)
                .pointerHoverIcon(PointerIcon.Hand)
                .semantics { contentDescription = "Calidad de audio: $badgeLabel. $summary. Abrir ruta de señal." }
                .padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(badgeShape)
                    .background(accent.copy(alpha = 0.16f))
                    .border(1.dp, accent.copy(alpha = 0.45f), badgeShape)
                    .padding(horizontal = 7.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.GraphicEq,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(12.dp)
                )
                Text(
                    text = badgeLabel,
                    color = accent,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
            if (summary.isNotBlank()) {
                Text(
                    text = summary,
                    color = colors.onSurfaceVariant,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    } else {
        Column(
            modifier = modifier,
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (summary.isNotBlank()) {
                Text(
                    text = summary,
                    color = colors.onSurfaceVariant,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                modifier = Modifier
                    .clip(badgeShape)
                    .background(accent.copy(alpha = 0.16f))
                    .border(1.dp, accent.copy(alpha = 0.50f), badgeShape)
                    .clickable(role = Role.Button, onClick = onClick)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .semantics { contentDescription = "Calidad de audio: $badgeLabel. Abrir ruta de señal en vivo." }
                    .padding(horizontal = 11.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.GraphicEq,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = badgeLabel,
                    color = accent,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

/**
 * Overlay translúcido interactivo "Audio Pipeline — Ruta de señal en vivo"
 * con 3 nodos conectados verticalmente: Fuente/Decoder -> DSP (Nuvox Engine) -> Salida (Output Device).
 */
@Composable
internal fun DesktopAudioPipelineOverlay(
    songTitle: String,
    songArtist: String,
    quality: AudioQualityInfo?,
    telemetry: LiveAudioTelemetry,
    equalizerState: DesktopEqualizerState,
    customProfiles: List<DesktopEqualizerProfile>,
    normalizeVolume: Boolean,
    onDismiss: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val accent = quality?.let { tierAccentColor(it.tier, colors.primary) } ?: colors.primary

    val sourceOrigin = quality?.sourceName ?: "Desconocido"
    val codecLabel = quality?.codec ?: AudioQualityInfo.normalizeCodecName(telemetry.audioCodecName)
    val bitrateLabel = (telemetry.audioBitrateKbps ?: quality?.bitrateKbps)?.let { "$it kbps" } ?: "—"
    val sourceRateLabel = formatSampleRateKhz(telemetry.audioSampleRateHz ?: quality?.sampleRateHz)
    val bitDepthLabel = if (quality?.isVerifiedLossless == true) {
        val bits = quality.bitDepth ?: inferBitDepthFromMpvFormat(telemetry.audioFormat) ?: 16
        "${bits}-bit Lossless"
    } else {
        "Lossy (con pérdida)"
    }

    val pcmFormatLabel = formatMpvSampleFormat(telemetry.audioFormat)
    val dspSampleRateLabel = formatSampleRateKhz(telemetry.audioSampleRateHz ?: quality?.sampleRateHz)
    val eqPresetLabel = resolveActiveEqPresetLabel(equalizerState, customProfiles)
    val vocalLabel = if (equalizerState.vocalAttenuation) "Activo 3 bandas" else "Off"
    val normLabel = if (normalizeVolume) "dynaudnorm (Activo)" else "Off"
    val stereoLabel = if (equalizerState.enabled && abs(equalizerState.stereoWidth) >= 0.05f) {
        val m = if (equalizerState.stereoWidth >= 0f) {
            1.0f + equalizerState.stereoWidth * 0.6f
        } else {
            1.0f + equalizerState.stereoWidth * 0.45f
        }
        "extrastereo (m=${formatFilterNumber(m)})"
    } else {
        "Off"
    }

    val driverLabel = formatAudioOutputDriver(telemetry.currentAo)
    val deviceName = telemetry.audioDeviceLabel
        ?: telemetry.audioDevice
        ?: "Dispositivo predeterminado del sistema"
    val outFormatSummary = listOf(
        formatMpvSampleFormat(telemetry.audioOutFormat ?: telemetry.audioFormat),
        formatSampleRateKhz(telemetry.audioOutSampleRateHz ?: telemetry.audioSampleRateHz ?: quality?.sampleRateHz),
        formatChannelsLabel(telemetry.audioOutChannels ?: telemetry.audioChannels, telemetry.audioChannelCount ?: quality?.channels)
    ).joinToString(" · ")
    val bitExactStatus = evaluateOutputPathStatus(quality, telemetry, equalizerState, normalizeVolume)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        Surface(
            modifier = Modifier
                .widthIn(min = 440.dp, max = 580.dp)
                .fillMaxWidth(0.92f)
                .onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown && event.key == Key.Escape) {
                        onDismiss()
                        true
                    } else {
                        false
                    }
                }
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        listOf(accent.copy(alpha = 0.45f), colors.outlineVariant.copy(alpha = 0.35f))
                    ),
                    shape = RoundedCornerShape(20.dp)
                ),
            shape = RoundedCornerShape(20.dp),
            color = colors.surface.copy(alpha = 0.94f),
            tonalElevation = 10.dp,
            shadowElevation = 24.dp
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Cabecera
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.GraphicEq,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Audio Pipeline — Ruta de señal en vivo",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (songTitle.isNotBlank()) {
                            val trackSubtitle = if (songArtist.isNotBlank()) "$songTitle · $songArtist" else songTitle
                            Text(
                                text = trackSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "Cerrar Audio Pipeline")
                    }
                }

                HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.35f))

                // 3 nodos conectados verticalmente
                Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                    PipelineNodeRow(
                        icon = Icons.Filled.Memory,
                        accent = accent,
                        stepTitle = "FUENTE / DECODER",
                        badgeText = quality?.badgeLabel() ?: "En vivo",
                        connectTop = false,
                        connectBottom = true,
                        rows = listOf(
                            "Origen" to sourceOrigin,
                            "Códec" to codecLabel,
                            "Bitrate" to bitrateLabel,
                            "Sample Rate" to sourceRateLabel,
                            "Profundidad" to bitDepthLabel
                        )
                    )

                    PipelineNodeRow(
                        icon = Icons.Filled.Tune,
                        accent = if (equalizerState.isProcessingActive || normalizeVolume) colors.primary else colors.onSurfaceVariant,
                        stepTitle = "DSP (Nuvox Engine)",
                        badgeText = if (equalizerState.isProcessingActive || normalizeVolume) "Activo" else "Bypass",
                        connectTop = true,
                        connectBottom = true,
                        rows = listOf(
                            "Formato PCM" to pcmFormatLabel,
                            "Sample Rate" to dspSampleRateLabel,
                            "Preset de EQ" to eqPresetLabel,
                            "Atenuador vocal" to vocalLabel,
                            "Normalización" to normLabel,
                            "Estéreo" to stereoLabel
                        )
                    )

                    PipelineNodeRow(
                        icon = Icons.Filled.Speaker,
                        accent = accent,
                        stepTitle = "SALIDA (OUTPUT DEVICE)",
                        badgeText = driverLabel,
                        connectTop = true,
                        connectBottom = false,
                        rows = listOf(
                            "Driver de audio" to driverLabel,
                            "Dispositivo" to deviceName,
                            "Formato de salida" to outFormatSummary,
                            "Ruta de señal" to bitExactStatus
                        )
                    )
                }

                HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.35f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Telemetría en vivo desde libmpv · Esc para cerrar",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant
                    )
                    FilledTonalButton(onClick = onDismiss) {
                        Text("Listo")
                    }
                }
            }
        }
    }
}

@Composable
private fun PipelineNodeRow(
    icon: ImageVector,
    accent: Color,
    stepTitle: String,
    badgeText: String,
    connectTop: Boolean,
    connectBottom: Boolean,
    rows: List<Pair<String, String>>
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Carril vertical conectado
        Column(
            modifier = Modifier
                .width(34.dp)
                .fillMaxHeight(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .width(2.dp)
                    .height(14.dp)
                    .background(if (connectTop) accent.copy(alpha = 0.55f) else Color.Transparent)
            )
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.16f))
                    .border(1.5.dp, accent.copy(alpha = 0.7f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(16.dp)
                )
            }
            Box(
                modifier = Modifier
                    .width(2.dp)
                    .weight(1f)
                    .background(if (connectBottom) accent.copy(alpha = 0.45f) else Color.Transparent)
            )
        }

        // Tarjeta del nodo
        Surface(
            modifier = Modifier
                .weight(1f)
                .padding(bottom = if (connectBottom) 12.dp else 0.dp),
            shape = RoundedCornerShape(14.dp),
            color = colors.surfaceContainerLow.copy(alpha = 0.85f),
            border = androidx.compose.foundation.BorderStroke(
                width = 1.dp,
                color = colors.outlineVariant.copy(alpha = 0.45f)
            )
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stepTitle,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = accent,
                        letterSpacing = 0.6.sp
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(accent.copy(alpha = 0.14f))
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = badgeText,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = accent
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                rows.forEach { (label, value) ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                            modifier = Modifier.widthIn(min = 110.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = value,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Medium,
                            color = colors.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
