package com.marco.nuvox.player

import com.marco.nuvox.data.awaitText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.abs

enum class LyricsSyncGranularity {
    SYLLABLE,
    WORD,
    LINE,
    PLAIN
}

data class LyricsSyllableToken(
    val text: String,
    val startMs: Long,
    val endMs: Long,
    val isBackground: Boolean = false
)

data class LyricsWordGroup(
    val tokens: List<LyricsSyllableToken>,
    val isBackground: Boolean = false
)

data class LyricsInstrumentalGap(
    val afterLineIndex: Int,
    val startMs: Long,
    val endMs: Long
)

data class LyricLine(
    val timeMs: Long,
    val text: String,
    val endMs: Long? = null,
    val syllables: List<LyricsSyllableToken> = emptyList(),
    val isBackground: Boolean = false
)

sealed class LyricsResult {
    data class Synced(
        val lines: List<LyricLine>,
        val granularity: LyricsSyncGranularity = LyricsSyncGranularity.LINE,
        val source: String? = null
    ) : LyricsResult()

    data class PlainOnly(
        val text: String,
        val source: String? = null
    ) : LyricsResult()

    object NotFound : LyricsResult()
    data class Error(val message: String) : LyricsResult()
}

fun LyricsResult.syncGranularity(): LyricsSyncGranularity = when (this) {
    is LyricsResult.Synced -> granularity
    is LyricsResult.PlainOnly -> LyricsSyncGranularity.PLAIN
    else -> LyricsSyncGranularity.PLAIN
}

fun LyricsResult.sourceLabel(): String? = when (this) {
    is LyricsResult.Synced -> source
    is LyricsResult.PlainOnly -> source
    else -> null
}

internal fun LyricsResult.withSource(providerName: String): LyricsResult = when (this) {
    is LyricsResult.Synced -> if (source.isNullOrBlank()) copy(source = providerName) else this
    is LyricsResult.PlainOnly -> if (source.isNullOrBlank()) copy(source = providerName) else this
    else -> this
}

internal enum class LyricsMatchPolicy(
    val maxDurationDiffSec: Double,
    val requireArtistMatch: Boolean
) {
    STRICT(maxDurationDiffSec = 5.0, requireArtistMatch = true),
    RELAXED_WITH_ARTIST(maxDurationDiffSec = 90.0, requireArtistMatch = true),
    EDIT_NO_ARTIST(maxDurationDiffSec = 100.0, requireArtistMatch = false)
}

internal data class LyricsKey(
    val title: String,
    val artist: String,
    val album: String,
    val duration: Int?,
    val videoId: String = ""
)

internal class LyricsCache(
    private val nowMs: () -> Long = { System.nanoTime() / 1_000_000 },
    private val maxEntries: Int = 128,
) {
    private data class Entry(val result: LyricsResult, val expiresAt: Long)

    private val entries = object : LinkedHashMap<LyricsKey, Entry>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<LyricsKey, Entry>?): Boolean = size > maxEntries
    }

    @Synchronized fun get(key: LyricsKey): LyricsResult? {
        val entry = entries[key] ?: return null
        if (entry.expiresAt > nowMs()) return entry.result
        entries.remove(key)
        return null
    }

    @Synchronized fun put(key: LyricsKey, result: LyricsResult) {
        if (result is LyricsResult.Error) return
        val ttl = if (result == LyricsResult.NotFound) 10 * 60_000L else 6 * 60 * 60_000L
        entries[key] = Entry(result, nowMs() + ttl)
    }
}

/**
 * Repositorio multi-proveedor de letras (LRCLIB + SimpMusic + KuGou LRC + YouTube Music oficial):
 * - Limpia sufijos de canales ("Oficial", "Official", "Canal Oficial") y créditos de productor ("Prod. ...")
 *   antes de consultar FTS de LRCLIB para no perder resultados de artistas hispanos.
 * - Valida coherencia de idioma/alfabeto ([LyricsLanguageGuard]) para evitar letras en inglés/portugués/chino
 *   en canciones en español.
 * - Expone búsqueda manual de candidatos ([searchLyricsCandidates]) y fijación manual por pista ([selectManualLyrics]).
 */
object LyricsRepository {
    private val base = "https://lrclib.net/api/".toHttpUrl()
    private val http = OkHttpClient.Builder()
        .connectTimeout(7, TimeUnit.SECONDS)
        .readTimeout(9, TimeUnit.SECONDS)
        .callTimeout(11, TimeUnit.SECONDS)
        .build()

    private val youLyPlusProvider = YouLyPlusLyricsProvider(http)
    private val simpMusicProvider = SimpMusicLyricsProvider(http)
    private val kuGouProvider = KuGouLyricsProvider(http)
    private val ytMusicProvider = YouTubeMusicLyricsProvider(http)

    private val cache = LyricsCache()
    private val manualOverridesByVideoId = ConcurrentHashMap<String, LyricsResult>()
    private val requests = Array(16) { Mutex() }

    fun cached(
        title: String,
        artist: String,
        album: String? = null,
        durationSeconds: Int? = null,
        videoId: String? = null
    ): LyricsResult? {
        videoId?.trim()?.takeIf { it.isNotEmpty() }?.let { id ->
            manualOverridesByVideoId[id]?.let { return it }
        }
        return cache.get(key(title, artist, album, durationSeconds, videoId))
    }

    /**
     * Fija manualmente un candidato elegido por el usuario para esta canción.
     */
    fun selectManualLyrics(
        videoId: String?,
        title: String,
        artist: String,
        album: String? = null,
        durationSeconds: Int? = null,
        chosen: LyricsResult
    ) {
        if (chosen !is LyricsResult.Synced && chosen !is LyricsResult.PlainOnly) return
        val cleanId = videoId?.trim().orEmpty()
        if (cleanId.isNotEmpty()) {
            if (manualOverridesByVideoId.size >= 256 && !manualOverridesByVideoId.containsKey(cleanId)) {
                manualOverridesByVideoId.keys.firstOrNull()?.let { manualOverridesByVideoId.remove(it) }
            }
            manualOverridesByVideoId[cleanId] = chosen
        }
        cache.put(key(title, artist, album, durationSeconds, videoId), chosen)
    }

    /**
     * Genera una consulta limpia sugerida para el selector manual de candidatos.
     */
    fun defaultCandidateQuery(rawTitle: String, rawArtist: String): String {
        val baseEditTitle = stripEditSuffixes(rawTitle)?.takeIf { isSpecificBaseTitle(it) }
        val cleanT = (baseEditTitle ?: rawTitle.cleanTitle()).trim()
        val cleanA = if (DJ_CHANNEL_SIGNAL_REGEX.containsMatchIn(rawArtist)) "" else rawArtist.cleanArtist()
        return listOf(cleanA, cleanT).filter { it.isNotBlank() }.joinToString(" ").ifBlank { rawTitle.trim() }
    }

    /**
     * Devuelve una lista de candidatos de múltiples proveedores para que el usuario
     * pueda elegir otra versión (ej. cambiar una letra plana por una sincronizada LRC).
     */
    suspend fun searchLyricsCandidates(
        query: String,
        titleHint: String = "",
        artistHint: String = "",
        durationSeconds: Int? = null,
        videoId: String? = null
    ): List<LyricsCandidate> = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim().ifBlank {
            "${artistHint.cleanArtist()} ${titleHint.cleanTitle()}".trim()
        }
        coroutineScope {
            val youLyDeferred = async {
                youLyPlusProvider.searchCandidates(cleanQuery, titleHint, artistHint, durationSeconds)
            }
            val lrcLibDeferred = async { searchLrcLibCandidates(cleanQuery, titleHint, artistHint) }
            val simpDeferred = async { simpMusicProvider.searchCandidates(cleanQuery, videoId) }
            val kuGouDeferred = async { kuGouProvider.searchCandidates(cleanQuery, titleHint, artistHint) }
            val ytDeferred = async {
                if (!videoId.isNullOrBlank()) {
                    val yt = runProviderSafely { ytMusicProvider.fetch(emptyList(), null, durationSeconds, videoId) }
                    if (yt is LyricsResult.Synced || yt is LyricsResult.PlainOnly) {
                        val tagged = yt.withSource("YouTube Music")
                        listOf(
                            LyricsCandidate(
                                id = "ytmusic-$videoId",
                                provider = "YouTube Music",
                                title = titleHint.ifBlank { cleanQuery },
                                artist = artistHint,
                                durationSec = durationSeconds,
                                isSynced = tagged is LyricsResult.Synced,
                                preview = buildCandidatePreview(tagged),
                                result = tagged,
                                granularity = tagged.syncGranularity()
                            )
                        )
                    } else emptyList()
                } else emptyList()
            }

            val all = youLyDeferred.await() + lrcLibDeferred.await() + simpDeferred.await() + kuGouDeferred.await() + ytDeferred.await()
            all.filter { it.preview.isNotBlank() }
                .sortedWith(
                    compareByDescending<LyricsCandidate> { granularityRank(it.granularity) }
                        .thenByDescending { it.isSynced }
                        .thenByDescending { cand ->
                            val diff = if (durationSeconds != null && cand.durationSec != null) {
                                abs(cand.durationSec - durationSeconds)
                            } else 30
                            1000 - diff.coerceAtMost(999)
                        }
                )
                .distinctBy { "${it.provider}|${normalize(it.title)}|${normalize(it.artist)}|${it.granularity}|${it.preview.take(40)}" }
                .take(24)
        }
    }

    private suspend fun searchLrcLibCandidates(
        query: String,
        expectedTitle: String,
        expectedArtist: String
    ): List<LyricsCandidate> {
        if (query.isBlank()) return emptyList()
        val (code, body) = try {
            request("search", mapOf("q" to query))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return emptyList()
        }
        if (code != 200) return emptyList()
        val arr = runCatching { JSONArray(body) }.getOrNull() ?: return emptyList()
        val metaLatin = !LyricsLanguageGuard.hasNonLatinScript(expectedTitle) &&
            !LyricsLanguageGuard.hasNonLatinScript(expectedArtist)
        val out = mutableListOf<LyricsCandidate>()
        for (i in 0 until minOf(14, arr.length())) {
            val entry = arr.optJSONObject(i) ?: continue
            val parsed = parseTrack(entry) ?: continue
            if (parsed !is LyricsResult.Synced && parsed !is LyricsResult.PlainOnly) continue
            val tName = entry.optString("trackName", query)
            val aName = entry.optString("artistName", "")
            if (metaLatin && (LyricsLanguageGuard.hasNonLatinScript(tName) || LyricsLanguageGuard.hasNonLatinScript(aName))) {
                continue
            }
            val tagged = parsed.withSource("LRCLIB")
            out += LyricsCandidate(
                id = "lrclib-${entry.optInt("id", i)}-$i",
                provider = "LRCLIB",
                title = tName,
                artist = aName,
                durationSec = entry.optDouble("duration", 0.0).takeIf { it.isFinite() && it > 0 }?.toInt(),
                isSynced = tagged is LyricsResult.Synced,
                preview = buildCandidatePreview(tagged),
                result = tagged,
                granularity = tagged.syncGranularity()
            )
        }
        return out
    }

    suspend fun fetchLyrics(
        title: String,
        artist: String,
        album: String? = null,
        durationSeconds: Int? = null,
        videoId: String? = null,
    ): LyricsResult = withContext(Dispatchers.IO) {
        if (title.isBlank() && videoId.isNullOrBlank()) return@withContext LyricsResult.NotFound
        videoId?.trim()?.takeIf { it.isNotEmpty() }?.let { id ->
            manualOverridesByVideoId[id]?.let { return@withContext it }
        }
        val key = key(title, artist, album, durationSeconds, videoId)
        cache.get(key)?.let { return@withContext it }
        requests[(key.hashCode() and Int.MAX_VALUE) % requests.size].withLock {
            videoId?.trim()?.takeIf { it.isNotEmpty() }?.let { id ->
                manualOverridesByVideoId[id]?.let { return@withLock it }
            }
            cache.get(key)?.let { return@withLock it }
            val variants = buildQueryVariants(title, artist)
            val result = try {
                // Paso 1: búsqueda estricta por YouLyPlus (sílaba/palabra) + LRCLIB + SimpMusic + KuGou + YT Music
                val strictResult = orchestrateProviders(
                    fetchLrcLib = { fetchFromLrcLib(variants, album, key.duration, LyricsMatchPolicy.STRICT) },
                    fetchKuGou = { kuGouProvider.fetch(variants, album, key.duration, LyricsMatchPolicy.STRICT) },
                    fetchYtMusic = { ytMusicProvider.fetch(variants, album, key.duration, videoId) },
                    fetchSimpMusic = { simpMusicProvider.fetch(variants, album, key.duration, videoId) },
                    fetchYouLyPlus = { youLyPlusProvider.fetch(variants, album, key.duration, videoId) }
                )
                val checkedStrict = if (strictResult is LyricsResult.Synced || strictResult is LyricsResult.PlainOnly) {
                    LyricsLanguageGuard.isResultLanguageCompatible(strictResult, title, artist, strictFallback = false)
                } else null

                if (checkedStrict is LyricsResult.Synced || checkedStrict is LyricsResult.PlainOnly) {
                    checkedStrict
                } else {
                    // Paso 2: respaldo controlado con filtro obligatorio de idioma
                    val fallbackResult = fetchEditFallback(title, artist, album, key.duration)
                    if (fallbackResult is LyricsResult.Synced || fallbackResult is LyricsResult.PlainOnly) {
                        fallbackResult
                    } else if (strictResult is LyricsResult.Error) {
                        strictResult
                    } else {
                        LyricsResult.NotFound
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                LyricsResult.Error("No se pudieron consultar los proveedores de letras. Probá de nuevo.")
            }
            cache.put(key, result)
            result
        }
    }

    internal suspend fun orchestrateProviders(
        fetchLrcLib: suspend () -> LyricsResult,
        fetchKuGou: suspend () -> LyricsResult,
        fetchYtMusic: suspend () -> LyricsResult,
        fetchSimpMusic: suspend () -> LyricsResult = { LyricsResult.NotFound },
        fetchYouLyPlus: suspend () -> LyricsResult = { LyricsResult.NotFound }
    ): LyricsResult = coroutineScope {
        val youLyDeferred = async { runProviderSafely(fetchYouLyPlus) }
        val lrclibDeferred = async { runProviderSafely(fetchLrcLib) }
        val simpDeferred = async { runProviderSafely(fetchSimpMusic) }
        val kugouDeferred = async { runProviderSafely(fetchKuGou) }

        val youLyResult = youLyDeferred.await()
        if (youLyResult is LyricsResult.Synced && isGranular(youLyResult.granularity)) {
            lrclibDeferred.cancel()
            simpDeferred.cancel()
            kugouDeferred.cancel()
            return@coroutineScope youLyResult
        }

        val lrclibResult = lrclibDeferred.await()
        if (lrclibResult is LyricsResult.Synced) {
            simpDeferred.cancel()
            kugouDeferred.cancel()
            if (isGranular(lrclibResult.granularity) || youLyResult !is LyricsResult.Synced) {
                return@coroutineScope lrclibResult
            }
            return@coroutineScope youLyResult
        }

        if (youLyResult is LyricsResult.Synced) {
            simpDeferred.cancel()
            kugouDeferred.cancel()
            return@coroutineScope youLyResult
        }

        val simpResult = simpDeferred.await()
        if (simpResult is LyricsResult.Synced) {
            kugouDeferred.cancel()
            return@coroutineScope simpResult
        }

        val kugouResult = kugouDeferred.await()
        if (kugouResult is LyricsResult.Synced) {
            return@coroutineScope kugouResult
        }

        val ytResult = runProviderSafely(fetchYtMusic)
        if (ytResult is LyricsResult.Synced) {
            return@coroutineScope ytResult
        }

        if (youLyResult is LyricsResult.PlainOnly) return@coroutineScope youLyResult
        if (lrclibResult is LyricsResult.PlainOnly) return@coroutineScope lrclibResult
        if (simpResult is LyricsResult.PlainOnly) return@coroutineScope simpResult
        if (ytResult is LyricsResult.PlainOnly) return@coroutineScope ytResult
        if (kugouResult is LyricsResult.PlainOnly) return@coroutineScope kugouResult

        val all = listOf(youLyResult, lrclibResult, simpResult, kugouResult, ytResult)
        if (all.any { it == LyricsResult.NotFound }) {
            LyricsResult.NotFound
        } else {
            all.filterIsInstance<LyricsResult.Error>().firstOrNull()
                ?: LyricsResult.NotFound
        }
    }

    private fun isGranular(granularity: LyricsSyncGranularity): Boolean =
        granularity == LyricsSyncGranularity.SYLLABLE || granularity == LyricsSyncGranularity.WORD

    internal fun granularityRank(granularity: LyricsSyncGranularity): Int = when (granularity) {
        LyricsSyncGranularity.SYLLABLE -> 3
        LyricsSyncGranularity.WORD -> 2
        LyricsSyncGranularity.LINE -> 1
        LyricsSyncGranularity.PLAIN -> 0
    }

    private suspend fun fetchEditFallback(
        rawTitle: String,
        rawArtist: String,
        album: String?,
        duration: Int?
    ): LyricsResult {
        val relaxedVariants = buildEditFallbackVariants(rawTitle, rawArtist)
        if (relaxedVariants.isNotEmpty()) {
            val withArtist = orchestrateFallbackSearch(
                fetchLrcLib = { fetchFromLrcLib(relaxedVariants, album, duration, LyricsMatchPolicy.RELAXED_WITH_ARTIST) },
                fetchSimpMusic = { simpMusicProvider.search(relaxedVariants, album, duration, LyricsMatchPolicy.RELAXED_WITH_ARTIST) },
                fetchKuGou = { kuGouProvider.fetch(relaxedVariants, album, duration, LyricsMatchPolicy.RELAXED_WITH_ARTIST) }
            )
            val checked = if (withArtist is LyricsResult.Synced || withArtist is LyricsResult.PlainOnly) {
                LyricsLanguageGuard.isResultLanguageCompatible(withArtist, rawTitle, rawArtist, strictFallback = true)
            } else null
            if (checked is LyricsResult.Synced || checked is LyricsResult.PlainOnly) {
                return checked
            }
        }

        // Paso 2B: solo para edits/remixes explícitos con título base específico (mínimo 2 palabras o >=8 letras),
        // verificando estrictamente compatibilidad de idioma para nunca traer una canción homónima en inglés/chino.
        if (looksLikeEditOrDjTrack(rawTitle, rawArtist)) {
            val noArtistVariants = buildNoArtistEditVariants(rawTitle)
            if (noArtistVariants.isNotEmpty()) {
                val withoutArtist = orchestrateFallbackSearch(
                    fetchLrcLib = { fetchFromLrcLib(noArtistVariants, album, duration, LyricsMatchPolicy.EDIT_NO_ARTIST) },
                    fetchSimpMusic = { simpMusicProvider.search(noArtistVariants, album, duration, LyricsMatchPolicy.EDIT_NO_ARTIST) },
                    fetchKuGou = { LyricsResult.NotFound }
                )
                val checked = if (withoutArtist is LyricsResult.Synced || withoutArtist is LyricsResult.PlainOnly) {
                    LyricsLanguageGuard.isResultLanguageCompatible(withoutArtist, rawTitle, rawArtist, strictFallback = true)
                } else null
                if (checked is LyricsResult.Synced || checked is LyricsResult.PlainOnly) {
                    return checked
                }
            }
        }
        return LyricsResult.NotFound
    }

    internal suspend fun orchestrateFallbackSearch(
        fetchLrcLib: suspend () -> LyricsResult,
        fetchSimpMusic: suspend () -> LyricsResult,
        fetchKuGou: suspend () -> LyricsResult
    ): LyricsResult = coroutineScope {
        val lrclibDeferred = async { runProviderSafely(fetchLrcLib) }
        val simpDeferred = async { runProviderSafely(fetchSimpMusic) }
        val kugouDeferred = async { runProviderSafely(fetchKuGou) }

        val lrclibResult = lrclibDeferred.await()
        if (lrclibResult is LyricsResult.Synced) {
            simpDeferred.cancel()
            kugouDeferred.cancel()
            return@coroutineScope lrclibResult
        }

        val simpResult = simpDeferred.await()
        if (simpResult is LyricsResult.Synced) {
            kugouDeferred.cancel()
            return@coroutineScope simpResult
        }

        val kugouResult = kugouDeferred.await()
        if (kugouResult is LyricsResult.Synced) {
            return@coroutineScope kugouResult
        }

        if (lrclibResult is LyricsResult.PlainOnly) return@coroutineScope lrclibResult
        if (simpResult is LyricsResult.PlainOnly) return@coroutineScope simpResult
        if (kugouResult is LyricsResult.PlainOnly) return@coroutineScope kugouResult
        LyricsResult.NotFound
    }

    private suspend fun runProviderSafely(call: suspend () -> LyricsResult): LyricsResult = try {
        call()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        LyricsResult.Error(e.message ?: "Error de red")
    }

    private suspend fun fetchFromLrcLib(
        variants: List<Pair<String, String>>,
        album: String?,
        duration: Int?,
        matchPolicy: LyricsMatchPolicy
    ): LyricsResult {
        var plainFallback: LyricsResult.PlainOnly? = null
        var lastError: LyricsResult.Error? = null
        var anyCompleted = false
        val strictLang = matchPolicy != LyricsMatchPolicy.STRICT

        for ((title, artist) in variants) {
            if (title.isBlank()) continue
            if (matchPolicy == LyricsMatchPolicy.STRICT &&
                duration != null &&
                artist.isNotBlank() &&
                !album.isNullOrBlank()
            ) {
                val exact = mapOf(
                    "track_name" to title,
                    "artist_name" to artist,
                    "album_name" to album,
                    "duration" to duration.toString()
                )
                val (code, body) = request("get", exact)
                if (code == 200) {
                    anyCompleted = true
                    val entry = JSONObject(body)
                    if (candidateScore(entry, title, artist, album, duration, matchPolicy) != null) {
                        val parsed = parseTrack(entry)?.let {
                            LyricsLanguageGuard.isResultLanguageCompatible(it, title, artist, strictLang)
                        }
                        when (parsed) {
                            is LyricsResult.Synced -> return parsed.withSource("LRCLIB")
                            is LyricsResult.PlainOnly -> if (plainFallback == null) plainFallback = parsed.withSource("LRCLIB") as LyricsResult.PlainOnly
                            else -> Unit
                        }
                    }
                } else if (code == 404 || code == 400) {
                    anyCompleted = true
                } else {
                    lastError = serviceError(code)
                }
            }

            // Si el artista trae varios colaboradores ("Roze, Max Carra"), probamos también solo con el artista principal
            val artistQueries = buildList {
                add(artist)
                val firstCollab = artist.split(ARTIST_COLLAB_SPLIT_REGEX).firstOrNull()?.trim().orEmpty()
                if (firstCollab.isNotBlank() && normalize(firstCollab) != normalize(artist)) {
                    add(firstCollab)
                }
            }

            for (queryArtist in artistQueries) {
                val query = "$queryArtist $title".trim()
                val (code, body) = request("search", mapOf("q" to query))
                if (code == 404) {
                    anyCompleted = true
                    continue
                }
                if (code != 200) {
                    lastError = serviceError(code)
                    continue
                }
                anyCompleted = true
                val candidate = chooseCandidate(
                    candidates = JSONArray(body),
                    title = title,
                    artist = artist,
                    album = album,
                    duration = duration,
                    matchPolicy = matchPolicy,
                    enforceLanguageGuard = matchPolicy != LyricsMatchPolicy.STRICT
                )
                when (candidate) {
                    is LyricsResult.Synced -> return candidate.withSource("LRCLIB")
                    is LyricsResult.PlainOnly -> if (plainFallback == null) plainFallback = candidate.withSource("LRCLIB") as LyricsResult.PlainOnly
                    else -> Unit
                }
            }
        }

        if (plainFallback != null) return plainFallback
        return if (anyCompleted) LyricsResult.NotFound else (lastError ?: LyricsResult.NotFound)
    }

    internal fun buildQueryVariants(rawTitle: String, rawArtist: String): List<Pair<String, String>> {
        val cleanedTitle = rawTitle.cleanTitle()
        val cleanedArtist = rawArtist.cleanArtist()
        val variants = ArrayList<Pair<String, String>>(6)
        if (cleanedTitle.isNotBlank()) {
            variants += cleanedTitle to cleanedArtist
            val beforePipe = cleanedTitle.replace(TRAILING_PIPE_SEGMENT, "").cleanTitle()
            if (beforePipe.isNotBlank() && normalize(beforePipe) != normalize(cleanedTitle)) {
                variants += beforePipe to cleanedArtist
            }
        }

        val dashSource = cleanedTitle.replace(TRAILING_PIPE_SEGMENT, "").cleanTitle()
        val dashMatch = ARTIST_TITLE_SPLIT_REGEX.find(dashSource)
        if (dashMatch != null) {
            val leftPart = dashMatch.groupValues[1].trim()
            val rightPart = dashMatch.groupValues[2].cleanTitle()
            val leftIsEditionOnly = EDITION_ONLY_REGEX.matches(normalize(leftPart))
            val rightIsEditionOnly = EDITION_ONLY_REGEX.matches(normalize(rightPart))

            when {
                rightIsEditionOnly && !leftIsEditionOnly -> {
                    val leftClean = leftPart.cleanTitle()
                    if (leftClean.isNotBlank()) {
                        val strippedEditTitle = "$leftClean ($rightPart)"
                        variants += strippedEditTitle to cleanedArtist
                    }
                }
                leftIsEditionOnly && !rightIsEditionOnly -> {
                    if (rightPart.isNotBlank()) {
                        variants += "$rightPart ($leftPart)" to cleanedArtist
                    }
                }
                rightPart.length >= 2 -> {
                    val leftArtist = leftPart.cleanArtist()
                    val primaryArtist = cleanedArtist.ifBlank { leftArtist }
                    variants += rightPart to primaryArtist
                    if (leftArtist.isNotBlank() && normalize(leftArtist) != normalize(primaryArtist)) {
                        variants += rightPart to leftArtist
                    }
                }
            }
        }
        return variants.distinctBy { normalize(it.first) to normalize(it.second) }
    }

    internal fun buildEditFallbackVariants(rawTitle: String, rawArtist: String): List<Pair<String, String>> {
        val cleanedTitle = rawTitle.cleanTitle()
        val cleanedArtist = rawArtist.cleanArtist()
        val artistCandidates = buildArtistQueryHints(rawTitle, cleanedArtist)
        val titleCandidates = buildList {
            stripEditSuffixes(rawTitle)?.let { add(it) }
            val dashMatch = ARTIST_TITLE_SPLIT_REGEX.find(cleanedTitle.replace(TRAILING_PIPE_SEGMENT, "").cleanTitle())
            if (dashMatch != null) {
                val leftPart = dashMatch.groupValues[1].trim()
                val rightPart = dashMatch.groupValues[2].trim()
                when {
                    EDITION_ONLY_REGEX.matches(normalize(rightPart)) -> {
                        add(leftPart.cleanTitle())
                        stripEditSuffixes(leftPart)?.let { add(it) }
                    }
                    EDITION_ONLY_REGEX.matches(normalize(leftPart)) -> {
                        add(rightPart.cleanTitle())
                        stripEditSuffixes(rightPart)?.let { add(it) }
                    }
                    else -> {
                        val rightClean = rightPart.cleanTitle()
                        if (rightClean.isNotBlank()) add(rightClean)
                        stripEditSuffixes(rightPart)?.let { add(it) }
                    }
                }
            }
            if (cleanedTitle.isNotBlank()) add(cleanedTitle)
        }
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { normalize(it) }

        val variants = ArrayList<Pair<String, String>>(titleCandidates.size * artistCandidates.size)
        for (titleCandidate in titleCandidates) {
            for (artistCandidate in artistCandidates) {
                variants += titleCandidate to artistCandidate
            }
        }
        return variants.distinctBy { normalize(it.first) to normalize(it.second) }
    }

    internal fun buildNoArtistEditVariants(rawTitle: String): List<Pair<String, String>> {
        val baseCandidates = buildList {
            stripEditSuffixes(rawTitle)?.let { add(it) }
            val dashMatch = ARTIST_TITLE_SPLIT_REGEX.find(rawTitle.cleanTitle())
            if (dashMatch != null) {
                val left = dashMatch.groupValues[1].trim()
                val right = dashMatch.groupValues[2].trim()
                if (EDITION_ONLY_REGEX.matches(normalize(right))) {
                    stripEditSuffixes(left)?.let { add(it) } ?: add(left.cleanTitle())
                } else {
                    stripEditSuffixes(right)?.let { add(it) }
                }
            }
        }
            .map { it.trim() }
            .filter { isSpecificBaseTitle(it) }
            .distinctBy { normalize(it) }

        return baseCandidates.map { it to "" }
    }

    /**
     * Evita falsos positivos en títulos de 1 sola palabra corta/ambigua ("Solo", "Fuego", "Loca")
     * cuando no coincide el artista: exige al menos 2 palabras o >= 8 caracteres.
     */
    internal fun isSpecificBaseTitle(candidate: String): Boolean {
        val norm = normalize(candidate)
        if (norm.isEmpty() || EDITION_ONLY_REGEX.matches(norm)) return false
        val words = norm.split(' ').count { it.isNotBlank() }
        return words >= 2 || norm.length >= 8
    }

    internal fun stripEditSuffixes(rawTitle: String): String? {
        var current = rawTitle
            .replace(TRAILING_PIPE_SEGMENT, "")
            .cleanTitle()
        if (current.isBlank()) return null

        var previous: String
        do {
            previous = current
            current = current
                .replace(EDIT_PARENTHETICAL_REGEX, " ")
                .replace(EDIT_BRACKETED_REGEX, " ")
                .replace(EDIT_DASH_SUFFIX_REGEX, "")
                .replace(EDIT_TRAILING_PHRASE_REGEX, "")
                .replace(EMPTY_BRACKETS_REGEX, " ")
                .replace(MULTI_SPACE_REGEX, " ")
                .trimTitleEdges()
        } while (current != previous && current.isNotBlank())

        if (current.isBlank()) return null
        val normCurrent = normalize(current)
        if (normCurrent.isEmpty() || EDITION_ONLY_REGEX.matches(normCurrent)) return null
        if (normCurrent == normalize(rawTitle.cleanTitle())) return null
        return current
    }

    internal fun looksLikeEditOrDjTrack(rawTitle: String, rawArtist: String): Boolean {
        return EDIT_SIGNAL_REGEX.containsMatchIn(rawTitle) || DJ_CHANNEL_SIGNAL_REGEX.containsMatchIn(rawArtist)
    }

    private fun buildArtistQueryHints(rawTitle: String, cleanedArtist: String): List<String> {
        val hints = ArrayList<String>(4)
        if (cleanedArtist.isNotBlank()) {
            hints += cleanedArtist
            val segments = cleanedArtist.split(ARTIST_COLLAB_SPLIT_REGEX).map { it.cleanArtist() }.filter { it.length >= 2 }
            if (segments.size > 1) {
                hints += segments.first()
            }
        }
        val dashMatch = ARTIST_TITLE_SPLIT_REGEX.find(rawTitle.cleanTitle())
        if (dashMatch != null) {
            val leftPart = dashMatch.groupValues[1].trim()
            val rightPart = dashMatch.groupValues[2].trim()
            if (!EDITION_ONLY_REGEX.matches(normalize(leftPart)) && !EDITION_ONLY_REGEX.matches(normalize(rightPart))) {
                val leftArtist = leftPart.cleanArtist()
                if (leftArtist.isNotBlank()) {
                    hints += leftArtist
                    val firstLeft = leftArtist.split(ARTIST_COLLAB_SPLIT_REGEX).firstOrNull()?.cleanArtist().orEmpty()
                    if (firstLeft.isNotBlank()) hints += firstLeft
                }
            }
        }
        FEAT_EXTRACT_REGEX.find(rawTitle)?.groupValues?.getOrNull(1)?.let { featRaw ->
            val firstGuest = featRaw.split(ARTIST_COLLAB_SPLIT_REGEX).firstOrNull()?.cleanArtist().orEmpty()
            if (firstGuest.isNotBlank()) hints += firstGuest
        }
        if (hints.isEmpty()) hints += ""
        return hints.distinctBy { normalize(it) }
    }

    internal fun chooseCandidate(
        candidates: JSONArray,
        title: String,
        artist: String = "",
        album: String? = null,
        duration: Int? = null,
    ): LyricsResult = chooseCandidate(candidates, title, artist, album, duration, LyricsMatchPolicy.STRICT, false)

    internal fun chooseCandidate(
        candidates: JSONArray,
        title: String,
        artist: String = "",
        album: String? = null,
        duration: Int? = null,
        matchPolicy: LyricsMatchPolicy,
        enforceLanguageGuard: Boolean = false
    ): LyricsResult =
        (0 until candidates.length()).asSequence()
            .mapNotNull { candidates.optJSONObject(it) }
            .mapNotNull { entry ->
                candidateScore(entry, title, artist, album, duration, matchPolicy)?.let { it to entry }
            }.sortedByDescending { it.first }
            .mapNotNull { (_, entry) ->
                val parsed = parseTrack(entry) ?: return@mapNotNull null
                if (enforceLanguageGuard && (parsed is LyricsResult.Synced || parsed is LyricsResult.PlainOnly)) {
                    LyricsLanguageGuard.isResultLanguageCompatible(parsed, title, artist, strictFallback = true)
                } else {
                    parsed
                }
            }
            .firstOrNull()
            ?: LyricsResult.NotFound

    private fun candidateScore(
        entry: JSONObject,
        title: String,
        artist: String,
        album: String?,
        duration: Int?,
        matchPolicy: LyricsMatchPolicy
    ): Int? {
        val candidateDuration = entry.optDouble("duration").takeIf { it.isFinite() && it > 0 }
        return scoreMetadataMatch(
            candidateTitle = entry.optString("trackName"),
            candidateArtist = entry.optString("artistName"),
            candidateAlbum = entry.optString("albumName"),
            candidateDurationSec = candidateDuration,
            hasSynced = entry.nonBlankText("syncedLyrics") != null,
            expectedTitle = title,
            expectedArtist = artist,
            expectedAlbum = album,
            expectedDurationSec = duration,
            policy = matchPolicy
        )
    }

    internal fun scoreMetadataMatch(
        candidateTitle: String,
        candidateArtist: String,
        candidateAlbum: String?,
        candidateDurationSec: Double?,
        hasSynced: Boolean,
        expectedTitle: String,
        expectedArtist: String,
        expectedAlbum: String?,
        expectedDurationSec: Int?,
        policy: LyricsMatchPolicy = LyricsMatchPolicy.STRICT
    ): Int? {
        val cleanCandidateTitle = normalize(candidateTitle.cleanTitle())
        val cleanExpectedTitle = normalize(expectedTitle.cleanTitle())
        if (cleanCandidateTitle.isEmpty() || cleanCandidateTitle != cleanExpectedTitle) return null

        val cleanExpectedArtist = normalize(expectedArtist.cleanArtist())
        val exactArtistMatch = cleanExpectedArtist.isNotEmpty() &&
            normalize(candidateArtist.cleanArtist()) == cleanExpectedArtist
        if (policy.requireArtistMatch &&
            cleanExpectedArtist.isNotEmpty() &&
            !artistsCompatible(expectedArtist, candidateArtist)
        ) {
            return null
        }

        val difference = expectedDurationSec?.let { expected ->
            candidateDurationSec?.let { abs(it - expected) }
        }
        if (difference != null && difference > policy.maxDurationDiffSec) return null
        if (policy.requireArtistMatch && cleanExpectedArtist.isEmpty() && difference == null) return null

        val durationScore = difference?.let {
            if (policy == LyricsMatchPolicy.STRICT) {
                (15 - it * 2).toInt()
            } else {
                (12 - (it / 8.0)).toInt().coerceAtLeast(0)
            }
        } ?: 0
        val albumScore = if (!expectedAlbum.isNullOrBlank() &&
            normalize(expectedAlbum) == normalize(candidateAlbum.orEmpty())
        ) 6 else 0
        val artistBonus = if (exactArtistMatch) 3 else 0
        val syncScore = if (hasSynced) 5 else 0
        return durationScore + albumScore + artistBonus + syncScore
    }

    internal fun artistsCompatible(expectedRaw: String, candidateRaw: String): Boolean {
        val expectedFull = normalizeArtistSegment(expectedRaw)
        val candidateFull = normalizeArtistSegment(candidateRaw)
        if (expectedFull.isEmpty()) return true
        if (candidateFull.isEmpty()) return false
        if (expectedFull == candidateFull) return true

        val expectedSegments = splitArtistSegments(expectedRaw)
        val candidateSegments = splitArtistSegments(candidateRaw)
        if (expectedSegments.isEmpty() || candidateSegments.isEmpty()) return false
        return expectedSegments.any { it in candidateSegments }
    }

    private fun splitArtistSegments(raw: String): Set<String> =
        raw.cleanArtist()
            .split(ARTIST_COLLAB_SPLIT_REGEX)
            .map { normalizeArtistSegment(it) }
            .filter { it.length >= 2 }
            .toSet()

    private fun normalizeArtistSegment(raw: String): String =
        normalize(raw.cleanArtist())

    private fun parseTrack(entry: JSONObject): LyricsResult? {
        if (entry.optBoolean("instrumental")) return LyricsResult.NotFound
        entry.nonBlankText("syncedLyrics")?.let { lrc ->
            parseLrcResult(lrc)?.let { return it }
        }
        return entry.nonBlankText("plainLyrics")?.let { LyricsResult.PlainOnly(it) }
    }

    private fun JSONObject.nonBlankText(name: String): String? =
        if (isNull(name)) null else optString(name).takeIf { it.isNotBlank() }

    private val timestamp = Regex("""\[(\d{1,3}):([0-5]\d)(?:[.:](\d{1,3}))?]""")
    private val enhancedTag = Regex("""<(\d{1,3}):([0-5]\d)(?:[.:](\d{1,3}))?>""")
    private val offsetTag = Regex("""(?im)^\s*\[offset:\s*([+-]?\d+)\s*]""")

    fun parseLrcResult(lrc: String, source: String? = null): LyricsResult.Synced? {
        val lines = parseLrc(lrc)
        if (lines.isEmpty()) return null
        val granularity = inferGranularityFromLines(lines)
        return LyricsResult.Synced(lines, granularity = granularity, source = source)
    }

    internal fun inferGranularityFromLines(lines: List<LyricLine>): LyricsSyncGranularity {
        val linesWithTokens = lines.filter { it.syllables.isNotEmpty() }
        if (linesWithTokens.isEmpty()) return LyricsSyncGranularity.LINE
        val hasIntraWordSplit = linesWithTokens.any { line ->
            val toks = line.syllables
            toks.size >= 2 && (0 until toks.lastIndex).any { idx ->
                val cur = toks[idx].text
                val next = toks[idx + 1].text
                cur.isNotEmpty() && next.isNotEmpty() && !cur.last().isWhitespace() && !next.first().isWhitespace()
            }
        }
        return if (hasIntraWordSplit) LyricsSyncGranularity.SYLLABLE else LyricsSyncGranularity.WORD
    }

    fun parseLrc(lrc: String): List<LyricLine> {
        val offset = offsetTag.find(lrc)?.groupValues?.get(1)?.toLongOrNull()
            ?.coerceIn(-86_400_000, 86_400_000) ?: 0
        val result = mutableListOf<LyricLine>()
        for (line in lrc.lineSequence()) {
            val times = mutableListOf<Long>()
            var textStart = 0
            while (true) {
                while (textStart < line.length && line[textStart].isWhitespace()) textStart++
                val match = timestamp.matchAt(line, textStart) ?: break
                val minutes = match.groupValues[1].toLong()
                val seconds = match.groupValues[2].toLong()
                val fraction = match.groupValues[3].padEnd(3, '0').toLong()
                times += (minutes * 60_000 + seconds * 1_000 + fraction - offset).coerceAtLeast(0)
                textStart = match.range.last + 1
            }
            if (times.isNotEmpty()) {
                val rawBody = line.substring(textStart).trim()
                val hasEnhanced = enhancedTag.containsMatchIn(rawBody)
                if (hasEnhanced && times.size == 1) {
                    val lineTime = times.first()
                    val (cleanText, tokens, lineEndMs) = parseEnhancedLrcLine(rawBody, lineTime, offset)
                    result += LyricLine(
                        timeMs = lineTime,
                        text = cleanText,
                        endMs = lineEndMs,
                        syllables = tokens
                    )
                } else {
                    val text = if (hasEnhanced) rawBody.replace(enhancedTag, "").trim() else rawBody
                    times.forEach { result += LyricLine(it, text) }
                }
            }
        }
        val sorted = result.sortedBy { it.timeMs }
        // Ajustar el endMs del último token en líneas Enhanced LRC usando el inicio de la línea siguiente cuando haga falta
        return sorted.mapIndexed { index, line ->
            if (line.syllables.isEmpty()) return@mapIndexed line
            val nextStart = sorted.getOrNull(index + 1)?.timeMs
            val lastTok = line.syllables.last()
            val fixedLastEnd = when {
                lastTok.endMs > lastTok.startMs && (nextStart == null || lastTok.endMs <= nextStart) -> lastTok.endMs
                nextStart != null && nextStart > lastTok.startMs -> minOf(nextStart, lastTok.startMs + 2_500L)
                else -> lastTok.startMs + 500L
            }
            if (fixedLastEnd == lastTok.endMs && line.endMs == fixedLastEnd) {
                line
            } else {
                val updatedTokens = line.syllables.dropLast(1) + lastTok.copy(endMs = fixedLastEnd)
                line.copy(endMs = fixedLastEnd, syllables = updatedTokens)
            }
        }
    }

    private fun parseEnhancedLrcLine(
        rawBody: String,
        lineStartMs: Long,
        offset: Long
    ): Triple<String, List<LyricsSyllableToken>, Long?> {
        val matches = enhancedTag.findAll(rawBody).toList()
        if (matches.isEmpty()) return Triple(rawBody.trim(), emptyList(), null)

        val rawTokens = mutableListOf<Pair<Long, String>>()
        var trailingEndMs: Long? = null

        val leadingText = rawBody.substring(0, matches.first().range.first)
        if (leadingText.isNotEmpty()) {
            rawTokens += lineStartMs to leadingText
        }

        for (i in matches.indices) {
            val m = matches[i]
            val minutes = m.groupValues[1].toLong()
            val seconds = m.groupValues[2].toLong()
            val fraction = m.groupValues[3].padEnd(3, '0').toLong()
            val tokStart = (minutes * 60_000 + seconds * 1_000 + fraction - offset).coerceAtLeast(0L)
            val segStart = m.range.last + 1
            val segEnd = if (i + 1 < matches.size) matches[i + 1].range.first else rawBody.length
            val segText = rawBody.substring(segStart, segEnd)
            if (segText.isEmpty() && i == matches.lastIndex) {
                trailingEndMs = tokStart
            } else if (segText.isNotEmpty()) {
                rawTokens += tokStart to segText
            }
        }

        if (rawTokens.isEmpty()) return Triple(rawBody.replace(enhancedTag, "").trim(), emptyList(), trailingEndMs)

        val tokens = rawTokens.mapIndexed { idx, (start, text) ->
            val nextStart = rawTokens.getOrNull(idx + 1)?.first
            val end = when {
                nextStart != null && nextStart > start -> nextStart
                idx == rawTokens.lastIndex && trailingEndMs != null && trailingEndMs > start -> trailingEndMs
                else -> start + (text.trim().length * 90L).coerceIn(220L, 900L)
            }
            LyricsSyllableToken(text = text, startMs = start, endMs = end)
        }
        val cleanText = tokens.joinToString("") { it.text }.trim()
        val lineEnd = trailingEndMs ?: tokens.lastOrNull()?.endMs
        return Triple(cleanText, tokens, lineEnd)
    }

    /**
     * Agrupa sílabas contiguas en palabras indivisibles respetando los espacios reales
     * al final de cada token para que la UI nunca corte una palabra a la mitad.
     */
    fun groupSyllablesIntoWords(tokens: List<LyricsSyllableToken>): List<LyricsWordGroup> {
        if (tokens.isEmpty()) return emptyList()
        val groups = mutableListOf<LyricsWordGroup>()
        var current = mutableListOf<LyricsSyllableToken>()
        var currentBg = tokens.first().isBackground

        for (token in tokens) {
            if (token.text.isEmpty()) continue
            if (current.isNotEmpty() && token.isBackground != currentBg) {
                groups += LyricsWordGroup(current.toList(), currentBg)
                current = mutableListOf()
                currentBg = token.isBackground
            }
            if (current.isEmpty()) currentBg = token.isBackground
            current += token
            if (token.text.last().isWhitespace()) {
                groups += LyricsWordGroup(current.toList(), currentBg)
                current = mutableListOf()
            }
        }
        if (current.isNotEmpty()) {
            groups += LyricsWordGroup(current.toList(), currentBg)
        }
        return groups
    }

    /**
     * Detecta interludios/pausas instrumentales largos (> 5 s) entre versos o en la intro
     * para mostrar indicadores rítmicos (`• • •`) justo cuando deja de cantar.
     */
    fun detectInstrumentalGaps(
        lines: List<LyricLine>,
        minGapMs: Long = 5_200L
    ): List<LyricsInstrumentalGap> {
        if (lines.isEmpty()) return emptyList()
        val gaps = mutableListOf<LyricsInstrumentalGap>()

        // Intro instrumental antes del primer verso
        val firstStart = lines.first().timeMs
        if (firstStart >= minGapMs + 800L) {
            gaps += LyricsInstrumentalGap(
                afterLineIndex = -1,
                startMs = 800L,
                endMs = (firstStart - 350L).coerceAtLeast(1_000L)
            )
        }

        for (i in 0 until lines.lastIndex) {
            val cur = lines[i]
            val next = lines[i + 1]
            if (next.timeMs <= cur.timeMs) continue

            val vocalEndMs = when {
                cur.endMs != null && cur.endMs > cur.timeMs -> cur.endMs
                cur.syllables.isNotEmpty() -> cur.syllables.last().endMs.coerceAtLeast(cur.timeMs)
                cur.text.isBlank() -> cur.timeMs
                else -> {
                    val estVocalMs = (cur.text.length * 68L).coerceIn(1_600L, 4_800L)
                    (cur.timeMs + estVocalMs).coerceAtMost(next.timeMs)
                }
            }
            val gapMs = next.timeMs - vocalEndMs
            if (gapMs >= minGapMs) {
                val gapStart = vocalEndMs + 350L
                val gapEnd = (next.timeMs - 300L).coerceAtLeast(gapStart + 500L)
                if (gapEnd > gapStart) {
                    gaps += LyricsInstrumentalGap(
                        afterLineIndex = i,
                        startMs = gapStart,
                        endMs = gapEnd
                    )
                }
            }
        }
        return gaps
    }

    fun activeInstrumentalGap(
        gaps: List<LyricsInstrumentalGap>,
        positionMs: Long
    ): LyricsInstrumentalGap? = gaps.firstOrNull { positionMs in it.startMs..it.endMs }

    fun currentLineIndex(lines: List<LyricLine>, positionMs: Long): Int {
        var low = 0
        var high = lines.size
        while (low < high) {
            val mid = (low + high) ushr 1
            if (lines[mid].timeMs <= positionMs) low = mid + 1 else high = mid
        }
        return low - 1
    }

    private val releaseNoise = Regex(
        """(?i)\b(?:official\s+(?:music\s+)?(?:video|audio|lyrics?\s*video|visualizer|hd|4k)|(?:video|audio|letra)\s+oficial|video\s+lyrics?|lyrics?\s*video|lyric\s*oficial|videoclip(?:\s+oficial)?|visualizer(?:\s+oficial)?)\b"""
    )
    private val PAREN_PRODUCER_NOISE = Regex(
        """(?i)\(\s*(?:prod\.?(?:\s+by)?|dir\.?(?:\s+by)?|directed\s+by|shot\s+by)\s+[^)]*\)|\[\s*(?:prod\.?(?:\s+by)?|dir\.?(?:\s+by)?|directed\s+by|shot\s+by)\s+[^\]]*]"""
    )
    private val PAREN_MEDIA_NOISE = Regex(
        """(?i)\(\s*(?:official|oficial|video|audio|lyric(?:s)?|letra(?:s)?|con\s+letra|visualizer|hd|4k|hq|videoclip|music\s+video|animated\s+video)[^)]*\)"""
    )
    private val BRACKET_MEDIA_NOISE = Regex(
        """(?i)\[\s*(?:official|oficial|video|audio|lyric(?:s)?|letra(?:s)?|con\s+letra|visualizer|hd|4k|hq|videoclip|music\s+video|animated\s+video)[^\]]*]"""
    )
    private val guestInline = Regex("""(?i)\(\s*(?:feat|ft|featuring)\.?\s+[^)]*\)|\[\s*(?:feat|ft|featuring)\.?\s+[^\]]*]""")
    private val guest = Regex("""(?i)(?:\s*[\[(]\s*|\s+)(?:feat|ft|featuring)\.?\s+.*$""")
    private val FEAT_EXTRACT_REGEX = Regex("""(?i)(?:\(|\[|\s)(?:feat|ft|featuring)\.?\s+([^)\]|]+?)(?:\)|\]|\||$)""")
    private val channelSuffix = Regex("""(?i)\s+-\s+topic$|(?<=[a-z0-9])vevo$""")
    private val CHANNEL_WORD_SUFFIX = Regex("""(?i)\s+\b(?:canal\s+oficial|oficial|official|music|m[úu]sica|tv|records|channel)\b$""")
    private val ARTIST_TITLE_SPLIT_REGEX = Regex("""^(.+?)\s+[-–—]\s+(.+)$""")
    private val TRAILING_PIPE_SEGMENT = Regex("""\s*(?:\||//)\s*.*$""")
    private val ARTIST_COLLAB_SPLIT_REGEX = Regex("""(?i)\s*(?:,|&|;|•|/|\bx\b|\by\b|\band\b)\s*""")
    private val EMPTY_BRACKETS_REGEX = Regex("""\(\s*\)|\[\s*]""")
    private val MULTI_SPACE_REGEX = Regex("""\s{2,}""")

    private const val EDIT_KEYWORDS =
        """turreo|rkt|guaracha|cumbia|villero|edit|remix|rmx|bootleg|mashup|rework|flip|vip|club|extended|radio\s+edit|sped\s*up|speed\s*up|slowed|reverb|nightcore|8d|bass\s*boost(?:ed)?|version|versi[óo]n|en\s*vivo|live|acoustic|ac[úu]stico|unplugged|session|cover|karaoke|instrumental"""

    private val EDIT_PARENTHETICAL_REGEX = Regex("""(?i)\([^)]*\b(?:$EDIT_KEYWORDS)\b[^)]*\)""")
    private val EDIT_BRACKETED_REGEX = Regex("""(?i)\[[^\]]*\b(?:$EDIT_KEYWORDS)\b[^\]]*]""")
    private val EDIT_DASH_SUFFIX_REGEX = Regex("""(?i)\s+[-–—/]\s+[^-–—/]*\b(?:$EDIT_KEYWORDS|dj\s+\S+|prod\.?\s*\S*)\b[^-–—/]*$""")
    private val EDIT_TRAILING_PHRASE_REGEX = Regex(
        """(?i)\s+\b(?:turreo\s+edit|turreo\s+remix|rkt\s+edit|rkt\s+remix|cumbia\s+edit|guaracha\s+edit|sped\s*up|speed\s*up|slowed(?:\s*\+\s*reverb)?|nightcore|bootleg|mashup|extended\s+mix|radio\s+edit|en\s+vivo|ac[úu]stico)\b.*$"""
    )
    private val EDIT_SIGNAL_REGEX = Regex("""(?i)\b(?:$EDIT_KEYWORDS)\b""")
    private val DJ_CHANNEL_SIGNAL_REGEX = Regex("""(?i)\b(?:dj\b|edits?|remix(?:es)?|turreo|bootleg|mashup|sessions?|prod\.?)\b""")

    private val EDITION_ONLY_REGEX = Regex(
        """^(?:remix|rmx|edit|turreo\s+edit|turreo\s+remix|rkt\s+edit|rkt\s+remix|cumbia\s+edit|guaracha\s+edit|bootleg|mashup|sped\s*up|speed\s*up|slowed|slowed\s+reverb|nightcore|extended|extended\s+mix|en\s+vivo|live|acoustic|acustico|instrumental|karaoke|remastered|remasterizado|radio\s+edit|version)$"""
    )
    private val accents = Regex("\\p{M}+")
    private val separators = Regex("[^\\p{L}\\p{N}]+")

    private fun String.cleanTitle(): String =
        replace(guestInline, " ")
            .replace(guest, "")
            .replace(PAREN_PRODUCER_NOISE, " ")
            .replace(PAREN_MEDIA_NOISE, " ")
            .replace(BRACKET_MEDIA_NOISE, " ")
            .replace(releaseNoise, " ")
            .replace(EMPTY_BRACKETS_REGEX, " ")
            .replace(MULTI_SPACE_REGEX, " ")
            .trimTitleEdges()
            .ifBlank { trim() }

    private fun String.trimTitleEdges(): String {
        var s = trim(' ', '-', '–', '—', '|', '/')
        if (s.startsWith("(") && !s.contains(")")) s = s.removePrefix("(")
        if (s.startsWith("[") && !s.contains("]")) s = s.removePrefix("[")
        if (s.endsWith(")") && !s.contains("(")) s = s.removeSuffix(")")
        if (s.endsWith("]") && !s.contains("[")) s = s.removeSuffix("]")
        return s.trim(' ', '-', '–', '—', '|', '/')
    }

    private fun String.cleanArtist(): String =
        replace(channelSuffix, "")
            .replace(guest, "")
            .replace(CHANNEL_WORD_SUFFIX, "")
            .trim()

    private fun normalize(value: String): String =
        Normalizer.normalize(value.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(accents, "").replace(separators, " ").trim()

    private fun key(title: String, artist: String, album: String?, duration: Int?, videoId: String?) =
        LyricsKey(
            title = title.trim().lowercase(Locale.ROOT),
            artist = artist.trim().lowercase(Locale.ROOT),
            album = album.orEmpty().trim().lowercase(Locale.ROOT),
            duration = duration?.takeIf { it > 0 },
            videoId = videoId.orEmpty().trim()
        )

    private suspend fun request(endpoint: String, parameters: Map<String, String>): Pair<Int, String> {
        val url = base.newBuilder().addPathSegment(endpoint)
        parameters.forEach { (key, value) -> url.addQueryParameter(key, value) }
        return http.newCall(
            Request.Builder().url(url.build())
                .header("User-Agent", "Nuvox/3.0.8 (https://github.com/nuvox-project/Nuvox)")
                .build()
        ).awaitText()
    }

    private fun serviceError(code: Int): LyricsResult.Error =
        LyricsResult.Error(
            if (code == 429) "LRCLIB está recibiendo demasiadas consultas. Reintentá más tarde."
            else "No se pudo consultar LRCLIB (HTTP $code)."
        )
}
