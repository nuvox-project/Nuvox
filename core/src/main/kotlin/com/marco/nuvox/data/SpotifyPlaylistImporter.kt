package com.marco.nuvox.data

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import java.io.IOException
import java.util.concurrent.TimeUnit

data class SpotifyPlaylistImport(
    val title: String,
    val songs: List<SearchResult>,
    val missingCount: Int,
    val reachedEmbedLimit: Boolean
)

internal data class SpotifyPlaylistTrack(
    val title: String,
    val artist: String,
    val durationSeconds: Int = 0,
    val sourceId: String? = null,
    val isPlayable: Boolean = true
)

internal data class SpotifyPlaylistEmbed(
    val title: String,
    val tracks: List<SpotifyPlaylistTrack?>,
    val thumbnail: String = "",
    val accessToken: String? = null,
    val totalCount: Int? = null
)

object SpotifyPlaylistImporter {
    private const val EMBED_PAGE_HINT = 100
    private const val MAX_EMBED_BYTES = 4L * 1024 * 1024
    private const val UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    private const val UNAVAILABLE = "La playlist de Spotify es privada, no existe o no está disponible."
    private const val INVALID_FORMAT = "No se pudo leer la playlist. Es posible que Spotify haya cambiado el formato."
    private val links = Regex("""(?i)https?://[^\s<>"“”]+""")
    private val playlistPath = Regex("""/(?:intl-[A-Za-z-]+/)?playlist/([A-Za-z0-9]{22})/?""")
    private val albumPath = Regex("""/(?:intl-[A-Za-z-]+/)?album/([A-Za-z0-9]{22})/?""")
    private val trackPath = Regex("""/(?:intl-[A-Za-z-]+/)?track/([A-Za-z0-9]{22})/?""")
    private val shortHosts = setOf("spotify.link", "spoti.fi", "spotify.app.link")
    internal val client = OkHttpClient.Builder()
        .followRedirects(false)
        .followSslRedirects(false)
        .callTimeout(12, TimeUnit.SECONDS)
        .build()
    private val searches = Semaphore(2)

    fun extractPlaylistId(text: String?): String? = spotifyUrls(text).firstNotNullOfOrNull { it.playlistId() }

    fun extractAlbumId(text: String?): String? = spotifyUrls(text).firstNotNullOfOrNull { it.albumId() }
        ?: Regex("""spotify:album:([A-Za-z0-9]{22})""").find(text.orEmpty())?.groupValues?.get(1)

    fun extractTrackId(text: String?): String? = spotifyUrls(text).firstNotNullOfOrNull { it.trackId() }
        ?: Regex("""spotify:track:([A-Za-z0-9]{22})""").find(text.orEmpty())?.groupValues?.get(1)

    fun isShortLink(text: String?): Boolean = spotifyUrls(text).any { it.host in shortHosts }

    private fun spotifyUrls(text: String?): Sequence<HttpUrl> =
        links.findAll(text.orEmpty().take(8192)).mapNotNull {
            it.value.trimEnd('.', ',', ')', ']').toHttpUrlOrNull()?.takeIf { url ->
                url.isHttps && url.port == 443 && url.username.isEmpty() && url.password.isEmpty()
            }
        }

    private fun HttpUrl.playlistId(): String? =
        if (host == "open.spotify.com") playlistPath.matchEntire(encodedPath)?.groupValues?.get(1) else null

    private fun HttpUrl.albumId(): String? =
        if (host == "open.spotify.com") albumPath.matchEntire(encodedPath)?.groupValues?.get(1) else null

    private fun HttpUrl.trackId(): String? =
        if (host == "open.spotify.com") trackPath.matchEntire(encodedPath)?.groupValues?.get(1) else null

    suspend fun resolveShortLink(text: String): String? = resolveShortLink(text, client)

    internal suspend fun resolveShortLink(text: String, redirectClient: OkHttpClient): String? {
        var url = spotifyUrls(text).firstOrNull { it.host in shortHosts } ?: return null
        repeat(5) {
            val request = spotifyRequest(url.toString())
            val location = redirectClient.newCall(request).awaitResponse { response ->
                response.header("Location")?.takeIf { response.isRedirect }
            } ?: return null
            url = url.resolve(location)?.takeIf {
                it.isHttps && it.port == 443 && it.username.isEmpty() && it.password.isEmpty()
            } ?: return null
            if (url.host == "open.spotify.com") return url.toString()
            if (url.host !in shortHosts) return null
        }
        return null
    }

    suspend fun importPlaylist(
        text: String,
        onProgress: (actual: Int, total: Int, nombreTema: String) -> Unit
    ): SpotifyPlaylistImport {
        val embed = try {
            val id = extractPlaylistId(text) ?: if (isShortLink(text)) {
                val link = resolveShortLink(text) ?: error("No se pudo abrir el enlace corto de Spotify.")
                extractPlaylistId(link)
            } else null
            checkNotNull(id) { "Ingresá un enlace válido a una playlist pública de Spotify." }
            val request = spotifyRequest("https://open.spotify.com/embed/playlist/$id")
            client.newCall(request).awaitResponse { response ->
                when (response.code) {
                    401, 403, 404, 410 -> error(UNAVAILABLE)
                    429 -> error("Spotify limitó las solicitudes. Volvé a intentar más tarde.")
                }
                check(response.isSuccessful) { "Spotify no pudo cargar la playlist." }
                val page = response.peekBody(MAX_EMBED_BYTES + 1)
                check(page.contentLength() <= MAX_EMBED_BYTES) { INVALID_FORMAT }
                parseEmbed(page.string())
            }
        } catch (e: IOException) {
            throw IllegalStateException("No se pudo conectar con Spotify. Revisá tu conexión y volvé a intentar.", e)
        }

        val tracks = embed.tracks
        onProgress(0, tracks.size, "")
        val songs = coroutineScope {
            val progress = Mutex()
            var completed = 0
            tracks.map { track ->
                async {
                    val song = track?.let {
                        searches.withPermit { findSharedSpotifySong(it.title, it.artist) }
                    }
                    progress.withLock {
                        onProgress(++completed, tracks.size, track?.title.orEmpty())
                    }
                    song
                }
            }.awaitAll().filterNotNull()
        }
        return SpotifyPlaylistImport(
            embed.title,
            songs,
            tracks.size - songs.size,
            embed.tracks.size == EMBED_PAGE_HINT
        )
    }

    internal suspend fun fetchEmbedEntity(entityType: String, id: String, httpClient: OkHttpClient = client): SpotifyPlaylistEmbed {
        val request = spotifyRequest("https://open.spotify.com/embed/$entityType/$id")
        return try {
            httpClient.newCall(request).awaitResponse { response ->
                when (response.code) {
                    401, 403, 404, 410 -> error(UNAVAILABLE)
                    429 -> error("Spotify limitó las solicitudes. Volvé a intentar más tarde.")
                }
                check(response.isSuccessful) { "Spotify no pudo cargar el contenido." }
                val page = response.peekBody(MAX_EMBED_BYTES + 1)
                check(page.contentLength() <= MAX_EMBED_BYTES) { INVALID_FORMAT }
                parseEmbed(page.string())
            }
        } catch (e: IOException) {
            throw IllegalStateException("No se pudo conectar con Spotify. Revisá tu conexión y volvé a intentar.", e)
        }
    }

    private fun spotifyRequest(url: String): Request =
        Request.Builder().url(url).header("User-Agent", UA).build()

    internal fun parseEmbed(html: String): SpotifyPlaylistEmbed {
        val script = Jsoup.parse(html).selectFirst("script#__NEXT_DATA__")?.data()
            ?: error(INVALID_FORMAT)
        val root = try {
            Json.parseToJsonElement(script) as? JsonObject
        } catch (e: IllegalArgumentException) {
            throw IllegalStateException(INVALID_FORMAT, e)
        }
        val state = root?.obj("props")?.obj("pageProps")?.obj("state") ?: error(INVALID_FORMAT)
        val data = state.obj("data") ?: error(INVALID_FORMAT)
        val entity = data.obj("entity") ?: error(if ("entity" in data) UNAVAILABLE else INVALID_FORMAT)
        val title = entity.string("name") ?: entity.string("title") ?: error(INVALID_FORMAT)
        val cover = entity.obj("coverArt")
            ?.let { it["sources"] as? JsonArray }
            ?.firstOrNull()
            ?.let { it as? JsonObject }
            ?.string("url")
            .orEmpty()
        val accessToken = state.obj("settings")?.obj("session")?.string("accessToken")
        val totalCount = (entity["trackCount"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull()
        val list = entity["trackList"] as? JsonArray
        val tracks = if (list != null) {
            val parsed = list.map { row ->
                val item = row as? JsonObject ?: return@map null
                val trackTitle = item.string("title") ?: return@map null
                val artist = item.string("subtitle") ?: return@map null
                val durationMs = (item["duration"] as? JsonPrimitive)?.contentOrNull?.toLongOrNull() ?: 0L
                val uri = item.string("uri") ?: item.string("uid")
                val sourceId = uri?.substringAfterLast(':')?.takeIf { it.isNotBlank() }
                val playable = (item["isPlayable"] as? JsonPrimitive)?.contentOrNull?.toBooleanStrictOrNull() ?: true
                SpotifyPlaylistTrack(
                    title = trackTitle,
                    artist = artist,
                    durationSeconds = (durationMs / 1000L).toInt().coerceAtLeast(0),
                    sourceId = sourceId,
                    isPlayable = playable
                )
            }
            check(list.isEmpty() || parsed.any { it != null }) { INVALID_FORMAT }
            parsed
        } else if (entity.string("type") == "track") {
            val artist = (entity["artists"] as? JsonArray)
                ?.mapNotNull { (it as? JsonObject)?.string("name") }
                ?.joinToString(", ")
                ?.takeIf { it.isNotBlank() }
                ?: entity.string("subtitle")
                .orEmpty()
            val durationMs = (entity["duration"] as? JsonPrimitive)?.contentOrNull?.toLongOrNull() ?: 0L
            val sourceId = entity.string("id") ?: entity.string("uri")?.substringAfterLast(':')
            listOf(
                SpotifyPlaylistTrack(
                    title = title,
                    artist = artist,
                    durationSeconds = (durationMs / 1000L).toInt().coerceAtLeast(0),
                    sourceId = sourceId,
                    isPlayable = true
                )
            )
        } else {
            error(INVALID_FORMAT)
        }
        return SpotifyPlaylistEmbed(
            title = title,
            tracks = tracks,
            thumbnail = cover,
            accessToken = accessToken,
            totalCount = totalCount
        )
    }

    private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject

    private fun JsonObject.string(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
}
