package com.marco.nuvox.player

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackLevelsTest {
    @Test fun qualityPrefersHighestAtOrBelowTargetAndFallsBackToLowestOverIt() {
        val streams = listOf(0, 256, 160, 128, 70, 50)
        assertEquals(256, streams.maxBy(AudioQuality.HIGH::rank))
        assertEquals(128, streams.maxBy(AudioQuality.NORMAL::rank))
        assertEquals(50, streams.maxBy(AudioQuality.DATA_SAVER::rank))
        assertEquals(70, listOf(0, 256, 70).maxBy(AudioQuality.DATA_SAVER::rank))
    }

    @Test fun replayGainUsesDecibelsAndSkipsInvalidOrPositiveGain() {
        assertEquals(0.501f, replayGainVolume("-6.0 dB"), 0.001f)
        for (tag in listOf(null, "NaN", "+20 dB", "abc")) {
            assertEquals(1f, replayGainVolume(tag), 0f)
        }
    }

    @Test fun fadesAreLimitedToMusicTransitionsAndBounded() {
        assertEquals(1_000L, transitionHalfMillis(2, 180_000L, live = false, repeatsTrack = false))
        assertEquals(0L, transitionHalfMillis(4, 900_000L, live = false, repeatsTrack = false))
        assertEquals(0L, transitionHalfMillis(4, 180_000L, live = true, repeatsTrack = false))
        assertEquals(0L, transitionHalfMillis(4, 180_000L, live = false, repeatsTrack = true))
        assertEquals(0.05f, transitionVolume(-1.0), 0f)
        assertEquals(1f, transitionVolume(2.0), 0f)
    }

    @Test fun overlappingCrossfadeDurationAndEqualPowerCurvesMaintainConstantPower() {
        assertEquals(6_000L, crossfadeOverlapMillis(6, 180_000L, live = false, repeatsTrack = false))
        assertEquals(11_000L, crossfadeOverlapMillis(12, 33_000L, live = false, repeatsTrack = false))
        assertEquals(0L, crossfadeOverlapMillis(0, 180_000L, live = false, repeatsTrack = false))
        assertEquals(0L, crossfadeOverlapMillis(6, 900_000L, live = false, repeatsTrack = false))
        assertEquals(0L, crossfadeOverlapMillis(6, 180_000L, live = true, repeatsTrack = false))
        assertEquals(0L, crossfadeOverlapMillis(6, 180_000L, live = false, repeatsTrack = true))

        assertEquals(1f, equalPowerFadeOut(0.0), 0.0001f)
        assertEquals(0f, equalPowerFadeIn(0.0), 0.0001f)
        assertEquals(0f, equalPowerFadeOut(1.0), 0.0001f)
        assertEquals(1f, equalPowerFadeIn(1.0), 0.0001f)

        for (p in listOf(0.0, 0.25, 0.5, 0.75, 1.0)) {
            val outV = equalPowerFadeOut(p)
            val inV = equalPowerFadeIn(p)
            assertEquals(1f, outV * outV + inV * inV, 0.001f)
        }
    }
}
