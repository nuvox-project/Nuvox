package com.marco.nuvox.data

import com.marco.nuvox.util.PlatformLog
import com.marco.nuvoxtube.YouTubeSearchApi
import com.marco.nuvoxtube.formatDurationSeconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem

data class YouTubePlaylistImport(
    val title: String,
    val songs: List<SearchResult>,
    val paginationIncomplete: Boolean,
    val thumbnail: String = ""
)

object YouTubePlaylistImporter {
    private const val TAG = "NuvoxPlaylistImport"
    private const val DEFAULT_TITLE = "Playlist de YouTube"
    private const val MAX_PAGES = 500
    private const val MAX_TRACKS = 50_000

    suspend fun importPlaylist(
        browseId: String,
        onProgress: ((loadedCount: Int, totalCount: Int?) -> Unit)? = null
    ): YouTubePlaylistImport = importPlaylist(
        browseId,
        loadBrowse = { YTMusicApi.getAlbumOrPlaylistDetails(it, "", throwOnFailure = true, onProgress = onProgress) },
        loadNewPipe = { url -> importWithNewPipe(url, onProgress) }
    )

    internal suspend fun importPlaylist(
        browseId: String,
        loadBrowse: suspend (String) -> AlbumOrPlaylistDetails,
        loadNewPipe: suspend (String) -> YouTubePlaylistImport
    ): YouTubePlaylistImport {
        var browseFailure: Exception? = null
        val details = try {
            loadBrowse(browseId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            browseFailure = e
            PlatformLog.w(TAG, "Falló InnerTube WEB_REMIX al importar la playlist", e)
            null
        }
        if (details != null && details.tracks.isNotEmpty()) {
            return YouTubePlaylistImport(
                title = details.header?.title.orEmpty().ifBlank { DEFAULT_TITLE },
                songs = details.tracks,
                paginationIncomplete = details.paginationIncomplete,
                thumbnail = details.header?.thumbnail.orEmpty()
                    .ifBlank { details.tracks.firstOrNull()?.thumbnail.orEmpty() }
            )
        }

        if (browseFailure == null) {
            PlatformLog.w(TAG, "InnerTube WEB_REMIX no devolvió temas. Probando NewPipe.")
        }
        return try {
            loadNewPipe(canonicalPlaylistUrl(browseId))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            browseFailure?.takeIf { it !== e }?.let(e::addSuppressed)
            throw e
        }
    }

    internal fun canonicalPlaylistUrl(browseId: String): String {
        val id = browseId.removePrefix("VL")
        require(id.matches(Regex("[A-Za-z0-9_-]+"))) { "ID de playlist de YouTube inválido" }
        return "https://www.youtube.com/playlist?list=$id"
    }

    private suspend fun importWithNewPipe(
        url: String,
        onProgress: ((loadedCount: Int, totalCount: Int?) -> Unit)? = null
    ): YouTubePlaylistImport {
        val service = NewPipe.getService(0)
        val info = runInterruptible(Dispatchers.IO) { PlaylistInfo.getInfo(service, url) }
        val title = info.name.orEmpty().ifBlank { DEFAULT_TITLE }
        val cover = info.thumbnails.lastOrNull()?.url.orEmpty()
        val reportedTotal = info.streamCount.takeIf { it > 0L && it <= Int.MAX_VALUE }?.toInt()
        info.errors.firstOrNull()?.let { PlatformLog.w(TAG, "NewPipe reportó un error al leer la playlist", it) }
        val tracks = linkedMapOf<String, SearchResult>()
        val seenPages = mutableSetOf<List<Any?>>()
        var items = info.relatedItems
        var next = info.nextPage
        var page = 0
        while (page < MAX_PAGES) {
            for (item in items) {
                val song = item.toImportSong() ?: continue
                if (song.videoId in tracks) continue
                if (tracks.size == MAX_TRACKS) {
                    onProgress?.invoke(tracks.size, reportedTotal)
                    return YouTubePlaylistImport(title, tracks.values.toList(), true, cover)
                }
                tracks[song.videoId] = song
            }
            onProgress?.invoke(tracks.size, reportedTotal)

            val cursor = next
            if (!Page.isValid(cursor)) {
                check(tracks.isNotEmpty()) { "NewPipe no devolvió temas reproducibles para la playlist." }
                return YouTubePlaylistImport(title, tracks.values.toList(), false, cover)
            }
            val pageKey = listOf(cursor.url, cursor.id, cursor.ids, cursor.body?.toList())
            if (page == MAX_PAGES - 1 || tracks.size == MAX_TRACKS || !seenPages.add(pageKey)) {
                check(tracks.isNotEmpty()) { "NewPipe agotó la paginación sin encontrar temas reproducibles." }
                return YouTubePlaylistImport(title, tracks.values.toList(), true, cover)
            }
            val more = try {
                runInterruptible(Dispatchers.IO) { PlaylistInfo.getMoreItems(service, url, cursor) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (tracks.isEmpty()) throw e
                PlatformLog.w(TAG, "Falló NewPipe al cargar la siguiente página de la playlist", e)
                return YouTubePlaylistImport(title, tracks.values.toList(), true, cover)
            }
            more.errors.firstOrNull()?.let { PlatformLog.w(TAG, "NewPipe reportó un error al leer la página", it) }
            items = more.items
            next = more.nextPage
            page++
        }
        return YouTubePlaylistImport(title, tracks.values.toList(), true, cover)
    }

    private fun StreamInfoItem.toImportSong(): SearchResult? {
        val id = YouTubeSearchApi.extractVideoId(url) ?: return null
        val seconds = duration.coerceIn(0, Int.MAX_VALUE.toLong()).toInt()
        return SearchResult(
            videoId = id,
            title = name.orEmpty(),
            artist = uploaderName.orEmpty(),
            duration = seconds,
            thumbnail = thumbnails.lastOrNull()?.url.orEmpty(),
            views = "",
            durationText = formatDurationSeconds(seconds),
            publishedTime = ""
        )
    }
}
