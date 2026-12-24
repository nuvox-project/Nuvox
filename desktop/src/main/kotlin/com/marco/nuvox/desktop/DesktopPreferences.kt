package com.marco.nuvox.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.marco.nuvox.data.KeyValueStore
import com.marco.nuvox.data.KeyValueStores
import com.marco.nuvox.player.AudioQuality
import com.marco.nuvox.player.snapEqualizerGainDb
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.UUID

internal object DesktopPreferences {
    private const val KEY_HAS_SEEN_WELCOME = "hasSeenWelcomeCover"
    private const val KEY_SHOW_WELCOME_ON_STARTUP = "showWelcomeOnStartup"
    private const val KEY_EQ_ENABLED = "eqEnabled"
    private const val KEY_EQ_PRESET_ID = "eqPresetId"
    private const val KEY_EQ_BANDS = "eqBands"
    private const val KEY_EQ_PREAMP_DB = "eqPreampDb"
    private const val KEY_EQ_AUTO_PREAMP = "eqAutoPreamp"
    private const val KEY_EQ_BASS_BOOST_DB = "eqBassBoostDb"
    private const val KEY_EQ_STEREO_WIDTH = "eqStereoWidth"
    private const val KEY_EQ_VOCAL_ATTENUATION = "eqVocalAttenuation"
    private const val KEY_EQ_CUSTOM_PROFILES = "eqCustomProfiles"
    private const val KEY_EQ_MIGRATED = "eqMigratedV2"
    private const val KEY_TRACK_LYRICS_OFFSETS = "trackLyricsOffsets"
    private const val KEY_PREFER_HIFI_FLAC = "preferHiFiFlac"
    private const val KEY_CUSTOM_HIFI_MIRROR_URL = "customHiFiMirrorUrl"
    private const val KEY_CONNECT_ENABLED = "connectEnabled"
    private const val KEY_CONNECT_GUEST_MODE = "connectGuestMode"
    private const val KEY_CONNECT_PREFERRED_IP = "connectPreferredIp"
    private const val MAX_TRACK_LYRICS_OFFSETS = 500

    const val LYRICS_OFFSET_MIN_MS = -15_000L
    const val LYRICS_OFFSET_MAX_MS = 15_000L

    private var storeOverride: KeyValueStore? = null
    private val defaultStore by lazy { KeyValueStores.get(dataDir, "desktop_playback") }
    private val store: KeyValueStore get() = storeOverride ?: defaultStore

    val videoHeights = listOf(0, 1080, 720, 480, 360)
    val lyricsOffsets = listOf(-1000L, -500L, 0L, 350L, 500L, 1000L)
    val defaultAudioDownloads: File get() = File(dataDir.parentFile, "downloads")

    var audioQuality by mutableStateOf(
        AudioQuality.entries.firstOrNull { it.name == store.getString("audioQuality") } ?: AudioQuality.HIGH
    )
        private set
    var preferHiFiFlac by mutableStateOf(store.getBoolean(KEY_PREFER_HIFI_FLAC, true))
        private set
    var customHiFiMirrorUrl by mutableStateOf(store.getString(KEY_CUSTOM_HIFI_MIRROR_URL).orEmpty())
        private set
    var maxVideoHeight by mutableStateOf(store.getString("videoHeight")?.toIntOrNull()?.takeIf { it in videoHeights } ?: 0)
        private set
    var hardwareDecoding by mutableStateOf(store.getBoolean("hardwareDecoding", true))
        private set
    var miniPlayerOnMinimize by mutableStateOf(store.getBoolean("miniPlayerOnMinimize", true))
        private set
    var lyricsOffsetMs by mutableStateOf(store.getString("lyricsOffsetMs")?.toLongOrNull()?.takeIf { it in lyricsOffsets } ?: 0L)
        private set
    private var downloadFolder by mutableStateOf(store.getString("downloadFolder")?.takeIf(String::isNotBlank)?.let(::File))
    var hasSeenWelcomeCover by mutableStateOf(store.getBoolean(KEY_HAS_SEEN_WELCOME, false))
        private set
    var showWelcomeOnStartup by mutableStateOf(store.getBoolean(KEY_SHOW_WELCOME_ON_STARTUP, false))
        private set

    var equalizerEnabled by mutableStateOf(store.getBoolean(KEY_EQ_ENABLED, true))
        private set
    var equalizerPresetId by mutableStateOf(readPresetId(store))
        private set
    var equalizerBands by mutableStateOf(readBands(store))
        private set
    var equalizerPreampDb by mutableStateOf(readPreampDb(store))
        private set
    var equalizerAutoPreamp by mutableStateOf(store.getBoolean(KEY_EQ_AUTO_PREAMP, true))
        private set
    var equalizerBassBoostDb by mutableStateOf(readBassBoostDb(store))
        private set
    var equalizerStereoWidth by mutableStateOf(readStereoWidth(store))
        private set
    var equalizerVocalAttenuation by mutableStateOf(store.getBoolean(KEY_EQ_VOCAL_ATTENUATION, false))
        private set
    var equalizerCustomProfiles by mutableStateOf(readCustomProfiles(store))
        private set
    var trackLyricsOffsets by mutableStateOf(readTrackLyricsOffsets(store))
        private set
    var connectEnabled by mutableStateOf(store.getBoolean(KEY_CONNECT_ENABLED, false))
        private set
    var connectGuestMode by mutableStateOf(store.getBoolean(KEY_CONNECT_GUEST_MODE, false))
        private set
    var connectPreferredIp by mutableStateOf(store.getString(KEY_CONNECT_PREFERRED_IP).orEmpty())
        private set

    val equalizerState: DesktopEqualizerState
        get() = DesktopEqualizerState(
            enabled = equalizerEnabled,
            presetId = equalizerPresetId,
            bands = equalizerBands,
            preampDb = equalizerPreampDb,
            autoPreamp = equalizerAutoPreamp,
            bassBoostDb = equalizerBassBoostDb,
            stereoWidth = equalizerStereoWidth,
            vocalAttenuation = equalizerVocalAttenuation
        )

    val audioDownloads: File get() = downloadFolder ?: defaultAudioDownloads
    val videoDownloads: File get() = File(downloadFolder ?: dataDir.parentFile, "Tube")

    fun updateAudioQuality(value: AudioQuality) {
        store.edit { putString("audioQuality", value.name) }
        audioQuality = value
    }

    fun updatePreferHiFiFlac(value: Boolean) {
        store.edit { putBoolean(KEY_PREFER_HIFI_FLAC, value) }
        preferHiFiFlac = value
    }

    fun updateCustomHiFiMirrorUrl(value: String) {
        val clean = value.trim()
        store.edit {
            if (clean.isEmpty()) remove(KEY_CUSTOM_HIFI_MIRROR_URL)
            else putString(KEY_CUSTOM_HIFI_MIRROR_URL, clean)
        }
        customHiFiMirrorUrl = clean
    }

    fun updateVideoHeight(value: Int) {
        store.edit { putString("videoHeight", value.toString()) }
        maxVideoHeight = value
    }

    fun updateHardwareDecoding(value: Boolean) {
        store.edit { putBoolean("hardwareDecoding", value) }
        hardwareDecoding = value
    }

    fun updateMiniPlayerOnMinimize(value: Boolean) {
        store.edit { putBoolean("miniPlayerOnMinimize", value) }
        miniPlayerOnMinimize = value
    }

    fun updateLyricsOffset(value: Long) {
        store.edit { putString("lyricsOffsetMs", value.toString()) }
        lyricsOffsetMs = value
    }

    fun lyricsOffsetForTrack(trackId: String?): Long {
        val cleanId = trackId?.trim().orEmpty()
        if (cleanId.isEmpty()) return lyricsOffsetMs
        return trackLyricsOffsets[cleanId] ?: lyricsOffsetMs
    }

    fun updateTrackLyricsOffset(trackId: String?, offsetMs: Long): Long {
        val clamped = offsetMs.coerceIn(LYRICS_OFFSET_MIN_MS, LYRICS_OFFSET_MAX_MS)
        val cleanId = trackId?.trim().orEmpty()
        if (cleanId.isEmpty()) {
            updateLyricsOffset(clamped)
            return clamped
        }
        val next = LinkedHashMap(trackLyricsOffsets)
        if (clamped == lyricsOffsetMs) {
            next.remove(cleanId)
        } else {
            next.remove(cleanId)
            next[cleanId] = clamped
            while (next.size > MAX_TRACK_LYRICS_OFFSETS) {
                val oldestKey = next.keys.firstOrNull() ?: break
                next.remove(oldestKey)
            }
        }
        store.edit {
            if (next.isEmpty()) remove(KEY_TRACK_LYRICS_OFFSETS)
            else putString(KEY_TRACK_LYRICS_OFFSETS, encodeTrackLyricsOffsets(next))
        }
        trackLyricsOffsets = next
        return clamped
    }

    fun resetTrackLyricsOffset(trackId: String?): Long =
        updateTrackLyricsOffset(trackId, 0L)

    fun updateDownloadFolder(folder: File?) {
        val selected = folder?.canonicalFile
        if (selected != null && (!selected.isDirectory || !selected.canWrite())) {
            throw IOException("Elegí una carpeta con permiso de escritura.")
        }
        store.edit {
            if (selected == null) remove("downloadFolder") else putString("downloadFolder", selected.path)
        }
        downloadFolder = selected
    }

    fun updateWelcomeCover(hasSeen: Boolean, showOnStartup: Boolean) {
        store.edit {
            putBoolean(KEY_HAS_SEEN_WELCOME, hasSeen)
            putBoolean(KEY_SHOW_WELCOME_ON_STARTUP, showOnStartup)
        }
        hasSeenWelcomeCover = hasSeen
        showWelcomeOnStartup = showOnStartup
    }

    fun updateShowWelcomeOnStartup(value: Boolean) {
        store.edit { putBoolean(KEY_SHOW_WELCOME_ON_STARTUP, value) }
        showWelcomeOnStartup = value
    }

    fun updateConnectEnabled(value: Boolean) {
        store.edit { putBoolean(KEY_CONNECT_ENABLED, value) }
        connectEnabled = value
    }

    fun updateConnectGuestMode(value: Boolean) {
        store.edit { putBoolean(KEY_CONNECT_GUEST_MODE, value) }
        connectGuestMode = value
    }

    fun updateConnectPreferredIp(ip: String) {
        val clean = ip.trim()
        store.edit {
            if (clean.isEmpty()) remove(KEY_CONNECT_PREFERRED_IP)
            else putString(KEY_CONNECT_PREFERRED_IP, clean)
        }
        connectPreferredIp = clean
    }

    fun updateEqualizerEnabled(enabled: Boolean) {
        store.edit { putBoolean(KEY_EQ_ENABLED, enabled) }
        equalizerEnabled = enabled
    }

    fun updateEqualizerBand(index: Int, gainDb: Float) {
        if (index !in desktopEqualizerFrequencies.indices) return
        val snapped = snapEqualizerGainDb(gainDb)
        val updated = equalizerBands.toMutableList().apply { this[index] = snapped }
        store.edit {
            putString(KEY_EQ_BANDS, encodeBands(updated))
            remove(KEY_EQ_PRESET_ID)
        }
        equalizerBands = updated
        equalizerPresetId = null
    }

    fun updateEqualizerBands(bands: List<Float>, presetId: String? = null) {
        val normalized = List(desktopEqualizerFrequencies.size) { index ->
            snapEqualizerGainDb(bands.getOrElse(index) { 0f })
        }
        store.edit {
            putString(KEY_EQ_BANDS, encodeBands(normalized))
            if (presetId == null) remove(KEY_EQ_PRESET_ID) else putString(KEY_EQ_PRESET_ID, presetId)
        }
        equalizerBands = normalized
        equalizerPresetId = presetId
    }

    fun selectEqualizerPreset(presetId: String): Boolean {
        val builtIn = desktopEqualizerBuiltInPresets.firstOrNull { it.id == presetId }
        if (builtIn != null) {
            val bands = builtIn.bandGainsDb.map { snapEqualizerGainDb(it) }
            val preamp = snapEqualizerGainDb(builtIn.preampDb)
            val bass = snapEqualizerGainDb(builtIn.bassBoostDb, minDb = 0f, maxDb = DESKTOP_BASS_BOOST_MAX_DB)
            val stereo = snapStereoWidth(builtIn.stereoWidth)
            store.edit {
                putString(KEY_EQ_PRESET_ID, builtIn.id)
                putString(KEY_EQ_BANDS, encodeBands(bands))
                putString(KEY_EQ_PREAMP_DB, preamp.toString())
                putString(KEY_EQ_BASS_BOOST_DB, bass.toString())
                putString(KEY_EQ_STEREO_WIDTH, stereo.toString())
            }
            equalizerPresetId = builtIn.id
            equalizerBands = bands
            equalizerPreampDb = preamp
            equalizerBassBoostDb = bass
            equalizerStereoWidth = stereo
            return true
        }
        val custom = equalizerCustomProfiles.firstOrNull { it.id == presetId } ?: return false
        val bands = custom.bands.map { snapEqualizerGainDb(it) }
        val preamp = snapEqualizerGainDb(custom.preampDb)
        val bass = snapEqualizerGainDb(custom.bassBoostDb, minDb = 0f, maxDb = DESKTOP_BASS_BOOST_MAX_DB)
        val stereo = snapStereoWidth(custom.stereoWidth)
        store.edit {
            putString(KEY_EQ_PRESET_ID, custom.id)
            putString(KEY_EQ_BANDS, encodeBands(bands))
            putString(KEY_EQ_PREAMP_DB, preamp.toString())
            putString(KEY_EQ_BASS_BOOST_DB, bass.toString())
            putString(KEY_EQ_STEREO_WIDTH, stereo.toString())
        }
        equalizerPresetId = custom.id
        equalizerBands = bands
        equalizerPreampDb = preamp
        equalizerBassBoostDb = bass
        equalizerStereoWidth = stereo
        return true
    }

    fun updateEqualizerPreamp(preampDb: Float) {
        val snapped = snapEqualizerGainDb(preampDb)
        store.edit { putString(KEY_EQ_PREAMP_DB, snapped.toString()) }
        equalizerPreampDb = snapped
    }

    fun updateEqualizerAutoPreamp(enabled: Boolean) {
        store.edit { putBoolean(KEY_EQ_AUTO_PREAMP, enabled) }
        equalizerAutoPreamp = enabled
    }

    fun updateEqualizerBassBoost(gainDb: Float) {
        val snapped = snapEqualizerGainDb(gainDb, minDb = 0f, maxDb = DESKTOP_BASS_BOOST_MAX_DB)
        store.edit { putString(KEY_EQ_BASS_BOOST_DB, snapped.toString()) }
        equalizerBassBoostDb = snapped
    }

    fun updateEqualizerStereoWidth(width: Float) {
        val snapped = snapStereoWidth(width)
        store.edit { putString(KEY_EQ_STEREO_WIDTH, snapped.toString()) }
        equalizerStereoWidth = snapped
    }

    fun updateEqualizerVocalAttenuation(enabled: Boolean) {
        store.edit { putBoolean(KEY_EQ_VOCAL_ATTENUATION, enabled) }
        equalizerVocalAttenuation = enabled
    }

    fun saveCustomEqualizerProfile(name: String): DesktopEqualizerProfile? {
        val trimmed = name.trim().take(48)
        if (trimmed.isEmpty()) return null
        val profile = DesktopEqualizerProfile(
            id = "custom:${UUID.randomUUID()}",
            name = trimmed,
            bands = equalizerBands.map { snapEqualizerGainDb(it) },
            preampDb = equalizerPreampDb,
            bassBoostDb = equalizerBassBoostDb,
            stereoWidth = equalizerStereoWidth
        )
        val updated = equalizerCustomProfiles + profile
        store.edit {
            putString(KEY_EQ_CUSTOM_PROFILES, encodeCustomProfiles(updated))
            putString(KEY_EQ_PRESET_ID, profile.id)
        }
        equalizerCustomProfiles = updated
        equalizerPresetId = profile.id
        return profile
    }

    fun renameCustomEqualizerProfile(id: String, newName: String): Boolean {
        val trimmed = newName.trim().take(48)
        if (trimmed.isEmpty()) return false
        val index = equalizerCustomProfiles.indexOfFirst { it.id == id }
        if (index < 0) return false
        val updated = equalizerCustomProfiles.toMutableList().apply {
            this[index] = this[index].copy(name = trimmed)
        }
        store.edit { putString(KEY_EQ_CUSTOM_PROFILES, encodeCustomProfiles(updated)) }
        equalizerCustomProfiles = updated
        return true
    }

    fun deleteCustomEqualizerProfile(id: String): Boolean {
        if (equalizerCustomProfiles.none { it.id == id }) return false
        val updated = equalizerCustomProfiles.filterNot { it.id == id }
        val clearPreset = equalizerPresetId == id
        store.edit {
            putString(KEY_EQ_CUSTOM_PROFILES, encodeCustomProfiles(updated))
            if (clearPreset) remove(KEY_EQ_PRESET_ID)
        }
        equalizerCustomProfiles = updated
        if (clearPreset) equalizerPresetId = null
        return true
    }

    fun resetEqualizer() {
        val flat = List(desktopEqualizerFrequencies.size) { 0f }
        store.edit {
            putBoolean(KEY_EQ_ENABLED, true)
            putString(KEY_EQ_PRESET_ID, "flat")
            putString(KEY_EQ_BANDS, encodeBands(flat))
            putString(KEY_EQ_PREAMP_DB, "0.0")
            putBoolean(KEY_EQ_AUTO_PREAMP, true)
            putString(KEY_EQ_BASS_BOOST_DB, "0.0")
            putString(KEY_EQ_STEREO_WIDTH, "0.0")
            putBoolean(KEY_EQ_VOCAL_ATTENUATION, false)
        }
        equalizerEnabled = true
        equalizerPresetId = "flat"
        equalizerBands = flat
        equalizerPreampDb = 0f
        equalizerAutoPreamp = true
        equalizerBassBoostDb = 0f
        equalizerStereoWidth = 0f
        equalizerVocalAttenuation = false
    }

    /**
     * Migra preferencias del ecualizador anterior (desktop_audio + desktop_layout.preamp) una única vez,
     * remuestreando las bandas históricas (60..16000 Hz) a las 10 bandas ISO musicales (32..16000 Hz).
     */
    fun migrateLegacyEqualizerIfNeeded(
        legacyAudioStore: KeyValueStore?,
        legacyLayoutStore: KeyValueStore?
    ): Boolean {
        val s = store
        if (s.getBoolean(KEY_EQ_MIGRATED, false)) return false
        val hasV2Data = s.getString(KEY_EQ_BANDS) != null ||
            s.getString(KEY_EQ_PRESET_ID) != null ||
            s.getString(KEY_EQ_PREAMP_DB) != null
        if (hasV2Data) {
            s.edit { putBoolean(KEY_EQ_MIGRATED, true) }
            return false
        }

        val legacyBands = legacyAudioStore?.getString("equalizerBands")
            ?.split(',')
            ?.mapNotNull(String::toFloatOrNull)
            ?.takeIf { it.size == legacyDesktopEqualizerFrequencies.size && it.all { g -> g in -18f..18f } }
        val legacyPreset = legacyAudioStore?.getString("equalizer")
        val legacyPreamp = legacyLayoutStore?.getString("preamp")?.toIntOrNull()?.coerceIn(-12, 12) ?: 0

        var migratedBands = List(desktopEqualizerFrequencies.size) { 0f }
        var migratedPresetId: String? = "flat"
        var migratedPreamp = snapEqualizerGainDb(legacyPreamp.toFloat())
        var migratedBass = 0f
        var migratedStereo = 0f
        var changed = legacyPreamp != 0

        if (legacyBands != null) {
            migratedBands = migrateLegacyEqualizerBands(legacyBands)
            migratedPresetId = null
            changed = true
        } else if (legacyPreset != null) {
            val mappedId = legacyPresetIdMap[legacyPreset]
            val builtIn = mappedId?.let { id -> desktopEqualizerBuiltInPresets.firstOrNull { it.id == id } }
            if (builtIn != null) {
                migratedPresetId = builtIn.id
                migratedBands = builtIn.bandGainsDb.map { snapEqualizerGainDb(it) }
                if (legacyPreamp == 0) migratedPreamp = snapEqualizerGainDb(builtIn.preampDb)
                migratedBass = snapEqualizerGainDb(builtIn.bassBoostDb, minDb = 0f, maxDb = DESKTOP_BASS_BOOST_MAX_DB)
                migratedStereo = snapStereoWidth(builtIn.stereoWidth)
                changed = true
            } else {
                val oldCurve = legacyDesktopEqualizerPresets[legacyPreset]
                if (oldCurve != null) {
                    migratedBands = migrateLegacyEqualizerBands(oldCurve)
                    migratedPresetId = null
                    changed = true
                }
            }
        }

        s.edit {
            putBoolean(KEY_EQ_MIGRATED, true)
            if (changed) {
                putBoolean(KEY_EQ_ENABLED, true)
                if (migratedPresetId == null) remove(KEY_EQ_PRESET_ID) else putString(KEY_EQ_PRESET_ID, migratedPresetId)
                putString(KEY_EQ_BANDS, encodeBands(migratedBands))
                putString(KEY_EQ_PREAMP_DB, migratedPreamp.toString())
                putBoolean(KEY_EQ_AUTO_PREAMP, true)
                putString(KEY_EQ_BASS_BOOST_DB, migratedBass.toString())
                putString(KEY_EQ_STEREO_WIDTH, migratedStereo.toString())
            }
        }
        if (changed) {
            equalizerEnabled = true
            equalizerPresetId = migratedPresetId
            equalizerBands = migratedBands
            equalizerPreampDb = migratedPreamp
            equalizerAutoPreamp = true
            equalizerBassBoostDb = migratedBass
            equalizerStereoWidth = migratedStereo
        }
        return changed
    }

    internal fun reloadFromStore(customStore: KeyValueStore? = null) {
        storeOverride = customStore
        val s = store
        audioQuality = AudioQuality.entries.firstOrNull { it.name == s.getString("audioQuality") } ?: AudioQuality.HIGH
        preferHiFiFlac = s.getBoolean(KEY_PREFER_HIFI_FLAC, true)
        customHiFiMirrorUrl = s.getString(KEY_CUSTOM_HIFI_MIRROR_URL).orEmpty()
        maxVideoHeight = s.getString("videoHeight")?.toIntOrNull()?.takeIf { it in videoHeights } ?: 0
        hardwareDecoding = s.getBoolean("hardwareDecoding", true)
        miniPlayerOnMinimize = s.getBoolean("miniPlayerOnMinimize", true)
        lyricsOffsetMs = s.getString("lyricsOffsetMs")?.toLongOrNull()?.takeIf { it in lyricsOffsets } ?: 0L
        downloadFolder = s.getString("downloadFolder")?.takeIf(String::isNotBlank)?.let(::File)
        hasSeenWelcomeCover = s.getBoolean(KEY_HAS_SEEN_WELCOME, false)
        showWelcomeOnStartup = s.getBoolean(KEY_SHOW_WELCOME_ON_STARTUP, false)
        equalizerEnabled = s.getBoolean(KEY_EQ_ENABLED, true)
        equalizerCustomProfiles = readCustomProfiles(s)
        equalizerPresetId = readPresetId(s, equalizerCustomProfiles)
        equalizerBands = readBands(s)
        equalizerPreampDb = readPreampDb(s)
        equalizerAutoPreamp = s.getBoolean(KEY_EQ_AUTO_PREAMP, true)
        equalizerBassBoostDb = readBassBoostDb(s)
        equalizerStereoWidth = readStereoWidth(s)
        equalizerVocalAttenuation = s.getBoolean(KEY_EQ_VOCAL_ATTENUATION, false)
        trackLyricsOffsets = readTrackLyricsOffsets(s)
        connectEnabled = s.getBoolean(KEY_CONNECT_ENABLED, false)
        connectGuestMode = s.getBoolean(KEY_CONNECT_GUEST_MODE, false)
        connectPreferredIp = s.getString(KEY_CONNECT_PREFERRED_IP).orEmpty()
    }

    private fun readPresetId(
        s: KeyValueStore,
        customs: List<DesktopEqualizerProfile> = readCustomProfiles(s)
    ): String? {
        val raw = s.getString(KEY_EQ_PRESET_ID)
        if (raw == null) {
            return if (s.getString(KEY_EQ_BANDS) == null) "flat" else null
        }
        val validBuiltIn = desktopEqualizerBuiltInPresets.any { it.id == raw }
        val validCustom = customs.any { it.id == raw }
        return raw.takeIf { validBuiltIn || validCustom }
    }

    private fun readBands(s: KeyValueStore): List<Float> {
        val parsed = s.getString(KEY_EQ_BANDS)
            ?.split(',')
            ?.mapNotNull(String::toFloatOrNull)
            ?.takeIf { it.size == desktopEqualizerFrequencies.size }
            ?.map { snapEqualizerGainDb(it) }
        return parsed ?: List(desktopEqualizerFrequencies.size) { 0f }
    }

    private fun readPreampDb(s: KeyValueStore): Float =
        s.getString(KEY_EQ_PREAMP_DB)?.toFloatOrNull()?.let { snapEqualizerGainDb(it) } ?: 0f

    private fun readBassBoostDb(s: KeyValueStore): Float =
        s.getString(KEY_EQ_BASS_BOOST_DB)?.toFloatOrNull()
            ?.let { snapEqualizerGainDb(it, minDb = 0f, maxDb = DESKTOP_BASS_BOOST_MAX_DB) } ?: 0f

    private fun readStereoWidth(s: KeyValueStore): Float =
        s.getString(KEY_EQ_STEREO_WIDTH)?.toFloatOrNull()?.let(::snapStereoWidth) ?: 0f

    private fun encodeTrackLyricsOffsets(map: Map<String, Long>): String {
        val obj = JSONObject()
        map.forEach { (id, ms) -> obj.put(id, ms) }
        return obj.toString()
    }

    private fun readTrackLyricsOffsets(s: KeyValueStore): Map<String, Long> {
        val raw = s.getString(KEY_TRACK_LYRICS_OFFSETS)?.takeIf(String::isNotBlank) ?: return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            val result = LinkedHashMap<String, Long>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val id = keys.next()
                val value = obj.optLong(id, Long.MIN_VALUE)
                if (id.isNotBlank() && value != Long.MIN_VALUE) {
                    result[id] = value.coerceIn(LYRICS_OFFSET_MIN_MS, LYRICS_OFFSET_MAX_MS)
                }
            }
            result
        }.getOrDefault(emptyMap())
    }

    private fun encodeBands(bands: List<Float>): String =
        bands.joinToString(",") { formatFilterNumber(snapEqualizerGainDb(it)) }

    private fun encodeCustomProfiles(profiles: List<DesktopEqualizerProfile>): String {
        val array = JSONArray()
        profiles.forEach { profile ->
            val obj = JSONObject()
                .put("id", profile.id)
                .put("name", profile.name)
                .put("bands", JSONArray(profile.bands.map { snapEqualizerGainDb(it).toDouble() }))
                .put("preampDb", profile.preampDb.toDouble())
                .put("bassBoostDb", profile.bassBoostDb.toDouble())
                .put("stereoWidth", profile.stereoWidth.toDouble())
            array.put(obj)
        }
        return array.toString()
    }

    private fun readCustomProfiles(s: KeyValueStore): List<DesktopEqualizerProfile> {
        val raw = s.getString(KEY_EQ_CUSTOM_PROFILES)?.takeIf(String::isNotBlank) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val id = obj.optString("id").takeIf(String::isNotBlank) ?: continue
                    val name = obj.optString("name").takeIf(String::isNotBlank) ?: continue
                    val bandsJson = obj.optJSONArray("bands") ?: continue
                    if (bandsJson.length() != desktopEqualizerFrequencies.size) continue
                    val bands = List(desktopEqualizerFrequencies.size) { idx ->
                        snapEqualizerGainDb(bandsJson.optDouble(idx, 0.0).toFloat())
                    }
                    add(
                        DesktopEqualizerProfile(
                            id = id,
                            name = name,
                            bands = bands,
                            preampDb = snapEqualizerGainDb(obj.optDouble("preampDb", 0.0).toFloat()),
                            bassBoostDb = snapEqualizerGainDb(
                                obj.optDouble("bassBoostDb", 0.0).toFloat(),
                                minDb = 0f,
                                maxDb = DESKTOP_BASS_BOOST_MAX_DB
                            ),
                            stereoWidth = snapStereoWidth(obj.optDouble("stereoWidth", 0.0).toFloat())
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}
