package com.marco.nuvox.player

import android.content.Context
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.Tracks
import com.marco.nuvox.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONObject
import java.io.DataInputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.text.Normalizer
import java.util.Locale

/** Searches Jamendo for an unambiguous title, artist and duration match. */
internal object PreviewFlacSource {
    val enabled: Boolean get() = BuildConfig.BUILD_TYPE == "v2preview"
    private val decisions = MutableStateFlow<Map<String, String>>(emptyMap())
    val playbackDecisions = decisions.asStateFlow()

    fun report(track: Uri, decision: String) {
        val id = track.lastPathSegment ?: return
        decisions.update { old ->
            old.entries.filter { it.key != id }.takeLast(23).associate { it.toPair() } + (id to decision)
        }
    }

    fun connectionStatus(value: String): String {
        if (value.isBlank()) return "Ingresá el Client ID de tu aplicación Jamendo."
        val probe = Uri.parse("https://api.jamendo.com/v3.0/tracks/").buildUpon()
            .appendQueryParameter("client_id", value.trim())
            .appendQueryParameter("limit", "1")
            .build()
        return try {
            val response = request(probe) { connection ->
                JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            }
            apiFailure(response) ?: "Jamendo aceptó el Client ID. La disponibilidad de FLAC depende de cada pista."
        } catch (_: IOException) {
            "No se pudo conectar a Jamendo."
        } catch (_: org.json.JSONException) {
            "Jamendo devolvió una respuesta inválida."
        }
    }

    fun apiFailure(response: JSONObject): String? {
        val headers = response.optJSONObject("headers") ?: return "Respuesta de Jamendo sin estado."
        if (headers.optString("status") == "success") return null
        val message = headers.optString("error_message")
        return when {
            message.contains("suspended", ignoreCase = true) ->
                "Jamendo suspendió ese Client ID. Usá el ID de tu propia aplicación."
            message.contains("client", ignoreCase = true) ->
                "Jamendo rechazó el Client ID. Revisá el valor en el portal."
            else -> "Jamendo rechazó la consulta. Código " + headers.optInt("code")
        }
    }

    fun inputCodec(tracks: Tracks): String? {
        if (!enabled) return null
        for (group in tracks.groups) {
            if (group.type != C.TRACK_TYPE_AUDIO) continue
            for (index in 0 until group.length) {
                if (!group.isTrackSelected(index)) continue
                val mime = group.getTrackFormat(index).sampleMimeType ?: continue
                return when (mime) {
                    "audio/flac" -> "FLAC"
                    "audio/opus" -> "Opus"
                    "audio/mp4a-latm", "audio/aac" -> "AAC"
                    "audio/mpeg" -> "MP3"
                    "audio/vorbis" -> "Vorbis"
                    else -> mime
                }
            }
        }
        return null
    }

    private fun preferences(context: Context) =
        context.getSharedPreferences("v2_preview_sources", Context.MODE_PRIVATE)

    fun clientId(context: Context): String = preferences(context).getString("jamendo_client_id", "").orEmpty()

    fun saveClientId(context: Context, value: String) {
        preferences(context).edit().putString("jamendo_client_id", value.trim()).apply()
        decisions.value = emptyMap()
    }

    private fun normalized(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFC).trim().lowercase(Locale.ROOT)
            .replace(Regex("\\s+"), " ")

    fun matches(title: String, artist: String, seconds: Int, candidateTitle: String,
                candidateArtist: String, candidateSeconds: Int): Boolean =
        title.isNotBlank() && artist.isNotBlank() && seconds > 0 && candidateSeconds > 0 &&
            normalized(title) == normalized(candidateTitle) &&
            normalized(artist) == normalized(candidateArtist) &&
            kotlin.math.abs(seconds.toLong() - candidateSeconds) <= 2

    fun resolve(context: Context, track: Uri): Uri? {
        if (!enabled) return null
        fun fallback(reason: String): Uri? {
            report(track, reason)
            return null
        }
        val id = clientId(context)
        val title = track.getQueryParameter("title").orEmpty()
        val artist = track.getQueryParameter("artist").orEmpty()
        val seconds = track.getQueryParameter("duration")?.toIntOrNull() ?: 0
        if (id.isBlank()) return fallback("Jamendo sin configurar.")
        if (title.isBlank() || artist.isBlank() || seconds <= 0)
            return fallback("Falta título, artista o duración para buscar la misma grabación.")
        val search = Uri.parse("https://api.jamendo.com/v3.0/tracks/").buildUpon()
            .appendQueryParameter("client_id", id)
            .appendQueryParameter("search", "$title $artist")
            .appendQueryParameter("audioformat", "flac")
            .appendQueryParameter("limit", "30")
            .build()
        return try {
            val response = request(search) { connection ->
                val bytes = ByteArray(256 * 1024)
                val count = connection.inputStream.use { input ->
                    var offset = 0
                    while (offset < bytes.size) {
                        val read = input.read(bytes, offset, bytes.size - offset)
                        if (read < 0) break
                        offset += read
                    }
                    if (offset == bytes.size) throw IOException("Respuesta demasiado grande")
                    offset
                }
                JSONObject(String(bytes, 0, count, Charsets.UTF_8))
            }
            apiFailure(response)?.let { return fallback(it) }
            val results = response.optJSONArray("results") ?: return fallback("Jamendo no devolvió pistas.")
            val candidates = (0 until results.length()).mapNotNull { results.optJSONObject(it) }
                .filter { matches(title, artist, seconds, it.optString("name"),
                    it.optString("artist_name"), it.optInt("duration")) }
                .distinctBy { it.optString("id") }
            if (candidates.isEmpty()) return fallback("Sin coincidencia de título, artista y duración en Jamendo.")
            if (candidates.size > 1) return fallback("Jamendo devolvió varias versiones compatibles.")
            val audio = candidates.single().optString("audio").takeIf { it.isNotBlank() }
                ?: return fallback("Jamendo no devolvió un stream para esa pista.")
            val stream = Uri.parse(audio)
            if (stream.scheme != "https" ||
                stream.host?.lowercase(Locale.ROOT)?.let { it == "jamendo.com" || it.endsWith(".jamendo.com") } != true
            ) return fallback("Jamendo devolvió una URL de audio incompatible.")
            val verified = request(stream, "bytes=0-41") { connection ->
                val header = ByteArray(42)
                DataInputStream(connection.inputStream).use { it.readFully(header) }
                val streamSeconds = flacDuration(header) ?: return@request null
                if (kotlin.math.abs(streamSeconds - seconds) <= 2.0) Uri.parse(connection.url.toString()) else null
            }
            if (verified == null) fallback("El stream de Jamendo no confirmó FLAC con la duración esperada.")
            else verified
        } catch (_: IOException) {
            fallback("No se pudo consultar Jamendo o abrir su stream.")
        } catch (_: org.json.JSONException) {
            fallback("Jamendo devolvió una respuesta inválida.")
        }
    }

    fun flacDuration(header: ByteArray): Double? {
        if (header.size < 42 || !header.copyOfRange(0, 4).contentEquals("fLaC".toByteArray()) ||
            header[4].toInt() and 0x7f != 0 || header[5].toInt() != 0 ||
            header[6].toInt() != 0 || header[7].toInt() != 34
        ) return null
        val info = (18..25).fold(0L) { value, index ->
            (value shl 8) or (header[index].toLong() and 0xff)
        }
        val rate = info ushr 44
        val samples = info and 0xFFFFFFFFFL
        return if (rate > 0 && samples > 0) samples.toDouble() / rate else null
    }

    private inline fun <T> request(uri: Uri, range: String? = null, read: (HttpURLConnection) -> T): T {
        val connection = URL(uri.toString()).openConnection() as HttpURLConnection
        connection.connectTimeout = 1800
        connection.readTimeout = 1800
        range?.let { connection.setRequestProperty("Range", it) }
        try {
            if (connection.responseCode !in 200..299 || connection.url.protocol != "https")
                throw IOException("Respuesta de fuente FLAC inválida")
            return read(connection)
        } finally {
            connection.disconnect()
        }
    }
}
