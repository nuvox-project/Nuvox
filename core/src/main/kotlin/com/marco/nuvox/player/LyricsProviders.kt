package com.marco.nuvox.player

import com.marco.nuvox.data.awaitText
import kotlinx.coroutines.CancellationException
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.Base64

/**
 * Candidato individual seleccionable manualmente por el usuario (estilo ReChord).
 */
data class LyricsCandidate(
    val id: String,
    val provider: String,
    val title: String,
    val artist: String,
    val durationSec: Int?,
    val isSynced: Boolean,
    val preview: String,
    val result: LyricsResult,
    val granularity: LyricsSyncGranularity = if (isSynced) LyricsSyncGranularity.LINE else LyricsSyncGranularity.PLAIN
)

internal fun buildCandidatePreview(result: LyricsResult): String {
    val lines = when (result) {
        is LyricsResult.Synced -> result.lines.map { it.text.trim() }.filter { it.isNotBlank() }
        is LyricsResult.PlainOnly -> result.text.lineSequence().map { it.trim() }.filter { it.isNotBlank() }.toList()
        else -> emptyList()
    }
    return lines.take(2).joinToString(" / ").take(120)
}

internal interface LyricsProvider {
    val name: String
    suspend fun fetch(
        variants: List<Pair<String, String>>,
        album: String?,
        durationSeconds: Int?,
        videoId: String?
    ): LyricsResult
}

/**
 * Proveedor prioritario de letras sincronizadas sílaba a sílaba / palabra por palabra
 * compatible con la API pública de YouLyPlus / LyricsPlus v2.
 */
internal class YouLyPlusLyricsProvider(
    private val http: OkHttpClient
) : LyricsProvider {
    override val name: String = "YouLyPlus"

    override suspend fun fetch(
        variants: List<Pair<String, String>>,
        album: String?,
        durationSeconds: Int?,
        videoId: String?
    ): LyricsResult = fetch(variants, album, durationSeconds, LyricsMatchPolicy.STRICT)

    suspend fun fetch(
        variants: List<Pair<String, String>>,
        album: String?,
        durationSeconds: Int?,
        matchPolicy: LyricsMatchPolicy
    ): LyricsResult {
        var sawError = false
        var anyCompleted = false
        val strictLang = matchPolicy != LyricsMatchPolicy.STRICT

        for ((title, artist) in variants) {
            if (title.isBlank()) continue
            val (status, body) = requestWithMirrors(title, artist, album, durationSeconds)
            if (status == null) {
                sawError = true
                continue
            }
            if (status == 404) {
                anyCompleted = true
                continue
            }
            if (status !in 200..299 || body.isNullOrBlank()) {
                sawError = true
                continue
            }
            anyCompleted = true

            val parsed = parseYouLyPlusResponse(
                rawBody = body,
                expectedTitle = title,
                expectedArtist = artist,
                expectedDurationSec = durationSeconds,
                matchPolicy = matchPolicy
            ) ?: continue

            val checked = LyricsLanguageGuard.isResultLanguageCompatible(
                result = parsed,
                expectedTitle = title,
                expectedArtist = artist,
                strictFallback = strictLang
            )
            if (checked is LyricsResult.Synced) {
                return checked.withSource(name)
            }
        }

        return when {
            anyCompleted -> LyricsResult.NotFound
            sawError -> LyricsResult.Error("No se pudo consultar YouLyPlus.")
            else -> LyricsResult.NotFound
        }
    }

    suspend fun searchCandidates(
        query: String,
        titleHint: String,
        artistHint: String,
        durationSeconds: Int?
    ): List<LyricsCandidate> {
        val (title, artist) = resolveSearchTitleArtist(query, titleHint, artistHint)
        if (title.isBlank()) return emptyList()

        val (status, body) = requestWithMirrors(title, artist, null, durationSeconds)
        if (status == null || status !in 200..299 || body.isNullOrBlank()) return emptyList()

        val root = runCatching { JSONObject(body) }.getOrNull() ?: return emptyList()
        val parsed = parseYouLyPlusResponse(
            rawBody = body,
            expectedTitle = title,
            expectedArtist = artist,
            expectedDurationSec = durationSeconds,
            matchPolicy = LyricsMatchPolicy.RELAXED_WITH_ARTIST
        ) ?: return emptyList()

        val checked = LyricsLanguageGuard.isResultLanguageCompatible(
            result = parsed,
            expectedTitle = title,
            expectedArtist = artist,
            strictFallback = false
        ) as? LyricsResult.Synced ?: return emptyList()

        val tagged = checked.withSource(name) as LyricsResult.Synced
        val meta = root.optJSONObject("metadata")
        val resolvedTitle = meta?.optString("title")?.takeIf { it.isNotBlank() } ?: title
        val resolvedArtist = meta?.optString("artist")?.takeIf { it.isNotBlank() } ?: artist
        val resolvedDuration = parseMetadataDurationSec(meta)?.toInt() ?: durationSeconds
        val metaSource = meta?.optString("source")?.takeIf { it.isNotBlank() }
        val providerLabel = if (metaSource != null) "YouLyPlus ($metaSource)" else name

        return listOf(
            LyricsCandidate(
                id = "youlyplus-${resolvedTitle.lowercase()}-${resolvedArtist.lowercase()}",
                provider = providerLabel,
                title = resolvedTitle,
                artist = resolvedArtist,
                durationSec = resolvedDuration,
                isSynced = true,
                preview = buildCandidatePreview(tagged),
                result = tagged,
                granularity = tagged.granularity
            )
        )
    }

    private fun resolveSearchTitleArtist(query: String, titleHint: String, artistHint: String): Pair<String, String> {
        val trimmedQuery = query.trim()
        val dashParts = Regex("""^(.+?)\s+[-–—]\s+(.+)$""").find(trimmedQuery)
        if (dashParts != null) {
            return dashParts.groupValues[2].trim() to dashParts.groupValues[1].trim()
        }
        if (titleHint.isNotBlank() && trimmedQuery.contains(titleHint.trim(), ignoreCase = true)) {
            return titleHint.trim() to artistHint.trim()
        }
        return (trimmedQuery.ifBlank { titleHint.trim() }) to artistHint.trim()
    }

    private suspend fun requestWithMirrors(
        title: String,
        artist: String,
        album: String?,
        durationSeconds: Int?
    ): Pair<Int?, String?> {
        var lastCode: Int? = null
        for (endpoint in ENDPOINTS) {
            val urlBuilder = endpoint.toHttpUrl().newBuilder()
                .addQueryParameter("title", title)
                .addQueryParameter("source", SOURCES_PARAM)
            if (artist.isNotBlank()) urlBuilder.addQueryParameter("artist", artist)
            if (!album.isNullOrBlank()) urlBuilder.addQueryParameter("album", album)
            if (durationSeconds != null && durationSeconds > 0) {
                urlBuilder.addQueryParameter("duration", durationSeconds.toString())
            }

            val response = try {
                http.newCall(
                    Request.Builder()
                        .url(urlBuilder.build())
                        .header("User-Agent", USER_AGENT)
                        .build()
                ).awaitText()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Error de red/timeout/TLS -> probar siguiente mirror
                continue
            }

            val (code, body) = response
            if (code in 200..299) {
                return code to body
            }
            lastCode = code
            // Si el mirror principal responde 404 real sobre lyricsplus.binimum.org no hace falta
            // esperar mirrors caídos, salvo en 5xx / 429 / 402 / 403.
            if (code == 404 && endpoint == PRIMARY_ENDPOINT) {
                return 404 to body
            }
        }
        return lastCode to null
    }

    internal companion object {
        internal const val PRIMARY_ENDPOINT = "https://lyricsplus.binimum.org/v2/lyrics/get"
        internal val ENDPOINTS = listOf(
            PRIMARY_ENDPOINT,
            "https://lyricsplus.atomix.one/v2/lyrics/get",
            "https://lyricsplus-seven.vercel.app/v2/lyrics/get",
            "https://lyricsplus.prjktla.workers.dev/v2/lyrics/get"
        )
        private const val SOURCES_PARAM = "apple,lyricsplus,musixmatch,spotify,musixmatch-word"
        private const val USER_AGENT = "Nuvox/3.0.8 (https://github.com/nuvox-project/Nuvox)"

        internal fun parseYouLyPlusResponse(
            rawBody: String,
            expectedTitle: String = "",
            expectedArtist: String = "",
            expectedDurationSec: Int? = null,
            matchPolicy: LyricsMatchPolicy = LyricsMatchPolicy.STRICT
        ): LyricsResult.Synced? {
            val root = runCatching { JSONObject(rawBody) }.getOrNull() ?: return null
            val lyricsArray = root.optJSONArray("lyrics") ?: return null
            if (lyricsArray.length() == 0) return null

            val metadata = root.optJSONObject("metadata")
            val metaDurationSec = parseMetadataDurationSec(metadata)
            if (expectedDurationSec != null && expectedDurationSec > 0 && metaDurationSec != null) {
                val maxDiff = if (matchPolicy == LyricsMatchPolicy.STRICT) 10.0 else matchPolicy.maxDurationDiffSec
                if (kotlin.math.abs(metaDurationSec - expectedDurationSec) > maxDiff) {
                    return null
                }
            }

            // Si la metadata trae artista y estamos en política que requiere artista, evitar canciones homónimas de otro artista
            val metaArtist = metadata?.optString("artist")?.takeIf { it.isNotBlank() }
            if (matchPolicy.requireArtistMatch &&
                expectedArtist.isNotBlank() &&
                metaArtist != null &&
                !LyricsRepository.artistsCompatible(expectedArtist, metaArtist)
            ) {
                return null
            }

            val rootType = root.optString("type", "").trim()
            val parsedLines = mutableListOf<LyricLine>()

            for (i in 0 until lyricsArray.length()) {
                val item = lyricsArray.optJSONObject(i) ?: continue
                val lineTime = item.optLong("time", -1L)
                if (lineTime < 0L) continue
                val lineDuration = item.optLong("duration", 0L).coerceAtLeast(0L)
                val element = item.optJSONObject("element")
                val lineBg = item.optBoolean("isBackground", false) ||
                    element?.optBoolean("isBackground", false) == true

                val syllabusArr = item.optJSONArray("syllabus")
                val tokens = mutableListOf<LyricsSyllableToken>()
                if (syllabusArr != null && syllabusArr.length() > 0) {
                    for (j in 0 until syllabusArr.length()) {
                        val syl = syllabusArr.optJSONObject(j) ?: continue
                        val sylText = syl.optString("text", "")
                        if (sylText.isEmpty()) continue
                        val sylTime = syl.optLong("time", lineTime).coerceAtLeast(0L)
                        val sylDur = syl.optLong("duration", 0L)
                        val sylBg = if (syl.has("isBackground")) syl.optBoolean("isBackground", lineBg) else lineBg
                        val rawEnd = if (sylDur > 0L) sylTime + sylDur else -1L
                        tokens += LyricsSyllableToken(
                            text = sylText,
                            startMs = sylTime,
                            endMs = rawEnd,
                            isBackground = sylBg
                        )
                    }
                }

                // Completar endMs faltantes en sílabas sin modificar el texto ni agregar espacios falsos
                val fixedTokens = tokens.mapIndexed { idx, tok ->
                    if (tok.endMs > tok.startMs) {
                        tok
                    } else {
                        val nextStart = tokens.getOrNull(idx + 1)?.startMs
                        val fallbackEnd = when {
                            nextStart != null && nextStart > tok.startMs -> nextStart
                            lineDuration > 0L && (lineTime + lineDuration) > tok.startMs -> lineTime + lineDuration
                            else -> tok.startMs + 250L
                        }
                        tok.copy(endMs = fallbackEnd)
                    }
                }

                // Unión natural de sílabas: respetar espacios reales sin insertar espacios falsos
                val joinedFromSyllables = fixedTokens.joinToString("") { it.text }.trim()
                val rawText = item.optString("text", "").trim()
                val finalText = when {
                    rawText.isNotEmpty() -> rawText
                    joinedFromSyllables.isNotEmpty() -> joinedFromSyllables
                    else -> ""
                }
                if (finalText.isEmpty() && fixedTokens.isEmpty()) continue

                val computedEndMs = when {
                    lineDuration > 0L -> lineTime + lineDuration
                    fixedTokens.isNotEmpty() -> fixedTokens.maxOf { it.endMs }
                    else -> null
                }

                parsedLines += LyricLine(
                    timeMs = lineTime,
                    text = finalText,
                    endMs = computedEndMs,
                    syllables = fixedTokens,
                    isBackground = lineBg
                )
            }

            if (parsedLines.isEmpty()) return null
            val sortedLines = parsedLines.sortedBy { it.timeMs }

            // Validación de duración de respaldo si metadata no informó totalDuration
            if (expectedDurationSec != null && expectedDurationSec > 0 && metaDurationSec == null) {
                val lastEndSec = (sortedLines.last().endMs ?: sortedLines.last().timeMs) / 1000.0
                if (lastEndSec > expectedDurationSec + 45.0) return null
            }

            val hasTokens = sortedLines.any { it.syllables.isNotEmpty() }
            val granularity = when {
                !hasTokens -> LyricsSyncGranularity.LINE
                rootType.equals("Syllable", ignoreCase = true) -> LyricsSyncGranularity.SYLLABLE
                else -> LyricsRepository.inferGranularityFromLines(sortedLines)
            }
            return LyricsResult.Synced(
                lines = sortedLines,
                granularity = granularity,
                source = "YouLyPlus"
            )
        }

        internal fun parseMetadataDurationSec(metadata: JSONObject?): Double? {
            if (metadata == null) return null
            val numeric = metadata.optDouble("duration", Double.NaN)
            if (numeric.isFinite() && numeric > 0.0) {
                return if (numeric > 10_000.0) numeric / 1000.0 else numeric
            }
            val totalStr = metadata.optString("totalDuration", "").trim()
            if (totalStr.isEmpty()) return null
            val parts = totalStr.split(":")
            return when (parts.size) {
                2 -> {
                    val m = parts[0].toDoubleOrNull() ?: return null
                    val s = parts[1].toDoubleOrNull() ?: return null
                    m * 60.0 + s
                }
                3 -> {
                    val h = parts[0].toDoubleOrNull() ?: return null
                    val m = parts[1].toDoubleOrNull() ?: return null
                    val s = parts[2].toDoubleOrNull() ?: return null
                    h * 3600.0 + m * 60.0 + s
                }
                else -> totalStr.toDoubleOrNull()
            }
        }
    }
}

/**
 * Proveedor comunitario indexado por YouTube `videoId` y búsqueda de metadatos
 * (https://api-lyrics.simpmusic.org).
 */
internal class SimpMusicLyricsProvider(
    private val http: OkHttpClient
) : LyricsProvider {
    override val name: String = "SimpMusic"

    private val apiRoot = "https://api-lyrics.simpmusic.org/v1".toHttpUrl()

    override suspend fun fetch(
        variants: List<Pair<String, String>>,
        album: String?,
        durationSeconds: Int?,
        videoId: String?
    ): LyricsResult {
        val refTitle = variants.firstOrNull()?.first.orEmpty()
        val refArtist = variants.firstOrNull()?.second.orEmpty()
        val byVideo = fetchByVideoId(videoId, refTitle, refArtist)
        if (byVideo is LyricsResult.Synced) {
            return byVideo.withSource(name)
        }
        val searchRes = search(variants, album, durationSeconds, LyricsMatchPolicy.STRICT)
        if (searchRes is LyricsResult.Synced) {
            return searchRes.withSource(name)
        }
        if (byVideo is LyricsResult.PlainOnly) {
            return byVideo.withSource(name)
        }
        if (searchRes is LyricsResult.PlainOnly) {
            return searchRes.withSource(name)
        }
        return if (byVideo is LyricsResult.Error && searchRes !is LyricsResult.NotFound) {
            byVideo
        } else if (searchRes is LyricsResult.Error && byVideo !is LyricsResult.NotFound) {
            searchRes
        } else {
            LyricsResult.NotFound
        }
    }

    suspend fun fetchByVideoId(
        videoId: String?,
        expectedTitle: String = "",
        expectedArtist: String = ""
    ): LyricsResult {
        val cleanId = videoId?.trim()?.takeIf {
            it.isNotEmpty() && !it.startsWith("content://") && !it.startsWith("file://")
        } ?: return LyricsResult.NotFound

        val url = apiRoot.newBuilder().addPathSegment(cleanId).build()
        val (code, body) = try {
            http.newCall(
                Request.Builder()
                    .url(url)
                    .header("User-Agent", USER_AGENT)
                    .build()
            ).awaitText()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return LyricsResult.Error("No se pudo consultar SimpMusic.")
        }

        if (code == 404) return LyricsResult.NotFound
        if (code !in 200..299) {
            return LyricsResult.Error("HTTP $code en SimpMusic.")
        }

        val items = extractEntries(body)
        if (items.isEmpty()) return LyricsResult.NotFound
        return chooseDirectVideoEntry(items, expectedTitle, expectedArtist)
    }

    suspend fun search(
        variants: List<Pair<String, String>>,
        album: String?,
        durationSeconds: Int?,
        matchPolicy: LyricsMatchPolicy = LyricsMatchPolicy.STRICT
    ): LyricsResult {
        var plainFallback: LyricsResult.PlainOnly? = null
        var sawHttpError = false
        var anyCompleted = false
        val strictLang = matchPolicy != LyricsMatchPolicy.STRICT

        for ((title, artist) in variants) {
            if (title.isBlank()) continue
            val query = if (artist.isNotBlank()) "$artist $title" else title
            val searchUrl = apiRoot.newBuilder()
                .addPathSegment("search")
                .addQueryParameter("q", query)
                .addQueryParameter("limit", "8")
                .build()

            val (code, body) = try {
                http.newCall(
                    Request.Builder()
                        .url(searchUrl)
                        .header("User-Agent", USER_AGENT)
                        .build()
                ).awaitText()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                sawHttpError = true
                continue
            }

            if (code == 404) {
                anyCompleted = true
                continue
            }
            if (code !in 200..299) {
                sawHttpError = true
                continue
            }
            anyCompleted = true

            val entries = extractEntries(body)
            if (entries.isEmpty()) continue

            val chosen = chooseSearchEntry(entries, title, artist, album, durationSeconds, matchPolicy)
            val langChecked = if (chosen is LyricsResult.Synced || chosen is LyricsResult.PlainOnly) {
                LyricsLanguageGuard.isResultLanguageCompatible(chosen, title, artist, strictLang)
            } else chosen

            when (langChecked) {
                is LyricsResult.Synced -> return langChecked.withSource(name)
                is LyricsResult.PlainOnly -> if (plainFallback == null) plainFallback = langChecked.withSource(name) as LyricsResult.PlainOnly
                else -> Unit
            }
        }

        if (plainFallback != null) return plainFallback
        return if (anyCompleted) {
            LyricsResult.NotFound
        } else if (sawHttpError) {
            LyricsResult.Error("No se pudo consultar SimpMusic.")
        } else {
            LyricsResult.NotFound
        }
    }

    suspend fun searchCandidates(query: String, videoId: String?): List<LyricsCandidate> {
        val out = mutableListOf<LyricsCandidate>()
        val cleanId = videoId?.trim()?.takeIf {
            it.isNotEmpty() && !it.startsWith("content://") && !it.startsWith("file://")
        }
        if (cleanId != null) {
            runCatching {
                val url = apiRoot.newBuilder().addPathSegment(cleanId).build()
                val (code, body) = http.newCall(
                    Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
                ).awaitText()
                if (code in 200..299) {
                    extractEntries(body).forEachIndexed { idx, entry ->
                        val parsed = parseSimpMusicEntry(entry)
                        if (parsed is LyricsResult.Synced || parsed is LyricsResult.PlainOnly) {
                            val tagged = parsed.withSource(name)
                            out += LyricsCandidate(
                                id = "simpmusic-vid-$cleanId-$idx",
                                provider = "SimpMusic",
                                title = entry.nonBlank("songTitle") ?: entry.nonBlank("title") ?: "Video actual",
                                artist = entry.nonBlank("artistName") ?: entry.nonBlank("artist") ?: "",
                                durationSec = entry.optInt("durationSeconds", 0).takeIf { it > 0 },
                                isSynced = tagged is LyricsResult.Synced,
                                preview = buildCandidatePreview(tagged),
                                result = tagged,
                                granularity = tagged.syncGranularity()
                            )
                        }
                    }
                }
            }
        }

        if (query.isNotBlank()) {
            runCatching {
                val searchUrl = apiRoot.newBuilder()
                    .addPathSegment("search")
                    .addQueryParameter("q", query.trim())
                    .addQueryParameter("limit", "8")
                    .build()
                val (code, body) = http.newCall(
                    Request.Builder().url(searchUrl).header("User-Agent", USER_AGENT).build()
                ).awaitText()
                if (code in 200..299) {
                    extractEntries(body).forEachIndexed { idx, entry ->
                        val parsed = parseSimpMusicEntry(entry)
                        if (parsed is LyricsResult.Synced || parsed is LyricsResult.PlainOnly) {
                            val tagged = parsed.withSource(name)
                            out += LyricsCandidate(
                                id = "simpmusic-q-$idx-${entry.optString("id", "$idx")}",
                                provider = "SimpMusic",
                                title = entry.nonBlank("songTitle") ?: entry.nonBlank("title") ?: query,
                                artist = entry.nonBlank("artistName") ?: entry.nonBlank("artist") ?: "",
                                durationSec = entry.optInt("durationSeconds", 0).takeIf { it > 0 },
                                isSynced = tagged is LyricsResult.Synced,
                                preview = buildCandidatePreview(tagged),
                                result = tagged,
                                granularity = tagged.syncGranularity()
                            )
                        }
                    }
                }
            }
        }
        return out
    }

    internal companion object {
        private const val USER_AGENT = "Nuvox/3.0.8 (https://github.com/nuvox-project/Nuvox)"

        internal fun extractEntries(rawBody: String): List<JSONObject> {
            val trimmed = rawBody.trim()
            if (trimmed.isEmpty()) return emptyList()
            if (trimmed.startsWith("[")) {
                val arr = runCatching { JSONArray(trimmed) }.getOrNull() ?: return emptyList()
                return (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
            }
            val root = runCatching { JSONObject(trimmed) }.getOrNull() ?: return emptyList()
            val dataArray = root.optJSONArray("data")
            if (dataArray != null) {
                return (0 until dataArray.length()).mapNotNull { dataArray.optJSONObject(it) }
            }
            val dataObject = root.optJSONObject("data")
            if (dataObject != null) {
                return listOf(dataObject)
            }
            return emptyList()
        }

        internal fun chooseDirectVideoEntry(
            entries: List<JSONObject>,
            expectedTitle: String = "",
            expectedArtist: String = ""
        ): LyricsResult {
            var plainFallback: LyricsResult.PlainOnly? = null
            for (entry in entries) {
                val parsed = parseSimpMusicEntry(entry) ?: continue
                val checked = if (expectedTitle.isNotBlank() || expectedArtist.isNotBlank()) {
                    LyricsLanguageGuard.isResultLanguageCompatible(
                        parsed,
                        expectedTitle,
                        expectedArtist,
                        strictFallback = false
                    ) ?: continue
                } else parsed

                when (checked) {
                    is LyricsResult.Synced -> return checked
                    is LyricsResult.PlainOnly -> if (plainFallback == null) plainFallback = checked
                    else -> Unit
                }
            }
            return plainFallback ?: LyricsResult.NotFound
        }

        internal fun chooseSearchEntry(
            entries: List<JSONObject>,
            expectedTitle: String,
            expectedArtist: String,
            expectedAlbum: String?,
            expectedDurationSec: Int?,
            matchPolicy: LyricsMatchPolicy
        ): LyricsResult {
            return entries.asSequence()
                .mapNotNull { entry ->
                    val parsed = parseSimpMusicEntry(entry) ?: return@mapNotNull null
                    if (parsed == LyricsResult.NotFound) return@mapNotNull null
                    val title = entry.nonBlank("songTitle")
                        ?: entry.nonBlank("title")
                        ?: entry.nonBlank("trackName")
                        ?: return@mapNotNull null
                    val artist = entry.nonBlank("artistName")
                        ?: entry.nonBlank("artist")
                        ?: ""
                    val album = entry.nonBlank("albumName") ?: entry.nonBlank("album")
                    val durationSec = entry.optDouble("durationSeconds")
                        .takeIf { it.isFinite() && it > 0.0 }
                        ?: entry.optDouble("duration").takeIf { it.isFinite() && it > 0.0 }
                    val score = LyricsRepository.scoreMetadataMatch(
                        candidateTitle = title,
                        candidateArtist = artist,
                        candidateAlbum = album,
                        candidateDurationSec = durationSec,
                        hasSynced = parsed is LyricsResult.Synced,
                        expectedTitle = expectedTitle,
                        expectedArtist = expectedArtist,
                        expectedAlbum = expectedAlbum,
                        expectedDurationSec = expectedDurationSec,
                        policy = matchPolicy
                    ) ?: return@mapNotNull null
                    score to parsed
                }
                .sortedByDescending { it.first }
                .map { it.second }
                .firstOrNull()
                ?: LyricsResult.NotFound
        }

        internal fun parseSimpMusicEntry(entry: JSONObject): LyricsResult? {
            if (entry.optBoolean("instrumental", false)) return LyricsResult.NotFound
            val syncedRaw = entry.nonBlank("syncedLyrics")
                ?: entry.nonBlank("syncedLyric")
                ?: entry.nonBlank("lrc")
            if (syncedRaw != null) {
                val parsed = LyricsRepository.parseLrcResult(syncedRaw)
                if (parsed != null) return parsed
                if (!syncedRaw.trimStart().startsWith("[")) {
                    return LyricsResult.PlainOnly(syncedRaw.trim())
                }
            }
            val plainRaw = entry.nonBlank("plainLyrics")
                ?: entry.nonBlank("plainLyric")
                ?: entry.nonBlank("lyrics")
            return plainRaw?.let { LyricsResult.PlainOnly(it.trim()) }
        }

        private fun JSONObject.nonBlank(key: String): String? =
            if (isNull(key)) null else optString(key).takeIf { it.isNotBlank() }
    }
}

/**
 * Proveedor secundario de letras sincronizadas LRC (KuGou).
 * Limpia traducciones CJK en archivos bilingües y descarta candidatos cuyo idioma
 * no coincida con el tema buscado.
 */
internal class KuGouLyricsProvider(
    private val http: OkHttpClient
) : LyricsProvider {
    override val name: String = "KuGou"

    private val searchSongBase = "https://mobileservice.kugou.com/api/v3/search/song".toHttpUrl()
    private val searchLyricsBase = "https://lyrics.kugou.com/search".toHttpUrl()
    private val downloadLyricsBase = "https://lyrics.kugou.com/download".toHttpUrl()

    override suspend fun fetch(
        variants: List<Pair<String, String>>,
        album: String?,
        durationSeconds: Int?,
        videoId: String?
    ): LyricsResult = fetch(variants, album, durationSeconds, LyricsMatchPolicy.STRICT)

    suspend fun fetch(
        variants: List<Pair<String, String>>,
        album: String?,
        durationSeconds: Int?,
        matchPolicy: LyricsMatchPolicy
    ): LyricsResult {
        var sawHttpError = false
        val strictLang = matchPolicy != LyricsMatchPolicy.STRICT
        for ((title, artist) in variants) {
            if (title.isBlank()) continue
            val keyword = if (artist.isNotBlank()) "$artist - $title" else title
            val searchUrl = searchSongBase.newBuilder()
                .addQueryParameter("version", "9108")
                .addQueryParameter("plat", "0")
                .addQueryParameter("pagesize", "8")
                .addQueryParameter("showtype", "0")
                .addQueryParameter("keyword", keyword)
                .build()

            val (code, body) = try {
                http.newCall(
                    Request.Builder()
                        .url(searchUrl)
                        .header("User-Agent", USER_AGENT)
                        .build()
                ).awaitText()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                sawHttpError = true
                continue
            }

            if (code !in 200..299) {
                if (code != 404) sawHttpError = true
                continue
            }

            val infoArray = runCatching {
                JSONObject(body).optJSONObject("data")?.optJSONArray("info")
            }.getOrNull() ?: continue

            val rankedHashes = rankKuGouCandidates(infoArray, title, artist, album, durationSeconds, matchPolicy)
            for ((hash, durationMs) in rankedHashes.take(3)) {
                val lrc = downloadKuGouLrc(title, hash, durationMs)
                if (lrc != null) {
                    val parsed = LyricsRepository.parseLrcResult(lrc, source = name)
                    if (parsed != null) {
                        val checked = LyricsLanguageGuard.isResultLanguageCompatible(
                            parsed,
                            expectedTitle = title,
                            expectedArtist = artist,
                            strictFallback = strictLang
                        )
                        if (checked is LyricsResult.Synced) {
                            return checked.withSource(name)
                        }
                    }
                }
            }
        }
        return if (sawHttpError) {
            LyricsResult.Error("No se pudo consultar KuGou.")
        } else {
            LyricsResult.NotFound
        }
    }

    suspend fun searchCandidates(
        query: String,
        expectedTitle: String,
        expectedArtist: String
    ): List<LyricsCandidate> {
        if (query.isBlank()) return emptyList()
        val searchUrl = searchSongBase.newBuilder()
            .addQueryParameter("version", "9108")
            .addQueryParameter("plat", "0")
            .addQueryParameter("pagesize", "5")
            .addQueryParameter("showtype", "0")
            .addQueryParameter("keyword", query.trim())
            .build()

        val (code, body) = try {
            http.newCall(Request.Builder().url(searchUrl).header("User-Agent", USER_AGENT).build()).awaitText()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return emptyList()
        }
        if (code !in 200..299) return emptyList()

        val infoArray = runCatching {
            JSONObject(body).optJSONObject("data")?.optJSONArray("info")
        }.getOrNull() ?: return emptyList()

        val out = mutableListOf<LyricsCandidate>()
        for (i in 0 until minOf(3, infoArray.length())) {
            val item = infoArray.optJSONObject(i) ?: continue
            val hash = item.optString("hash", "").takeIf { it.isNotBlank() } ?: continue
            val songName = item.optString("songname", query)
            val singerName = item.optString("singername", "")
            val durSec = item.optInt("duration", 0).takeIf { it > 0 }
            val lrc = downloadKuGouLrc(songName, hash, (durSec ?: 0) * 1000) ?: continue
            val parsed = LyricsRepository.parseLrcResult(lrc, source = name) ?: continue
            val sanitized = LyricsLanguageGuard.sanitizeSyncedLines(parsed.lines, expectedTitle, expectedArtist)
            if (sanitized.isEmpty()) continue
            val res = parsed.copy(lines = sanitized)
            out += LyricsCandidate(
                id = "kugou-$hash",
                provider = "KuGou",
                title = songName,
                artist = singerName,
                durationSec = durSec,
                isSynced = true,
                preview = buildCandidatePreview(res),
                result = res,
                granularity = res.granularity
            )
        }
        return out
    }

    internal fun rankKuGouCandidates(
        infoArray: JSONArray,
        expectedTitle: String,
        expectedArtist: String,
        expectedAlbum: String?,
        expectedDurationSec: Int?,
        matchPolicy: LyricsMatchPolicy = LyricsMatchPolicy.STRICT
    ): List<Pair<String, Int>> {
        val metaLatinOnly = !LyricsLanguageGuard.hasNonLatinScript(expectedTitle) &&
            !LyricsLanguageGuard.hasNonLatinScript(expectedArtist)
        return (0 until infoArray.length()).asSequence()
            .mapNotNull { infoArray.optJSONObject(it) }
            .mapNotNull { item ->
                val hash = item.optString("hash", "").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val songName = item.optString("songname", "")
                val singerName = item.optString("singername", "")
                if (metaLatinOnly &&
                    (LyricsLanguageGuard.hasNonLatinScript(songName) || LyricsLanguageGuard.hasNonLatinScript(singerName))
                ) {
                    return@mapNotNull null
                }
                val albumName = item.optString("album_name", "")
                val durationSec = item.optInt("duration", 0).takeIf { it > 0 }?.toDouble()
                val score = LyricsRepository.scoreMetadataMatch(
                    candidateTitle = songName,
                    candidateArtist = singerName,
                    candidateAlbum = albumName,
                    candidateDurationSec = durationSec,
                    hasSynced = true,
                    expectedTitle = expectedTitle,
                    expectedArtist = expectedArtist,
                    expectedAlbum = expectedAlbum,
                    expectedDurationSec = expectedDurationSec,
                    policy = matchPolicy
                ) ?: return@mapNotNull null
                val durMs = ((durationSec ?: expectedDurationSec?.toDouble() ?: 0.0) * 1000).toInt()
                Triple(score, hash, durMs)
            }
            .sortedByDescending { it.first }
            .map { it.second to it.third }
            .distinctBy { it.first }
            .toList()
    }

    private suspend fun downloadKuGouLrc(title: String, hash: String, durationMs: Int): String? {
        val searchUrl = searchLyricsBase.newBuilder()
            .addQueryParameter("ver", "1")
            .addQueryParameter("man", "yes")
            .addQueryParameter("client", "pc")
            .addQueryParameter("keyword", title)
            .addQueryParameter("duration", durationMs.coerceAtLeast(0).toString())
            .addQueryParameter("hash", hash)
            .build()

        val (searchCode, searchBody) = try {
            http.newCall(
                Request.Builder().url(searchUrl).header("User-Agent", USER_AGENT).build()
            ).awaitText()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return null
        }
        if (searchCode !in 200..299) return null

        val candidate = runCatching {
            JSONObject(searchBody).optJSONArray("candidates")?.optJSONObject(0)
        }.getOrNull() ?: return null

        val id = candidate.optString("id", "").takeIf { it.isNotBlank() } ?: return null
        val accessKey = candidate.optString("accesskey", "").takeIf { it.isNotBlank() } ?: return null

        val downloadUrl = downloadLyricsBase.newBuilder()
            .addQueryParameter("ver", "1")
            .addQueryParameter("client", "pc")
            .addQueryParameter("id", id)
            .addQueryParameter("accesskey", accessKey)
            .addQueryParameter("fmt", "lrc")
            .addQueryParameter("charset", "utf8")
            .build()

        val (dlCode, dlBody) = try {
            http.newCall(
                Request.Builder().url(downloadUrl).header("User-Agent", USER_AGENT).build()
            ).awaitText()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return null
        }
        if (dlCode !in 200..299) return null

        val encoded = runCatching { JSONObject(dlBody).optString("content", "") }.getOrNull()
            ?.takeIf { it.isNotBlank() } ?: return null

        return runCatching {
            String(Base64.getMimeDecoder().decode(encoded), Charsets.UTF_8)
                .removePrefix("\uFEFF")
                .takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    private companion object {
        const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
    }
}

/**
 * Proveedor oficial de pestaña de Letras de YouTube Music (InnerTube `next` -> `browse`),
 * usado como respaldo cuando se conoce el `videoId` de la pista.
 */
internal class YouTubeMusicLyricsProvider(
    private val http: OkHttpClient
) : LyricsProvider {
    override val name: String = "YouTube Music"

    private val nextEndpoint = "https://music.youtube.com/youtubei/v1/next?prettyPrint=false".toHttpUrl()
    private val browseEndpoint = "https://music.youtube.com/youtubei/v1/browse?prettyPrint=false".toHttpUrl()
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    override suspend fun fetch(
        variants: List<Pair<String, String>>,
        album: String?,
        durationSeconds: Int?,
        videoId: String?
    ): LyricsResult {
        val cleanId = videoId?.trim()?.takeIf {
            it.isNotEmpty() && !it.startsWith("content://") && !it.startsWith("file://")
        } ?: return LyricsResult.NotFound

        val nextPayload = JSONObject()
            .put("videoId", cleanId)
            .put("context", webRemixContext())
            .toString()

        val (nextCode, nextBody) = try {
            http.newCall(
                Request.Builder()
                    .url(nextEndpoint)
                    .post(nextPayload.toRequestBody(jsonMediaType))
                    .header("User-Agent", WEB_UA)
                    .header("Origin", "https://music.youtube.com")
                    .header("Referer", "https://music.youtube.com/")
                    .build()
            ).awaitText()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return LyricsResult.Error("No se pudo consultar letras de YouTube Music.")
        }

        if (nextCode !in 200..299) {
            return if (nextCode == 404) LyricsResult.NotFound else LyricsResult.Error("HTTP $nextCode en YouTube Music.")
        }

        val browseId = runCatching { extractLyricsBrowseId(JSONObject(nextBody)) }.getOrNull()
            ?: return LyricsResult.NotFound

        val browsePayload = JSONObject()
            .put("browseId", browseId)
            .put("context", webRemixContext())
            .toString()

        val (browseCode, browseBody) = try {
            http.newCall(
                Request.Builder()
                    .url(browseEndpoint)
                    .post(browsePayload.toRequestBody(jsonMediaType))
                    .header("User-Agent", WEB_UA)
                    .header("Origin", "https://music.youtube.com")
                    .header("Referer", "https://music.youtube.com/")
                    .build()
            ).awaitText()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return LyricsResult.Error("No se pudo abrir la letra en YouTube Music.")
        }

        if (browseCode !in 200..299) {
            return if (browseCode == 404) LyricsResult.NotFound else LyricsResult.Error("HTTP $browseCode en letra de YouTube Music.")
        }

        return runCatching { parseBrowseLyricsResponse(JSONObject(browseBody)).withSource(name) }
            .getOrDefault(LyricsResult.NotFound)
    }

    private fun webRemixContext(): JSONObject = JSONObject().put(
        "client",
        JSONObject()
            .put("clientName", "WEB_REMIX")
            .put("clientVersion", "1.20241118.01.00")
            .put("hl", "es-419")
    )

    internal companion object {
        private const val WEB_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"

        internal fun extractLyricsBrowseId(nextRoot: JSONObject): String? {
            val tabs = nextRoot
                .optJSONObject("contents")
                ?.optJSONObject("singleColumnMusicWatchNextResultsRenderer")
                ?.optJSONObject("tabbedRenderer")
                ?.optJSONObject("watchNextTabbedResultsRenderer")
                ?.optJSONArray("tabs")
                ?: return null

            for (i in 0 until tabs.length()) {
                val tabRenderer = tabs.optJSONObject(i)?.optJSONObject("tabRenderer") ?: continue
                if (tabRenderer.optBoolean("unselectable", false)) continue
                val browseEndpoint = tabRenderer.optJSONObject("endpoint")?.optJSONObject("browseEndpoint") ?: continue
                val browseId = browseEndpoint.optString("browseId", "")
                val pageType = browseEndpoint
                    .optJSONObject("browseEndpointContextSupportedConfigs")
                    ?.optJSONObject("browseEndpointContextMusicConfig")
                    ?.optString("pageType", "")
                    .orEmpty()
                if (browseId.isNotBlank() &&
                    (pageType == "MUSIC_PAGE_TYPE_TRACK_LYRICS" || browseId.startsWith("MPLYt"))
                ) {
                    return browseId
                }
            }
            return null
        }

        internal fun parseBrowseLyricsResponse(browseRoot: JSONObject): LyricsResult {
            val timedArray = findJsonArrayByKey(browseRoot, "timedLyricsData")
            if (timedArray != null) {
                val lines = mutableListOf<LyricLine>()
                for (i in 0 until timedArray.length()) {
                    val item = timedArray.optJSONObject(i) ?: continue
                    val text = item.optString("lyricLine", "").trim()
                    val startMs = item.optJSONObject("cueRange")
                        ?.optString("startTimeMilliseconds")
                        ?.toLongOrNull()
                        ?: continue
                    if (text.isNotEmpty() || lines.isNotEmpty()) {
                        lines += LyricLine(startMs.coerceAtLeast(0L), text)
                    }
                }
                if (lines.size >= 2) {
                    return LyricsResult.Synced(lines.sortedBy { it.timeMs })
                }
            }

            val shelf = findJsonObjectByKey(browseRoot, "musicDescriptionShelfRenderer")
            val runs = shelf?.optJSONObject("description")?.optJSONArray("runs")
            if (runs != null && runs.length() > 0) {
                val sb = StringBuilder()
                for (i in 0 until runs.length()) {
                    sb.append(runs.optJSONObject(i)?.optString("text", "").orEmpty())
                }
                val plain = sb.toString().trim()
                if (plain.isNotBlank()) {
                    return LyricsResult.PlainOnly(plain)
                }
            }

            return LyricsResult.NotFound
        }

        private fun findJsonObjectByKey(node: Any?, targetKey: String): JSONObject? {
            when (node) {
                is JSONObject -> {
                    node.optJSONObject(targetKey)?.let { return it }
                    val keys = node.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        findJsonObjectByKey(node.opt(k), targetKey)?.let { return it }
                    }
                }
                is JSONArray -> {
                    for (i in 0 until node.length()) {
                        findJsonObjectByKey(node.opt(i), targetKey)?.let { return it }
                    }
                }
            }
            return null
        }

        private fun findJsonArrayByKey(node: Any?, targetKey: String): JSONArray? {
            when (node) {
                is JSONObject -> {
                    node.optJSONArray(targetKey)?.let { return it }
                    val keys = node.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        findJsonArrayByKey(node.opt(k), targetKey)?.let { return it }
                    }
                }
                is JSONArray -> {
                    for (i in 0 until node.length()) {
                        findJsonArrayByKey(node.opt(i), targetKey)?.let { return it }
                    }
                }
            }
            return null
        }
    }
}
