package com.marco.nuvox.data

import com.marco.nuvox.util.PlatformLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import java.io.IOException
import java.net.URLEncoder
import java.text.Normalizer
import java.util.concurrent.TimeUnit
import kotlin.math.abs

enum class MediaPlatform(val displayName: String) {
    YOUTUBE("YouTube"),
    YOUTUBE_MUSIC("YouTube Music"),
    SPOTIFY("Spotify"),
    DEEZER("Deezer"),
    APPLE_MUSIC("Apple Music"),
    TIDAL("Tidal"),
    QOBUZ("Qobuz"),
    ARCHIVE_ORG("Archive.org")
}

enum class MediaLinkKind(val displayName: String) {
    TRACK("Canción"),
    ALBUM("Álbum"),
    PLAYLIST("Playlist")
}

data class DetectedMediaLink(
    val platform: MediaPlatform,
    val kind: MediaLinkKind,
    val id: String,
    val normalizedUrl: String,
    val isShortLink: Boolean = false
)

data class ImportTrack(
    val key: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val durationSeconds: Int = 0,
    val thumbnail: String = "",
    val videoId: String? = null,
    val sourceId: String? = null,
    val isrc: String? = null,
    val directAudioUrl: String? = null,
    val directFormatLabel: String? = null,
    val platform: MediaPlatform,
    val available: Boolean = true,
    val unavailableReason: String? = null,
    val alreadyDownloaded: Boolean = false
)

data class MediaImportPreview(
    val platform: MediaPlatform,
    val kind: MediaLinkKind,
    val sourceId: String,
    val title: String,
    val subtitle: String = "",
    val thumbnail: String = "",
    val tracks: List<ImportTrack>,
    val totalReportedCount: Int? = null,
    val paginationIncomplete: Boolean = false,
    val notice: String? = null
)

data class ImportProgress(
    val loadedCount: Int,
    val totalCount: Int? = null,
    val message: String = ""
)

object DownloadMatcher {
    private val DIACRITICS = Regex("\\p{InCombiningDiacriticalMarks}+")
    private val NON_ALNUM = Regex("[^a-z0-9]+")
    private val NOISE_SUFFIX = Regex(
        """\s*[\(\[](?:official\s+(?:video|audio|music\s+video|lyric\s+video)|lyrics?|remastered(?:\s+\d{4})?|audio|hd|4k|explicit|feat\.?[^\)\]]*)[\)\]]""",
        RegexOption.IGNORE_CASE
    )

    fun normalizeForMatch(value: String): String {
        val cleaned = NOISE_SUFFIX.replace(value, " ")
        val decomposed = Normalizer.normalize(cleaned, Normalizer.Form.NFD)
        val ascii = DIACRITICS.replace(decomposed, "").lowercase()
        return NON_ALNUM.replace(ascii, " ").trim()
    }

    fun trackSignature(artist: String, title: String): String {
        val normTitle = normalizeForMatch(title)
        val normArtist = normalizeForMatch(artist.substringBefore(",").substringBefore("·").substringBefore("•"))
        return if (normTitle.isBlank()) "" else "$normArtist|$normTitle"
    }

    fun markAlreadyDownloaded(
        tracks: List<ImportTrack>,
        downloaded: List<DownloadedSong>
    ): List<ImportTrack> {
        if (tracks.isEmpty() || downloaded.isEmpty()) return tracks
        val videoIds = downloaded.mapNotNull { it.videoId.takeIf(String::isNotBlank) }.toSet()
        val sourceIds = downloaded.mapNotNull { it.sourceId?.takeIf(String::isNotBlank) }.toSet()
        val isrcs = downloaded.mapNotNull { it.isrc?.trim()?.uppercase()?.takeIf(String::isNotBlank) }.toSet()
        val signatures = downloaded.mapNotNull {
            trackSignature(it.artist, it.title).takeIf(String::isNotBlank)
        }.toSet()

        return tracks.map { track ->
            val matched = (!track.videoId.isNullOrBlank() && track.videoId in videoIds) ||
                (!track.sourceId.isNullOrBlank() && track.sourceId in sourceIds) ||
                (!track.isrc.isNullOrBlank() && track.isrc.trim().uppercase() in isrcs) ||
                trackSignature(track.artist, track.title).let { it.isNotBlank() && it in signatures }
            if (matched == track.alreadyDownloaded) track else track.copy(alreadyDownloaded = matched)
        }
    }

    fun defaultSelectionKeys(tracks: List<ImportTrack>): Set<String> =
        tracks.filter { it.available && !it.alreadyDownloaded }.mapTo(linkedSetOf()) { it.key }

    fun filterTracks(
        tracks: List<ImportTrack>,
        query: String,
        hideAlreadyDownloaded: Boolean
    ): List<ImportTrack> {
        val needle = normalizeForMatch(query)
        return tracks.filter { track ->
            if (hideAlreadyDownloaded && track.alreadyDownloaded) return@filter false
            if (needle.isBlank()) return@filter true
            normalizeForMatch(track.title).contains(needle) ||
                normalizeForMatch(track.artist).contains(needle) ||
                normalizeForMatch(track.album).contains(needle)
        }
    }
}

object MediaLinkImporter {
    private const val TAG = "NuvoxMediaImport"
    private const val UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    private const val MAX_HTML_BYTES = 6L * 1024 * 1024

    private val URL_REGEX = Regex("""(?i)https?://[^\s<>"“”]+""")
    private val YT_VIDEO_ID = Regex("[A-Za-z0-9_-]{11}")
    private val YT_BROWSE_ALBUM = Regex("/browse/(MPREb_[A-Za-z0-9_-]+|OLAK5uy_[A-Za-z0-9_-]+)")
    private val DEEZER_PATH = Regex("/(?:[a-z]{2}(?:-[a-z]{2})?/)?(playlist|album|track)/(\\d+)/?", RegexOption.IGNORE_CASE)
    private val APPLE_PATH = Regex("/[a-z]{2}/(playlist|album|song)/(?:[^/]+/)?([A-Za-z0-9._-]+)/?", RegexOption.IGNORE_CASE)
    private val TIDAL_PATH = Regex("/(?:browse/)?(playlist|album|track)/([A-Za-z0-9-]+)/?", RegexOption.IGNORE_CASE)
    private val QOBUZ_PATH = Regex("/(?:[a-z]{2}-[a-z]{2}/)?(playlist|album|track)/(?:[^/]+/)?([A-Za-z0-9_-]+)/?", RegexOption.IGNORE_CASE)
    private val ARCHIVE_PATH = Regex("/details/([^/?#]+)", RegexOption.IGNORE_CASE)

    private val DEEZER_SHORT_HOSTS = setOf("deezer.page.link", "link.deezer.com")
    private val YT_HOSTS = setOf("youtube.com", "www.youtube.com", "m.youtube.com", "youtu.be")
    private val APPLE_HOSTS = setOf("music.apple.com")
    private val TIDAL_HOSTS = setOf("tidal.com", "www.tidal.com", "listen.tidal.com", "embed.tidal.com")
    private val QOBUZ_HOSTS = setOf("qobuz.com", "www.qobuz.com", "open.qobuz.com", "play.qobuz.com")
    private val ARCHIVE_HOSTS = setOf("archive.org", "www.archive.org")
    private val DEEZER_HOSTS = setOf("deezer.com", "www.deezer.com")

    private val defaultClient = OkHttpClient.Builder()
        .followRedirects(true)
        .followSslRedirects(true)
        .callTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    fun detectLink(text: String?): DetectedMediaLink? {
        val raw = text?.trim().orEmpty()
        if (raw.isBlank()) return null

        // 1. Spotify URIs & links
        SpotifyPlaylistImporter.extractPlaylistId(raw)?.let { id ->
            return DetectedMediaLink(MediaPlatform.SPOTIFY, MediaLinkKind.PLAYLIST, id, "https://open.spotify.com/playlist/$id")
        }
        SpotifyPlaylistImporter.extractAlbumId(raw)?.let { id ->
            return DetectedMediaLink(MediaPlatform.SPOTIFY, MediaLinkKind.ALBUM, id, "https://open.spotify.com/album/$id")
        }
        SpotifyPlaylistImporter.extractTrackId(raw)?.let { id ->
            return DetectedMediaLink(MediaPlatform.SPOTIFY, MediaLinkKind.TRACK, id, "https://open.spotify.com/track/$id")
        }
        if (SpotifyPlaylistImporter.isShortLink(raw)) {
            val shortUrl = extractUrls(raw).firstOrNull()?.toString() ?: raw
            return DetectedMediaLink(MediaPlatform.SPOTIFY, MediaLinkKind.PLAYLIST, shortUrl, shortUrl, isShortLink = true)
        }

        // 2. YouTube / YT Music playlists (list=...)
        YouTubePlaylistLink.browseId(raw)?.let { browseId ->
            val url = extractUrls(raw).firstOrNull()
            val isMusic = url?.host == "music.youtube.com" || raw.contains("music.youtube.com", ignoreCase = true)
            val isAlbum = browseId.removePrefix("VL").startsWith("OLAK5uy_")
            return DetectedMediaLink(
                platform = if (isMusic) MediaPlatform.YOUTUBE_MUSIC else MediaPlatform.YOUTUBE,
                kind = if (isAlbum) MediaLinkKind.ALBUM else MediaLinkKind.PLAYLIST,
                id = browseId,
                normalizedUrl = if (isMusic) "https://music.youtube.com/playlist?list=${browseId.removePrefix("VL")}"
                else YouTubePlaylistImporter.canonicalPlaylistUrl(browseId)
            )
        }

        // 3. Inspect candidate HTTP(S) URLs
        val urls = extractUrls(raw).toList().ifEmpty {
            listOfNotNull(("https://$raw").toHttpUrlOrNull())
        }
        for (url in urls) {
            val host = url.host.lowercase()
            val path = url.encodedPath

            // YouTube Music album browse (/browse/MPREb_...)
            if (host == "music.youtube.com") {
                YT_BROWSE_ALBUM.find(path)?.groupValues?.get(1)?.let { browseId ->
                    return DetectedMediaLink(MediaPlatform.YOUTUBE_MUSIC, MediaLinkKind.ALBUM, browseId, "https://music.youtube.com/browse/$browseId")
                }
                extractYouTubeVideoId(url)?.let { vid ->
                    return DetectedMediaLink(MediaPlatform.YOUTUBE_MUSIC, MediaLinkKind.TRACK, vid, "https://music.youtube.com/watch?v=$vid")
                }
            }

            // YouTube single video / shorts / live / youtu.be
            if (host in YT_HOSTS) {
                extractYouTubeVideoId(url)?.let { vid ->
                    return DetectedMediaLink(MediaPlatform.YOUTUBE, MediaLinkKind.TRACK, vid, "https://www.youtube.com/watch?v=$vid")
                }
            }

            // Deezer short links
            if (host in DEEZER_SHORT_HOSTS) {
                return DetectedMediaLink(MediaPlatform.DEEZER, MediaLinkKind.PLAYLIST, url.toString(), url.toString(), isShortLink = true)
            }

            // Deezer canonical links
            if (host in DEEZER_HOSTS) {
                DEEZER_PATH.matchEntire(path)?.let { m ->
                    val type = m.groupValues[1].lowercase()
                    val id = m.groupValues[2]
                    val kind = when (type) {
                        "track" -> MediaLinkKind.TRACK
                        "album" -> MediaLinkKind.ALBUM
                        else -> MediaLinkKind.PLAYLIST
                    }
                    return DetectedMediaLink(MediaPlatform.DEEZER, kind, id, "https://www.deezer.com/$type/$id")
                }
            }

            // Apple Music
            if (host in APPLE_HOSTS) {
                APPLE_PATH.matchEntire(path)?.let { m ->
                    val type = m.groupValues[1].lowercase()
                    val id = m.groupValues[2]
                    val trackQuery = url.queryParameter("i")?.takeIf { it.all(Char::isDigit) }
                    val kind = when {
                        type == "song" || (type == "album" && trackQuery != null) -> MediaLinkKind.TRACK
                        type == "album" -> MediaLinkKind.ALBUM
                        else -> MediaLinkKind.PLAYLIST
                    }
                    return DetectedMediaLink(MediaPlatform.APPLE_MUSIC, kind, trackQuery ?: id, url.toString())
                }
            }

            // Tidal
            if (host in TIDAL_HOSTS) {
                TIDAL_PATH.matchEntire(path)?.let { m ->
                    val type = m.groupValues[1].lowercase()
                    val id = m.groupValues[2]
                    val kind = when (type) {
                        "track" -> MediaLinkKind.TRACK
                        "album" -> MediaLinkKind.ALBUM
                        else -> MediaLinkKind.PLAYLIST
                    }
                    return DetectedMediaLink(MediaPlatform.TIDAL, kind, id, "https://tidal.com/browse/$type/$id")
                }
            }

            // Qobuz
            if (host in QOBUZ_HOSTS) {
                QOBUZ_PATH.matchEntire(path)?.let { m ->
                    val type = m.groupValues[1].lowercase()
                    val id = m.groupValues[2]
                    val kind = when (type) {
                        "track" -> MediaLinkKind.TRACK
                        "album" -> MediaLinkKind.ALBUM
                        else -> MediaLinkKind.PLAYLIST
                    }
                    return DetectedMediaLink(MediaPlatform.QOBUZ, kind, id, url.toString())
                }
            }

            // Archive.org
            if (host in ARCHIVE_HOSTS) {
                ARCHIVE_PATH.find(path)?.groupValues?.get(1)?.let { id ->
                    return DetectedMediaLink(MediaPlatform.ARCHIVE_ORG, MediaLinkKind.ALBUM, id, "https://archive.org/details/$id")
                }
            }
        }
        return null
    }

    suspend fun inspectLink(
        text: String,
        existingDownloads: List<DownloadedSong> = emptyList(),
        onProgress: (ImportProgress) -> Unit = {},
        httpClient: OkHttpClient = defaultClient
    ): MediaImportPreview = withContext(Dispatchers.IO) {
        currentCoroutineContext().ensureActive()
        val initial = detectLink(text)
            ?: error("Ingresá un enlace válido de YouTube, YT Music, Spotify, Deezer, Apple Music, Tidal, Qobuz o Archive.org.")

        val detected = if (initial.isShortLink) {
            onProgress(ImportProgress(0, null, "Resolviendo enlace corto…"))
            val resolved = when (initial.platform) {
                MediaPlatform.SPOTIFY -> SpotifyPlaylistImporter.resolveShortLink(initial.normalizedUrl)
                MediaPlatform.DEEZER -> resolveRedirectUrl(initial.normalizedUrl, httpClient)
                else -> initial.normalizedUrl
            } ?: error("No se pudo abrir el enlace corto de ${initial.platform.displayName}.")
            detectLink(resolved) ?: error("El enlace corto no apunta a una canción, álbum o playlist compatible.")
        } else {
            initial
        }

        val preview = when (detected.platform) {
            MediaPlatform.YOUTUBE, MediaPlatform.YOUTUBE_MUSIC ->
                inspectYouTube(detected, onProgress, httpClient)
            MediaPlatform.SPOTIFY ->
                inspectSpotify(detected, onProgress, httpClient)
            MediaPlatform.DEEZER ->
                inspectDeezer(detected, onProgress, httpClient)
            MediaPlatform.APPLE_MUSIC ->
                inspectAppleMusic(detected, onProgress, httpClient)
            MediaPlatform.TIDAL ->
                inspectTidal(detected, onProgress, httpClient)
            MediaPlatform.QOBUZ ->
                inspectQobuz(detected, onProgress, httpClient)
            MediaPlatform.ARCHIVE_ORG ->
                inspectArchiveOrg(detected, onProgress, httpClient)
        }

        val marked = DownloadMatcher.markAlreadyDownloaded(preview.tracks, existingDownloads)
        preview.copy(tracks = marked)
    }

    /**
     * Resolución perezosa de una única pista externa (Spotify/Deezer/Apple/Tidal/Qobuz)
     * en YouTube Music justo antes de descargar o guardar. Respeta duración cercana.
     */
    suspend fun resolveTrackToYouTube(
        track: ImportTrack,
        searchFn: suspend (String) -> List<SearchResult> = { q -> YTMusicApi.searchSongs(q) }
    ): SearchResult? {
        if (!track.videoId.isNullOrBlank()) {
            return SearchResult(
                videoId = track.videoId,
                title = track.title,
                artist = track.artist,
                duration = track.durationSeconds,
                thumbnail = track.thumbnail,
                views = "",
                durationText = formatDuration(track.durationSeconds),
                publishedTime = ""
            )
        }
        val query = "${track.title} ${track.artist}".trim()
        if (query.isBlank()) return null
        val candidates = searchFn(query).filter { it.videoId.isNotBlank() }
        if (candidates.isEmpty()) return null
        return selectBestYouTubeCandidate(track, candidates)
    }

    internal fun selectBestYouTubeCandidate(
        track: ImportTrack,
        candidates: List<SearchResult>
    ): SearchResult? {
        if (candidates.isEmpty()) return null
        val targetTitle = DownloadMatcher.normalizeForMatch(track.title)
        val targetArtist = DownloadMatcher.normalizeForMatch(track.artist.substringBefore(","))
        val targetDuration = track.durationSeconds

        return candidates.maxByOrNull { candidate ->
            var score = 0
            val candTitle = DownloadMatcher.normalizeForMatch(candidate.title)
            val candArtist = DownloadMatcher.normalizeForMatch(candidate.artist)
            if (targetTitle.isNotBlank()) {
                when {
                    candTitle == targetTitle -> score += 50
                    candTitle.contains(targetTitle) || targetTitle.contains(candTitle) -> score += 30
                }
            }
            if (targetArtist.isNotBlank()) {
                when {
                    candArtist == targetArtist -> score += 40
                    candArtist.contains(targetArtist) || targetArtist.contains(candArtist) -> score += 25
                }
            }
            if (targetDuration > 0 && candidate.duration > 0) {
                val diff = abs(candidate.duration - targetDuration)
                score += when {
                    diff <= 3 -> 40
                    diff <= 8 -> 28
                    diff <= 15 -> 12
                    diff <= 30 -> 0
                    else -> -45
                }
            }
            score
        }
    }

    private suspend fun inspectYouTube(
        detected: DetectedMediaLink,
        onProgress: (ImportProgress) -> Unit,
        httpClient: OkHttpClient
    ): MediaImportPreview {
        if (detected.kind == MediaLinkKind.TRACK) {
            onProgress(ImportProgress(0, 1, "Cargando canción de ${detected.platform.displayName}…"))
            val oembed = try {
                httpGetJson(
                    "https://www.youtube.com/oembed?url=https://www.youtube.com/watch?v=${detected.id}&format=json",
                    httpClient
                )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            val title = oembed?.optString("title")?.trim()?.takeIf { it.isNotBlank() } ?: "Tema ${detected.id}"
            val artist = oembed?.optString("author_name")?.trim().orEmpty()
                .removeSuffix(" - Topic").trim()
            val thumb = oembed?.optString("thumbnail_url")?.trim().orEmpty()
                .ifBlank { "https://i.ytimg.com/vi/${detected.id}/hqdefault.jpg" }
            val track = ImportTrack(
                key = "yt:${detected.id}",
                title = title,
                artist = artist,
                durationSeconds = 0,
                thumbnail = thumb,
                videoId = detected.id,
                sourceId = detected.id,
                platform = detected.platform,
                available = true
            )
            onProgress(ImportProgress(1, 1, "Cargada 1 canción"))
            return MediaImportPreview(
                platform = detected.platform,
                kind = MediaLinkKind.TRACK,
                sourceId = detected.id,
                title = title,
                subtitle = artist,
                thumbnail = thumb,
                tracks = listOf(track),
                totalReportedCount = 1
            )
        }

        onProgress(ImportProgress(0, null, "Cargando ${detected.kind.displayName.lowercase()} de ${detected.platform.displayName}…"))
        val imported = YouTubePlaylistImporter.importPlaylist(detected.id) { loaded, total ->
            onProgress(ImportProgress(loaded, total))
        }
        val tracks = imported.songs.mapIndexed { idx, song ->
            ImportTrack(
                key = "yt:${song.videoId}:$idx",
                title = song.title.ifBlank { "Tema sin título" },
                artist = song.artist,
                durationSeconds = song.duration,
                thumbnail = song.thumbnail,
                videoId = song.videoId,
                sourceId = song.videoId,
                platform = detected.platform,
                available = song.videoId.isNotBlank()
            )
        }
        val notice = if (imported.paginationIncomplete) {
            "YouTube interrumpió la paginación tras cargar ${tracks.size} canciones. Podés importar y descargar todas las obtenidas."
        } else null
        return MediaImportPreview(
            platform = detected.platform,
            kind = detected.kind,
            sourceId = detected.id,
            title = imported.title,
            subtitle = "${tracks.size} canciones",
            thumbnail = imported.thumbnail.ifBlank { tracks.firstOrNull()?.thumbnail.orEmpty() },
            tracks = tracks,
            totalReportedCount = tracks.size,
            paginationIncomplete = imported.paginationIncomplete,
            notice = notice
        )
    }

    private suspend fun inspectSpotify(
        detected: DetectedMediaLink,
        onProgress: (ImportProgress) -> Unit,
        httpClient: OkHttpClient
    ): MediaImportPreview {
        val entityType = when (detected.kind) {
            MediaLinkKind.TRACK -> "track"
            MediaLinkKind.ALBUM -> "album"
            MediaLinkKind.PLAYLIST -> "playlist"
        }
        onProgress(ImportProgress(0, null, "Leyendo metadatos públicos de Spotify…"))
        val embed = SpotifyPlaylistImporter.fetchEmbedEntity(entityType, detected.id, httpClient)
        val collected = mutableListOf<ImportTrack>()

        embed.tracks.forEachIndexed { idx, row ->
            if (row == null) {
                collected.add(
                    ImportTrack(
                        key = "sp:unavailable:$idx",
                        title = "Tema no disponible",
                        artist = "",
                        platform = MediaPlatform.SPOTIFY,
                        available = false,
                        unavailableReason = "Eliminado o no disponible en Spotify"
                    )
                )
            } else {
                collected.add(
                    ImportTrack(
                        key = "sp:${row.sourceId ?: idx}:$idx",
                        title = row.title,
                        artist = row.artist,
                        durationSeconds = row.durationSeconds,
                        thumbnail = embed.thumbnail,
                        sourceId = row.sourceId,
                        platform = MediaPlatform.SPOTIFY,
                        available = row.isPlayable,
                        unavailableReason = if (row.isPlayable) null else "No disponible en Spotify"
                    )
                )
            }
        }
        onProgress(ImportProgress(collected.size, embed.totalCount))

        var paginationIncomplete = false
        var notice: String? = null

        // Si el embed expone un token de sesión anónimo y hay más pistas, paginamos vía Web API pública.
        if (detected.kind != MediaLinkKind.TRACK && !embed.accessToken.isNullOrBlank() && collected.size >= 50) {
            val apiPath = if (detected.kind == MediaLinkKind.ALBUM) {
                "https://api.spotify.com/v1/albums/${detected.id}/tracks?limit=50&offset=${collected.size}"
            } else {
                "https://api.spotify.com/v1/playlists/${detected.id}/tracks?limit=100&offset=${collected.size}"
            }
            val (extra, incomplete) = paginateSpotifyApi(
                startUrl = apiPath,
                accessToken = embed.accessToken,
                albumName = if (detected.kind == MediaLinkKind.ALBUM) embed.title else "",
                fallbackThumb = embed.thumbnail,
                alreadyLoaded = collected.size,
                reportedTotal = embed.totalCount,
                onProgress = onProgress,
                httpClient = httpClient
            )
            collected.addAll(extra)
            paginationIncomplete = incomplete
        } else if (detected.kind == MediaLinkKind.PLAYLIST &&
            ((embed.totalCount != null && embed.totalCount > collected.size) || collected.size == 100)
        ) {
            paginationIncomplete = true
            notice = "Spotify limita las vistas públicas sin sesión a los primeros ${collected.size} temas. Se cargaron todos los disponibles públicamente."
        }

        if (paginationIncomplete && notice == null) {
            notice = "Spotify limitó la paginación pública sin sesión tras ${collected.size} temas. Podés trabajar con todas las canciones obtenidas."
        }

        return MediaImportPreview(
            platform = MediaPlatform.SPOTIFY,
            kind = detected.kind,
            sourceId = detected.id,
            title = embed.title,
            subtitle = "${collected.count { it.available }} canciones disponibles",
            thumbnail = embed.thumbnail,
            tracks = collected,
            totalReportedCount = embed.totalCount ?: collected.size,
            paginationIncomplete = paginationIncomplete,
            notice = notice
        )
    }

    internal suspend fun paginateSpotifyApi(
        startUrl: String,
        accessToken: String,
        albumName: String,
        fallbackThumb: String,
        alreadyLoaded: Int,
        reportedTotal: Int?,
        onProgress: (ImportProgress) -> Unit,
        httpClient: OkHttpClient
    ): Pair<List<ImportTrack>, Boolean> {
        val extra = mutableListOf<ImportTrack>()
        val seenUrls = mutableSetOf<String>()
        var nextUrl: String? = startUrl
        var total = reportedTotal

        while (nextUrl != null) {
            currentCoroutineContext().ensureActive()
            val url = nextUrl
            if (!seenUrls.add(url)) return extra to true
            val body = try {
                httpGetString(url, httpClient, mapOf("Authorization" to "Bearer $accessToken"))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return extra to true
            }
            if (body == null) return extra to true
            val json = try {
                JSONObject(body)
            } catch (_: Exception) {
                return extra to true
            }
            total = json.optInt("total", -1).takeIf { it > 0 } ?: total
            val items = json.optJSONArray("items") ?: break
            for (i in 0 until items.length()) {
                val entry = items.optJSONObject(i) ?: continue
                val trackObj = entry.optJSONObject("track") ?: entry
                val trackTitle = trackObj.optString("name").trim()
                if (trackTitle.isBlank()) {
                    extra.add(
                        ImportTrack(
                            key = "sp:api:unavail:${alreadyLoaded + extra.size}",
                            title = "Tema no disponible",
                            artist = "",
                            platform = MediaPlatform.SPOTIFY,
                            available = false,
                            unavailableReason = "Eliminado o no disponible"
                        )
                    )
                    continue
                }
                val artistsArr = trackObj.optJSONArray("artists")
                val artist = buildString {
                    if (artistsArr != null) {
                        for (a in 0 until artistsArr.length()) {
                            val name = artistsArr.optJSONObject(a)?.optString("name")?.trim().orEmpty()
                            if (name.isNotBlank()) {
                                if (isNotEmpty()) append(", ")
                                append(name)
                            }
                        }
                    }
                }
                val durationSec = (trackObj.optLong("duration_ms", 0L) / 1000L).toInt().coerceAtLeast(0)
                val id = trackObj.optString("id").takeIf { it.isNotBlank() }
                val isrc = trackObj.optJSONObject("external_ids")?.optString("isrc")?.takeIf { it.isNotBlank() }
                val trackAlbum = trackObj.optJSONObject("album")?.optString("name")?.takeIf { it.isNotBlank() } ?: albumName
                val thumb = trackObj.optJSONObject("album")?.optJSONArray("images")?.optJSONObject(0)?.optString("url")
                    ?.takeIf { it.isNotBlank() } ?: fallbackThumb
                extra.add(
                    ImportTrack(
                        key = "sp:${id ?: (alreadyLoaded + extra.size)}:${alreadyLoaded + extra.size}",
                        title = trackTitle,
                        artist = artist,
                        album = trackAlbum,
                        durationSeconds = durationSec,
                        thumbnail = thumb,
                        sourceId = id,
                        isrc = isrc,
                        platform = MediaPlatform.SPOTIFY,
                        available = true
                    )
                )
            }
            onProgress(ImportProgress(alreadyLoaded + extra.size, total))
            nextUrl = json.optString("next").takeIf { it.isNotBlank() && it != "null" }
        }
        return extra to false
    }

    internal suspend fun inspectDeezer(
        detected: DetectedMediaLink,
        onProgress: (ImportProgress) -> Unit,
        httpClient: OkHttpClient = defaultClient
    ): MediaImportPreview {
        onProgress(ImportProgress(0, null, "Cargando desde Deezer…"))
        when (detected.kind) {
            MediaLinkKind.TRACK -> {
                val json = httpGetJson("https://api.deezer.com/track/${detected.id}", httpClient)
                    ?: error("No se pudo obtener la canción de Deezer.")
                checkDeezerError(json)
                val track = parseDeezerTrack(json, 0, fallbackAlbum = "", fallbackCover = "")
                onProgress(ImportProgress(1, 1))
                return MediaImportPreview(
                    platform = MediaPlatform.DEEZER,
                    kind = MediaLinkKind.TRACK,
                    sourceId = detected.id,
                    title = track.title,
                    subtitle = track.artist,
                    thumbnail = track.thumbnail,
                    tracks = listOf(track),
                    totalReportedCount = 1
                )
            }
            MediaLinkKind.ALBUM, MediaLinkKind.PLAYLIST -> {
                val typePath = if (detected.kind == MediaLinkKind.ALBUM) "album" else "playlist"
                val meta = httpGetJson("https://api.deezer.com/$typePath/${detected.id}", httpClient)
                    ?: error("No se pudo conectar con Deezer.")
                checkDeezerError(meta)
                val title = meta.optString("title").ifBlank { "Lista de Deezer" }
                val cover = meta.optString("cover_big").ifBlank { meta.optString("picture_big") }
                    .ifBlank { meta.optString("cover_medium") }
                val totalReported = meta.optInt("nb_tracks", -1).takeIf { it > 0 }
                val fallbackAlbum = if (detected.kind == MediaLinkKind.ALBUM) title else ""

                val tracks = mutableListOf<ImportTrack>()
                val seenUrls = mutableSetOf<String>()
                var nextUrl: String? = "https://api.deezer.com/$typePath/${detected.id}/tracks?limit=100&index=0"
                var incomplete = false

                while (nextUrl != null) {
                    currentCoroutineContext().ensureActive()
                    val url = nextUrl
                    if (!seenUrls.add(url)) {
                        incomplete = true
                        break
                    }
                    val page = try {
                        httpGetJson(url, httpClient)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        incomplete = true
                        null
                    }
                    if (page == null) {
                        incomplete = true
                        break
                    }
                    if (page.has("error")) {
                        if (tracks.isEmpty()) checkDeezerError(page)
                        incomplete = true
                        break
                    }
                    val data = page.optJSONArray("data") ?: break
                    if (data.length() == 0) break
                    for (i in 0 until data.length()) {
                        val row = data.optJSONObject(i) ?: continue
                        tracks.add(parseDeezerTrack(row, tracks.size, fallbackAlbum, cover))
                    }
                    onProgress(ImportProgress(tracks.size, totalReported))
                    nextUrl = page.optString("next").takeIf { it.isNotBlank() && it != "null" }
                }

                val notice = if (incomplete) {
                    "Deezer interrumpió la paginación tras ${tracks.size} canciones. Podés importar y descargar las obtenidas."
                } else null

                return MediaImportPreview(
                    platform = MediaPlatform.DEEZER,
                    kind = detected.kind,
                    sourceId = detected.id,
                    title = title,
                    subtitle = "${tracks.count { it.available }} canciones disponibles",
                    thumbnail = cover,
                    tracks = tracks,
                    totalReportedCount = totalReported ?: tracks.size,
                    paginationIncomplete = incomplete,
                    notice = notice
                )
            }
        }
    }

    private fun checkDeezerError(json: JSONObject) {
        val err = json.optJSONObject("error") ?: return
        val code = err.optInt("code", 0)
        val msg = when (code) {
            800 -> "El contenido de Deezer no existe o es privado."
            4 -> "Deezer limitó temporalmente las solicitudes. Volvé a intentar en unos segundos."
            else -> err.optString("message").ifBlank { "Deezer devolvió un error al leer el enlace." }
        }
        error(msg)
    }

    private fun parseDeezerTrack(
        obj: JSONObject,
        index: Int,
        fallbackAlbum: String,
        fallbackCover: String
    ): ImportTrack {
        val id = obj.optLong("id", 0L).takeIf { it > 0L }?.toString()
        val title = obj.optString("title").trim()
        val artist = obj.optJSONObject("artist")?.optString("name")?.trim().orEmpty()
        val albumObj = obj.optJSONObject("album")
        val album = albumObj?.optString("title")?.trim()?.takeIf { it.isNotBlank() } ?: fallbackAlbum
        val cover = albumObj?.optString("cover_big")?.takeIf { it.isNotBlank() }
            ?: albumObj?.optString("cover_medium")?.takeIf { it.isNotBlank() }
            ?: fallbackCover
        val duration = obj.optInt("duration", 0).coerceAtLeast(0)
        val isrc = obj.optString("isrc").trim().takeIf { it.isNotBlank() }
        val readable = obj.optBoolean("readable", true) && title.isNotBlank()
        return ImportTrack(
            key = "dz:${id ?: index}:$index",
            title = title.ifBlank { "Tema no disponible" },
            artist = artist,
            album = album,
            durationSeconds = duration,
            thumbnail = cover,
            sourceId = id,
            isrc = isrc,
            platform = MediaPlatform.DEEZER,
            available = readable,
            unavailableReason = if (readable) null else "No disponible en Deezer"
        )
    }

    internal suspend fun inspectAppleMusic(
        detected: DetectedMediaLink,
        onProgress: (ImportProgress) -> Unit,
        httpClient: OkHttpClient = defaultClient
    ): MediaImportPreview {
        onProgress(ImportProgress(0, null, "Leyendo metadatos públicos de Apple Music…"))
        val html = httpGetString(detected.normalizedUrl, httpClient)
            ?: error("No se pudo abrir la página de Apple Music.")
        return parseHtmlMusicMetadata(
            html = html,
            platform = MediaPlatform.APPLE_MUSIC,
            kind = detected.kind,
            sourceId = detected.id,
            onProgress = onProgress
        )
    }

    internal suspend fun inspectTidal(
        detected: DetectedMediaLink,
        onProgress: (ImportProgress) -> Unit,
        httpClient: OkHttpClient = defaultClient
    ): MediaImportPreview {
        onProgress(ImportProgress(0, null, "Leyendo metadatos públicos de Tidal…"))
        val html = httpGetString(detected.normalizedUrl, httpClient)
            ?: error("No se pudo abrir la página de Tidal.")
        return parseHtmlMusicMetadata(
            html = html,
            platform = MediaPlatform.TIDAL,
            kind = detected.kind,
            sourceId = detected.id,
            onProgress = onProgress
        )
    }

    internal suspend fun inspectQobuz(
        detected: DetectedMediaLink,
        onProgress: (ImportProgress) -> Unit,
        httpClient: OkHttpClient = defaultClient
    ): MediaImportPreview {
        onProgress(ImportProgress(0, null, "Leyendo metadatos públicos de Qobuz…"))
        val html = httpGetString(detected.normalizedUrl, httpClient)
            ?: error("No se pudo abrir la página de Qobuz.")
        return parseHtmlMusicMetadata(
            html = html,
            platform = MediaPlatform.QOBUZ,
            kind = detected.kind,
            sourceId = detected.id,
            onProgress = onProgress
        )
    }

    /**
     * Parser compartido para páginas públicas de Apple Music, Tidal y Qobuz:
     * 1) `script#serialized-server-data` (Apple Music)
     * 2) JSON-LD `<script type="application/ld+json">` (`MusicPlaylist`, `MusicAlbum`, `MusicRecording`)
     * 3) Fallback OpenGraph (`og:title`, `og:description`, `og:image`).
     */
    internal fun parseHtmlMusicMetadata(
        html: String,
        platform: MediaPlatform,
        kind: MediaLinkKind,
        sourceId: String,
        onProgress: (ImportProgress) -> Unit = {}
    ): MediaImportPreview {
        val doc = Jsoup.parse(html)
        val ogTitle = doc.selectFirst("meta[property=og:title]")?.attr("content")?.trim().orEmpty()
        val ogImage = doc.selectFirst("meta[property=og:image]")?.attr("content")?.trim().orEmpty()
        val ogDesc = doc.selectFirst("meta[property=og:description]")?.attr("content")?.trim().orEmpty()

        val tracks = mutableListOf<ImportTrack>()
        var resolvedTitle = ogTitle
        var resolvedThumb = ogImage

        // 1. JSON-LD (MusicPlaylist / MusicAlbum / MusicRecording)
        for (script in doc.select("script[type=application/ld+json]")) {
            val raw = script.data().trim()
            if (raw.isBlank()) continue
            val rootObj = try {
                if (raw.startsWith("[")) JSONArray(raw).optJSONObject(0) else JSONObject(raw)
            } catch (_: Exception) {
                null
            } ?: continue
            val name = rootObj.optString("name").trim()
            if (name.isNotBlank()) resolvedTitle = name
            val image = extractJsonLdImage(rootObj)
            if (image.isNotBlank()) resolvedThumb = image

            val type = rootObj.optString("@type")
            val ldTracks = rootObj.opt("track")
            when {
                ldTracks is JSONArray -> {
                    for (i in 0 until ldTracks.length()) {
                        val item = ldTracks.optJSONObject(i) ?: continue
                        parseJsonLdTrack(item, tracks.size, platform, resolvedTitle, resolvedThumb)?.let(tracks::add)
                    }
                }
                ldTracks is JSONObject -> {
                    val items = ldTracks.optJSONArray("itemListElement")
                    if (items != null) {
                        for (i in 0 until items.length()) {
                            val elem = items.optJSONObject(i) ?: continue
                            val item = elem.optJSONObject("item") ?: elem
                            parseJsonLdTrack(item, tracks.size, platform, resolvedTitle, resolvedThumb)?.let(tracks::add)
                        }
                    } else {
                        parseJsonLdTrack(ldTracks, tracks.size, platform, resolvedTitle, resolvedThumb)?.let(tracks::add)
                    }
                }
                type.equals("MusicRecording", ignoreCase = true) -> {
                    parseJsonLdTrack(rootObj, tracks.size, platform, "", resolvedThumb)?.let(tracks::add)
                }
            }
        }

        // 2. Apple Music serialized-server-data fallback (si JSON-LD no trajo la lista)
        if (tracks.isEmpty() && platform == MediaPlatform.APPLE_MUSIC) {
            val serverData = doc.selectFirst("script#serialized-server-data")?.data().orEmpty()
            if (serverData.isNotBlank()) {
                extractAppleSerializedTracks(serverData, resolvedTitle, resolvedThumb, tracks)
            }
        }

        // 3. Fallback OpenGraph para temas sueltos si no hubo JSON-LD
        if (tracks.isEmpty() && kind == MediaLinkKind.TRACK && resolvedTitle.isNotBlank()) {
            val cleanTitle = resolvedTitle
                .substringBefore(" on Apple Music")
                .substringBefore(" en Apple Music")
                .substringBefore(" | TIDAL")
                .substringBefore(" | Qobuz")
                .trim()
            val guessedArtist = ogDesc.substringAfter("by ", "").substringBefore(".").substringBefore("·").trim()
                .ifBlank { ogDesc.split("·", "•", "-").firstOrNull()?.trim().orEmpty() }
            tracks.add(
                ImportTrack(
                    key = "${platform.name.lowercase()}:$sourceId:0",
                    title = cleanTitle,
                    artist = guessedArtist,
                    thumbnail = resolvedThumb,
                    sourceId = sourceId,
                    platform = platform,
                    available = true
                )
            )
            resolvedTitle = cleanTitle
        }

        if (tracks.isEmpty()) {
            error("No se pudieron leer pistas públicas desde ${platform.displayName}. Verificá que el enlace sea público.")
        }

        onProgress(ImportProgress(tracks.size, tracks.size))
        return MediaImportPreview(
            platform = platform,
            kind = kind,
            sourceId = sourceId,
            title = resolvedTitle.ifBlank { "${kind.displayName} de ${platform.displayName}" },
            subtitle = "${tracks.count { it.available }} canciones disponibles",
            thumbnail = resolvedThumb,
            tracks = tracks,
            totalReportedCount = tracks.size
        )
    }

    private fun parseJsonLdTrack(
        obj: JSONObject,
        index: Int,
        platform: MediaPlatform,
        fallbackAlbum: String,
        fallbackThumb: String
    ): ImportTrack? {
        val title = obj.optString("name").trim()
        if (title.isBlank()) return null
        val artist = when (val by = obj.opt("byArtist")) {
            is JSONObject -> by.optString("name").trim()
            is JSONArray -> (0 until by.length())
                .mapNotNull { by.optJSONObject(it)?.optString("name")?.trim()?.takeIf(String::isNotBlank) }
                .joinToString(", ")
            is String -> by.trim()
            else -> ""
        }
        val album = when (val inAlbum = obj.opt("inAlbum")) {
            is JSONObject -> inAlbum.optString("name").trim().ifBlank { fallbackAlbum }
            is String -> inAlbum.trim().ifBlank { fallbackAlbum }
            else -> fallbackAlbum
        }
        val duration = parseIso8601Duration(obj.optString("duration"))
        val isrc = obj.optString("isrcCode").trim().ifBlank { obj.optString("isrc").trim() }.takeIf { it.isNotBlank() }
        val id = obj.optString("@id").ifBlank { obj.optString("url") }.substringAfterLast('/').takeIf { it.isNotBlank() }
        val thumb = extractJsonLdImage(obj).ifBlank { fallbackThumb }
        return ImportTrack(
            key = "${platform.name.lowercase()}:${id ?: index}:$index",
            title = title,
            artist = artist,
            album = album,
            durationSeconds = duration,
            thumbnail = thumb,
            sourceId = id,
            isrc = isrc,
            platform = platform,
            available = true
        )
    }

    private fun extractAppleSerializedTracks(
        jsonText: String,
        fallbackAlbum: String,
        fallbackThumb: String,
        out: MutableList<ImportTrack>
    ) {
        val root = try {
            if (jsonText.trimStart().startsWith("[")) JSONArray(jsonText) else JSONObject(jsonText)
        } catch (_: Exception) {
            return
        }
        val found = mutableListOf<JSONObject>()
        collectObjectsWithKeys(root, setOf("title", "artistName"), found)
        val seen = mutableSetOf<String>()
        for (item in found) {
            val title = item.optString("title").trim()
            val artist = item.optString("artistName").trim()
            if (title.isBlank() || artist.isBlank()) continue
            val id = item.optString("id").takeIf { it.isNotBlank() }
            val dedup = id ?: "$artist|$title"
            if (!seen.add(dedup)) continue
            val durationMs = item.optLong("duration", 0L)
            val durationSec = if (durationMs > 10_000L) (durationMs / 1000L).toInt() else durationMs.toInt().coerceAtLeast(0)
            val isrc = item.optString("isrc").trim().takeIf { it.isNotBlank() }
            out.add(
                ImportTrack(
                    key = "apple:${id ?: out.size}:${out.size}",
                    title = title,
                    artist = artist,
                    album = fallbackAlbum,
                    durationSeconds = durationSec,
                    thumbnail = fallbackThumb,
                    sourceId = id,
                    isrc = isrc,
                    platform = MediaPlatform.APPLE_MUSIC,
                    available = true
                )
            )
        }
    }

    private fun collectObjectsWithKeys(node: Any?, requiredKeys: Set<String>, out: MutableList<JSONObject>) {
        when (node) {
            is JSONObject -> {
                if (requiredKeys.all { node.has(it) && node.optString(it).isNotBlank() }) {
                    out.add(node)
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    collectObjectsWithKeys(node.opt(keys.next()), requiredKeys, out)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    collectObjectsWithKeys(node.opt(i), requiredKeys, out)
                }
            }
        }
    }

    internal suspend fun inspectArchiveOrg(
        detected: DetectedMediaLink,
        onProgress: (ImportProgress) -> Unit,
        httpClient: OkHttpClient = defaultClient
    ): MediaImportPreview {
        onProgress(ImportProgress(0, null, "Leyendo catálogo de Archive.org…"))
        val meta = httpGetJson("https://archive.org/metadata/${detected.id}", httpClient)
            ?: error("No se pudo obtener el elemento de Archive.org.")
        return parseArchiveOrgMetadata(detected.id, meta, onProgress)
    }

    internal fun parseArchiveOrgMetadata(
        identifier: String,
        meta: JSONObject,
        onProgress: (ImportProgress) -> Unit = {}
    ): MediaImportPreview {
        val md = meta.optJSONObject("metadata") ?: JSONObject()
        val albumTitle = md.optString("title").trim().ifBlank { identifier }
        val creator = when (val c = md.opt("creator")) {
            is String -> c.trim()
            is JSONArray -> (0 until c.length()).mapNotNull { c.optString(it).takeIf(String::isNotBlank) }.joinToString(", ")
            else -> ""
        }
        val cover = "https://archive.org/services/img/$identifier"
        val files = meta.optJSONArray("files") ?: JSONArray()

        data class CandidateFile(
            val name: String,
            val stem: String,
            val ext: String,
            val priority: Int,
            val title: String,
            val artist: String,
            val durationSeconds: Int,
            val trackOrder: Int
        )

        val candidates = mutableListOf<CandidateFile>()
        for (i in 0 until files.length()) {
            val f = files.optJSONObject(i) ?: continue
            val name = f.optString("name").trim()
            if (name.isBlank()) continue
            val ext = name.substringAfterLast('.', "").lowercase()
            val priority = archiveAudioPriority(ext) ?: continue
            val stem = name.substringBeforeLast('.').lowercase()
            val title = f.optString("title").trim()
                .ifBlank { name.substringAfterLast('/').substringBeforeLast('.') }
            val artist = f.optString("artist").trim().ifBlank { f.optString("creator").trim() }.ifBlank { creator }
            val duration = parseArchiveDuration(f.optString("length"))
            val trackOrder = f.optString("track").substringBefore('/').toIntOrNull() ?: (10_000 + i)
            candidates.add(CandidateFile(name, stem, ext, priority, title, artist, duration, trackOrder))
        }

        // Si existen versiones FLAC y MP3 del mismo tema (mismo stem), nos quedamos con la de mayor calidad.
        val bestByStem = linkedMapOf<String, CandidateFile>()
        for (c in candidates) {
            val current = bestByStem[c.stem]
            if (current == null || c.priority > current.priority) {
                bestByStem[c.stem] = c
            }
        }

        val sorted = bestByStem.values.sortedWith(compareBy<CandidateFile> { it.trackOrder }.thenBy { it.name })
        val tracks = sorted.mapIndexed { idx, file ->
            val encodedPath = file.name.split("/").joinToString("/") { seg ->
                URLEncoder.encode(seg, "UTF-8").replace("+", "%20")
            }
            ImportTrack(
                key = "archive:$identifier:${file.name}",
                title = file.title,
                artist = file.artist,
                album = albumTitle,
                durationSeconds = file.durationSeconds,
                thumbnail = cover,
                sourceId = "$identifier/${file.name}",
                directAudioUrl = "https://archive.org/download/$identifier/$encodedPath",
                directFormatLabel = file.ext.uppercase(),
                platform = MediaPlatform.ARCHIVE_ORG,
                available = true
            )
        }

        if (tracks.isEmpty()) {
            error("Este enlace de Archive.org no contiene pistas de audio compatibles (FLAC, MP3, OGG, M4A, WAV).")
        }
        onProgress(ImportProgress(tracks.size, tracks.size))
        return MediaImportPreview(
            platform = MediaPlatform.ARCHIVE_ORG,
            kind = if (tracks.size == 1) MediaLinkKind.TRACK else MediaLinkKind.ALBUM,
            sourceId = identifier,
            title = albumTitle,
            subtitle = creator.ifBlank { "${tracks.size} archivos de audio" },
            thumbnail = cover,
            tracks = tracks,
            totalReportedCount = tracks.size
        )
    }

    private fun archiveAudioPriority(ext: String): Int? = when (ext) {
        "flac" -> 6
        "wav" -> 5
        "m4a" -> 4
        "aac" -> 3
        "ogg", "opus" -> 2
        "mp3" -> 1
        else -> null
    }

    private fun parseArchiveDuration(raw: String): Int {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return 0
        if (":" in trimmed) {
            val parts = trimmed.split(":").mapNotNull { it.toDoubleOrNull()?.toInt() }
            return when (parts.size) {
                2 -> parts[0] * 60 + parts[1]
                3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
                else -> 0
            }
        }
        return trimmed.toDoubleOrNull()?.toInt()?.coerceAtLeast(0) ?: 0
    }

    internal fun parseIso8601Duration(raw: String): Int {
        val m = Regex("""PT(?:(\d+)H)?(?:(\d+)M)?(?:(\d+)S)?""", RegexOption.IGNORE_CASE).matchEntire(raw.trim())
            ?: return 0
        val h = m.groupValues[1].toIntOrNull() ?: 0
        val min = m.groupValues[2].toIntOrNull() ?: 0
        val s = m.groupValues[3].toIntOrNull() ?: 0
        return h * 3600 + min * 60 + s
    }

    private fun extractJsonLdImage(obj: JSONObject): String = when (val img = obj.opt("image")) {
        is String -> img.trim()
        is JSONObject -> img.optString("url").trim()
        is JSONArray -> (0 until img.length()).firstNotNullOfOrNull { idx ->
            when (val elem = img.opt(idx)) {
                is String -> elem.trim().takeIf(String::isNotBlank)
                is JSONObject -> elem.optString("url").trim().takeIf(String::isNotBlank)
                else -> null
            }
        }.orEmpty()
        else -> ""
    }

    private fun extractUrls(text: String): Sequence<HttpUrl> =
        URL_REGEX.findAll(text.take(8192)).mapNotNull { match ->
            match.value.trimEnd('.', ',', ')', ']', '}', ';', '!', '?').toHttpUrlOrNull()?.takeIf { url ->
                (url.isHttps || url.scheme == "http") && url.username.isEmpty() && url.password.isEmpty()
            }
        }

    private fun extractYouTubeVideoId(url: HttpUrl): String? {
        val host = url.host.lowercase()
        val path = url.encodedPath.removeSuffix("/")
        if (host == "youtu.be") {
            return path.removePrefix("/").takeIf(YT_VIDEO_ID::matches)
        }
        if (path == "/watch") {
            return url.queryParameter("v")?.takeIf(YT_VIDEO_ID::matches)
        }
        val shortMatch = Regex("^/(?:shorts|live|embed)/([A-Za-z0-9_-]{11})$").matchEntire(path)
        return shortMatch?.groupValues?.get(1)
    }

    private suspend fun resolveRedirectUrl(url: String, httpClient: OkHttpClient): String? {
        val request = Request.Builder().url(url).header("User-Agent", UA).build()
        return try {
            httpClient.newCall(request).awaitResponse { response ->
                response.request.url.toString()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun httpGetJson(url: String, httpClient: OkHttpClient): JSONObject? {
        val text = httpGetString(url, httpClient) ?: return null
        return try {
            JSONObject(text)
        } catch (e: Exception) {
            PlatformLog.w(TAG, "Respuesta JSON inválida desde $url", e)
            null
        }
    }

    private suspend fun httpGetString(
        url: String,
        httpClient: OkHttpClient,
        extraHeaders: Map<String, String> = emptyMap()
    ): String? {
        val reqBuilder = Request.Builder()
            .url(url)
            .header("User-Agent", UA)
            .header("Accept-Language", "es-AR,es;q=0.9,en;q=0.8")
        extraHeaders.forEach { (k, v) -> reqBuilder.header(k, v) }
        return try {
            httpClient.newCall(reqBuilder.build()).awaitResponse { response ->
                if (!response.isSuccessful) return@awaitResponse null
                val body = response.peekBody(MAX_HTML_BYTES + 1)
                if (body.contentLength() > MAX_HTML_BYTES) return@awaitResponse null
                body.string()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            throw IllegalStateException("Error de conexión al consultar $url", e)
        }
    }

    private fun formatDuration(seconds: Int): String {
        if (seconds <= 0) return ""
        val mins = seconds / 60
        val secs = seconds % 60
        return "%d:%02d".format(mins, secs)
    }
}
