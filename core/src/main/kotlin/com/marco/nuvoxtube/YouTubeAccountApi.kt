package com.marco.nuvoxtube

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

data class TubeAccountProfile(
    val name: String,
    val handle: String = "",
    val photoUrl: String = ""
)

data class TubeAccountSyncResult(
    val profile: TubeAccountProfile?,
    val subscriptions: List<TubeSubscription>?,
    val liked: List<TubeVideo>?,
    val watchLater: List<TubeVideo>?,
    val history: List<TubeVideo>?
) {
    // null indica una consulta fallida. Una lista vacía es una respuesta válida.
    val syncError: String? get() {
        val missing = buildList {
            if (profile == null) add("perfil")
            if (subscriptions == null) add("suscripciones")
            if (liked == null) add("Me gusta")
            if (watchLater == null) add("Ver más tarde")
            if (history == null) add("historial")
        }
        return if (missing.isEmpty()) null else "No se pudo sincronizar " + missing.joinToString()
    }
}

/**
 * Cliente InnerTube autenticado contra www.youtube.com usando la cookie de sesión
 * (SAPISID / __Secure-3PAPISID) almacenada en YTMusicApi.
 */
object YouTubeAccountApi {
    private const val ORIGIN = "https://www.youtube.com"
    private const val ACCOUNT_MENU_URL = "$ORIGIN/youtubei/v1/account/account_menu?prettyPrint=false"
    private const val BROWSE_URL = "$ORIGIN/youtubei/v1/browse?prettyPrint=false"
    private const val CLIENT_VERSION = "2.20250401.00.00"
    private const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36"

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    suspend fun syncAll(cookie: String): TubeAccountSyncResult = coroutineScope {
        fun <T> section(fetch: suspend () -> T) = async(Dispatchers.IO) {
            try {
                fetch()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
        }
        val profileJob = section { fetchAccountProfile(cookie) }
        val subsJob = section { fetchSubscriptions(cookie) }
        val likedJob = section { fetchBrowseVideos(cookie, "VLLL", limit = 60) }
        val watchLaterJob = section { fetchBrowseVideos(cookie, "VLWL", limit = 60) }
        val historyJob = section { fetchBrowseVideos(cookie, "FEhistory", limit = 50) }

        TubeAccountSyncResult(
            profile = profileJob.await(),
            subscriptions = subsJob.await(),
            liked = likedJob.await(),
            watchLater = watchLaterJob.await(),
            history = historyJob.await()
        )
    }

    suspend fun fetchAccountProfile(cookie: String): TubeAccountProfile? = withContext(Dispatchers.IO) {
        val root = postInnerTube(ACCOUNT_MENU_URL, cookie, browseId = null) ?: return@withContext null
        val header = findFirstObject(root, "activeAccountHeaderRenderer") ?: return@withContext null
        val name = extractText(header["accountName"]).ifBlank { "Cuenta de YouTube" }
        val handle = extractText(header["channelHandle"])
        val photo = extractLastThumbnail(header["accountPhoto"])
        TubeAccountProfile(name = name, handle = handle, photoUrl = photo)
    }

    suspend fun fetchSubscriptions(cookie: String, limit: Int = 100): List<TubeSubscription> = withContext(Dispatchers.IO) {
        val root = postInnerTube(BROWSE_URL, cookie, browseId = "FEchannels") ?: throw java.io.IOException("Suscripciones no disponibles")
        val collected = mutableListOf<TubeSubscription>()
        val seen = mutableSetOf<String>()

        fun collectChannels(element: JsonElement) {
            if (collected.size >= limit) return
            when (element) {
                is JsonObject -> {
                    val renderer = element["channelRenderer"]?.jsonObject
                        ?: element["gridChannelRenderer"]?.jsonObject
                    if (renderer != null) {
                        parseSubscription(renderer)?.let { sub ->
                            val key = sub.channelUrl.ifBlank { sub.channel.lowercase() }
                            if (seen.add(key)) collected += sub
                        }
                    }
                    element.values.forEach { collectChannels(it) }
                }
                is JsonArray -> element.forEach { collectChannels(it) }
                else -> Unit
            }
        }

        collectChannels(root)
        collected
    }

    suspend fun fetchBrowseVideos(cookie: String, browseId: String, limit: Int = 60): List<TubeVideo> = withContext(Dispatchers.IO) {
        val root = postInnerTube(BROWSE_URL, cookie, browseId = browseId) ?: throw java.io.IOException("Videos no disponibles")
        val collected = mutableListOf<TubeVideo>()
        val seen = mutableSetOf<String>()

        fun collectVideos(element: JsonElement) {
            if (collected.size >= limit) return
            when (element) {
                is JsonObject -> {
                    val renderer = element["playlistVideoRenderer"]?.jsonObject
                        ?: element["videoRenderer"]?.jsonObject
                    if (renderer != null) {
                        parseVideo(renderer)?.let { video ->
                            if (seen.add(video.id)) collected += video
                        }
                    }
                    element.values.forEach { collectVideos(it) }
                }
                is JsonArray -> element.forEach { collectVideos(it) }
                else -> Unit
            }
        }

        collectVideos(root)
        collected
    }

    private fun postInnerTube(url: String, cookie: String, browseId: String?): JsonObject? {
        val auth = buildSapisidHash(cookie) ?: return null
        val payload = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", "WEB")
                    put("clientVersion", CLIENT_VERSION)
                    put("hl", "es")
                    put("gl", "AR")
                }
            }
            if (browseId != null) put("browseId", browseId)
        }

        val request = Request.Builder()
            .url(url)
            .header("Content-Type", "application/json")
            .header("Cookie", cookie)
            .header("Authorization", auth)
            .header("Origin", ORIGIN)
            .header("Referer", "$ORIGIN/")
            .header("X-Origin", ORIGIN)
            .header("X-Goog-AuthUser", "0")
            .header("X-Youtube-Client-Name", "1")
            .header("X-Youtube-Client-Version", CLIENT_VERSION)
            .header("User-Agent", USER_AGENT)
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        return client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val body = response.body?.string().orEmpty()
            if (body.isBlank()) return null
            runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
                ?.takeUnless { "error" in it || it.isEmpty() }
        }
    }

    internal fun buildSapisidHash(cookie: String, nowSeconds: Long = System.currentTimeMillis() / 1000L): String? {
        val sapisid = extractCookieValue(cookie, "SAPISID")
            ?: extractCookieValue(cookie, "__Secure-3PAPISID")
            ?: extractCookieValue(cookie, "__Secure-1PAPISID")
            ?: return null
        val digest = MessageDigest.getInstance("SHA-1")
            .digest("$nowSeconds $sapisid $ORIGIN".toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString("") { "%02x".format(it) }
        return "SAPISIDHASH ${nowSeconds}_$hex"
    }

    private fun extractCookieValue(cookie: String, name: String): String? =
        cookie.split(';')
            .map { it.trim() }
            .firstOrNull { it.startsWith("$name=") }
            ?.substringAfter('=')
            ?.trim()
            ?.takeIf { it.isNotBlank() }

    private fun parseSubscription(obj: JsonObject): TubeSubscription? {
        val title = extractText(obj["title"]).trim()
        if (title.isBlank()) return null
        val browseId = obj["channelId"]?.jsonPrimitive?.contentOrNull
            ?: obj["navigationEndpoint"]?.jsonObject
                ?.get("browseEndpoint")?.jsonObject
                ?.get("browseId")?.jsonPrimitive?.contentOrNull
        val canonical = obj["navigationEndpoint"]?.jsonObject
            ?.get("browseEndpoint")?.jsonObject
            ?.get("canonicalBaseUrl")?.jsonPrimitive?.contentOrNull
        val url = when {
            !browseId.isNullOrBlank() -> "$ORIGIN/channel/$browseId"
            !canonical.isNullOrBlank() -> "$ORIGIN$canonical"
            else -> ""
        }
        val avatar = extractLastThumbnail(obj["thumbnail"])
        return TubeSubscription(channel = title, channelUrl = url, avatar = avatar)
    }

    private fun parseVideo(obj: JsonObject): TubeVideo? {
        val id = obj["videoId"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return null
        val title = extractText(obj["title"]).trim().ifBlank { return null }

        val byline = obj["shortBylineText"] ?: obj["longBylineText"] ?: obj["ownerText"]
        val channel = extractText(byline).trim().ifBlank { "YouTube" }
        val channelUrl = extractChannelUrl(byline)
        val thumb = extractLastThumbnail(obj["thumbnail"]).ifBlank { "https://i.ytimg.com/vi/$id/hqdefault.jpg" }
        val durationText = extractText(obj["lengthText"])
        val durationSeconds = obj["lengthSeconds"]?.jsonPrimitive?.contentOrNull?.toIntOrNull()
            ?: parseDurationSeconds(durationText)
        val published = extractText(obj["publishedTimeText"])
        val viewText = extractText(obj["viewCountText"]).ifBlank { extractText(obj["shortViewCountText"]) }
        val viewCount = fullViewCount.matchEntire(viewText.trim())?.groupValues?.get(1)
            ?.filter(Char::isDigit)?.toLongOrNull()
        val channelAvatar = findFirstObject(obj, "channelThumbnailWithLinkRenderer")
            ?.get("thumbnail").let(::extractLastThumbnail)

        return TubeVideo(
            id = id,
            title = title,
            channel = channel,
            thumbnail = thumb,
            views = viewCount?.let(YouTubeSearchApi::formatViewCount) ?: viewText,
            published = relativeAgeMinutes(published)?.let(YouTubeSearchApi::formatPublishedAge) ?: published,
            durationText = durationText,
            durationSeconds = durationSeconds,
            channelUrl = channelUrl,
            channelAvatar = channelAvatar
        )
    }

    private val fullViewCount = Regex("""([0-9]+(?:[.,\s][0-9]{3})*)\s+(?:vistas?|visualizaciones?|views?)""", RegexOption.IGNORE_CASE)

    private fun extractChannelUrl(byline: JsonElement?): String {
        val firstRun = byline?.jsonObject?.get("runs")?.jsonArray?.firstOrNull()?.jsonObject ?: return ""
        val browse = firstRun["navigationEndpoint"]?.jsonObject?.get("browseEndpoint")?.jsonObject ?: return ""
        val browseId = browse["browseId"]?.jsonPrimitive?.contentOrNull
        val canonical = browse["canonicalBaseUrl"]?.jsonPrimitive?.contentOrNull
        return when {
            !browseId.isNullOrBlank() -> "$ORIGIN/channel/$browseId"
            !canonical.isNullOrBlank() -> "$ORIGIN$canonical"
            else -> ""
        }
    }

    private fun extractLastThumbnail(element: JsonElement?): String {
        val thumbs = element?.jsonObject?.get("thumbnails")?.jsonArray ?: return ""
        val raw = thumbs.lastOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull.orEmpty()
        return when {
            raw.startsWith("//") -> "https:$raw"
            else -> raw
        }
    }

    private fun extractText(element: JsonElement?): String {
        val obj = element as? JsonObject ?: return ""
        obj["simpleText"]?.jsonPrimitive?.contentOrNull?.let { if (it.isNotBlank()) return it }
        val runs = obj["runs"] as? JsonArray ?: return ""
        return runs.mapNotNull { (it as? JsonObject)?.get("text")?.jsonPrimitive?.contentOrNull }
            .joinToString("")
    }

    private fun findFirstObject(element: JsonElement, key: String): JsonObject? = when (element) {
        is JsonObject -> {
            element[key]?.let { it as? JsonObject }
                ?: element.values.firstNotNullOfOrNull { findFirstObject(it, key) }
        }
        is JsonArray -> element.firstNotNullOfOrNull { findFirstObject(it, key) }
        else -> null
    }

    private fun parseDurationSeconds(text: String): Int {
        val parts = text.trim().split(':').mapNotNull { it.toIntOrNull() }
        return when (parts.size) {
            2 -> parts[0] * 60 + parts[1]
            3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
            else -> 0
        }
    }
}
