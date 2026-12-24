package com.marco.nuvox.desktop

import com.marco.nuvox.player.EQUALIZER_GAIN_STEP_DB
import com.marco.nuvox.player.EQUALIZER_MAX_GAIN_DB
import com.marco.nuvox.player.EQUALIZER_MIN_GAIN_DB
import com.marco.nuvox.player.MUSICAL_10_BAND_FREQUENCIES_HZ
import com.marco.nuvox.player.MUSICAL_10_BAND_PRESETS
import com.marco.nuvox.player.MusicalEqualizerPreset
import com.marco.nuvox.player.migrateEqualizerBandsDb
import com.marco.nuvox.player.recommendedAutoPreampDb
import com.marco.nuvox.player.snapEqualizerGainDb
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

internal const val DESKTOP_BASS_BOOST_MAX_DB = 8f
internal const val DESKTOP_STEREO_WIDTH_MIN = -1f
internal const val DESKTOP_STEREO_WIDTH_MAX = 1f
internal const val DESKTOP_STEREO_WIDTH_STEP = 0.1f

/** Frecuencias ISO musicales estándar de 10 bandas (32 Hz .. 16 kHz). */
internal val desktopEqualizerFrequencies: List<Int> = MUSICAL_10_BAND_FREQUENCIES_HZ

/** Presets integrados calibrados para las 10 bandas ISO musicales. */
internal val desktopEqualizerBuiltInPresets: List<MusicalEqualizerPreset> = MUSICAL_10_BAND_PRESETS

/** Frecuencias históricas del ecualizador anterior (usadas para migración transparente). */
internal val legacyDesktopEqualizerFrequencies: List<Int> =
    listOf(60, 170, 310, 600, 1000, 3000, 6000, 12000, 14000, 16000)

/** Presets históricos del ecualizador anterior (usados para migración transparente). */
internal val legacyDesktopEqualizerPresets: Map<String, List<Float>> = mapOf(
    "Flat" to "0 0 0 0 0 0 0 0 0 0",
    "Classical" to "0 0 0 0 0 0 -7.2 -7.2 -7.2 -9.6",
    "Club" to "0 0 8 5.6 5.6 5.6 3.2 0 0 0",
    "Dance" to "9.6 7.2 2.4 0 0 -5.6 -7.2 -7.2 0 0",
    "Full bass" to "-8 9.6 9.6 5.6 1.6 -4 -8 -10.4 -11.2 -11.2",
    "Full bass and treble" to "7.2 5.6 0 -7.2 -4.8 1.6 8 11.2 12 12",
    "Full treble" to "-9.6 -9.6 -9.6 -4 2.4 11.2 16 16 16 16.8",
    "Headphones" to "4.8 11.2 5.6 -3.2 -2.4 1.6 4.8 9.6 12.8 14.4",
    "Large Hall" to "10.4 10.4 5.6 5.6 0 -4.8 -4.8 -4.8 0 0",
    "Live" to "-4.8 0 4 5.6 5.6 5.6 4 2.4 2.4 2.4",
    "Party" to "7.2 7.2 0 0 0 0 0 0 7.2 7.2",
    "Pop" to "-1.6 4.8 7.2 8 5.6 0 -2.4 -2.4 -1.6 -1.6",
    "Reggae" to "0 0 0 -5.6 0 6.4 6.4 0 0 0",
    "Rock" to "8 4.8 -5.6 -8 -3.2 4 8.8 11.2 11.2 11.2",
    "Ska" to "-2.4 -4.8 -4 0 4 5.6 8.8 9.6 11.2 9.6",
    "Soft" to "4.8 1.6 0 -2.4 0 4 8 9.6 11.2 12",
    "Soft rock" to "4 4 2.4 0 -4 -5.6 -3.2 0 2.4 8.8",
    "Techno" to "8 5.6 0 -5.6 -4.8 0 8 9.6 9.6 8.8"
).mapValues { (_, gains) -> gains.split(' ').map(String::toFloat) }

internal val legacyPresetIdMap: Map<String, String> = mapOf(
    "Flat" to "flat",
    "Classical" to "classical",
    "Full bass" to "bass_boost",
    "Headphones" to "headphones_hifi",
    "Pop" to "pop",
    "Rock" to "rock",
    "Soft" to "late_night",
    "Techno" to "electronic",
    "Dance" to "electronic"
)

internal data class DesktopEqualizerProfile(
    val id: String,
    val name: String,
    val bands: List<Float>,
    val preampDb: Float = 0f,
    val bassBoostDb: Float = 0f,
    val stereoWidth: Float = 0f
)

internal data class DesktopEqualizerState(
    val enabled: Boolean = true,
    val presetId: String? = "flat",
    val bands: List<Float> = List(desktopEqualizerFrequencies.size) { 0f },
    val preampDb: Float = 0f,
    val autoPreamp: Boolean = true,
    val bassBoostDb: Float = 0f,
    val stereoWidth: Float = 0f,
    val vocalAttenuation: Boolean = false
) {
    fun normalized(): DesktopEqualizerState {
        val safeBands = List(desktopEqualizerFrequencies.size) { index ->
            snapEqualizerGainDb(bands.getOrElse(index) { 0f })
        }
        return copy(
            bands = safeBands,
            preampDb = snapEqualizerGainDb(preampDb),
            bassBoostDb = snapEqualizerGainDb(bassBoostDb, minDb = 0f, maxDb = DESKTOP_BASS_BOOST_MAX_DB),
            stereoWidth = snapStereoWidth(stereoWidth)
        )
    }

    /** True cuando el ecualizador o el atenuador vocal tienen algún efecto distinto de plano. */
    val isProcessingActive: Boolean
        get() = vocalAttenuation || (enabled && (
            bands.any { abs(it) >= 0.05f } ||
                abs(preampDb) >= 0.05f ||
                bassBoostDb >= 0.05f ||
                abs(stereoWidth) >= 0.05f
            ))
}

internal fun snapStereoWidth(value: Float): Float {
    if (!value.isFinite()) return 0f
    val clamped = value.coerceIn(DESKTOP_STEREO_WIDTH_MIN, DESKTOP_STEREO_WIDTH_MAX)
    val snapped = (clamped / DESKTOP_STEREO_WIDTH_STEP).roundToInt() * DESKTOP_STEREO_WIDTH_STEP
    return if (snapped == -0f) 0f else snapped.coerceIn(DESKTOP_STEREO_WIDTH_MIN, DESKTOP_STEREO_WIDTH_MAX)
}

internal fun autoPreampCompensationDb(state: DesktopEqualizerState): Float =
    if (!state.enabled || !state.autoPreamp) 0f
    else recommendedAutoPreampDb(state.bands, state.bassBoostDb)

internal fun effectiveDesktopPreampDb(state: DesktopEqualizerState): Float {
    if (!state.enabled) return 0f
    val total = state.preampDb + autoPreampCompensationDb(state)
    return snapEqualizerGainDb(total, minDb = -18f, maxDb = EQUALIZER_MAX_GAIN_DB, stepDb = EQUALIZER_GAIN_STEP_DB)
}

internal fun migrateLegacyEqualizerBands(legacyBands: List<Float>): List<Float> =
    migrateEqualizerBandsDb(legacyBands, legacyDesktopEqualizerFrequencies, desktopEqualizerFrequencies)

internal fun desktopAudioFilters(state: DesktopEqualizerState, normalize: Boolean): String {
    val clean = state.normalized()
    val preFilters = buildList {
        if (clean.enabled) {
            val effectivePreamp = effectiveDesktopPreampDb(clean)
            if (abs(effectivePreamp) >= 0.05f) {
                add("volume=${formatFilterNumber(effectivePreamp)}dB")
            }
            desktopEqualizerFrequencies.zip(clean.bands).forEach { (frequency, gain) ->
                if (abs(gain) >= 0.05f) {
                    add("equalizer=f=$frequency:t=o:w=1:g=${formatFilterNumber(gain)}")
                }
            }
            if (clean.bassBoostDb >= 0.05f) {
                add("bass=g=${formatFilterNumber(clean.bassBoostDb)}:f=85:t=q:w=0.7")
            }
            if (abs(clean.stereoWidth) >= 0.05f) {
                // m < 1.0 aplica crossfeed suave para auriculares; m > 1.0 amplía la escena estéreo.
                val m = if (clean.stereoWidth >= 0f) {
                    1.0f + clean.stereoWidth * 0.6f
                } else {
                    1.0f + clean.stereoWidth * 0.45f
                }
                add("extrastereo=m=${formatFilterNumber(m)}")
            }
        }
    }
    val postFilters = buildList {
        if (normalize) {
            add("dynaudnorm")
        }
        if (clean.enabled && clean.autoPreamp) {
            val hasBoost = clean.bands.any { it > 0.05f } || clean.bassBoostDb > 0.05f || clean.preampDb > 0.05f
            if (hasBoost) {
                add("alimiter=limit=0.95:attack=5:release=50:level=disabled")
            }
        }
    }

    if (!clean.vocalAttenuation) {
        val all = preFilters + postFilters
        return if (all.isEmpty()) "" else all.joinToString(",", "lavfi=[", "]")
    }

    // Crossover local de 3 bandas para Karaoke:
    // 1. Graves (< 220 Hz): intactos para conservar bombo y bajo con cuerpo.
    // 2. Banda vocal (220–4000 Hz): atenúa voz central (mlev=0.14) realzando acompañamiento estéreo (slev=1.40).
    // 3. Agudos y brillo (> 4000 Hz): preserva platillos y aire estéreo con realce suave de brillo (+1.8 dB @ 6.5 kHz).
    val chain1 = (preFilters + "asplit=3[vlo][vmid][vhi]").joinToString(",")
    val chain2 = "[vlo]lowpass=f=220[vbass]"
    val chain3 = "[vmid]highpass=f=220,lowpass=f=4000,stereotools=mlev=0.14:slev=1.40[vvocal]"
    val chain4 = "[vhi]highpass=f=4000,stereotools=mlev=0.75:slev=1.25,treble=g=1.8:f=6500[vtreble]"
    val postWithLimiter = if (postFilters.any { it.startsWith("alimiter=") }) {
        postFilters
    } else {
        postFilters + "alimiter=limit=0.95:attack=5:release=50:level=disabled"
    }
    val chain5 = (listOf("[vbass][vvocal][vtreble]amix=inputs=3:duration=shortest:normalize=0") + postWithLimiter).joinToString(",")
    return "lavfi=[$chain1;$chain2;$chain3;$chain4;$chain5]"
}

internal fun desktopAudioFilters(bands: List<Float>, preamp: Int, normalize: Boolean): String =
    desktopAudioFilters(
        state = DesktopEqualizerState(
            enabled = true,
            bands = bands,
            preampDb = preamp.toFloat(),
            autoPreamp = false
        ),
        normalize = normalize
    )

internal fun formatFilterNumber(value: Float): String {
    val rounded = (value * 100f).roundToInt() / 100f
    val normalized = if (rounded == -0f) 0f else rounded
    return if (normalized == normalized.toInt().toFloat()) {
        normalized.toInt().toString()
    } else {
        String.format(Locale.US, "%.2f", normalized).trimEnd('0').trimEnd('.')
    }
}

internal fun formatGainDb(value: Float): String {
    val snapped = snapEqualizerGainDb(value, minDb = -18f, maxDb = 18f)
    val prefix = if (snapped > 0f) "+" else ""
    return "$prefix${String.format(Locale.US, "%.1f", snapped)}"
}
