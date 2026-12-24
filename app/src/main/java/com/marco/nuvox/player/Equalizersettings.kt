package com.marco.nuvox.player

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

/** presetIndex cuando el usuario movió las bandas a mano o eligió un preset curado/propio. */
const val EQ_PRESET_CUSTOM = -1

/**
 * Perfil personalizado guardado por el usuario (ej. "Auriculares", "Auto", "Fiesta").
 */
data class CustomEqualizerProfile(
    val id: String,
    val name: String,
    val bandLevels: List<Int>,
    val bandFrequencies: List<Int>,
    val preampMb: Int = 0,
    val bassBoost: Int = 0,
    val virtualizerStrength: Int = 0,
)

/**
 * Configuración completa del Ecualizador Avanzado:
 * - [bandLevels] en millibels (100 mB = 1.0 dB), mapeables entre 5 y 10 bandas vía escala logarítmica.
 * - [preampMb] ganancia previa en millibels (-1200..+1200 mB = -12..+12 dB).
 * - [bassBoost] refuerzo de sub-graves (0..1000).
 * - [virtualizerStrength] amplitud estéreo / sonido espacial (0..1000).
 * - [limiterEnabled] limitador anti-clipping para evitar distorsión al subir graves o preamp.
 * - [builtInPresetId] identificador de preset curado de Nuvox (ej. "bass_boost", "urban_turreo"), si aplica.
 * - [customProfileId] identificador de perfil guardado por el usuario, si aplica.
 */
data class EqualizerSettings(
    val enabled: Boolean = false,
    val presetIndex: Int = EQ_PRESET_CUSTOM,
    val bandLevels: List<Int> = emptyList(),
    val bassBoost: Int = 0,
    val bandFrequencies: List<Int> = emptyList(),
    val presetName: String? = null,
    val preampMb: Int = 0,
    val virtualizerStrength: Int = 0,
    val limiterEnabled: Boolean = true,
    val builtInPresetId: String? = null,
    val customProfileId: String? = null,
    val customProfiles: List<CustomEqualizerProfile> = emptyList(),
)

private val Context.equalizerStore: DataStore<Preferences> by preferencesDataStore(name = "nuvox_equalizer")

class EqualizerSettingsRepository private constructor(context: Context) {
    private val store = context.applicationContext.equalizerStore

    val flow: Flow<EqualizerSettings> = store.data.map { it.toSettings() }

    suspend fun update(transform: (EqualizerSettings) -> EqualizerSettings) {
        store.edit { prefs ->
            val next = transform(prefs.toSettings())
            prefs[ENABLED] = next.enabled
            prefs[PRESET] = next.presetIndex
            prefs[LEVELS] = next.bandLevels.joinToString(",")
            prefs[BASS] = next.bassBoost.coerceIn(0, 1000)
            prefs[FREQUENCIES] = next.bandFrequencies.joinToString(",")
            next.presetName?.let { prefs[PRESET_NAME] = it } ?: prefs.remove(PRESET_NAME)
            prefs[PREAMP_MB] = next.preampMb.coerceIn(-1200, 1200)
            prefs[VIRTUALIZER] = next.virtualizerStrength.coerceIn(0, 1000)
            prefs[LIMITER_ENABLED] = next.limiterEnabled
            next.builtInPresetId?.let { prefs[BUILTIN_PRESET_ID] = it } ?: prefs.remove(BUILTIN_PRESET_ID)
            next.customProfileId?.let { prefs[CUSTOM_PROFILE_ID] = it } ?: prefs.remove(CUSTOM_PROFILE_ID)
            prefs[CUSTOM_PROFILES_JSON] = encodeCustomProfiles(next.customProfiles)
        }
    }

    private fun Preferences.toSettings() = EqualizerSettings(
        enabled = this[ENABLED] ?: false,
        presetIndex = this[PRESET] ?: EQ_PRESET_CUSTOM,
        bandLevels = this[LEVELS]
            ?.split(",")
            ?.mapNotNull { it.trim().toIntOrNull() }
            ?: emptyList(),
        bassBoost = (this[BASS] ?: 0).coerceIn(0, 1000),
        bandFrequencies = this[FREQUENCIES]?.split(",")?.mapNotNull { it.trim().toIntOrNull() }.orEmpty(),
        presetName = this[PRESET_NAME],
        preampMb = (this[PREAMP_MB] ?: 0).coerceIn(-1200, 1200),
        virtualizerStrength = (this[VIRTUALIZER] ?: 0).coerceIn(0, 1000),
        limiterEnabled = this[LIMITER_ENABLED] ?: true,
        builtInPresetId = this[BUILTIN_PRESET_ID],
        customProfileId = this[CUSTOM_PROFILE_ID],
        customProfiles = decodeCustomProfiles(this[CUSTOM_PROFILES_JSON]),
    )

    companion object {
        private val ENABLED = booleanPreferencesKey("eq_enabled")
        private val PRESET = intPreferencesKey("eq_preset")
        private val LEVELS = stringPreferencesKey("eq_levels")
        private val BASS = intPreferencesKey("eq_bass")
        private val FREQUENCIES = stringPreferencesKey("eq_band_frequencies_hz")
        private val PRESET_NAME = stringPreferencesKey("eq_preset_name")
        private val PREAMP_MB = intPreferencesKey("eq_preamp_mb")
        private val VIRTUALIZER = intPreferencesKey("eq_virtualizer")
        private val LIMITER_ENABLED = booleanPreferencesKey("eq_limiter_enabled")
        private val BUILTIN_PRESET_ID = stringPreferencesKey("eq_builtin_preset_id")
        private val CUSTOM_PROFILE_ID = stringPreferencesKey("eq_custom_profile_id")
        private val CUSTOM_PROFILES_JSON = stringPreferencesKey("eq_custom_profiles_json")

        @Volatile private var instance: EqualizerSettingsRepository? = null

        fun get(context: Context): EqualizerSettingsRepository =
            instance ?: synchronized(this) {
                instance ?: EqualizerSettingsRepository(context.applicationContext).also { instance = it }
            }

        internal fun encodeCustomProfiles(profiles: List<CustomEqualizerProfile>): String {
            val arr = JSONArray()
            profiles.forEach { profile ->
                val obj = JSONObject()
                obj.put("id", profile.id)
                obj.put("name", profile.name)
                obj.put("levels", JSONArray(profile.bandLevels))
                obj.put("freqs", JSONArray(profile.bandFrequencies))
                obj.put("preampMb", profile.preampMb)
                obj.put("bassBoost", profile.bassBoost)
                obj.put("virtualizer", profile.virtualizerStrength)
                arr.put(obj)
            }
            return arr.toString()
        }

        internal fun decodeCustomProfiles(raw: String?): List<CustomEqualizerProfile> {
            if (raw.isNullOrBlank()) return emptyList()
            val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
            val list = ArrayList<CustomEqualizerProfile>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id", "").takeIf { it.isNotBlank() } ?: continue
                val name = obj.optString("name", "").trim().takeIf { it.isNotBlank() } ?: continue
                val levelsArr = obj.optJSONArray("levels") ?: continue
                val freqsArr = obj.optJSONArray("freqs") ?: JSONArray()
                val levels = List(levelsArr.length()) { idx -> levelsArr.optInt(idx, 0) }
                val freqs = List(freqsArr.length()) { idx -> freqsArr.optInt(idx, 0) }
                list += CustomEqualizerProfile(
                    id = id,
                    name = name,
                    bandLevels = levels,
                    bandFrequencies = freqs,
                    preampMb = obj.optInt("preampMb", 0).coerceIn(-1200, 1200),
                    bassBoost = obj.optInt("bassBoost", 0).coerceIn(0, 1000),
                    virtualizerStrength = obj.optInt("virtualizer", 0).coerceIn(0, 1000),
                )
            }
            return list
        }
    }
}
