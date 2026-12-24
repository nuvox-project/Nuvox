package com.marco.nuvox.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EqualizerCurveTest {
    @Test fun mapsSavedCurveBetweenDevicesOnLogFrequencyScale() {
        assertEquals(listOf(0, 300, 600, 600),
            mapEqualizerBands(listOf(600, 0), listOf(400, 100), listOf(50, 200, 400, 800)))
    }

    @Test fun keepsLegacyLevelsAndResamplesRatherThanResettingTheProfile() {
        assertEquals(listOf(400, -400), mapEqualizerBands(listOf(400, -400), emptyList(), listOf(100, 1_000)))
        assertEquals(listOf(400, 0, -400),
            mapEqualizerBands(listOf(400, -400), emptyList(), listOf(100, 300, 1_000)))
    }

    @Test fun builtInTenBandPresetsHaveValidIsoGeometryAndHeadroomCalculation() {
        assertEquals(10, ISO_10_BAND_FREQUENCIES_HZ.size)
        assertEquals(10, ISO_10_BAND_CUTOFF_HZ.size)
        assertEquals(ISO_10_BAND_FREQUENCIES_HZ.sorted(), ISO_10_BAND_FREQUENCIES_HZ)

        for (preset in BUILT_IN_10_BAND_PRESETS) {
            assertEquals(preset.id, 10, preset.bandLevelsMb.size)
            assertTrue(preset.id, preset.preampMb in -1200..1200)
            assertTrue(preset.id, preset.bandLevelsMb.all { it in -1500..1500 })

            // Al mapear un preset de 10 bandas a un dispositivo clásico de 5 bandas, conserva las 5 bandas
            val mapped5 = mapEqualizerBands(preset.bandLevelsMb, ISO_10_BAND_FREQUENCIES_HZ, listOf(60, 230, 910, 3600, 14000))
            assertEquals(5, mapped5.size)
        }

        assertEquals(0, recommendedHeadroomPreampMb(listOf(0, 100, -200)))
        assertEquals(-360, recommendedHeadroomPreampMb(listOf(600, 300, 0)))
        assertEquals(-900, recommendedHeadroomPreampMb(listOf(1500, 1200, 0)))
    }

    @Test fun musicalTenBandPresetsAndHelpersAreValid() {
        assertEquals(
            listOf(32, 64, 125, 250, 500, 1_000, 2_000, 4_000, 8_000, 16_000),
            MUSICAL_10_BAND_FREQUENCIES_HZ
        )
        assertEquals(10, MUSICAL_10_BAND_PRESETS.size)
        for (preset in MUSICAL_10_BAND_PRESETS) {
            assertEquals(preset.id, 10, preset.bandGainsDb.size)
            assertTrue(preset.id, preset.bandGainsDb.all { it in EQUALIZER_MIN_GAIN_DB..EQUALIZER_MAX_GAIN_DB })
            assertTrue(preset.id, preset.preampDb in EQUALIZER_MIN_GAIN_DB..EQUALIZER_MAX_GAIN_DB)
            assertEquals(preset.id, preset.bandGainsDb, preset.bandGainsDb.map { snapEqualizerGainDb(it) })
        }

        assertEquals(3.5f, snapEqualizerGainDb(3.4f), 0.001f)
        assertEquals(-12.0f, snapEqualizerGainDb(-18.0f), 0.001f)
        assertEquals(12.0f, snapEqualizerGainDb(15.2f), 0.001f)
        assertEquals(0.0f, snapEqualizerGainDb(Float.NaN), 0.001f)

        assertEquals(0.0f, recommendedAutoPreampDb(listOf(0f, -2f, -4f)), 0.001f)
        assertEquals(-6.0f, recommendedAutoPreampDb(listOf(6f, 3f, 0f)), 0.001f)
        assertEquals(-7.0f, recommendedAutoPreampDb(listOf(6f, 3f, 0f), bassBoostDb = 2f), 0.001f)

        val migrated = migrateEqualizerBandsDb(
            savedGainsDb = listOf(8f, 4f, 0f, -4f, -2f, 2f, 6f, 10f, 12f, 14f),
            savedFrequenciesHz = listOf(60, 170, 310, 600, 1000, 3000, 6000, 12000, 14000, 16000)
        )
        assertEquals(10, migrated.size)
        assertTrue(migrated.all { it in EQUALIZER_MIN_GAIN_DB..EQUALIZER_MAX_GAIN_DB })
        assertEquals(8.0f, migrated[0], 0.001f)
        assertEquals(12.0f, migrated.last(), 0.001f)

        assertEquals("32", formatEqualizerFrequency(32))
        assertEquals("500", formatEqualizerFrequency(500))
        assertEquals("1k", formatEqualizerFrequency(1_000))
        assertEquals("16k", formatEqualizerFrequency(16_000))
    }
}
