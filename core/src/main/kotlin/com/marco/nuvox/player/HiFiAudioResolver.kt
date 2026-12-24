package com.marco.nuvox.player

import com.marco.nuvox.data.AudioContainerFormat
import com.marco.nuvox.data.AudioContainerInspector
import com.marco.nuvox.data.YTMusicApi
import com.marco.nuvox.data.awaitResponse
import com.marco.nuvox.util.PlatformLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.URLEncoder
import java.text.Normalizer
import java.util.Base64
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.abs

data class HiFiTrackRequest(
    val videoId: String,
    val title: String,
    val artist: String,
    val durationSec: Int = 0,
    val isrc: String? = null
)

data class CleanedTrackMetadata(
    val cleanTitle: String,
    val cleanArtist: String,
    val durationSec: Int,
    val isrc: String?
)

data class ResolvedAudioStream(
    val url: String,
    val quality: AudioQualityInfo,
    val isFallback: Boolean,
    val headers: Map<String, String> = emptyMap()
)

data class HiFiProbeResponse(
    val statusCode: Int,
    val contentType: String?,
    val headerBytes: ByteArray
)

data class HiFiMirrorProbeResult(
    val url: String,
    val available: Boolean,
    val latencyMs: Long,
    val statusCode: Int? = null,
    val detail: String = ""
)

interface HiFiHttpTransport {
    suspend fun getText(url: String, headers: Map<String, String> = emptyMap()): Pair<Int, String>?
    suspend fun probeBytes(url: String, maxBytes: Int = 42, headers: Map<String, String> = emptyMap()): HiFiProbeResponse?
}

internal class OkHttpHiFiTransport(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(3_500, TimeUnit.MILLISECONDS)
        .readTimeout(4_500, TimeUnit.MILLISECONDS)
        .callTimeout(6_000, TimeUnit.MILLISECONDS)
        .followRedirects(true)
        .build()
) : HiFiHttpTransport {

    override suspend fun getText(url: String, headers: Map<String, String>): Pair<Int, String>? = try {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", DEFAULT_USER_AGENT)
            .header("Accept", "application/json, text/plain;q=0.8")
        headers.forEach { (k, v) -> builder.header(k, v) }
        client.newCall(builder.build()).awaitResponse { response ->
            val body = response.body?.string().orEmpty()
            response.code to body
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    override suspend fun probeBytes(
        url: String,
        maxBytes: Int,
        headers: Map<String, String>
    ): HiFiProbeResponse? = try {
        val clamped = maxBytes.coerceIn(16, 128)
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", DEFAULT_USER_AGENT)
            .header("Range", "bytes=0-${clamped - 1}")
        headers.forEach { (k, v) -> builder.header(k, v) }
        client.newCall(builder.build()).awaitResponse { response ->
            val contentType = response.header("Content-Type")
            val stream = response.body?.byteStream()
            val buffer = ByteArray(clamped)
            var total = 0
            if (stream != null) {
                while (total < clamped) {
                    val read = stream.read(buffer, total, clamped - total)
                    if (read <= 0) break
                    total += read
                }
            }
            HiFiProbeResponse(
                statusCode = response.code,
                contentType = contentType,
                headerBytes = buffer.copyOf(total)
            )
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    private companion object {
        const val DEFAULT_USER_AGENT = "Nuvox/2.0 (HiFiAudioResolver)"
    }
}

/**
 * Motor HiFi FLAC modular con resolución en cascada, caché en memoria,
 * cooldown por mirror caído, verificación estricta de bytes mágicos `fLaC`
 * y failover 100% transparente al extractor actual de YouTube / YouTube Music.
 */
class HiFiAudioResolver(
    private val transport: HiFiHttpTransport = OkHttpHiFiTransport(),
    private val fallbackResolver: suspend (videoId: String, quality: AudioQuality) -> String? = { id, q ->
        YTMusicApi.getAudioUrl(id, q)
    },
    private val tidalMirrors: List<String> = DEFAULT_TIDAL_MIRRORS,
    private val qobuzMirrors: List<String> = DEFAULT_QOBUZ_MIRRORS,
    private val enableArchiveOrg: Boolean = true,
    private val mirrorCooldownMs: Long = DEFAULT_MIRROR_COOLDOWN_MS,
    private val cacheTtlMs: Long = DEFAULT_CACHE_TTL_MS,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val customMirrorUrlProvider: () -> String? = { null },
    private val remoteInstanceListUrls: List<String> = DEFAULT_REMOTE_INSTANCE_LIST_URLS,
    private val enableRemoteDiscovery: Boolean = true,
    private val remoteDiscoveryTtlMs: Long = DEFAULT_REMOTE_DISCOVERY_TTL_MS,
    private val remoteDiscoveryTimeoutMs: Long = DEFAULT_REMOTE_DISCOVERY_TIMEOUT_MS,
    private val probeTimeoutMs: Long = DEFAULT_PROBE_TIMEOUT_MS
) {
    private data class CacheKey(
        val videoId: String,
        val preferHiFi: Boolean,
        val fallbackQuality: AudioQuality
    )

    private data class CacheEntry(
        val stream: ResolvedAudioStream,
        val expiresAtMs: Long
    )

    private val streamCache = ConcurrentHashMap<CacheKey, CacheEntry>()
    private val mirrorCooldownUntil = ConcurrentHashMap<String, Long>()
    private val remoteDiscoveryMutex = Mutex()
    @Volatile
    private var cachedRemoteMirrors: List<String> = emptyList()
    @Volatile
    private var remoteMirrorsExpiresAtMs: Long = 0L

    fun clearCache() {
        streamCache.clear()
    }

    fun clearMirrorCooldowns() {
        mirrorCooldownUntil.clear()
    }

    fun isMirrorOnCooldown(mirrorBaseUrl: String): Boolean {
        val until = mirrorCooldownUntil[mirrorBaseUrl.trimEnd('/')] ?: return false
        return clockMs() < until
    }

    fun markMirrorFailed(mirrorBaseUrl: String) {
        val key = mirrorBaseUrl.trimEnd('/')
        mirrorCooldownUntil[key] = clockMs() + mirrorCooldownMs
    }

    fun markMirrorHealthy(mirrorBaseUrl: String) {
        mirrorCooldownUntil.remove(mirrorBaseUrl.trimEnd('/'))
    }

    /**
     * Limpia cooldowns de mirrors y fuerza la actualización de la lista remota
     * de instancias activas de hifi-api / Monochrome.
     */
    suspend fun refreshMirrors(forceRemoteFetch: Boolean = true): List<String> = withContext(Dispatchers.IO) {
        clearMirrorCooldowns()
        if (forceRemoteFetch) {
            remoteDiscoveryMutex.withLock {
                remoteMirrorsExpiresAtMs = 0L
            }
        }
        resolveEffectiveTidalMirrors()
    }

    /**
     * Verifica rápidamente si un servidor mirror HiFi responde JSON válido (HTTP 200,
     * sin HTML de bloqueo ni 429) y mide la latencia en milisegundos.
     */
    suspend fun probeMirror(url: String): HiFiMirrorProbeResult = withContext(Dispatchers.IO) {
        val normalized = normalizeMirrorUrl(url)
            ?: return@withContext HiFiMirrorProbeResult(
                url = url.trim(),
                available = false,
                latencyMs = 0L,
                statusCode = null,
                detail = "URL inválida"
            )

        val startMs = clockMs()
        val probeUrl = "$normalized/search/?s=test"
        val response = withTimeoutOrNull(probeTimeoutMs) {
            transport.getText(probeUrl)
        }
        val latencyMs = (clockMs() - startMs).coerceAtLeast(0L)

        if (response == null) {
            return@withContext HiFiMirrorProbeResult(
                url = normalized,
                available = false,
                latencyMs = latencyMs,
                statusCode = null,
                detail = "Sin respuesta"
            )
        }

        val (statusCode, body) = response
        if (statusCode == 429) {
            return@withContext HiFiMirrorProbeResult(
                url = normalized,
                available = false,
                latencyMs = latencyMs,
                statusCode = statusCode,
                detail = "HTTP 429"
            )
        }
        if (statusCode != 200) {
            return@withContext HiFiMirrorProbeResult(
                url = normalized,
                available = false,
                latencyMs = latencyMs,
                statusCode = statusCode,
                detail = "HTTP $statusCode"
            )
        }
        if (looksLikeHtml(body) || !isValidJson(body)) {
            return@withContext HiFiMirrorProbeResult(
                url = normalized,
                available = false,
                latencyMs = latencyMs,
                statusCode = statusCode,
                detail = "Respuesta inválida"
            )
        }

        markMirrorHealthy(normalized)
        HiFiMirrorProbeResult(
            url = normalized,
            available = true,
            latencyMs = latencyMs,
            statusCode = statusCode,
            detail = "Conectado"
        )
    }

    internal suspend fun resolveEffectiveTidalMirrors(): List<String> {
        val custom = normalizeMirrorUrl(customMirrorUrlProvider())
        val remote = if (enableRemoteDiscovery) loadRemoteMirrorsIfNeeded() else emptyList()
        val ordered = LinkedHashSet<String>()
        if (custom != null) ordered += custom
        remote.forEach { normalizeMirrorUrl(it)?.let(ordered::add) }
        tidalMirrors.forEach { normalizeMirrorUrl(it)?.let(ordered::add) }
        return ordered.toList()
    }

    private suspend fun loadRemoteMirrorsIfNeeded(): List<String> {
        if (remoteInstanceListUrls.isEmpty()) return emptyList()
        val now = clockMs()
        if (now < remoteMirrorsExpiresAtMs) {
            return cachedRemoteMirrors
        }
        return remoteDiscoveryMutex.withLock {
            val lockedNow = clockMs()
            if (lockedNow < remoteMirrorsExpiresAtMs) {
                return@withLock cachedRemoteMirrors
            }
            val discovered = withTimeoutOrNull(remoteDiscoveryTimeoutMs) {
                val found = LinkedHashSet<String>()
                for (listUrl in remoteInstanceListUrls) {
                    val normalizedListUrl = normalizeMirrorUrl(listUrl) ?: continue
                    val resp = transport.getText(normalizedListUrl) ?: continue
                    if (resp.first !in 200..299 || looksLikeHtml(resp.second)) continue
                    val parsed = parseRemoteInstanceList(resp.second)
                    if (parsed.isNotEmpty()) {
                        found.addAll(parsed)
                        break
                    }
                }
                found.toList()
            }
            if (!discovered.isNullOrEmpty()) {
                cachedRemoteMirrors = discovered
                remoteMirrorsExpiresAtMs = clockMs() + remoteDiscoveryTtlMs
                PlatformLog.d("HiFiAudioResolver", "Lista remota de mirrors HiFi actualizada: ${discovered.size} instancias")
            } else {
                // Fallo o timeout: no bloquear, usar mirrors embebidos y reintentar recién tras un breve intervalo.
                remoteMirrorsExpiresAtMs = clockMs() + minOf(remoteDiscoveryTtlMs, REMOTE_FAILURE_RETRY_MS)
            }
            cachedRemoteMirrors
        }
    }

    suspend fun resolve(
        request: HiFiTrackRequest,
        preferHiFi: Boolean = true,
        fallbackQuality: AudioQuality = AudioQuality.HIGH
    ): ResolvedAudioStream? = withContext(Dispatchers.IO) {
        val key = CacheKey(request.videoId.trim(), preferHiFi, fallbackQuality)
        val now = clockMs()
        streamCache[key]?.let { cached ->
            if (cached.expiresAtMs > now) return@withContext cached.stream
            streamCache.remove(key)
        }

        val cleaned = cleanMetadata(request)

        val resolved: ResolvedAudioStream? = if (preferHiFi && cleaned.cleanTitle.isNotBlank()) {
            tryResolveTidalHiFi(cleaned)
                ?: tryResolveQobuzHiFi(cleaned)
                ?: (if (enableArchiveOrg) tryResolveArchiveOrg(cleaned) else null)
                ?: resolveFallback(request.videoId, fallbackQuality)
        } else {
            resolveFallback(request.videoId, fallbackQuality)
        }

        if (resolved != null) {
            if (streamCache.size >= MAX_CACHE_ENTRIES) {
                evictExpiredOrOldest()
            }
            streamCache[key] = CacheEntry(resolved, clockMs() + cacheTtlMs)
        }
        resolved
    }

    private suspend fun resolveFallback(videoId: String, quality: AudioQuality): ResolvedAudioStream? {
        val url = fallbackResolver(videoId, quality)?.takeIf { it.isNotBlank() } ?: return null
        return ResolvedAudioStream(
            url = url,
            quality = AudioQualityInfo.fromYouTubeStreamUrl(url, sourceName = "YouTube Music"),
            isFallback = true
        )
    }

    private fun evictExpiredOrOldest() {
        val now = clockMs()
        val iterator = streamCache.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (entry.value.expiresAtMs <= now) iterator.remove()
        }
        if (streamCache.size >= MAX_CACHE_ENTRIES) {
            streamCache.keys.take(MAX_CACHE_ENTRIES / 4).forEach { streamCache.remove(it) }
        }
    }

    // ───────────────────────── Nivel 1A: Mirrors Tidal hifi-api ─────────────────────────

    private suspend fun tryResolveTidalHiFi(meta: CleanedTrackMetadata): ResolvedAudioStream? {
        val query = buildSearchQuery(meta)
        if (query.isBlank()) return null

        val mirrors = resolveEffectiveTidalMirrors()
        for (rawBase in mirrors) {
            val base = rawBase.trimEnd('/')
            if (isMirrorOnCooldown(base)) continue

            val searchUrl = "$base/search/?s=${urlEncode(query)}"
            val searchResp = transport.getText(searchUrl)
            if (searchResp == null || searchResp.first !in 200..299 || !looksLikeJson(searchResp.second)) {
                markMirrorFailed(base)
                continue
            }

            val trackId = parseTidalBestTrackId(searchResp.second, meta)
            if (trackId == null) {
                markMirrorHealthy(base)
                continue
            }

            for (requestedQuality in listOf("HI_RES_LOSSLESS", "LOSSLESS")) {
                val trackUrl = "$base/track/?id=$trackId&quality=$requestedQuality"
                val trackResp = transport.getText(trackUrl)
                if (trackResp == null || trackResp.first !in 200..299 || !looksLikeJson(trackResp.second)) {
                    markMirrorFailed(base)
                    break
                }
                val candidate = parseTidalTrackStream(trackResp.second) ?: continue
                val verified = verifyFlacStream(
                    url = candidate.url,
                    sourceName = "Tidal HiFi",
                    expectedDurationSec = meta.durationSec,
                    hintBitDepth = candidate.bitDepth,
                    hintSampleRateHz = candidate.sampleRateHz,
                    hintBitrateKbps = candidate.bitrateKbps
                )
                if (verified != null) {
                    markMirrorHealthy(base)
                    PlatformLog.d("HiFiAudioResolver", "Tidal HiFi verificado en $base: ${verified.quality.formatTechnicalSummary()}")
                    return verified
                }
            }
        }
        return null
    }

    private data class CandidateStream(
        val url: String,
        val bitDepth: Int? = null,
        val sampleRateHz: Int? = null,
        val bitrateKbps: Int? = null
    )

    private fun parseTidalBestTrackId(jsonText: String, meta: CleanedTrackMetadata): String? {
        val root = runCatching { JSONObject(jsonText) }.getOrNull() ?: return null
        val items = root.optJSONObject("data")?.optJSONArray("items")
            ?: root.optJSONObject("tracks")?.optJSONArray("items")
            ?: root.optJSONArray("items")
            ?: return null

        var bestId: String? = null
        var bestScore = -1
        for (i in 0 until items.length()) {
            val item = items.optJSONObject(i) ?: continue
            val id = item.opt("id")?.toString()?.takeIf { it.isNotBlank() } ?: continue
            val title = item.optString("title").takeIf { it.isNotBlank() } ?: continue
            val artist = item.optJSONObject("artist")?.optString("name")
                ?: item.optJSONArray("artists")?.optJSONObject(0)?.optString("name")
                ?: ""
            val duration = item.optInt("duration", 0)
            val isrc = item.optString("isrc").takeIf { it.isNotBlank() }

            val score = scoreCandidateMatch(meta, title, artist, duration, isrc)
            if (score > bestScore) {
                bestScore = score
                bestId = id
            }
        }
        return if (bestScore >= MIN_MATCH_SCORE) bestId else null
    }

    private fun parseTidalTrackStream(jsonText: String): CandidateStream? {
        val trimmed = jsonText.trim()
        val obj: JSONObject = if (trimmed.startsWith("[")) {
            val arr = runCatching { JSONArray(trimmed) }.getOrNull() ?: return null
            (0 until arr.length()).asSequence()
                .mapNotNull { arr.optJSONObject(it) }
                .firstOrNull {
                    it.has("OriginalTrackUrl") || it.has("manifest") || it.has("url") || it.has("data")
                } ?: return null
        } else {
            runCatching { JSONObject(trimmed) }.getOrNull() ?: return null
        }

        val data = obj.optJSONObject("data") ?: obj
        val bitDepth = data.optInt("bitDepth", 0).takeIf { it > 0 }
        val sampleRate = data.optInt("sampleRate", 0).takeIf { it > 0 }
        val directUrl = data.optString("OriginalTrackUrl").takeIf { it.startsWith("http") }
            ?: data.optString("url").takeIf { it.startsWith("http") }
        if (directUrl != null) {
            return CandidateStream(directUrl, bitDepth = bitDepth, sampleRateHz = sampleRate)
        }

        val manifestB64 = data.optString("manifest").takeIf { it.isNotBlank() } ?: return null
        val decoded = runCatching { String(Base64.getDecoder().decode(manifestB64), Charsets.UTF_8) }.getOrNull()
            ?: return null
        val manifestJson = runCatching { JSONObject(decoded) }.getOrNull() ?: return null
        val mime = manifestJson.optString("mimeType").lowercase(Locale.ROOT)
        if (mime.isNotBlank() && !mime.contains("flac")) return null
        val urls = manifestJson.optJSONArray("urls") ?: return null
        val firstUrl = (0 until urls.length()).asSequence()
            .mapNotNull { urls.optString(it).takeIf { u -> u.startsWith("http") } }
            .firstOrNull() ?: return null
        return CandidateStream(firstUrl, bitDepth = bitDepth, sampleRateHz = sampleRate)
    }

    // ───────────────────────── Nivel 1B: Mirrors Qobuz / DAB ─────────────────────────

    private suspend fun tryResolveQobuzHiFi(meta: CleanedTrackMetadata): ResolvedAudioStream? {
        val query = buildSearchQuery(meta)
        if (query.isBlank()) return null

        for (rawBase in qobuzMirrors) {
            val base = rawBase.trimEnd('/')
            if (isMirrorOnCooldown(base)) continue

            val isSquid = base.contains("squid.wtf", ignoreCase = true)
            val searchUrl = if (isSquid) {
                "$base/api/get-music?q=${urlEncode(query)}&offset=0"
            } else {
                "$base/api/search?q=${urlEncode(query)}&type=track"
            }

            val searchResp = transport.getText(searchUrl)
            if (searchResp == null || searchResp.first !in 200..299 || !looksLikeJson(searchResp.second)) {
                markMirrorFailed(base)
                continue
            }

            val trackId = parseQobuzBestTrackId(searchResp.second, meta)
            if (trackId == null) {
                markMirrorHealthy(base)
                continue
            }

            val streamUrlEndpoint = if (isSquid) {
                "$base/api/download-music?track_id=$trackId&quality=27"
            } else {
                "$base/api/stream?trackId=$trackId&quality=27"
            }
            val streamResp = transport.getText(streamUrlEndpoint)
            if (streamResp == null || streamResp.first !in 200..299 || !looksLikeJson(streamResp.second)) {
                markMirrorFailed(base)
                continue
            }
            val candidate = parseQobuzStreamUrl(streamResp.second) ?: continue
            val verified = verifyFlacStream(
                url = candidate.url,
                sourceName = "Qobuz",
                expectedDurationSec = meta.durationSec,
                hintBitDepth = candidate.bitDepth,
                hintSampleRateHz = candidate.sampleRateHz,
                hintBitrateKbps = candidate.bitrateKbps
            )
            if (verified != null) {
                markMirrorHealthy(base)
                PlatformLog.d("HiFiAudioResolver", "Qobuz HiFi verificado en $base: ${verified.quality.formatTechnicalSummary()}")
                return verified
            }
        }
        return null
    }

    private fun parseQobuzBestTrackId(jsonText: String, meta: CleanedTrackMetadata): String? {
        val root = runCatching { JSONObject(jsonText) }.getOrNull() ?: return null
        val items = root.optJSONObject("data")?.optJSONObject("tracks")?.optJSONArray("items")
            ?: root.optJSONObject("tracks")?.optJSONArray("items")
            ?: root.optJSONArray("tracks")
            ?: root.optJSONArray("items")
            ?: return null

        var bestId: String? = null
        var bestScore = -1
        for (i in 0 until items.length()) {
            val item = items.optJSONObject(i) ?: continue
            val id = item.opt("id")?.toString()?.takeIf { it.isNotBlank() } ?: continue
            val title = item.optString("title").takeIf { it.isNotBlank() } ?: continue
            val artist = item.optJSONObject("performer")?.optString("name")
                ?: item.optJSONObject("artist")?.optString("name")
                ?: item.optString("artist").takeIf { it.isNotBlank() }
                ?: ""
            val duration = item.optInt("duration", 0)
            val isrc = item.optString("isrc").takeIf { it.isNotBlank() }

            val score = scoreCandidateMatch(meta, title, artist, duration, isrc)
            if (score > bestScore) {
                bestScore = score
                bestId = id
            }
        }
        return if (bestScore >= MIN_MATCH_SCORE) bestId else null
    }

    private fun parseQobuzStreamUrl(jsonText: String): CandidateStream? {
        val root = runCatching { JSONObject(jsonText) }.getOrNull() ?: return null
        val data = root.optJSONObject("data") ?: root
        val url = data.optString("url").takeIf { it.startsWith("http") }
            ?: root.optString("url").takeIf { it.startsWith("http") }
            ?: return null
        val bitDepth = data.optInt("bit_depth", data.optInt("bitDepth", 0)).takeIf { it > 0 }
        val sampleRateRaw = data.optDouble("sampling_rate", data.optDouble("sampleRate", 0.0))
        val sampleRateHz = when {
            sampleRateRaw <= 0.0 -> null
            sampleRateRaw < 1_000.0 -> (sampleRateRaw * 1_000.0).toInt()
            else -> sampleRateRaw.toInt()
        }
        return CandidateStream(url = url, bitDepth = bitDepth, sampleRateHz = sampleRateHz)
    }

    // ───────────────────────── Nivel 2: Archive.org (FLAC real) ─────────────────────────

    private suspend fun tryResolveArchiveOrg(meta: CleanedTrackMetadata): ResolvedAudioStream? {
        val base = ARCHIVE_ORG_BASE
        if (isMirrorOnCooldown(base)) return null

        val queryParts = buildList {
            add("title:(${escapeArchiveQuery(meta.cleanTitle)})")
            if (meta.cleanArtist.isNotBlank()) {
                add("creator:(${escapeArchiveQuery(meta.cleanArtist)})")
            }
            add("format:(Flac)")
        }.joinToString(" AND ")

        val searchUrl = "$base/advancedsearch.php?q=${urlEncode(queryParts)}&fl[]=identifier,title,creator&rows=4&output=json"
        val searchResp = transport.getText(searchUrl)
        if (searchResp == null || searchResp.first !in 200..299 || !looksLikeJson(searchResp.second)) {
            markMirrorFailed(base)
            return null
        }

        val docs = runCatching {
            JSONObject(searchResp.second).optJSONObject("response")?.optJSONArray("docs")
        }.getOrNull() ?: return null

        markMirrorHealthy(base)

        for (i in 0 until minOf(docs.length(), 3)) {
            val doc = docs.optJSONObject(i) ?: continue
            val identifier = doc.optString("identifier").takeIf { it.isNotBlank() } ?: continue
            val docTitle = doc.optString("title")
            val docCreator = doc.optString("creator")

            val metaResp = transport.getText("$base/metadata/${urlEncode(identifier)}") ?: continue
            if (metaResp.first !in 200..299 || !looksLikeJson(metaResp.second)) continue

            val files = runCatching { JSONObject(metaResp.second).optJSONArray("files") }.getOrNull() ?: continue
            val bestFile = selectBestArchiveFlacFile(files, meta, docTitle, docCreator) ?: continue
            val downloadUrl = "$base/download/$identifier/${encodePathSegments(bestFile.name)}"

            val verified = verifyFlacStream(
                url = downloadUrl,
                sourceName = "Archive.org",
                expectedDurationSec = meta.durationSec,
                hintBitrateKbps = bestFile.estimatedBitrateKbps
            )
            if (verified != null) {
                PlatformLog.d("HiFiAudioResolver", "Archive.org FLAC verificado: ${verified.quality.formatTechnicalSummary()}")
                return verified
            }
        }
        return null
    }

    private data class ArchiveFlacFile(
        val name: String,
        val estimatedBitrateKbps: Int?
    )

    private fun selectBestArchiveFlacFile(
        files: JSONArray,
        meta: CleanedTrackMetadata,
        fallbackTitle: String,
        fallbackArtist: String
    ): ArchiveFlacFile? {
        var best: ArchiveFlacFile? = null
        var bestScore = -1

        for (i in 0 until files.length()) {
            val file = files.optJSONObject(i) ?: continue
            val name = file.optString("name").takeIf { it.endsWith(".flac", ignoreCase = true) } ?: continue
            val title = file.optString("title").ifBlank {
                name.substringAfterLast('/').substringBeforeLast('.').replace('_', ' ').ifBlank { fallbackTitle }
            }
            val artist = file.optString("artist")
                .ifBlank { file.optString("creator") }
                .ifBlank { fallbackArtist }
            val durationSec = parseArchiveDurationSec(file.optString("length"))
            val sizeBytes = file.optString("size").toLongOrNull() ?: 0L
            val estBitrateKbps = if (sizeBytes > 0L && durationSec > 0) {
                ((sizeBytes * 8L) / (durationSec * 1000L)).toInt().takeIf { it in 200..9_000 }
            } else {
                null
            }

            val score = scoreCandidateMatch(meta, title, artist, durationSec, isrc = null)
            if (score > bestScore) {
                bestScore = score
                best = ArchiveFlacFile(name, estBitrateKbps)
            }
        }
        return if (bestScore >= MIN_MATCH_SCORE) best else null
    }

    // ───────────────────────── Verificación estricta de FLAC real ─────────────────────────

    internal suspend fun verifyFlacStream(
        url: String,
        sourceName: String,
        expectedDurationSec: Int = 0,
        hintBitDepth: Int? = null,
        hintSampleRateHz: Int? = null,
        hintBitrateKbps: Int? = null,
        headers: Map<String, String> = emptyMap()
    ): ResolvedAudioStream? {
        if (!url.startsWith("http://") && !url.startsWith("https://")) return null

        val probe = transport.probeBytes(url, maxBytes = 42, headers = headers) ?: return null
        if (probe.statusCode !in 200..299) return null

        val ct = probe.contentType?.lowercase(Locale.ROOT).orEmpty()
        if (ct.contains("text/html") ||
            ct.contains("application/json") ||
            ct.contains("audio/webm") ||
            ct.contains("audio/ogg") ||
            ct.contains("audio/mp4") ||
            ct.contains("audio/aac") ||
            ct.contains("audio/mpeg")
        ) {
            return null
        }

        // Magic bytes estrictos: debe ser FLAC real ("fLaC").
        val detectedContainer = AudioContainerInspector.detect(probe.headerBytes, probe.headerBytes.size)
        val streamInfo = AudioQualityInfo.parseFlacStreamInfo(probe.headerBytes, probe.headerBytes.size)
        if (detectedContainer != AudioContainerFormat.FLAC || streamInfo == null) {
            return null
        }

        // Si tenemos duración esperada y el header FLAC expone duración real, validamos tolerancia (±5 s).
        val headerDuration = streamInfo.durationSec
        if (expectedDurationSec > 0 && headerDuration != null && headerDuration > 0.0) {
            if (abs(headerDuration - expectedDurationSec.toDouble()) > DURATION_TOLERANCE_SEC.toDouble()) {
                return null
            }
        }

        val finalSampleRate = streamInfo.sampleRateHz.takeIf { it > 0 } ?: hintSampleRateHz
        val finalBitDepth = streamInfo.bitDepth.takeIf { it > 0 } ?: hintBitDepth ?: 16
        val finalChannels = streamInfo.channels.takeIf { it > 0 } ?: 2

        val quality = AudioQualityInfo.classify(
            codec = "FLAC",
            sampleRateHz = finalSampleRate,
            bitDepth = finalBitDepth,
            bitrateKbps = hintBitrateKbps,
            channels = finalChannels,
            sourceName = sourceName,
            isVerifiedLossless = true
        )
        if (!quality.isVerifiedLossless) return null

        return ResolvedAudioStream(
            url = url,
            quality = quality,
            isFallback = false,
            headers = headers
        )
    }

    companion object {
        const val DURATION_TOLERANCE_SEC = 5
        const val DEFAULT_MIRROR_COOLDOWN_MS = 5 * 60_000L
        const val DEFAULT_CACHE_TTL_MS = 15 * 60_000L
        const val DEFAULT_REMOTE_DISCOVERY_TTL_MS = 30 * 60_000L
        const val DEFAULT_REMOTE_DISCOVERY_TIMEOUT_MS = 2_500L
        const val DEFAULT_PROBE_TIMEOUT_MS = 4_000L
        private const val REMOTE_FAILURE_RETRY_MS = 2 * 60_000L
        private const val MAX_CACHE_ENTRIES = 200
        private const val MIN_MATCH_SCORE = 65
        private const val ARCHIVE_ORG_BASE = "https://archive.org"

        val DEFAULT_REMOTE_INSTANCE_LIST_URLS: List<String> = listOf(
            "https://raw.githubusercontent.com/monochrome-music/monochrome/main/public/instances.json",
            "https://raw.githubusercontent.com/binimum/hifi-api/main/instances.json"
        )

        val DEFAULT_TIDAL_MIRRORS: List<String> = listOf(
            "https://eu-central.monochrome.tf",
            "https://us-west.monochrome.tf",
            "https://arran.monochrome.tf",
            "https://triton.squid.wtf",
            "https://monochrome-api.samidy.com",
            "https://wolf.qqdl.site",
            "https://maus.qqdl.site",
            "https://vogel.qqdl.site",
            "https://hund.qqdl.site",
            "https://katze.qqdl.site"
        )

        val DEFAULT_QOBUZ_MIRRORS: List<String> = listOf(
            "https://qobuz.squid.wtf",
            "https://dabmusic.xyz",
            "https://dab.yeet.su"
        )

        private val NOISE_BRACKET_REGEX = Regex(
            """[\(\[\{]\s*(official\s*(music\s*)?(video|audio|lyric\s*video|visualizer|hd|4k)|video\s*oficial|audio\s*oficial|letra|lyrics?|lyric\s*video|visualizer|remaster(ed)?(\s*\d{4})?|\d{4}\s*remaster(ed)?|hd|hq|4k|explicit|clean\s*version|full\s*audio|original\s*mix)\s*[\)\]\}]""",
            RegexOption.IGNORE_CASE
        )

        private val TRAILING_NOISE_REGEX = Regex(
            """(\s*[-|•]\s*(official\s*(music\s*)?(video|audio|lyric\s*video)|video\s*oficial|audio\s*oficial|lyrics?|letra|remaster(ed)?(\s*\d{4})?|\d{4}\s*remaster(ed)?|hd|hq|4k))+$""",
            RegexOption.IGNORE_CASE
        )

        private val FEATURE_REGEX = Regex(
            """[\(\[]?\s*(feat\.?|ft\.?|featuring|con)\s+[^\)\]]+[\)\]]?""",
            RegexOption.IGNORE_CASE
        )

        private val ARTIST_NOISE_REGEX = Regex(
            """(\s*-\s*topic|\s+vevo|\s+official)$""",
            RegexOption.IGNORE_CASE
        )

        private val VARIANT_GUARD_TOKENS = listOf(
            "remix", "cover", "karaoke", "tribute", "sped up", "slowed", "nightcore", "8d", "instrumental", "live"
        )

        fun cleanTitle(rawTitle: String): String {
            var cleaned = rawTitle.trim()
            cleaned = NOISE_BRACKET_REGEX.replace(cleaned, " ")
            cleaned = TRAILING_NOISE_REGEX.replace(cleaned, " ")
            cleaned = FEATURE_REGEX.replace(cleaned, " ")
            cleaned = cleaned.replace(Regex("""\s{2,}"""), " ").trim()
            cleaned = cleaned.trimEnd('-', '|', '•', ' ')
            return cleaned
        }

        fun cleanArtist(rawArtist: String): String {
            var cleaned = rawArtist.trim()
            cleaned = ARTIST_NOISE_REGEX.replace(cleaned, "")
            cleaned = cleaned.substringBefore(" • ").substringBefore(" & ").substringBefore(",").trim()
            cleaned = cleaned.replace(Regex("""\s{2,}"""), " ").trim()
            return cleaned
        }

        fun cleanMetadata(request: HiFiTrackRequest): CleanedTrackMetadata = CleanedTrackMetadata(
            cleanTitle = cleanTitle(request.title),
            cleanArtist = cleanArtist(request.artist),
            durationSec = request.durationSec.coerceAtLeast(0),
            isrc = request.isrc?.trim()?.uppercase(Locale.ROOT)?.takeIf { it.length == 12 }
        )

        fun isDurationCompatible(
            expectedSec: Int,
            candidateSec: Int,
            toleranceSec: Int = DURATION_TOLERANCE_SEC
        ): Boolean {
            if (expectedSec <= 0 || candidateSec <= 0) return true
            return abs(expectedSec - candidateSec) <= toleranceSec
        }

        fun normalizeForCompare(text: String): String =
            Normalizer.normalize(text, Normalizer.Form.NFD)
                .replace(Regex("\\p{M}+"), "")
                .lowercase(Locale.ROOT)
                .replace(Regex("[^a-z0-9\\s]"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()

        internal fun scoreCandidateMatch(
            expected: CleanedTrackMetadata,
            candidateTitle: String,
            candidateArtist: String,
            candidateDurationSec: Int,
            isrc: String?
        ): Int {
            // Si ambos tienen ISRC y coinciden, es el mismo master grabado.
            val cleanIsrc = isrc?.trim()?.uppercase(Locale.ROOT)
            if (expected.isrc != null && cleanIsrc != null && expected.isrc == cleanIsrc) {
                if (!isDurationCompatible(expected.durationSec, candidateDurationSec)) return -1
                return 100
            }

            if (!isDurationCompatible(expected.durationSec, candidateDurationSec)) return -1

            val normExpectedTitle = normalizeForCompare(expected.cleanTitle)
            val normCandTitle = normalizeForCompare(cleanTitle(candidateTitle))
            if (normExpectedTitle.isBlank() || normCandTitle.isBlank()) return -1

            // Evitar remixes/covers/karaoke cuando la pista buscada no pidió esa variante.
            val rawCandLower = normalizeForCompare(candidateTitle)
            for (token in VARIANT_GUARD_TOKENS) {
                val candHas = containsWord(rawCandLower, token)
                val expectedHas = containsWord(normExpectedTitle, token)
                if (candHas && !expectedHas) return -1
            }

            var score = 0
            score += when {
                normCandTitle == normExpectedTitle -> 55
                tokenOverlapRatio(normExpectedTitle, normCandTitle) >= 0.8 -> 42
                normCandTitle.contains(normExpectedTitle) || normExpectedTitle.contains(normCandTitle) -> 35
                else -> return -1
            }

            val normExpectedArtist = normalizeForCompare(expected.cleanArtist)
            val normCandArtist = normalizeForCompare(cleanArtist(candidateArtist))
            if (normExpectedArtist.isNotBlank() && normCandArtist.isNotBlank()) {
                score += when {
                    normCandArtist == normExpectedArtist -> 35
                    normCandArtist.contains(normExpectedArtist) || normExpectedArtist.contains(normCandArtist) -> 28
                    tokenOverlapRatio(normExpectedArtist, normCandArtist) >= 0.5 -> 20
                    else -> return -1
                }
            } else {
                score += 15
            }

            if (expected.durationSec > 0 && candidateDurationSec > 0) {
                val diff = abs(expected.durationSec - candidateDurationSec)
                score += when {
                    diff <= 1 -> 10
                    diff <= 3 -> 7
                    else -> 4
                }
            }
            return score
        }

        private fun containsWord(haystack: String, needle: String): Boolean =
            Regex("""(^|\s)${Regex.escape(needle)}(\s|$)""").containsMatchIn(haystack)

        private fun tokenOverlapRatio(a: String, b: String): Double {
            val ta = a.split(' ').filter { it.isNotBlank() }.toSet()
            val tb = b.split(' ').filter { it.isNotBlank() }.toSet()
            if (ta.isEmpty() || tb.isEmpty()) return 0.0
            val common = ta.intersect(tb).size.toDouble()
            return common / maxOf(ta.size, tb.size).toDouble()
        }

        private fun buildSearchQuery(meta: CleanedTrackMetadata): String =
            listOf(meta.cleanArtist, meta.cleanTitle).filter { it.isNotBlank() }.joinToString(" ").trim()

        fun normalizeMirrorUrl(raw: String?): String? {
            val trimmed = raw?.trim().orEmpty()
            if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() }) return null
            val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
            val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return null
            if (scheme != "http" && scheme != "https") return null
            val host = uri.host?.takeIf { it.isNotBlank() } ?: return null
            if (host.contains("..")) return null
            return trimmed.trimEnd('/')
        }

        fun parseRemoteInstanceList(raw: String): List<String> {
            val trimmed = raw.trim()
            if (trimmed.isEmpty() || looksLikeHtml(trimmed)) return emptyList()
            val results = LinkedHashSet<String>()

            fun collectFromArray(array: JSONArray?) {
                if (array == null) return
                for (i in 0 until array.length()) {
                    val item = array.opt(i)
                    when (item) {
                        is String -> normalizeMirrorUrl(item)?.let(results::add)
                        is JSONObject -> {
                            if (!isInstanceObjectHealthy(item)) continue
                            val candidate = item.optString("url")
                                .ifBlank { item.optString("api") }
                                .ifBlank { item.optString("baseUrl") }
                                .ifBlank { item.optString("instance") }
                            normalizeMirrorUrl(candidate)?.let(results::add)
                        }
                    }
                }
            }

            when {
                trimmed.startsWith("[") -> {
                    val arr = runCatching { JSONArray(trimmed) }.getOrNull() ?: return emptyList()
                    collectFromArray(arr)
                }
                trimmed.startsWith("{") -> {
                    val obj = runCatching { JSONObject(trimmed) }.getOrNull() ?: return emptyList()
                    val arrayKeys = listOf("api", "instances", "mirrors", "servers", "urls", "tidal", "streaming")
                    for (key in arrayKeys) {
                        val arr = obj.optJSONArray(key)
                        if (arr != null) collectFromArray(arr)
                    }
                    // Soporte para objetos anidados tipo {"data": {"instances": [...]}}
                    obj.optJSONObject("data")?.let { dataObj ->
                        for (key in arrayKeys) {
                            val arr = dataObj.optJSONArray(key)
                            if (arr != null) collectFromArray(arr)
                        }
                    }
                }
                else -> {
                    trimmed.lineSequence().forEach { line ->
                        val clean = line.trim()
                        if (clean.startsWith("http://") || clean.startsWith("https://")) {
                            normalizeMirrorUrl(clean)?.let(results::add)
                        }
                    }
                }
            }
            return results.toList()
        }

        private fun isInstanceObjectHealthy(obj: JSONObject): Boolean {
            if (obj.has("online") && !obj.optBoolean("online", true)) return false
            if (obj.has("healthy") && !obj.optBoolean("healthy", true)) return false
            if (obj.has("active") && !obj.optBoolean("active", true)) return false
            if (obj.has("up") && !obj.optBoolean("up", true)) return false
            val status = obj.optString("status").trim().lowercase(Locale.ROOT)
            if (status in setOf("down", "offline", "dead", "error", "disabled", "blocked", "unhealthy")) {
                return false
            }
            return true
        }

        private fun looksLikeJson(body: String): Boolean {
            val trimmed = body.trimStart()
            return trimmed.startsWith("{") || trimmed.startsWith("[")
        }

        private fun isValidJson(body: String): Boolean {
            val trimmed = body.trim()
            if (trimmed.isEmpty()) return false
            return when {
                trimmed.startsWith("{") -> runCatching { JSONObject(trimmed) }.isSuccess
                trimmed.startsWith("[") -> runCatching { JSONArray(trimmed) }.isSuccess
                else -> false
            }
        }

        private fun looksLikeHtml(body: String): Boolean {
            val prefix = body.trimStart().take(120).lowercase(Locale.ROOT)
            return prefix.startsWith("<!doctype") ||
                prefix.startsWith("<html") ||
                prefix.startsWith("<head") ||
                prefix.startsWith("<body") ||
                prefix.startsWith("<?xml")
        }

        private fun urlEncode(value: String): String =
            URLEncoder.encode(value, Charsets.UTF_8.name())

        private fun encodePathSegments(path: String): String =
            path.split('/').joinToString("/") { segment ->
                URLEncoder.encode(segment, Charsets.UTF_8.name()).replace("+", "%20")
            }

        private fun escapeArchiveQuery(value: String): String =
            value.replace("\"", "").replace("(", "").replace(")", "").trim()

        private fun parseArchiveDurationSec(raw: String): Int {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return 0
            trimmed.toDoubleOrNull()?.let { return it.toInt().coerceAtLeast(0) }
            val parts = trimmed.split(':').mapNotNull { it.toIntOrNull() }
            return when (parts.size) {
                2 -> parts[0] * 60 + parts[1]
                3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
                else -> 0
            }
        }
    }
}
