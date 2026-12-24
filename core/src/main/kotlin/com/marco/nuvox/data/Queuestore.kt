package com.marco.nuvox.data

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.marco.nuvox.player.RepeatMode
import com.marco.nuvox.util.PlatformLog
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject

// Persistencia de la cola de reproducción (DataStore "playback_queue_store").
// Los campos de SearchResult que se guardan: videoId, title, artist,
// thumbnail, duration (Int), durationText, publishedTime, views y isExplicit.
// Si SearchResult cambia, ajustar encodeQueueJson() y decodeQueueJson() juntos.

object QueueStore {
    private val KEY_QUEUE_JSON = stringPreferencesKey("queue_json")
    private val KEY_CURRENT_INDEX = intPreferencesKey("current_index")
    private val KEY_SHUFFLE_ENABLED = booleanPreferencesKey("shuffle_enabled")
    private val KEY_REPEAT_MODE = stringPreferencesKey("repeat_mode")

    private fun ds(context: Any) = NuvoxDataStores.get(context, "playback_queue_store")

    data class RestoredState(
        val queue: List<SearchResult>,
        val currentIndex: Int,
        val shuffleEnabled: Boolean,
        val repeatMode: RepeatMode
    )

    internal fun encodeQueueJson(queue: List<SearchResult>): String {
        val jsonArray = JSONArray()
        queue.forEach { song ->
            val obj = JSONObject()
            obj.put("videoId", song.videoId)
            obj.put("title", song.title)
            obj.put("artist", song.artist)
            obj.put("thumbnail", song.thumbnail)
            obj.put("duration", song.duration)
            obj.put("durationText", song.durationText)
            obj.put("publishedTime", song.publishedTime)
            obj.put("views", song.views)
            obj.put("isExplicit", song.isExplicit)
            jsonArray.put(obj)
        }
        return jsonArray.toString()
    }

    internal fun decodeQueueJson(jsonString: String): List<SearchResult>? {
        val jsonArray = try {
            JSONArray(jsonString)
        } catch (e: Exception) {
            PlatformLog.e("NuvoxPlayback", "JSON de cola guardado corrupto, se descarta: ${e.message}")
            return null
        }

        val queue = ArrayList<SearchResult>(jsonArray.length())
        for (i in 0 until jsonArray.length()) {
            val obj = jsonArray.getJSONObject(i)
            queue.add(
                SearchResult(
                    videoId = obj.getString("videoId"),
                    title = obj.getString("title"),
                    artist = obj.getString("artist"),
                    thumbnail = obj.optString("thumbnail", ""),
                    duration = obj.optInt("duration", 0),
                    durationText = obj.optString("durationText", ""),
                    publishedTime = obj.optString("publishedTime", ""),
                    views = obj.optString("views", ""),
                    isExplicit = obj.optBoolean("isExplicit", false)
                )
            )
        }
        return queue
    }

    suspend fun save(
        context: Any,
        queue: List<SearchResult>,
        currentIndex: Int,
        shuffleEnabled: Boolean,
        repeatMode: RepeatMode
    ) {
        val encoded = encodeQueueJson(queue)
        ds(context).edit { prefs ->
            prefs[KEY_QUEUE_JSON] = encoded
            prefs[KEY_CURRENT_INDEX] = currentIndex
            prefs[KEY_SHUFFLE_ENABLED] = shuffleEnabled
            prefs[KEY_REPEAT_MODE] = repeatMode.name
        }
    }

    /**
     * Actualiza únicamente el cursor y modos de reproducción sin volver a serializar
     * el JSON completo de la cola cuando la lista de canciones no cambió.
     * Si el JSON aún no existe en disco, usa [fallbackQueue] para persistirlo completo.
     */
    suspend fun saveCursor(
        context: Any,
        currentIndex: Int,
        shuffleEnabled: Boolean,
        repeatMode: RepeatMode,
        fallbackQueue: List<SearchResult>? = null
    ) {
        ds(context).edit { prefs ->
            if (prefs[KEY_QUEUE_JSON] == null && fallbackQueue != null) {
                prefs[KEY_QUEUE_JSON] = encodeQueueJson(fallbackQueue)
            }
            prefs[KEY_CURRENT_INDEX] = currentIndex
            prefs[KEY_SHUFFLE_ENABLED] = shuffleEnabled
            prefs[KEY_REPEAT_MODE] = repeatMode.name
        }
    }

    suspend fun restore(context: Any): RestoredState? {
        val prefs = ds(context).data.first()
        val jsonString = prefs[KEY_QUEUE_JSON] ?: return null
        val queue = decodeQueueJson(jsonString) ?: return null

        val currentIndex = prefs[KEY_CURRENT_INDEX] ?: -1
        val shuffleEnabled = prefs[KEY_SHUFFLE_ENABLED] ?: false
        val repeatModeName = prefs[KEY_REPEAT_MODE] ?: RepeatMode.OFF.name
        val repeatMode = try {
            RepeatMode.valueOf(repeatModeName)
        } catch (e: Exception) {
            PlatformLog.e("NuvoxPlayback", "repeatMode guardado inválido (\"$repeatModeName\"), uso OFF: ${e.message}")
            RepeatMode.OFF
        }

        return RestoredState(queue, currentIndex, shuffleEnabled, repeatMode)
    }

    suspend fun clear(context: Any) {
        ds(context).edit { it.clear() }
    }
}
