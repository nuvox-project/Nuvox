package com.marco.nuvox.player

import kotlin.math.ln
import kotlin.math.roundToInt

/** Frecuencias centrales ISO estándar de 10 bandas (en Hz). */
val ISO_10_BAND_FREQUENCIES_HZ: List<Int> = listOf(
    31, 62, 125, 250, 500, 1_000, 2_000, 4_000, 8_000, 16_000
)

/** Frecuencias de corte superiores correspondientes a cada banda ISO para DynamicsProcessing. */
val ISO_10_BAND_CUTOFF_HZ: List<Float> = listOf(
    44f, 88f, 177f, 355f, 710f, 1_420f, 2_840f, 5_680f, 11_360f, 20_000f
)

data class BuiltInEqualizerPreset(
    val id: String,
    val name: String,
    /** Niveles en millibels (100 mB = 1.0 dB) para las 10 bandas ISO. */
    val bandLevelsMb: List<Int>,
    val preampMb: Int = 0
)

val BUILT_IN_10_BAND_PRESETS: List<BuiltInEqualizerPreset> = listOf(
    BuiltInEqualizerPreset(
        id = "flat",
        name = "Plano",
        bandLevelsMb = listOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0)
    ),
    BuiltInEqualizerPreset(
        id = "bass_boost",
        name = "Graves Profundos",
        bandLevelsMb = listOf(650, 550, 400, 150, 0, -50, 0, 100, 150, 200),
        preampMb = -200
    ),
    BuiltInEqualizerPreset(
        id = "urban_turreo",
        name = "Urbano / RKT",
        bandLevelsMb = listOf(700, 650, 350, 0, -150, 0, 250, 350, 400, 300),
        preampMb = -250
    ),
    BuiltInEqualizerPreset(
        id = "rock",
        name = "Rock",
        bandLevelsMb = listOf(500, 380, 150, -150, -200, 100, 320, 450, 500, 450),
        preampMb = -150
    ),
    BuiltInEqualizerPreset(
        id = "pop",
        name = "Pop",
        bandLevelsMb = listOf(-100, 150, 350, 420, 250, 0, -100, 150, 280, 250),
        preampMb = -100
    ),
    BuiltInEqualizerPreset(
        id = "electronic",
        name = "Electrónica",
        bandLevelsMb = listOf(580, 480, 180, 0, -200, 150, 100, 280, 480, 550),
        preampMb = -200
    ),
    BuiltInEqualizerPreset(
        id = "vocal_podcast",
        name = "Voces / Podcast",
        bandLevelsMb = listOf(-300, -200, -50, 200, 420, 480, 380, 180, 0, -150)
    ),
    BuiltInEqualizerPreset(
        id = "acoustic",
        name = "Acústico",
        bandLevelsMb = listOf(350, 300, 150, 50, 180, 150, 280, 320, 350, 220),
        preampMb = -100
    ),
    BuiltInEqualizerPreset(
        id = "clarity",
        name = "Claridad HD",
        bandLevelsMb = listOf(200, 150, 0, -100, 0, 150, 300, 450, 550, 600),
        preampMb = -150
    ),
    BuiltInEqualizerPreset(
        id = "late_night",
        name = "Nocturno Suave",
        bandLevelsMb = listOf(-250, -150, 100, 200, 150, 100, 0, -150, -250, -350),
        preampMb = 150
    )
)

fun mapEqualizerBands(savedLevels: List<Int>, savedFrequencies: List<Int>, targetFrequencies: List<Int>): List<Int> {
    if (targetFrequencies.isEmpty()) return emptyList()
    if (savedLevels.isEmpty()) return List(targetFrequencies.size) { 0 }
    val measured = savedLevels.size == savedFrequencies.size && savedFrequencies.all { it > 0 }
    if (!measured) {
        // Antes se guardaban solo índices. Conservá la forma relativa de esa curva.
        return targetFrequencies.indices.map { index ->
            val position = index.toDouble() * savedLevels.lastIndex / targetFrequencies.lastIndex.coerceAtLeast(1)
            val left = position.toInt()
            interpolate(savedLevels[left], savedLevels[(left + 1).coerceAtMost(savedLevels.lastIndex)], position - left)
        }
    }
    val points = savedFrequencies.zip(savedLevels).distinctBy { it.first }.sortedBy { it.first }
    return targetFrequencies.map { frequency ->
        val right = points.indexOfFirst { it.first >= frequency }
        when {
            right < 0 -> points.last().second
            right == 0 -> points.first().second
            else -> {
                val (startHz, startLevel) = points[right - 1]
                val (endHz, endLevel) = points[right]
                val share = ln(frequency.toDouble() / startHz) / ln(endHz.toDouble() / startHz)
                interpolate(startLevel, endLevel, share)
            }
        }
    }
}

/**
 * Sugiere una atenuación automática de preamplificador (headroom negativo en millibels)
 * según el pico positivo máximo de las bandas cuando el usuario desea evitar saturación.
 */
fun recommendedHeadroomPreampMb(bandLevelsMb: List<Int>): Int {
    val maxBoost = bandLevelsMb.maxOrNull() ?: 0
    return if (maxBoost <= 150) 0 else -(maxBoost * 6 / 10).coerceAtMost(900)
}

/** Frecuencias centrales ISO musicales estándar de 10 bandas (en Hz) para escritorio y DSP fino. */
val MUSICAL_10_BAND_FREQUENCIES_HZ: List<Int> = listOf(
    32, 64, 125, 250, 500, 1_000, 2_000, 4_000, 8_000, 16_000
)

const val EQUALIZER_MIN_GAIN_DB: Float = -12f
const val EQUALIZER_MAX_GAIN_DB: Float = 12f
const val EQUALIZER_GAIN_STEP_DB: Float = 0.5f

data class MusicalEqualizerPreset(
    val id: String,
    val name: String,
    /** Ganancias en dB (-12.0..+12.0 en pasos de 0.5 dB) para las 10 bandas ISO musicales. */
    val bandGainsDb: List<Float>,
    val preampDb: Float = 0f,
    val bassBoostDb: Float = 0f,
    val stereoWidth: Float = 0f
)

val MUSICAL_10_BAND_PRESETS: List<MusicalEqualizerPreset> = listOf(
    MusicalEqualizerPreset(
        id = "flat",
        name = "Plano",
        bandGainsDb = listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)
    ),
    MusicalEqualizerPreset(
        id = "bass_boost",
        name = "Graves potentes",
        bandGainsDb = listOf(6.0f, 5.5f, 4.0f, 1.5f, 0f, -0.5f, 0f, 1.0f, 1.5f, 2.0f),
        bassBoostDb = 2.0f
    ),
    MusicalEqualizerPreset(
        id = "rock",
        name = "Rock",
        bandGainsDb = listOf(4.5f, 3.5f, 1.5f, -1.5f, -2.0f, 1.0f, 3.0f, 4.5f, 5.0f, 4.0f)
    ),
    MusicalEqualizerPreset(
        id = "pop",
        name = "Pop",
        bandGainsDb = listOf(-1.0f, 1.5f, 3.5f, 4.0f, 2.5f, 0f, -1.0f, 1.5f, 3.0f, 2.5f)
    ),
    MusicalEqualizerPreset(
        id = "electronic",
        name = "Electrónica",
        bandGainsDb = listOf(5.5f, 4.5f, 1.5f, 0f, -2.0f, 1.5f, 1.0f, 3.0f, 4.5f, 5.5f),
        bassBoostDb = 1.5f
    ),
    MusicalEqualizerPreset(
        id = "acoustic_folk",
        name = "Acústico / Folk",
        bandGainsDb = listOf(2.5f, 2.5f, 1.5f, 0.5f, 1.5f, 1.5f, 2.5f, 3.0f, 3.0f, 2.0f)
    ),
    MusicalEqualizerPreset(
        id = "vocal_podcast",
        name = "Vocal / Podcast",
        bandGainsDb = listOf(-3.5f, -2.5f, -0.5f, 2.0f, 4.0f, 4.5f, 3.5f, 1.5f, 0f, -1.5f)
    ),
    MusicalEqualizerPreset(
        id = "classical",
        name = "Clásica",
        bandGainsDb = listOf(3.0f, 2.0f, 1.0f, 0f, -0.5f, -0.5f, 0.5f, 2.0f, 3.0f, 3.5f)
    ),
    MusicalEqualizerPreset(
        id = "late_night",
        name = "Nocturno (bajo volumen)",
        bandGainsDb = listOf(2.5f, 2.0f, 1.0f, 1.5f, 1.0f, 0.5f, 0f, -1.5f, -2.5f, -3.5f),
        preampDb = -1.5f
    ),
    MusicalEqualizerPreset(
        id = "headphones_hifi",
        name = "Auriculares / Hi-Fi",
        bandGainsDb = listOf(3.0f, 2.5f, 1.0f, -0.5f, -1.0f, 0.5f, 1.5f, 2.5f, 3.5f, 3.0f),
        stereoWidth = -0.2f
    )
)

/** Ajusta una ganancia en dB al rango permitido y al paso fino (por defecto 0.5 dB). */
fun snapEqualizerGainDb(
    gainDb: Float,
    minDb: Float = EQUALIZER_MIN_GAIN_DB,
    maxDb: Float = EQUALIZER_MAX_GAIN_DB,
    stepDb: Float = EQUALIZER_GAIN_STEP_DB
): Float {
    if (!gainDb.isFinite()) return 0f
    val clamped = gainDb.coerceIn(minDb, maxDb)
    if (stepDb <= 0f) return clamped
    val snapped = (clamped / stepDb).roundToInt() * stepDb
    return if (snapped == -0f) 0f else snapped.coerceIn(minDb, maxDb)
}

/**
 * Remuestrea una curva guardada en dB desde frecuencias anteriores (por ejemplo el viejo EQ de 60..16000 Hz)
 * hacia las frecuencias ISO musicales actuales, manteniendo la forma en escala logarítmica.
 */
fun migrateEqualizerBandsDb(
    savedGainsDb: List<Float>,
    savedFrequenciesHz: List<Int>,
    targetFrequenciesHz: List<Int> = MUSICAL_10_BAND_FREQUENCIES_HZ
): List<Float> {
    if (targetFrequenciesHz.isEmpty()) return emptyList()
    if (savedGainsDb.isEmpty()) return List(targetFrequenciesHz.size) { 0f }
    val savedMb = savedGainsDb.map { (it.coerceIn(-24f, 24f) * 100f).roundToInt() }
    return mapEqualizerBands(savedMb, savedFrequenciesHz, targetFrequenciesHz)
        .map { mb -> snapEqualizerGainDb(mb / 100f) }
}

/**
 * Calcula la compensación automática de preamp (headroom negativo en dB) para evitar clipping digital
 * cuando una o más bandas (o el refuerzo de graves) superan 0 dB.
 */
fun recommendedAutoPreampDb(bandGainsDb: List<Float>, bassBoostDb: Float = 0f): Float {
    val maxBandBoost = bandGainsDb.maxOrNull()?.coerceAtLeast(0f) ?: 0f
    val safeBassBoost = bassBoostDb.coerceAtLeast(0f)
    val peakBoost = maxOf(maxBandBoost, safeBassBoost) + minOf(maxBandBoost, safeBassBoost) * 0.5f
    if (peakBoost < 0.25f) return 0f
    return -snapEqualizerGainDb(peakBoost, minDb = 0f, maxDb = EQUALIZER_MAX_GAIN_DB)
}

/** Etiqueta compacta para cada frecuencia del ecualizador (ej. 32, 64, 1k, 16k). */
fun formatEqualizerFrequency(hz: Int): String =
    if (hz >= 1_000 && hz % 1_000 == 0) "${hz / 1_000}k" else hz.toString()

private fun interpolate(from: Int, to: Int, share: Double): Int =
    (from * (1.0 - share) + to * share).roundToInt()
