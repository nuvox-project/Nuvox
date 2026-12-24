package com.marco.nuvox.desktop

import com.marco.nuvox.data.JsonFileKeyValueStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.Locale

class DesktopEqualizerTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @After
    fun restoreStore() {
        DesktopPreferences.reloadFromStore(null)
    }

    @Test
    fun flatCurveAndBypassGenerateExpectedLibmpvFilters() {
        val flat = DesktopEqualizerState()
        assertEquals("", desktopAudioFilters(flat, normalize = false))
        assertEquals("lavfi=[dynaudnorm]", desktopAudioFilters(flat, normalize = true))
        assertFalse(flat.isProcessingActive)

        val boostedBypassed = DesktopEqualizerState(
            enabled = false,
            bands = listOf(6f, 4f, 0f, 0f, 0f, 0f, 0f, 0f, 2f, 3f),
            preampDb = 2f,
            autoPreamp = true,
            bassBoostDb = 3f,
            stereoWidth = 0.5f
        )
        assertEquals("", desktopAudioFilters(boostedBypassed, normalize = false))
        assertEquals("lavfi=[dynaudnorm]", desktopAudioFilters(boostedBypassed, normalize = true))
        assertFalse(boostedBypassed.isProcessingActive)
    }

    @Test
    fun boostedCurveWithAutoPreampAddsHeadroomAndLimiterWithDotDecimals() {
        val previousLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("es-AR"))
            val state = DesktopEqualizerState(
                enabled = true,
                bands = listOf(5.5f, 3.0f, 0f, 0f, -1.5f, 0f, 0f, 0f, 2.5f, 0f),
                preampDb = 0f,
                autoPreamp = true,
                bassBoostDb = 2.0f,
                stereoWidth = 0.5f
            )
            assertTrue(state.isProcessingActive)
            assertEquals(-6.5f, autoPreampCompensationDb(state), 0.001f)
            assertEquals(-6.5f, effectiveDesktopPreampDb(state), 0.001f)

            val filter = desktopAudioFilters(state, normalize = false)
            assertTrue(filter.startsWith("lavfi=["))
            assertTrue(filter.endsWith("]"))
            assertTrue(filter.contains("volume=-6.5dB"))
            assertTrue(filter.contains("equalizer=f=32:t=o:w=1:g=5.5"))
            assertTrue(filter.contains("equalizer=f=500:t=o:w=1:g=-1.5"))
            assertTrue(filter.contains("bass=g=2:f=85:t=q:w=0.7"))
            assertTrue(filter.contains("extrastereo=m=1.3"))
            assertTrue(filter.contains("alimiter=limit=0.95:attack=5:release=50:level=disabled"))
        } finally {
            Locale.setDefault(previousLocale)
        }
    }

    @Test
    fun disablingAutoPreampSkipsHeadroomCompensationAndLimiter() {
        val state = DesktopEqualizerState(
            enabled = true,
            bands = listOf(6f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
            preampDb = 0f,
            autoPreamp = false
        )
        assertEquals(0f, autoPreampCompensationDb(state), 0.001f)
        assertEquals(0f, effectiveDesktopPreampDb(state), 0.001f)
        val filter = desktopAudioFilters(state, normalize = false)
        assertEquals("lavfi=[equalizer=f=32:t=o:w=1:g=6]", filter)
    }

    @Test
    fun preferencesPersistAndReloadBandsBypassPreampAndCustomProfiles() {
        val prefsFile = File(tempFolder.root, "desktop_playback.json")
        DesktopPreferences.reloadFromStore(JsonFileKeyValueStore(prefsFile))

        DesktopPreferences.updateEqualizerBand(0, 4.5f)
        DesktopPreferences.updateEqualizerBand(9, -2.5f)
        DesktopPreferences.updateEqualizerPreamp(1.5f)
        DesktopPreferences.updateEqualizerAutoPreamp(false)
        DesktopPreferences.updateEqualizerBassBoost(3.0f)
        DesktopPreferences.updateEqualizerStereoWidth(-0.4f)
        DesktopPreferences.updateEqualizerEnabled(false)

        val saved = DesktopPreferences.saveCustomEqualizerProfile("Mis Auriculares")
        assertNotNull(saved)
        val profileId = saved!!.id

        DesktopPreferences.reloadFromStore(JsonFileKeyValueStore(prefsFile))
        assertFalse(DesktopPreferences.equalizerEnabled)
        assertEquals(profileId, DesktopPreferences.equalizerPresetId)
        assertEquals(4.5f, DesktopPreferences.equalizerBands[0], 0.001f)
        assertEquals(-2.5f, DesktopPreferences.equalizerBands[9], 0.001f)
        assertEquals(1.5f, DesktopPreferences.equalizerPreampDb, 0.001f)
        assertFalse(DesktopPreferences.equalizerAutoPreamp)
        assertEquals(3.0f, DesktopPreferences.equalizerBassBoostDb, 0.001f)
        assertEquals(-0.4f, DesktopPreferences.equalizerStereoWidth, 0.001f)
        assertEquals(1, DesktopPreferences.equalizerCustomProfiles.size)
        assertEquals("Mis Auriculares", DesktopPreferences.equalizerCustomProfiles.first().name)

        // Renombrar perfil personalizado
        assertTrue(DesktopPreferences.renameCustomEqualizerProfile(profileId, "Estudio Nocturno"))
        DesktopPreferences.reloadFromStore(JsonFileKeyValueStore(prefsFile))
        assertEquals("Estudio Nocturno", DesktopPreferences.equalizerCustomProfiles.first().name)

        // Seleccionar un preset integrado y luego volver al perfil personalizado
        assertTrue(DesktopPreferences.selectEqualizerPreset("rock"))
        assertEquals("rock", DesktopPreferences.equalizerPresetId)
        assertTrue(DesktopPreferences.selectEqualizerPreset(profileId))
        assertEquals(4.5f, DesktopPreferences.equalizerBands[0], 0.001f)

        // Eliminar perfil personalizado conserva la curva activa pero limpia presetId
        assertTrue(DesktopPreferences.deleteCustomEqualizerProfile(profileId))
        DesktopPreferences.reloadFromStore(JsonFileKeyValueStore(prefsFile))
        assertTrue(DesktopPreferences.equalizerCustomProfiles.isEmpty())
        assertNull(DesktopPreferences.equalizerPresetId)
        assertEquals(4.5f, DesktopPreferences.equalizerBands[0], 0.001f)
    }

    @Test
    fun migratesLegacyCustomBandsAndPreampSafelyOnce() {
        val prefsFile = File(tempFolder.root, "desktop_playback.json")
        val legacyAudio = JsonFileKeyValueStore(File(tempFolder.root, "desktop_audio.json"))
        val legacyLayout = JsonFileKeyValueStore(File(tempFolder.root, "desktop_layout.json"))

        legacyAudio.edit {
            putString("equalizerBands", "8,6,2,0,-2,1,4,8,10,15")
        }
        legacyLayout.edit {
            putString("preamp", "-3")
        }

        DesktopPreferences.reloadFromStore(JsonFileKeyValueStore(prefsFile))
        val migrated = DesktopPreferences.migrateLegacyEqualizerIfNeeded(legacyAudio, legacyLayout)
        assertTrue(migrated)
        assertNull(DesktopPreferences.equalizerPresetId)
        assertEquals(-3.0f, DesktopPreferences.equalizerPreampDb, 0.001f)
        assertEquals(10, DesktopPreferences.equalizerBands.size)
        assertEquals(8.0f, DesktopPreferences.equalizerBands[0], 0.001f)
        assertEquals(12.0f, DesktopPreferences.equalizerBands.last(), 0.001f)

        // No debe sobrescribir cambios posteriores al volver a ejecutarse
        DesktopPreferences.updateEqualizerPreamp(2.0f)
        assertFalse(DesktopPreferences.migrateLegacyEqualizerIfNeeded(legacyAudio, legacyLayout))
        assertEquals(2.0f, DesktopPreferences.equalizerPreampDb, 0.001f)
    }

    @Test
    fun migratesLegacyNamedPresetToEquivalentIsoPreset() {
        val prefsFile = File(tempFolder.root, "desktop_playback.json")
        val legacyAudio = JsonFileKeyValueStore(File(tempFolder.root, "desktop_audio.json"))
        legacyAudio.edit { putString("equalizer", "Rock") }

        DesktopPreferences.reloadFromStore(JsonFileKeyValueStore(prefsFile))
        assertTrue(DesktopPreferences.migrateLegacyEqualizerIfNeeded(legacyAudio, null))
        assertEquals("rock", DesktopPreferences.equalizerPresetId)
        assertEquals(
            desktopEqualizerBuiltInPresets.first { it.id == "rock" }.bandGainsDb,
            DesktopPreferences.equalizerBands
        )
    }

    @Test
    fun embeddedLibmpvAcceptsGeneratedAudioFilterChains() {
        val dll = listOf(
            File("native/win-x64/libmpv-2.dll"),
            File("desktop/native/win-x64/libmpv-2.dll")
        ).firstOrNull { it.isFile }
        Assume.assumeTrue("libmpv-2.dll no disponible en este entorno de test", dll != null)

        MpvPlayer().use { mpv ->
            val fullChain = desktopAudioFilters(
                DesktopEqualizerState(
                    enabled = true,
                    bands = listOf(4.5f, 3.0f, 1.5f, 0f, -1.5f, 0f, 2.0f, 3.5f, 4.0f, 2.5f),
                    preampDb = 1.0f,
                    autoPreamp = true,
                    bassBoostDb = 2.5f,
                    stereoWidth = 0.4f
                ),
                normalize = false
            )
            assertTrue("libmpv rechazó cadena completa: $fullChain", mpv.setEqualizer(fullChain))

            val crossfeedChain = desktopAudioFilters(
                DesktopEqualizerState(
                    enabled = true,
                    bands = List(10) { 0f },
                    stereoWidth = -0.5f
                ),
                normalize = true
            )
            assertTrue("libmpv rechazó crossfeed + dynaudnorm: $crossfeedChain", mpv.setEqualizer(crossfeedChain))

            // Atenuador vocal local 3 bandas (Karaoke) solo, incluso con EQ en bypass
            val vocalOnlyChain = desktopAudioFilters(
                DesktopEqualizerState(
                    enabled = false,
                    vocalAttenuation = true
                ),
                normalize = false
            )
            assertTrue(vocalOnlyChain.contains("asplit=3[vlo][vmid][vhi]"))
            assertTrue(vocalOnlyChain.contains("lowpass=f=220[vbass]"))
            assertTrue(vocalOnlyChain.contains("highpass=f=220,lowpass=f=4000,stereotools=mlev=0.14:slev=1.40[vvocal]"))
            assertTrue(vocalOnlyChain.contains("highpass=f=4000,stereotools=mlev=0.75:slev=1.25,treble=g=1.8:f=6500[vtreble]"))
            assertTrue(vocalOnlyChain.contains("amix=inputs=3:duration=shortest:normalize=0"))
            assertTrue(vocalOnlyChain.contains("alimiter=limit=0.95:attack=5:release=50:level=disabled"))
            assertTrue("libmpv rechazó atenuador vocal 3 bandas solo: $vocalOnlyChain", mpv.setEqualizer(vocalOnlyChain))

            // Atenuador vocal 3 bandas combinado con Ecualizador Pro + dynaudnorm + alimiter
            val vocalPlusEqChain = desktopAudioFilters(
                DesktopEqualizerState(
                    enabled = true,
                    bands = listOf(4.0f, 2.5f, 0f, -1.0f, 0f, 0f, 1.5f, 2.0f, 3.0f, 1.5f),
                    preampDb = 0.5f,
                    autoPreamp = true,
                    bassBoostDb = 2.0f,
                    stereoWidth = 0.3f,
                    vocalAttenuation = true
                ),
                normalize = true
            )
            assertTrue(vocalPlusEqChain.contains("equalizer=f=32:t=o:w=1:g=4"))
            assertTrue(vocalPlusEqChain.contains("stereotools=mlev=0.14:slev=1.40"))
            assertTrue(vocalPlusEqChain.contains("treble=g=1.8:f=6500"))
            assertTrue(vocalPlusEqChain.contains("amix=inputs=3:duration=shortest:normalize=0"))
            assertTrue(vocalPlusEqChain.contains("dynaudnorm"))
            assertTrue(vocalPlusEqChain.contains("alimiter="))
            assertTrue("libmpv rechazó atenuador vocal 3 bandas + EQ Pro: $vocalPlusEqChain", mpv.setEqualizer(vocalPlusEqChain))

            assertTrue("libmpv rechazó bypass vacío", mpv.setEqualizer(""))
        }
    }

    @Test
    fun persistsPerTrackLyricsOffsetAndVocalAttenuationInDesktopPreferences() {
        val prefsFile = File(tempFolder.root, "desktop_playback.json")
        DesktopPreferences.reloadFromStore(JsonFileKeyValueStore(prefsFile))

        assertEquals(0L, DesktopPreferences.lyricsOffsetForTrack("vid_karaoke_1"))
        assertFalse(DesktopPreferences.equalizerVocalAttenuation)

        DesktopPreferences.updateTrackLyricsOffset("vid_karaoke_1", -1500L)
        DesktopPreferences.updateTrackLyricsOffset("vid_karaoke_2", 1000L)
        DesktopPreferences.updateEqualizerVocalAttenuation(true)

        DesktopPreferences.reloadFromStore(JsonFileKeyValueStore(prefsFile))
        assertEquals(-1500L, DesktopPreferences.lyricsOffsetForTrack("vid_karaoke_1"))
        assertEquals(1000L, DesktopPreferences.lyricsOffsetForTrack("vid_karaoke_2"))
        assertEquals(0L, DesktopPreferences.lyricsOffsetForTrack("vid_other"))
        assertTrue(DesktopPreferences.equalizerVocalAttenuation)
        assertTrue(DesktopPreferences.equalizerState.vocalAttenuation)
        assertTrue(DesktopPreferences.equalizerState.isProcessingActive)

        DesktopPreferences.resetTrackLyricsOffset("vid_karaoke_1")
        DesktopPreferences.reloadFromStore(JsonFileKeyValueStore(prefsFile))
        assertEquals(0L, DesktopPreferences.lyricsOffsetForTrack("vid_karaoke_1"))
        assertEquals(1000L, DesktopPreferences.lyricsOffsetForTrack("vid_karaoke_2"))
    }
}
