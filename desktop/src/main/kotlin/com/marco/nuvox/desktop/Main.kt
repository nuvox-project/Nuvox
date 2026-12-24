package com.marco.nuvox.desktop

import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.res.loadImageBitmap
import androidx.compose.ui.res.useResource
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import com.marco.nuvox.player.SmartPlaylistsProvider
import com.marco.nuvox.player.SimilarSongsEngine
import com.marco.nuvox.player.AudioQualityInfo
import com.marco.nuvox.player.HiFiAudioResolver
import com.marco.nuvox.player.HiFiMirrorProbeResult
import com.marco.nuvox.player.HiFiTrackRequest
import com.marco.nuvox.data.AudioContainerFormat
import com.marco.nuvox.data.AudioContainerInspector
import com.marco.nuvox.data.PlayStatsStore
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.ContextMenuArea
import androidx.compose.foundation.ContextMenuItem
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Podcasts
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.AlertDialog
import com.marco.nuvox.data.ImportTrack
import com.marco.nuvox.data.MediaImportPreview
import com.marco.nuvox.data.MediaLinkImporter
import com.marco.nuvox.data.SpotifyPlaylistImporter
import com.marco.nuvox.data.UpdatePlatform
import com.marco.nuvox.ui.PlaylistImportDialog
import com.marco.nuvox.ui.StartupUpdateNotice
import com.marco.nuvox.ui.WelcomeCoverScreen
import com.marco.nuvox.ui.nuvoxDesktopWelcomeConfig
import com.marco.nuvox.ui.shouldShowWelcomeCover
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.produceState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.PlatformTextInputInterceptor
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.Tray
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import androidx.compose.ui.awt.ComposeWindow
import com.marco.nuvox.data.AlbumsStore
import com.marco.nuvox.data.DownloadStatus
import com.marco.nuvox.data.DownloadedSong
import com.marco.nuvox.data.DownloadsStore
import com.marco.nuvox.data.EpisodeProgress
import com.marco.nuvox.data.EpisodeProgressStore
import com.marco.nuvox.data.FavoriteSong
import com.marco.nuvox.data.FavoritesStore
import com.marco.nuvox.data.FollowedPodcast
import com.marco.nuvox.data.HomeSection
import com.marco.nuvox.data.MoodGenreCategory
import com.marco.nuvox.data.OkHttpDownloaderImpl
import com.marco.nuvox.data.Playlist
import com.marco.nuvox.data.PlaylistsStore
import com.marco.nuvox.data.PodcastChannelDetails
import com.marco.nuvox.data.PodcastDiscovery
import com.marco.nuvox.data.PodcastEpisode
import com.marco.nuvox.data.PodcastIdeaSection
import com.marco.nuvox.data.PodcastResult
import com.marco.nuvox.data.PodcastsStore
import com.marco.nuvox.data.RecentSong
import com.marco.nuvox.data.RecentsStore
import com.marco.nuvox.data.SavedAlbum
import com.marco.nuvox.data.SearchDiscoveryCatalog
import com.marco.nuvox.data.SearchHistoryStore
import com.marco.nuvox.data.SessionStorage
import com.marco.nuvox.data.YTMusicApi
import com.marco.nuvox.data.toFavoriteSong
import com.marco.nuvox.data.toSearchResult
import com.marco.nuvox.data.SearchResult
import com.marco.nuvox.data.SongAlbumInfo
import java.awt.Desktop
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import javax.swing.JFileChooser
import javax.swing.SwingUtilities
import javax.swing.filechooser.FileNameExtensionFilter
import java.awt.datatransfer.StringSelection
import com.marco.nuvox.player.LyricLine
import com.marco.nuvox.player.LyricsRepository
import com.marco.nuvox.player.LyricsResult
import com.marco.nuvox.player.LyricsDisplayMode
import com.marco.nuvox.player.LyricsTranslationResult
import com.marco.nuvox.player.TranslatedLyrics
import com.marco.nuvox.player.sourceLabel
import com.marco.nuvox.player.syncGranularity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jetbrains.skia.Image as SkiaImage
import org.json.JSONArray
import org.json.JSONObject
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import androidx.compose.material.icons.filled.Settings
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

internal val Bg @Composable get() = MaterialTheme.colorScheme.surface
internal val RailBg @Composable get() = MaterialTheme.colorScheme.surfaceContainerLow
internal val CardBg @Composable get() = MaterialTheme.colorScheme.surfaceContainer
internal val Green @Composable get() = MaterialTheme.colorScheme.primary
internal val Muted @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
internal val ErrorRed = Color(0xFFFF6B6B)
// Texto principal: blanco. Se fija como color por defecto de TODA la app (ver NuvoxTheme).
internal val TextMain @Composable get() = MaterialTheme.colorScheme.onSurface
private val zoomInKeys = setOf(Key.Equals, Key.Plus, Key.NumPadAdd)
private val zoomOutKeys = setOf(Key.Minus, Key.NumPadSubtract)
private val zoomResetKeys = setOf(Key.Zero, Key.NumPad0)

// Carpeta de datos de Nuvox en la PC (%APPDATA%\Nuvox\datastore).
internal val dataDir: File by lazy {
    val appData = System.getenv("APPDATA") ?: System.getProperty("user.home")
    File(appData, "Nuvox/datastore").apply { mkdirs() }
}

// Guarda la sesión (cookie, foto) en %APPDATA%\Nuvox\session.json, cifrada con
// DPAPI (Windows). En Android esto lo hace SharedPreferences; en PC hay que
// decírselo a YTMusicApi.
//
// Los archivos viejos en texto plano se migran solos: al leerlos se detecta que
// no tienen la cabecera DPAPI, se cargan y se reescriben cifrados.
private class FileSessionStorage(private val file: File) : SessionStorage {
    private val data = HashMap<String, String>()

    init {
        load()
    }

    private fun load() {
        val raw = runCatching { if (file.exists()) file.readBytes() else null }
            .getOrNull() ?: return

        val encrypted = raw.hasSessionMagic()
        val jsonBytes = if (encrypted) {
            SessionCrypto.unprotect(raw.copyOfRange(SessionCrypto.MAGIC.size, raw.size))
        } else {
            // Formato viejo: JSON en claro. Se acepta para migrar, nunca para escribir.
            raw
        } ?: return

        val parsed = runCatching {
            val o = JSONObject(String(jsonBytes, Charsets.UTF_8))
            val loaded = HashMap<String, String>()
            for (k in o.keys()) loaded[k] = o.getString(k)
            loaded
        }.getOrNull() ?: return

        data.clear()
        data.putAll(parsed)

        // Migración transparente: reescribir el archivo en claro como DPAPI.
        if (!encrypted && data.isNotEmpty()) save()
    }

    @Synchronized
    override fun getString(key: String): String? = data[key]

    @Synchronized
    override fun putString(key: String, value: String) {
        data[key] = value
        save()
    }

    @Synchronized
    override fun remove(key: String) {
        data.remove(key)
        save()
    }

    private fun save() {
        val tmp = File(file.parentFile, file.name + ".tmp")
        try {
            file.parentFile?.mkdirs()
            val json = JSONObject(data).toString().toByteArray(Charsets.UTF_8)
            val encrypted = SessionCrypto.protect(json)
            if (encrypted == null) {
                // Fail-closed: si DPAPI falla NO se guardan cookies en texto plano.
                // La sesión sigue viva en memoria, pero no se persiste.
                System.err.println(
                    "Nuvox: no se pudo cifrar session.json con DPAPI; no se guardó la sesión."
                )
                return
            }
            tmp.writeBytes(SessionCrypto.MAGIC + encrypted)
            runCatching {
                Files.move(
                    tmp.toPath(),
                    file.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE
                )
            }.onFailure {
                // Algunos filesystems no soportan ATOMIC_MOVE: reemplazo simple.
                Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        } catch (e: Exception) {
            System.err.println("Nuvox: no se pudo guardar session.json: ${e.message}")
            runCatching { tmp.delete() }
        }
    }
}

private val sessionStore: SessionStorage by lazy { FileSessionStorage(File(dataDir.parentFile, "session.json")) }

internal data class Song(
    val videoId: String,
    val title: String,
    val artist: String,
    val thumbnail: String,
    val durationSec: Int,
    // Cómo convertirla en favorita. Null si no se puede (p. ej. canciones tocadas desde Inicio).
    val toFav: (() -> FavoriteSong)? = null,
    // Si es un episodio de podcast, permite guardar/reanudar progreso y agregarlo a "Más tarde".
    val isPodcastEpisode: Boolean = false,
    val podcastBrowseId: String? = null,
    val description: String? = null,
    val publishedText: String? = null,
    val durationText: String? = null,
    val isLive: Boolean = false
) {
    val isLiveStream: Boolean
        get() = isLive || durationText.orEmpty().trim().let { text ->
            text.equals("EN VIVO", ignoreCase = true) ||
                text.equals("EN DIRECTO", ignoreCase = true) ||
                text.equals("LIVE", ignoreCase = true)
        }
}

private fun com.marco.nuvoxtube.TubeVideo.asDesktopSong(podcast: Boolean = false) = Song(
    id, title, channel, if (thumbnail.isNotBlank()) thumbnail else "", durationSeconds,
    toFav = { FavoriteSong(id, title, channel, thumbnail, System.currentTimeMillis()) },
    isPodcastEpisode = podcast && !isLiveStream,
    durationText = durationText.ifBlank { null },
    isLive = isLiveStream
)

private fun Song.asTubeVideo() = com.marco.nuvoxtube.TubeVideo(
    id = videoId, title = title, channel = artist, thumbnail = thumbnail,
    durationSeconds = durationSec, durationText = durationText.orEmpty(),
    published = publishedText.orEmpty(), description = description.orEmpty(),
    isLive = isLiveStream
)

internal fun Song.asSearchResult() = SearchResult(
    videoId, title, artist, durationSec, thumbnail, "", durationText.orEmpty(), publishedText.orEmpty()
)

internal enum class Loop { OFF, ALL, ONE }

// De dónde viene lo que está sonando: sirve para mostrarlo y para volver a esa pantalla.
internal data class PlaySource(
    val label: String,
    val section: Int? = null,   // 1 = Buscar, 2 = Biblioteca
    val route: Route? = null    // álbum / playlist / artista / podcast
)

internal fun RecentSong.toSong() = Song(
    videoId, title, artist, thumbnail, 0,
    toFav = { FavoriteSong(videoId, title, artist, thumbnail, System.currentTimeMillis()) }
)

// Para escrituras que no se tienen que cancelar cuando se cierra un diálogo o una pantalla.
internal val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

private fun FavoriteSong.toSong(): Song = Song(videoId, title, artist, thumbnail, 0, toFav = { this })

private fun DownloadedSong.toSong() = Song(
    videoId, title, artist, thumbnail, 0,
    toFav = { FavoriteSong(videoId, title, artist, thumbnail, System.currentTimeMillis()) }
)

/** Parsea duraciones como "1:23:45", "45:10", "52 min", "1 h 15 min" a segundos. */
private fun parseDurationTextSec(raw: String?): Int {
    if (raw.isNullOrBlank()) return 0
    val clean = raw.trim().lowercase()
    if (clean.contains(":")) {
        val parts = clean.split(":").mapNotNull { it.trim().toIntOrNull() }
        return when (parts.size) {
            3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
            2 -> parts[0] * 60 + parts[1]
            else -> 0
        }
    }
    var totalSec = 0
    Regex("""(\d+)\s*h""").find(clean)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { totalSec += it * 3600 }
    Regex("""(\d+)\s*min""").find(clean)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { totalSec += it * 60 }
    Regex("""(\d+)\s*s""").find(clean)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { totalSec += it }
    return totalSec
}

private fun PodcastEpisode.toSong(podcastName: String, channelId: String?, fallbackThumb: String): Song {
    val thumb = thumbnail.ifBlank { fallbackThumb }
    val sec = parseDurationTextSec(durationText)
    return Song(
        videoId = videoId,
        title = title,
        artist = podcastName,
        thumbnail = thumb,
        durationSec = sec,
        toFav = { FavoriteSong(videoId, title, podcastName, thumb, System.currentTimeMillis()) },
        isPodcastEpisode = true,
        podcastBrowseId = channelId,
        description = description,
        publishedText = publishedText,
        durationText = durationText
    )
}

// Búsqueda pedida desde el buscador global de arriba: SearchScreen la ejecuta al abrirse.
internal data class PendingSearch(val query: String, val id: Int)

// Texto y estado del desplegable del buscador global (vive en App para poder dibujarlo encima de todo).
internal class GlobalSearchState {
    var text by mutableStateOf("")
    var listOpen by mutableStateOf(false)
}

private data class Access(val title: String, val subtitle: String, val icon: ImageVector, val onClick: () -> Unit)

internal data class CardUi(
    val id: String,
    val title: String,
    val subtitle: String,
    val thumbnail: String,
    val wide: Boolean,
    val type: String,
    val moodCategory: MoodGenreCategory?
)

internal data class SectionUi(val title: String, val cards: List<CardUi>)

internal fun HomeSection.toUi() = SectionUi(
    title,
    items.map { CardUi(it.id, it.title, it.subtitle, it.thumbnail, it.isWideThumbnail, it.type.toString(), it.moodCategory) }
)

// Pantallas de detalle que se apilan sobre la sección actual.
internal sealed interface Route {
    data class Album(
        val browseId: String,
        val title: String,
        val subtitle: String,
        val thumbnail: String,
        val artist: String
    ) : Route

    data class Artist(val name: String) : Route
    data object MoodsHome : Route
    data class Mood(val category: MoodGenreCategory) : Route
    data class Chart(val title: String, val browseId: String, val params: String?) : Route
    data object History : Route
    data class MyPlaylist(val id: String) : Route
    data object Downloads : Route
    // "Mostrar todo" de una sección de Inicio / Explorar.
    data class Section(val title: String, val cards: List<CardUi>) : Route
    // Lote B: Podcasts y Episodios para más tarde
    data class Podcast(
        val browseId: String,
        val title: String = "",
        val subtitle: String = "",
        val thumbnail: String = ""
    ) : Route
    data object PodcastsExplore : Route
    data object PodcastRanking : Route
    data object PodcastNew : Route
    data class PodcastCategory(val title: String, val query: String, val colorArgb: Long) : Route
    data object AudiobooksExplore : Route
    data class AudiobookCategory(val category: SearchDiscoveryCatalog.AudiobookCategorySpec) : Route
    data object LiveSessions : Route
    data object LaterEpisodes : Route
    // Lote C: "Tus Me gusta" de YouTube Music (cuenta conectada)
    data object YtLikedSongs : Route
}

// ───────────────────────────── Episodios para más tarde (persistencia en disco) ─────────────────────────────

internal data class LaterEpisodeItem(
    val videoId: String,
    val title: String,
    val podcastName: String,
    val podcastBrowseId: String?,
    val thumbnail: String,
    val description: String?,
    val durationText: String?,
    val publishedText: String?,
    val addedAt: Long
) {
    fun toSong(): Song = Song(
        videoId = videoId,
        title = title,
        artist = podcastName,
        thumbnail = thumbnail,
        durationSec = parseDurationTextSec(durationText),
        toFav = { FavoriteSong(videoId, title, podcastName, thumbnail, System.currentTimeMillis()) },
        isPodcastEpisode = true,
        podcastBrowseId = podcastBrowseId,
        description = description,
        publishedText = publishedText,
        durationText = durationText
    )
}

private object LaterEpisodesStore {
    private val file: File by lazy { File(dataDir.parentFile, "later_episodes.json") }
    private val lock = Any()
    private val _items = MutableStateFlow<List<LaterEpisodeItem>>(emptyList())
    private var loaded = false

    private fun ensureLoaded() = synchronized(lock) {
        if (loaded) return@synchronized
        loaded = true
        if (!file.exists()) return@synchronized
        try {
            val arr = JSONArray(file.readText())
            val list = mutableListOf<LaterEpisodeItem>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val vid = o.optString("videoId").takeIf { it.isNotBlank() } ?: continue
                list.add(
                    LaterEpisodeItem(
                        videoId = vid,
                        title = o.optString("title", "Episodio"),
                        podcastName = o.optString("podcastName", "Podcast"),
                        podcastBrowseId = o.optString("podcastBrowseId").takeIf { it.isNotBlank() },
                        thumbnail = o.optString("thumbnail", ""),
                        description = o.optString("description").takeIf { it.isNotBlank() },
                        durationText = o.optString("durationText").takeIf { it.isNotBlank() },
                        publishedText = o.optString("publishedText").takeIf { it.isNotBlank() },
                        addedAt = o.optLong("addedAt", 0L)
                    )
                )
            }
            _items.value = list
        } catch (e: Exception) {
            _items.value = emptyList()
        }
    }

    private fun persist(list: List<LaterEpisodeItem>) {
        try {
            file.parentFile?.mkdirs()
            val arr = JSONArray()
            list.forEach { item ->
                arr.put(
                    JSONObject().apply {
                        put("videoId", item.videoId)
                        put("title", item.title)
                        put("podcastName", item.podcastName)
                        item.podcastBrowseId?.let { put("podcastBrowseId", it) }
                        put("thumbnail", item.thumbnail)
                        item.description?.let { put("description", it) }
                        item.durationText?.let { put("durationText", it) }
                        item.publishedText?.let { put("publishedText", it) }
                        put("addedAt", item.addedAt)
                    }
                )
            }
            file.writeText(arr.toString())
        } catch (e: Exception) {
        }
    }

    fun flow(): StateFlow<List<LaterEpisodeItem>> {
        ensureLoaded()
        return _items.asStateFlow()
    }

    fun toggle(item: LaterEpisodeItem): Boolean = synchronized(lock) {
        ensureLoaded()
        val current = _items.value
        val exists = current.any { it.videoId == item.videoId }
        val updated = if (exists) {
            current.filterNot { it.videoId == item.videoId }
        } else {
            listOf(item) + current
        }
        _items.value = updated
        persist(updated)
        !exists
    }

    fun remove(videoId: String) = synchronized(lock) {
        ensureLoaded()
        val updated = _items.value.filterNot { it.videoId == videoId }
        _items.value = updated
        persist(updated)
    }

    fun clearAll() = synchronized(lock) {
        ensureLoaded()
        _items.value = emptyList()
        persist(emptyList())
    }
}

// ───────────────────────────── Controlador de Podcasts y Episodios ─────────────────────────────

internal data class LatestPodcastEpisodeItem(
    val podcastBrowseId: String,
    val podcastTitle: String,
    val podcastThumbnail: String,
    val episode: PodcastEpisode
)

internal class PodcastsController(private val scope: CoroutineScope) {
    var followed by mutableStateOf<List<FollowedPodcast>>(emptyList())
        private set
    var followedIds by mutableStateOf<Set<String>>(emptySet())
        private set
    var progressMap by mutableStateOf<Map<String, EpisodeProgress>>(emptyMap())
        private set
    var laterEpisodes by mutableStateOf<List<LaterEpisodeItem>>(emptyList())
        private set
    var laterIds by mutableStateOf<Set<String>>(emptySet())
        private set

    // Cache en memoria de los últimos episodios de los podcasts seguidos
    var latestEpisodes by mutableStateOf<List<LatestPodcastEpisodeItem>>(emptyList())
        private set
    var loadingLatest by mutableStateOf(false)
        private set

    init {
        scope.launch {
            try {
                PodcastsStore.getFollowedPodcasts(dataDir).collect { list ->
                    val prevIds = followedIds
                    followed = list.sortedByDescending { it.followedAt }
                    followedIds = followed.map { it.browseId }.toSet()
                    if (followedIds != prevIds) {
                        refreshLatestEpisodes()
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
            }
        }
        scope.launch {
            try {
                EpisodeProgressStore.progressFlow(dataDir).collect { map ->
                    progressMap = map
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
            }
        }
        scope.launch {
            try {
                LaterEpisodesStore.flow().collect { list ->
                    laterEpisodes = list
                    laterIds = list.map { it.videoId }.toSet()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
            }
        }
    }

    fun isFollowing(browseId: String): Boolean = browseId in followedIds

    fun toggleFollow(browseId: String, title: String, subtitle: String, thumbnail: String) {
        appScope.launch {
            try {
                PodcastsStore.toggleFollow(
                    dataDir,
                    FollowedPodcast(
                        browseId = browseId,
                        title = title,
                        subtitle = subtitle,
                        thumbnail = thumbnail,
                        followedAt = System.currentTimeMillis()
                    )
                )
            } catch (e: Exception) {
            }
        }
    }

    fun updateThumbnail(browseId: String, thumbnail: String) {
        if (thumbnail.isBlank()) return
        appScope.launch {
            try {
                PodcastsStore.updateThumbnail(dataDir, browseId, thumbnail)
            } catch (e: Exception) {
            }
        }
    }

    fun registerEpisodes(videoIds: Collection<String>) {
        if (videoIds.isEmpty()) return
        appScope.launch {
            try {
                EpisodeProgressStore.registerPodcastEpisodes(dataDir, videoIds)
            } catch (e: Exception) {
            }
        }
    }

    fun progressOf(videoId: String): EpisodeProgress? = progressMap[videoId]

    fun markFinished(videoId: String) {
        appScope.launch {
            try {
                EpisodeProgressStore.markFinished(dataDir, videoId)
            } catch (e: Exception) {
            }
        }
    }

    fun isLater(videoId: String): Boolean = videoId in laterIds

    fun toggleLater(song: Song) {
        appScope.launch {
            LaterEpisodesStore.toggle(
                LaterEpisodeItem(
                    videoId = song.videoId,
                    title = song.title,
                    podcastName = song.artist,
                    podcastBrowseId = song.podcastBrowseId,
                    thumbnail = song.thumbnail,
                    description = song.description,
                    durationText = song.durationText,
                    publishedText = song.publishedText,
                    addedAt = System.currentTimeMillis()
                )
            )
        }
    }

    fun removeLater(videoId: String) {
        appScope.launch { LaterEpisodesStore.remove(videoId) }
    }

    fun clearAllLater() {
        appScope.launch { LaterEpisodesStore.clearAll() }
    }

    fun refreshLatestEpisodes() {
        val currentFollowed = followed
        if (currentFollowed.isEmpty()) {
            latestEpisodes = emptyList()
            return
        }
        scope.launch {
            loadingLatest = true
            try {
                val fetched = withContext(Dispatchers.IO) {
                    currentFollowed.take(12).map { pod ->
                        async {
                            try {
                                val details = YTMusicApi.getPodcastChannelDetails(pod.browseId)
                                val thumb = details?.thumbnail?.ifBlank { pod.thumbnail } ?: pod.thumbnail
                                if (thumb.isNotBlank() && thumb != pod.thumbnail) {
                                    PodcastsStore.updateThumbnail(dataDir, pod.browseId, thumb)
                                }
                                val eps = details?.episodes.orEmpty().take(5)
                                EpisodeProgressStore.registerPodcastEpisodes(dataDir, eps.map { it.videoId })
                                eps.map { ep ->
                                    LatestPodcastEpisodeItem(
                                        podcastBrowseId = pod.browseId,
                                        podcastTitle = details?.name?.ifBlank { pod.title } ?: pod.title,
                                        podcastThumbnail = thumb,
                                        episode = ep
                                    )
                                }
                            } catch (e: Exception) {
                                emptyList()
                            }
                        }
                    }.awaitAll().flatten()
                }
                latestEpisodes = fetched
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
            } finally {
                loadingLatest = false
            }
        }
    }
}

internal val LocalPodcasts = compositionLocalOf<PodcastsController?> { null }

// ───────────────────────────── Helper de Playlists (renombrar / reordenar / guardar cola) ─────────────────────────────

private fun renamePlaylistInStore(playlistId: String, newName: String) {
    val clean = newName.trim()
    if (clean.isEmpty()) return
    appScope.launch {
        try {
            PlaylistsStore.renamePlaylist(dataDir, playlistId, clean)
        } catch (e: Exception) {
        }
    }
}

private fun movePlaylistInStore(playlistId: String, delta: Int) {
    appScope.launch {
        try {
            PlaylistsStore.movePlaylist(dataDir, playlistId, delta)
        } catch (e: Exception) {
        }
    }
}

private fun saveSongsAsNewPlaylist(name: String, songs: List<Song>) {
    val clean = name.trim()
    if (clean.isEmpty() || songs.isEmpty()) return
    appScope.launch {
        try {
            val favSongs = songs.distinctBy { it.videoId }.map { s ->
                s.toFav?.invoke()
                    ?: FavoriteSong(s.videoId, s.title, s.artist, s.thumbnail, System.currentTimeMillis())
            }
            val newPl = Playlist(
                id = java.util.UUID.randomUUID().toString(),
                name = clean,
                songs = favSongs,
                createdAt = System.currentTimeMillis()
            )
            PlaylistsStore.restorePlaylists(dataDir, listOf(newPl))
        } catch (e: Exception) {
        }
    }
}

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
fun main() {
    if (System.getProperty("sun.java2d.d3d") == null) {
        System.setProperty("sun.java2d.d3d", "false")
    }
    val resetResult = completePendingDesktopReset(dataDir.parentFile.toPath(), desktopLyricsCacheDirectory().toPath())
    recordDesktopDiagnostic("Inicio de Nuvox Desktop")
    SearchDiscoveryCatalog.audiobookDiagnosticLogger = { message ->
        recordDesktopDiagnostic(message)
    }
    PlayStatsStore.init(File(dataDir.parentFile, "play_stats.json"))
    // Sin esto, YTMusicApi no sabe dónde guardar la sesión en PC y el login falla.
    YTMusicApi.sessionStorageFactory = { sessionStore }

    // Igual que MainActivity.onCreate.
    if (NewPipe.getDownloader() == null) {
        NewPipe.init(
            OkHttpDownloaderImpl(OkHttpClient(), youtubeAcceptLanguage = "es-AR,es;q=0.9"),
            Localization("es"),
            ContentCountry("AR")
        )
    }

    application {
        val scope = rememberCoroutineScope()
        val downloads = remember { DownloadsController(scope) }
        val podcasts = remember { PodcastsController(scope) }
        val player = remember {
            PlayerController(scope).also { p ->
                p.localPathOf = { id -> downloads.localPathOf(id) }
                if (DesktopLayoutPreferences.restoreSession) p.restoreQueue()
            }
        }
        val favs = remember { FavoritesController(scope) }
        val account = remember { AccountController(scope) }
        val paletteFile = remember { File(dataDir.parentFile, "desktop_theme.txt") }
        var palette by remember { mutableStateOf(readDesktopPalette(paletteFile)) }
        var paletteError by remember { mutableStateOf(false) }
        val logoFile = remember { File(dataDir.parentFile, "desktop_logo.txt") }
        var logo by remember { mutableStateOf(readDesktopLogo(logoFile)) }
        var logoError by remember { mutableStateOf(false) }
        var partyMode by remember { mutableStateOf(false) }
        var tubeFullscreen by remember { mutableStateOf(false) }
        // Sube cada vez que se aprieta Ctrl+Espacio: el buscador global lo escucha y toma el foco.
        var focusSearchTick by remember { mutableStateOf(0) }
        var navigationShortcut by remember { mutableStateOf<DesktopShortcut?>(null) }
        var editingText by remember { mutableStateOf(false) }
        val textInput = remember {
            PlatformTextInputInterceptor { request, next ->
                editingText = true
                try {
                    next.startInputMethod(request)
                } finally {
                    editingText = false
                }
            }
        }
        val savedBounds = remember { restoredDesktopBounds() }
        val mainWindowState = rememberWindowState(
            size = savedBounds?.let { DpSize(it.width.dp, it.height.dp) } ?: DpSize(1360.dp, 860.dp),
            position = savedBounds?.let { WindowPosition(it.x.dp, it.y.dp) } ?: WindowPosition.PlatformDefault
        )
        var mainWindow by remember { mutableStateOf<ComposeWindow?>(null) }
        var preFullscreenSnapshot by remember { mutableStateOf<DesktopWindowGeometrySnapshot?>(null) }
        var lastNormalFloatingBounds by remember {
            mutableStateOf(savedBounds?.let { java.awt.Rectangle(it.x, it.y, it.width, it.height) })
        }
        fun setTubeFullscreen(enabled: Boolean) {
            if (tubeFullscreen == enabled) return
            if (enabled) {
                val win = mainWindow
                val currentPlacement = mainWindowState.placement
                val liveBounds = win?.bounds?.takeIf { it.width > 0 && it.height > 0 }?.let { java.awt.Rectangle(it) }
                if (currentPlacement == WindowPlacement.Floating && liveBounds != null) {
                    lastNormalFloatingBounds = liveBounds
                }
                val savedPos = if (currentPlacement == WindowPlacement.Floating && liveBounds != null) {
                    WindowPosition.Absolute(liveBounds.x.dp, liveBounds.y.dp)
                } else {
                    mainWindowState.position
                }
                val savedSize = if (currentPlacement == WindowPlacement.Floating && liveBounds != null) {
                    DpSize(liveBounds.width.dp, liveBounds.height.dp)
                } else {
                    mainWindowState.size
                }
                preFullscreenSnapshot = DesktopWindowGeometrySnapshot(
                    placement = resolveDesktopWindowPlacement(
                        current = currentPlacement,
                        partyMode = false,
                        tubeFullscreen = false,
                        restoredPlacement = if (currentPlacement == WindowPlacement.Maximized) {
                            WindowPlacement.Maximized
                        } else {
                            WindowPlacement.Floating
                        }
                    ),
                    position = savedPos,
                    size = savedSize,
                    awtBounds = if (currentPlacement == WindowPlacement.Floating) liveBounds else lastNormalFloatingBounds,
                    floatingFallbackBounds = lastNormalFloatingBounds
                )
                tubeFullscreen = true
                if (!mainWindowState.isMinimized) {
                    enterBorderlessFullscreen(win, mainWindowState)
                }
            } else {
                val snapshot = preFullscreenSnapshot
                preFullscreenSnapshot = null
                tubeFullscreen = false
                if (!mainWindowState.isMinimized) {
                    exitBorderlessFullscreen(mainWindow, mainWindowState, snapshot)
                }
            }
        }
        LaunchedEffect(partyMode, tubeFullscreen, mainWindowState.isMinimized) {
            if (mainWindowState.isMinimized) return@LaunchedEffect
            if (tubeFullscreen) {
                enterBorderlessFullscreen(mainWindow, mainWindowState)
            } else if (!partyMode && mainWindowState.placement == WindowPlacement.Fullscreen) {
                mainWindowState.placement = WindowPlacement.Floating
                revalidateDesktopWindow(mainWindow)
            }
        }
        LaunchedEffect(mainWindowState, DesktopLayoutPreferences.rememberWindow) {
            snapshotFlow { Triple(mainWindowState.position, mainWindowState.size, mainWindowState.placement) }
                .collectLatest { (position, size, placement) ->
                    delay(350)
                    if (!tubeFullscreen && !partyMode && placement == WindowPlacement.Floating && position is WindowPosition.Absolute) {
                        val x = position.x.value.toInt()
                        val y = position.y.value.toInt()
                        val w = size.width.value.toInt()
                        val h = size.height.value.toInt()
                        if (w > 0 && h > 0) {
                            lastNormalFloatingBounds = java.awt.Rectangle(x, y, w, h)
                            if (DesktopLayoutPreferences.rememberWindow) {
                                DesktopLayoutPreferences.windowBounds = listOf(x, y, w, h).joinToString(",")
                            }
                        }
                    }
                }
        }
        var miniManual by remember { mutableStateOf(false) }
        var miniDismissed by remember(mainWindowState.isMinimized) { mutableStateOf(false) }
        val tubeMini = account.tubeState.miniPlayback
        val miniVisible = shouldShowDesktopMiniPlayer(
            manual = miniManual,
            minimized = mainWindowState.isMinimized,
            enabled = DesktopPreferences.miniPlayerOnMinimize,
            dismissed = miniDismissed,
            hasMusic = player.current != null,
            hasTubeVideo = tubeMini != null
        )
        fun dismissMini() {
            miniManual = false
            miniDismissed = true
        }
        fun handleShortcut(
            event: androidx.compose.ui.input.key.KeyEvent,
            editing: Boolean,
            playback: Boolean? = null,
            miniTube: TubeMiniPlayback? = null
        ): Boolean {
            if (event.type != KeyEventType.KeyDown) return false
            val chord = event.desktopChord() ?: return false
            val action = DesktopLayoutPreferences.shortcuts.actionFor(chord, editing) ?: return false
            if (playback != null && action.playback != playback) return false
            when (action) {
                DesktopShortcut.PLAY -> if (miniTube != null) miniTube.playback.toggle?.invoke() else player.togglePlay()
                DesktopShortcut.NEXT -> if (miniTube != null) miniTube.next?.invoke() else player.next()
                DesktopShortcut.PREVIOUS -> if (miniTube != null) miniTube.previous?.invoke() else player.previous()
                DesktopShortcut.VOLUME_UP -> player.setVolumeLevel((player.volume + 5).coerceAtMost(100f))
                DesktopShortcut.VOLUME_DOWN -> player.setVolumeLevel((player.volume - 5).coerceAtLeast(0f))
                DesktopShortcut.MUTE -> player.toggleMute()
                DesktopShortcut.MINI -> if (miniVisible) dismissMini() else miniManual = true
                else -> {
                    if (tubeFullscreen) setTubeFullscreen(false)
                    partyMode = false
                    mainWindowState.isMinimized = false
                    mainWindow?.toFront()
                    mainWindow?.requestFocus()
                    if (action == DesktopShortcut.SEARCH) focusSearchTick++ else navigationShortcut = action
                }
            }
            return true
        }
        val closeApp = {
            player.release()
            recordDesktopDiagnostic("Cierre de Nuvox Desktop")
            exitApplication()
        }
        LaunchedEffect(player, DesktopLayoutPreferences.normalizeVolume) {
            player.applyAudioFilters(immediate = true)
        }
        LaunchedEffect(DesktopLayoutPreferences.imageCacheMiB) {
            updateDesktopImageCacheLimit(DesktopLayoutPreferences.imageCacheMiB)
        }
        val icon = BitmapPainter(useResource(logo.resource, ::loadImageBitmap))
        val hiddenInTray = DesktopLayoutPreferences.minimizeToTray && java.awt.SystemTray.isSupported() &&
            mainWindowState.isMinimized
        if (hiddenInTray) {
            val restore = { mainWindowState.isMinimized = false }
            Tray(icon, tooltip = "Nuvox", onAction = { restore() }) {
                Item("Restaurar Nuvox", onClick = restore)
                Item("Salir de Nuvox", onClick = closeApp)
            }
        }

        Window(
            onCloseRequest = closeApp,
            undecorated = true,
            resizable = !tubeFullscreen,
            title = "Nuvox",
            icon = icon,
            state = mainWindowState,
            visible = !hiddenInTray,
            onPreviewKeyEvent = { ev ->
                when {
                    partyMode && ev.type == KeyEventType.KeyDown && ev.key == Key.Escape -> {
                        partyMode = false
                        true
                    }
                    tubeFullscreen && ev.type == KeyEventType.KeyDown && ev.key == Key.Escape -> {
                        setTubeFullscreen(false)
                        true
                    }
                    ev.type == KeyEventType.KeyDown && ev.isCtrlPressed &&
                        (ev.key in zoomInKeys || ev.key in zoomOutKeys || ev.key in zoomResetKeys) -> {
                        DesktopLayoutPreferences.uiScale = when (ev.key) {
                            in zoomInKeys -> (DesktopLayoutPreferences.uiScale + 5).coerceAtMost(150)
                            in zoomOutKeys -> (DesktopLayoutPreferences.uiScale - 5).coerceAtLeast(75)
                            else -> 100
                        }
                        true
                    }
                    else -> handleShortcut(ev, editingText, playback = false)
                }
            },
            onKeyEvent = { handleShortcut(it, editingText, playback = true) }
        ) {
            DisposableEffect(window) {
                window.minimumSize = java.awt.Dimension(560, 420)
                configureUndecoratedDesktopWindow(window)
                mainWindow = window
                onDispose { mainWindow = null }
            }
            NuvoxTheme(palette) {
                DesktopWindowFrame(
                    windowState = mainWindowState,
                    showTitleBar = !partyMode && !tubeFullscreen,
                    onClose = closeApp
                ) {
                    val density = LocalDensity.current
                    CompositionLocalProvider(
                        LocalDensity provides Density(density.density * (DesktopLayoutPreferences.uiScale / 100f), density.fontScale),
                        LocalDownloads provides downloads,
                        LocalPodcasts provides podcasts
                    ) {
                        InterceptPlatformTextInput(textInput) { App(
                            owner = window,
                            player = player,
                            favs = favs,
                            account = account,
                            selectedPalette = palette,
                            paletteError = paletteError,
                            selectedLogo = logo,
                            logoError = logoError,
                            onPalette = { selected ->
                                paletteError = !saveDesktopPalette(paletteFile, selected)
                                if (!paletteError) palette = selected
                            },
                            onLogo = { selected ->
                                logoError = !saveDesktopLogo(logoFile, selected)
                                if (!logoError) logo = selected
                            },
                            partyMode = partyMode,
                            onPartyMode = { enabled ->
                                if (enabled && tubeFullscreen) setTubeFullscreen(false)
                                partyMode = enabled
                            },
                            isFullscreen = tubeFullscreen || mainWindowState.placement == WindowPlacement.Fullscreen,
                            onToggleFullscreen = {
                                mainWindowState.placement = togglePartyWindowPlacement(mainWindowState.placement)
                            },
                            tubeFullscreen = tubeFullscreen,
                            onTubeFullscreen = ::setTubeFullscreen,
                            onToggleMiniPlayer = { if (miniVisible) dismissMini() else miniManual = true },
                            focusSearchTick = focusSearchTick,
                            navigationShortcut = navigationShortcut,
                            onShortcutHandled = { navigationShortcut = null },
                            resetResult = resetResult,
                            onFactoryReset = { includeDownloads, files ->
                                try {
                                    reopenForDesktopReset(dataDir.parentFile.toPath(), includeDownloads, files)
                                    closeApp()
                                    null
                                } catch (_: java.io.IOException) {
                                    "No se pudo volver a abrir Nuvox. Tus datos siguen en su lugar."
                                }
                            },
                        ) }
                    }
                }
            }
        }
        mainWindow?.let { owner ->
            DesktopMiniPlayerWindow(owner, mainWindowState, miniVisible, ::dismissMini,
                onKeyEvent = { handleShortcut(it, false, miniTube = tubeMini) }) { restore, dismiss ->
                NuvoxTheme(palette) {
                    val song = player.current
                    val length = player.lengthMs.takeIf { it > 0 } ?: song?.durationSec?.times(1_000L) ?: 0L
                    if (tubeMini != null) {
                        val playback = tubeMini.playback
                        DesktopMiniPlayerCard(
                            title = tubeMini.video.title,
                            artist = tubeMini.video.channel.orEmpty(),
                            artwork = tubeMini.video.thumbnail,
                            progress = if (!playback.isLive && !tubeMini.video.isLiveStream && playback.duration > 0) {
                                (playback.position.toFloat() / playback.duration).coerceIn(0f, 1f)
                            } else 0f,
                            isPlaying = playback.playing,
                            loading = playback.loading,
                            onPrevious = tubeMini.previous,
                            onToggle = { playback.toggle?.invoke() },
                            animateProgress = true,
                            onNext = tubeMini.next,
                            onRestore = restore,
                            onClose = dismiss
                        )
                    } else DesktopMiniPlayerCard(
                        title = song?.title,
                        artist = song?.artist.orEmpty(),
                        artwork = song?.thumbnail.orEmpty(),
                        progress = if (!player.isCurrentLive && song?.isLiveStream != true && length > 0) {
                            (player.positionMs.toFloat() / length).coerceIn(0f, 1f)
                        } else 0f,
                        isPlaying = player.isPlaying,
                        loading = player.loading,
                        onPrevious = player::previous,
                        onToggle = player::togglePlay,
                        onNext = { player.next() },
                        onRestore = restore,
                        onClose = dismiss
                    )
                }
            }
        }
    }
}

// ───────────────────────────── Favoritos ─────────────────────────────

internal class FavoritesController(private val scope: CoroutineScope) {
    var songs by mutableStateOf<List<Song>>(emptyList())
        private set
    var ids by mutableStateOf<Set<String>>(emptySet())
        private set

    init {
        // Se escucha el store UNA sola vez para todo el programa.
        scope.launch {
            try {
                FavoritesStore.getFavorites(dataDir).collect { list ->
                    songs = list.map { f ->
                        val r = f.toSearchResult()
                        Song(r.videoId, r.title, r.artist, r.thumbnail, r.duration, toFav = { f })
                    }
                    ids = songs.map { it.videoId }.toSet()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // sin favoritos si el store falla
            }
        }
    }

    fun isFav(videoId: String) = videoId in ids

    fun toggle(f: FavoriteSong) {
        scope.launch {
            try {
                FavoritesStore.toggleFavorite(dataDir, f)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
            }
        }
    }

    fun importAll(songsToImport: List<Song>) {
        appScope.launch {
            for (s in songsToImport) {
                if (s.videoId !in ids) {
                    val fav = s.toFav?.invoke()
                        ?: FavoriteSong(s.videoId, s.title, s.artist, s.thumbnail, System.currentTimeMillis())
                    try {
                        FavoritesStore.toggleFavorite(dataDir, fav)
                    } catch (e: Exception) {
                    }
                }
            }
        }
    }

    fun toggleOf(song: Song): (() -> Unit)? = song.toFav?.let { make -> { toggle(make()) } }
}

// ───────────────────────────── Descargas (offline) ─────────────────────────────

internal data class Notice(val text: String, val error: Boolean)

// Se baja de a trozos de 8 MB: googlevideo frena los pedidos de archivos enteros.


internal class DownloadsController(private val scope: CoroutineScope) {
    /** Descargas que existen de verdad en el disco, las más nuevas primero. */
    var items by mutableStateOf<List<DownloadedSong>>(emptyList())
        private set
    private var downloadedIds by mutableStateOf<Set<String>>(emptySet())

    /** Lo que se está bajando ahora mismo. */
    var pending by mutableStateOf<List<Song>>(emptyList())
        private set
    var notice by mutableStateOf<Notice?>(null)
        private set

    private val batchCoordinator = BatchDownloadCoordinator(appScope, maxConcurrency = 3)
    val batchState: StateFlow<BatchDownloadState> = batchCoordinator.state

    fun startLinkBatchDownload(
        preview: MediaImportPreview,
        selectedTracks: List<ImportTrack>,
        saveInSubfolder: Boolean
    ) {
        val folder = DesktopPreferences.audioDownloads
        val quality = DesktopPreferences.audioQuality
        batchCoordinator.startBatch(
            title = preview.title,
            playlistId = preview.sourceId,
            playlistThumbnail = preview.thumbnail.takeIf { it.isNotBlank() },
            tracks = selectedTracks,
            baseFolder = folder,
            saveInSubfolder = saveInSubfolder,
            quality = quality,
            onTrackDownloaded = { downloaded ->
                DownloadsStore.addDownload(dataDir, downloaded)
            }
        )
        notice = Notice("Iniciando descarga de ${selectedTracks.size} canciones de «${preview.title}».", false)
    }

    fun cancelBatchDownload() {
        batchCoordinator.cancelBatch()
    }

    fun retryFailedBatchDownloads() {
        batchCoordinator.retryFailed()
    }

    fun dismissBatchSummary() {
        batchCoordinator.dismissSummary()
    }

    init {
        scope.launch {
            try {
                DownloadsStore.getDownloads(dataDir).collect { list ->
                    // Si el archivo se borró a mano, esa descarga no cuenta.
                    val ok = withContext(Dispatchers.IO) {
                        list.filter { File(it.localPath.toString()).exists() }
                    }
                    items = ok.sortedByDescending { it.downloadedAt }
                    downloadedIds = ok.map { it.videoId }.toSet()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // sin descargas si el store falla
            }
        }
    }

    fun isDownloaded(videoId: String) = videoId in downloadedIds

    fun isDownloading(videoId: String) = pending.any { it.videoId == videoId }

    /** Ruta del archivo local si la canción está descargada; si no, null. */
    fun localPathOf(videoId: String): String? =
        if (videoId in downloadedIds) items.firstOrNull { it.videoId == videoId }?.localPath?.toString() else null

    fun clearNotice() {
        notice = null
    }

    @Synchronized
    private fun updatePending(change: (List<Song>) -> List<Song>) {
        pending = change(pending)
    }

    fun download(song: Song) {
        if (isDownloaded(song.videoId) || isDownloading(song.videoId)) return
        val folder = DesktopPreferences.audioDownloads
        val quality = DesktopPreferences.audioQuality
        updatePending { it + song }
        DownloadStatus.markStart(song.videoId)
        appScope.launch {
            val error: String? = try {
                fetch(song, folder, quality)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                e.message ?: "error desconocido."
            }
            DownloadStatus.markEnd(song.videoId)
            updatePending { list -> list.filter { it.videoId != song.videoId } }
            notice = if (error == null) {
                Notice("Descargada «${song.title}»: ya suena sin internet.", false)
            } else {
                Notice("No se pudo descargar «${song.title}»: $error", true)
            }
        }
    }

    /** Devuelve null si salió bien, o el motivo del fallo. */
    private suspend fun fetch(song: Song, folder: File, quality: com.marco.nuvox.player.AudioQuality): String? {
        java.nio.file.Files.createDirectories(folder.toPath())
        var lastError = "no se pudo bajar el audio."
        for (attempt in 0 until 3) {
            val url = try {
                YTMusicApi.getAudioUrl(song.videoId, quality)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            if (url == null) {
                lastError = "no se pudo obtener el audio de esta canción."
                break
            }
            val tmp = File.createTempFile("audio-", ".part", folder)
            try {
                val mime = downloadMedia(http, url, tmp, 1024L * 1024 * 1024)
                val ext = if (mime.contains("webm", ignoreCase = true)) "webm" else "m4a"
                val dest = File(folder, "${song.videoId}.$ext")
                java.nio.file.Files.move(tmp.toPath(), dest.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
                DownloadsStore.addDownload(
                    dataDir,
                    DownloadedSong(
                        videoId = song.videoId,
                        title = song.title,
                        artist = song.artist,
                        thumbnail = song.thumbnail,
                        localPath = dest.absolutePath,
                        downloadedAt = System.currentTimeMillis()
                    )
                )
                return null
            } catch (e: CancellationException) {
                tmp.delete()
                throw e
            } catch (e: Exception) {
                tmp.delete()
                lastError = e.message ?: "error de red."
                // La URL pudo ser rechazada (403) o estar frenada: se avisa para que el próximo intento pida otra.
                YTMusicApi.reportAudioUrlRejected(song.videoId)
            }
        }
        return lastError
    }

    fun remove(videoId: String) {
        val song = items.firstOrNull { it.videoId == videoId } ?: return
        scope.launch {
            if (!DownloadsStore.deleteDownloadedFile(dataDir, song)) {
                notice = Notice("No se pudo eliminar ${song.title}", true)
            }
        }
    }

    fun removeAll() {
        items.map { it.videoId }.forEach { remove(it) }
    }
}

internal val LocalDownloads = compositionLocalOf<DownloadsController?> { null }

// ───────────────────────────── Cuenta de Google (cookie + accountsCookie + foto + estado) ─────────────────────────────

private val REGIONAL_ACCOUNTS_HOST = Regex(
    """^accounts\.google\.(com|co\.[a-z]{2}|com\.[a-z]{2}|[a-z]{2})$""",
    RegexOption.IGNORE_CASE
)

/**
 * Solo se acepta `accounts.google.com` o una variante regional conocida
 * (`accounts.google.com.ar`, `accounts.google.co.uk`, ...). Evita que un host
 * pegado a mano mande las cookies de cuentas a un dominio de terceros.
 */
private fun sanitizeAccountsHost(raw: String?, fallback: String = "accounts.google.com"): String {
    val clean = raw.orEmpty()
        .trim()
        .removePrefix("https://")
        .removePrefix("http://")
        .substringBefore('/')
        .trim()
        .lowercase()
    return when {
        clean == "accounts.google.com" -> clean
        REGIONAL_ACCOUNTS_HOST.matches(clean) -> clean
        else -> fallback
    }
}

private class AccountController(private val scope: CoroutineScope) {
    val tubeState = DesktopTubeState(dataDir, scope)
    var tubeProfile by mutableStateOf<com.marco.nuvoxtube.TubeAccountProfile?>(null)
        private set
    val displayName get() = tubeProfile?.name ?: accountName
    val displayPhoto get() = photoUrl ?: tubeProfile?.photoUrl?.takeIf(String::isNotBlank)
    var loggedIn by mutableStateOf(false)
        private set
    var photoUrl by mutableStateOf<String?>(null)
        private set
    var accountName by mutableStateOf<String?>(null)
        private set
    var busy by mutableStateOf(true)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var statusNotice by mutableStateOf<String?>(null)
        private set

    // Detalles de diagnóstico de la sesión actual (leídos de sessionStore)
    var hasMusicSapisid by mutableStateOf(false)
        private set
    var hasAccountsCookie by mutableStateOf(false)
        private set
    var savedAccountsHost by mutableStateOf("accounts.google.com")
        private set

    // Sube cuando cambia la sesión o el usuario pide recargar el feed personalizado.
    var version by mutableStateOf(0)
        private set

    init {
        scope.launch {
            withContext(Dispatchers.IO) {
                try {
                    YTMusicApi.restoreSession(dataDir)
                } catch (e: Exception) {
                }
            }
            refresh()
            val restoredCookie = YTMusicApi.getSessionCookie()
            if (restoredCookie != null) {
                val profile = runCatching { YTMusicApi.verifyAccountSession(restoredCookie) }.getOrNull()
                if (restoredCookie == YTMusicApi.getSessionCookie()) accountName = profile?.name
            }
            busy = false
            if (loggedIn) {
                synchronize()
            }
        }
        scope.launch {
            try {
                YTMusicApi.isLoggedInFlow.collect { on ->
                    loggedIn = on
                    syncSessionDiagnostics()
                }
            } catch (e: Exception) {
            }
        }
        scope.launch {
            try {
                YTMusicApi.profilePhotoUrl.collect { url ->
                    photoUrl = url
                }
            } catch (e: Exception) {
            }
        }
    }

    private fun syncSessionDiagnostics() {
        val music = sessionStore.getString("cookie")
        val acc = sessionStore.getString("accounts_cookie")
        val host = sessionStore.getString("accounts_host") ?: "accounts.google.com"
        hasMusicSapisid = SessionCookieParser.hasSession(music.orEmpty())
        hasAccountsCookie = !acc.isNullOrBlank()
        savedAccountsHost = sanitizeAccountsHost(host, "accounts.google.com")
    }

    private suspend fun refresh() {
        val state = withContext(Dispatchers.IO) {
            try {
                val on = YTMusicApi.isLoggedIn()
                val photo: String? = if (on) YTMusicApi.getProfilePhotoUrl() else null
                on to photo
            } catch (e: Exception) {
                false to null
            }
        }
        loggedIn = state.first
        photoUrl = state.second
        syncSessionDiagnostics()
    }

    fun clearMessages() {
        error = null
        statusNotice = null
    }

    fun showInputError(message: String) {
        statusNotice = null
        error = message
    }

    fun login(
        rawMusicCookie: String,
        rawAccountsCookie: String = "",
        accountsHostInput: String = "accounts.google.com",
        customPhotoUrl: String = ""
    ) {
        if (busy) return
        clearMessages()
        val bundle = SessionCookieParser.parse(rawMusicCookie, rawAccountsCookie)
        val cookie = bundle.musicCookie
        if (!SessionCookieParser.hasSession(cookie)) {
            error = "No se encontró una sesión activa. Falta SAPISID o __Secure-3PAPISID. Iniciá sesión en YouTube Music antes de copiar o exportar las cookies."
            return
        }
        val finalHost = sanitizeAccountsHost(bundle.accountsHost ?: accountsHostInput)
        busy = true
        scope.launch {
            try {
                val profile = YTMusicApi.verifyAccountSession(cookie)
                if (profile == null) {
                    error = "YouTube Music no pudo confirmar la sesión. Iniciá sesión en el navegador y volvé a copiar o exportar las cookies."
                    return@launch
                }
                withContext(Dispatchers.IO) {
                    YTMusicApi.loginWithCookies(dataDir, cookie, bundle.accountsCookie, finalHost)
                    sessionStore.putString("tube_cookie", bundle.tubeCookie)
                    val photo = customPhotoUrl.trim().ifBlank { profile.photoUrl.orEmpty() }
                    if (photo.isNotBlank()) YTMusicApi.cacheProfilePhotoUrl(dataDir, photo)
                }
                accountName = profile.name
                tubeProfile = null
                refresh()
                version++
                if (syncTube()) statusNotice = "Cuenta conectada a Música y Tube."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = "No se pudo conectar con YouTube Music. Volvé a intentarlo."
            } finally {
                busy = false
            }
        }
    }

    fun updateAccountsOrPhoto(
        rawAccountsCookie: String,
        accountsHostInput: String,
        customPhotoUrl: String
    ) {
        if (busy) return
        busy = true
        scope.launch {
            error = null
            statusNotice = null
            val currentMusic = sessionStore.getString("cookie")
            if (currentMusic.isNullOrBlank()) {
                busy = false
                error = "No hay cookie de música guardada."
                return@launch
            }
            val cleanHost = sanitizeAccountsHost(
                accountsHostInput,
                sanitizeAccountsHost(savedAccountsHost)
            )
            val accCookie = SessionCookieParser.parse("", rawAccountsCookie).accountsCookie
                ?: sessionStore.getString("accounts_cookie")

            withContext(Dispatchers.IO) {
                YTMusicApi.loginWithCookies(
                    context = dataDir,
                    musicCookie = currentMusic,
                    accountsCookie = accCookie,
                    accountsHost = cleanHost
                )
                if (customPhotoUrl.isNotBlank()) {
                    YTMusicApi.cacheProfilePhotoUrl(dataDir, customPhotoUrl.trim())
                } else if (accCookie != null) {
                    val fetched = YTMusicApi.tryFetchProfilePhotoViaListAccounts()
                    if (!fetched.isNullOrBlank()) {
                        YTMusicApi.cacheProfilePhotoUrl(dataDir, fetched)
                    }
                }
            }
            refresh()
            busy = false
            statusNotice = if (!photoUrl.isNullOrBlank()) {
                "Foto de perfil actualizada."
            } else {
                "Datos de cuenta guardados (si ListAccounts no devolvió foto, podés pegar la URL del avatar abajo)."
            }
        }
    }

    fun tryFetchPhoto() {
        if (busy) return
        busy = true
        scope.launch {
            error = null
            statusNotice = null
            val found = withContext(Dispatchers.IO) {
                try {
                    val url = YTMusicApi.tryFetchProfilePhotoViaListAccounts()
                    if (!url.isNullOrBlank()) {
                        YTMusicApi.cacheProfilePhotoUrl(dataDir, url)
                    }
                    url
                } catch (e: Exception) {
                    null
                }
            }
            refresh()
            busy = false
            if (!found.isNullOrBlank()) {
                statusNotice = "Foto de perfil obtenida desde ListAccounts."
            } else {
                error = if (!hasAccountsCookie) {
                    "Falta la cookie de accounts.google.com (o pegá directamente la URL de tu foto)."
                } else {
                    "ListAccounts no devolvió foto para $savedAccountsHost. Podés pegar la URL de la imagen directamente."
                }
            }
        }
    }

    private suspend fun syncTube(): Boolean {
        val cookie = (sessionStore.getString("tube_cookie") ?: YTMusicApi.getSessionCookie()).orEmpty()
        if (!SessionCookieParser.hasSession(cookie)) {
            error = "Tube necesita las cookies de www.youtube.com de la misma sesión."
            return false
        }
        val result = com.marco.nuvoxtube.YouTubeAccountApi.syncAll(cookie)
        tubeProfile = result.profile ?: tubeProfile
        val saved = tubeState.editLibrary {
            val library = tubeState.library
            result.subscriptions?.let { library.mergeSubscriptions(it) }
            result.liked?.let { library.mergeLikedVideos(it) }
            result.watchLater?.let { library.mergeWatchLater(it) }
            result.history?.let { library.mergeHistory(it) }
        }
        if (!saved) error = "No se pudieron guardar todos los cambios de Tube."
        else if (result.syncError != null) error = result.syncError
        return saved && result.syncError == null
    }

    fun synchronize() {
        if (busy || !loggedIn) return
        busy = true
        clearMessages()
        scope.launch {
            try {
                val tube = async { syncTube() }
                val music = async {
                    YTMusicApi.getHomeFeedCached(forceRefresh = true)
                    YTMusicApi.getExploreFeedCached(forceRefresh = true)
                }
                music.await()
                if (tube.await()) statusNotice = "Música actualizada y biblioteca de Tube sincronizada."
                version++
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                error = "No se pudo completar la sincronización."
            } finally {
                busy = false
            }
        }
    }

    fun logout() {
        if (busy) return
        busy = true
        scope.launch {
            withContext(Dispatchers.IO) {
                try {
                    sessionStore.remove("tube_cookie")
                    YTMusicApi.logout(dataDir)
                } catch (e: Exception) {
                }
            }
            accountName = null
            tubeProfile = null
            refresh()
            busy = false
            version++
            statusNotice = null
            error = null
        }
    }
}

@Composable
internal fun AccountAvatar(photo: String?, initial: String?, modifier: Modifier) {
    Box(
        modifier.clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        val bitmap = rememberRemoteImage(photo.orEmpty())
        if (bitmap != null) {
            Image(bitmap, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Text(initial ?: "?", style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun AccountSettingsContent(account: AccountController, onAccount: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        AccountAvatar(account.displayPhoto, account.displayName?.firstOrNull()?.uppercase(), Modifier.size(40.dp))
        Column(Modifier.weight(1f)) {
            Text(account.displayName ?: if (account.loggedIn) "Cuenta conectada" else "Sin sesión")
            account.tubeProfile?.handle?.takeIf(String::isNotBlank)?.let { Text(it, color = Muted) }
        }
        TextButton(onAccount) { Text(if (account.loggedIn) "Administrar cuenta" else "Conectar cuenta") }
    }
    if (account.loggedIn) {
        Row {
            TextButton(account::synchronize, enabled = !account.busy) { Text("Sincronizar") }
            TextButton(account::logout, enabled = !account.busy) { Text("Cerrar sesión") }
        }
    }
    if (account.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    account.statusNotice?.let { Text(it, color = Green) }
    account.error?.let { Text(it, color = ErrorRed) }
}

@Composable
private fun AccountDialog(account: AccountController, onClose: () -> Unit) {
    var musicCookie by remember { mutableStateOf("") }
    var accountsCookie by remember { mutableStateOf("") }
    var accountsHost by remember(account.savedAccountsHost) { mutableStateOf(account.savedAccountsHost) }
    var customPhoto by remember(account.photoUrl) { mutableStateOf(account.photoUrl.orEmpty()) }
    var showManual by remember(account.loggedIn) { mutableStateOf(false) }
    var showAdvanced by remember { mutableStateOf(false) }
    var importingCookies by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun connect(raw: String) {
        musicCookie = ""
        account.login(raw, accountsCookie, accountsHost, customPhoto.takeUnless { account.loggedIn }.orEmpty())
    }

    fun openInBrowser(url: String, errorMessage: String) {
        try {
            Desktop.getDesktop().browse(java.net.URI.create(url))
        } catch (e: Exception) {
            account.showInputError(errorMessage)
        }
    }

    fun importCookies() {
        if (importingCookies || account.busy) return
        importingCookies = true
        scope.launch {
            try {
                val file = chooseCookiesFile() ?: return@launch
                if (!file.extension.equals("txt", ignoreCase = true)) {
                    account.showInputError("Elegí un archivo .txt.")
                    return@launch
                }
                val bytes = withContext(Dispatchers.IO) {
                    file.inputStream().use { it.readNBytes(1_048_577) }
                }
                if (bytes.size > 1_048_576) account.showInputError("Elegí un archivo .txt de hasta 1 MB.")
                else connect(bytes.toString(Charsets.UTF_8))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                account.showInputError("No se pudo leer el archivo de cookies.")
            } finally {
                importingCookies = false
            }
        }
    }

    AlertDialog(
        onDismissRequest = onClose,
        containerColor = CardBg,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(if (account.loggedIn) Green else Color(0xFF2A2A2A)),
                    contentAlignment = Alignment.Center
                ) {
                    if (account.loggedIn) {
                        AccountAvatar(account.displayPhoto, account.displayName?.firstOrNull()?.uppercase(), Modifier.fillMaxSize())
                    } else {
                        DesktopIcon(
                            Icons.Filled.AccountCircle,
                            contentDescription = null,
                            tint = if (account.loggedIn) Color.Black else Muted
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    if (account.loggedIn) account.displayName?.let { "Conectado como $it" } ?: "Cuenta conectada"
                    else "Conectar cuenta de YouTube",
                    fontWeight = FontWeight.ExtraBold
                )
            }
        },
        text = {
            Column(Modifier.width(520.dp).heightIn(max = 480.dp).verticalScroll(rememberScrollState())) {
                Text("Usá la misma sesión de YouTube (cookies.txt) para personalizar Música y sincronizar tu perfil, suscripciones, Me gusta, Ver más tarde e historial de Tube. Los datos se combinan con tu biblioteca local.", color = Muted, fontSize = 13.sp)
                Spacer(Modifier.height(12.dp))
                if (account.loggedIn) {
                    account.tubeProfile?.handle?.takeIf(String::isNotBlank)?.let { Text(it, color = Muted) }
                    // Resumen del estado de la sesión actual
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF161616))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            "✓ Cookie de YouTube Music activa (${if (account.hasMusicSapisid) "SAPISID OK" else "sin SAPISID"})",
                            color = Green,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            if (account.hasAccountsCookie)
                                "✓ Cookie de ${account.savedAccountsHost} guardada"
                            else
                                "• Cookie de accounts.google no cargada (opcional, solo para ListAccounts)",
                            color = if (account.hasAccountsCookie) Green else Muted,
                            fontSize = 12.sp
                        )
                        Text(
                            if (!account.photoUrl.isNullOrBlank()) "✓ Foto de perfil configurada"
                            else "• Sin foto de perfil guardada todavía",
                            color = if (!account.photoUrl.isNullOrBlank()) Green else Muted,
                            fontSize = 12.sp
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { account.synchronize() },
                            enabled = !account.busy,
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)
                        ) {
                            DesktopIcon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Sincronizar Música y Tube", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                        Button(
                            onClick = { account.tryFetchPhoto() },
                            enabled = !account.busy,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2A2A2A), contentColor = Color.White)
                        ) {
                            Text("Buscar foto (ListAccounts)", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    TextButton(onClick = ::importCookies, enabled = !account.busy && !importingCookies) {
                        Text("Actualizar cookies.txt")
                    }
                    TextButton(onClick = { showAdvanced = !showAdvanced }) {
                        Text(
                            if (showAdvanced) "Ocultar opciones de foto / cookie de accounts"
                            else "Configurar foto de perfil o cookie de accounts.google…",
                            color = Green,
                            fontSize = 12.sp
                        )
                    }
                    if (showAdvanced) {
                        OutlinedTextField(
                            value = customPhoto,
                            onValueChange = { customPhoto = it; account.clearMessages() },
                            placeholder = { Text("URL de foto de perfil (opcional, ej. https://lh3.googleusercontent.com/...)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = accountsHost,
                            onValueChange = { accountsHost = it; account.clearMessages() },
                            placeholder = { Text("Dominio accounts (ej. accounts.google.com o accounts.google.com.ar)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = accountsCookie,
                            onValueChange = { accountsCookie = it; account.clearMessages() },
                            placeholder = { Text("Cookie de accounts.google.com (opcional, para ListAccounts)") },
                            minLines = 2,
                            maxLines = 3,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = { account.updateAccountsOrPhoto(accountsCookie, accountsHost, customPhoto) },
                            enabled = !account.busy,
                            colors = ButtonDefaults.buttonColors(containerColor = Green, contentColor = Color.Black)
                        ) {
                            Text("Guardar cambios de cuenta", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                } else {
                    Text(
                        "1. Instalá la extensión Get cookies.txt LOCALLY en Chrome, Edge o Brave.\n" +
                            "2. Con tu sesión de YouTube iniciada, exportá las cookies de youtube.com que sirven para Música y Tube.\n" +
                            "3. Tocá Importar cookies.txt y elegí el archivo descargado.",
                        color = Muted,
                        fontSize = 13.sp
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(onClick = ::importCookies, enabled = !account.busy && !importingCookies) { Text("Importar cookies.txt") }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = {
                            openInBrowser("https://music.youtube.com", "No se pudo abrir YouTube Music en el navegador.")
                        }) { Text("Abrir YouTube Music") }
                        TextButton(onClick = {
                            openInBrowser(
                                "https://chromewebstore.google.com/detail/get-cookiestxt-locally/cclelndahbckbenkjhflpdbgdldlbecc",
                                "No se pudo abrir la tienda de extensiones en el navegador."
                            )
                        }) { Text("Abrir tienda de extensiones") }
                    }
                    TextButton(
                        onClick = {
                            showManual = !showManual
                            if (!showManual) {
                                musicCookie = ""
                                accountsCookie = ""
                                account.clearMessages()
                            }
                        },
                        enabled = !account.busy
                    ) {
                        Text(if (showManual) "Ocultar opciones avanzadas" else "Opciones avanzadas (pegar manualmente)")
                    }
                    if (showManual) {
                        Text(
                            "Acepta cookies crudas, encabezados HTTP o «Copiar como cURL» desde F12 > Red.",
                            color = Muted,
                            fontSize = 13.sp
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(enabled = !account.busy, onClick = {
                            val raw = runCatching {
                                Toolkit.getDefaultToolkit().systemClipboard.getData(DataFlavor.stringFlavor) as? String
                            }.getOrNull()
                            if (raw.isNullOrBlank()) account.showInputError("El portapapeles no contiene texto para pegar.")
                            else connect(raw)
                        }) { Text("Pegar del portapapeles") }
                        OutlinedTextField(
                            value = musicCookie,
                            onValueChange = { musicCookie = it; account.clearMessages() },
                            placeholder = { Text("Cookies, encabezados HTTP o cURL") },
                            minLines = 2,
                            maxLines = 3,
                            enabled = !account.busy,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(
                            value = accountsCookie,
                            onValueChange = { accountsCookie = it; account.clearMessages() },
                            placeholder = { Text("Cookie de accounts.google.com / accounts.google.com.ar (opcional)") },
                            minLines = 2,
                            maxLines = 3,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(
                            value = accountsHost,
                            onValueChange = { accountsHost = it; account.clearMessages() },
                            placeholder = { Text("Host de accounts (default: accounts.google.com)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(
                            value = customPhoto,
                            onValueChange = { customPhoto = it; account.clearMessages() },
                            placeholder = { Text("URL directa de tu foto de perfil (opcional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        TextButton(
                            onClick = { connect(musicCookie) },
                            enabled = !account.busy && musicCookie.isNotBlank()
                        ) {
                            Text("Conectar", color = Green, fontWeight = FontWeight.Bold)
                        }
                    }
                    Text("Las cookies se guardan únicamente en esta PC.", color = Muted, fontSize = 11.sp)
                }
                account.statusNotice?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = Green, fontSize = 13.sp)
                }
                account.error?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = ErrorRed, fontSize = 13.sp)
                }
                if (account.busy) {
                    Spacer(Modifier.height(8.dp))
                    CircularProgressIndicator(Modifier.size(22.dp), color = Green, strokeWidth = 2.dp)
                }
            }
        },
        confirmButton = {
            if (account.loggedIn) {
                TextButton(onClick = { account.logout() }, enabled = !account.busy) { Text("Cerrar sesión", color = ErrorRed) }
            }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cerrar") } }
    )
}

private suspend fun chooseCookiesFile(): File? = suspendCancellableCoroutine { continuation ->
    // El diálogo modal inicia un loop de eventos AWT. Dejá que Compose termine el clic primero.
    SwingUtilities.invokeLater {
        if (!continuation.isActive) return@invokeLater
        continuation.resumeWith(runCatching {
            val picker = JFileChooser().apply {
                fileFilter = FileNameExtensionFilter("Archivos de texto (*.txt)", "txt")
                isAcceptAllFileFilterUsed = false
            }
            val parent = java.awt.KeyboardFocusManager.getCurrentKeyboardFocusManager().activeWindow
            if (picker.showOpenDialog(parent) == JFileChooser.APPROVE_OPTION) picker.selectedFile else null
        })
    }
}

// ───────────────────────────── Reproductor (libmpv) ─────────────────────────────

internal class PlayerController(private val scope: CoroutineScope) {
    private val audioDispatcher = Dispatchers.IO.limitedParallelism(1)
    private val engine = runCatching { MpvPlayer(pollDispatcher = audioDispatcher) }
    private val player = engine.getOrNull()

    private fun audioCommand(command: MpvPlayer.() -> Unit) {
        val engine = player ?: return
        scope.launch(audioDispatcher) { engine.command() }
    }
    private val audioSettings = com.marco.nuvox.data.KeyValueStores.get(dataDir, "desktop_audio")
    private val lyricsSettings by lazy { com.marco.nuvox.data.KeyValueStores.get(dataDir, "desktop_lyrics_offsets") }
    var syncedLyricsVisible = false

    @Volatile private var anchorPositionMs: Long = 0L
    @Volatile private var anchorMonoNanos: Long = System.nanoTime()
    @Volatile private var anchorPlaying: Boolean = false
    @Volatile private var anchorSpeed: Float = 1f

    private fun updatePositionAnchor(posMs: Long, playing: Boolean, sampledAtNanos: Long = System.nanoTime()) {
        anchorPositionMs = posMs.coerceAtLeast(0L)
        anchorMonoNanos = sampledAtNanos
        anchorPlaying = playing
        anchorSpeed = playbackSpeed
    }

    /** Posición interpolada suavemente con System.nanoTime() para barrido sílaba a sílaba a 60 fps. */
    fun smoothPositionMs(): Long {
        val base = anchorPositionMs
        if (!anchorPlaying || loading || isCurrentLive) return base
        val elapsedMs = ((System.nanoTime() - anchorMonoNanos) / 1_000_000.0 * anchorSpeed)
            .toLong()
            .coerceAtLeast(0L)
        val interpolated = base + elapsedMs
        val maxLen = lengthMs
        return if (maxLen > 0L) interpolated.coerceAtMost(maxLen) else interpolated
    }

    fun lyricsOffsetMs(videoId: String): Long {
        val cleanId = videoId.trim()
        if (cleanId.isNotEmpty() && DesktopPreferences.trackLyricsOffsets.containsKey(cleanId)) {
            return DesktopPreferences.lyricsOffsetForTrack(cleanId)
        }
        return lyricsSettings.getString(cleanId)?.toLongOrNull() ?: DesktopPreferences.lyricsOffsetForTrack(cleanId)
    }

    fun saveLyricsOffset(videoId: String, offsetMs: Long): Boolean = try {
        DesktopPreferences.updateTrackLyricsOffset(videoId, offsetMs)
        runCatching {
            if (lyricsSettings.getString(videoId) != null) {
                lyricsSettings.edit { remove(videoId) }
            }
        }
        true
    } catch (_: java.io.IOException) {
        message = "No se pudo guardar el ajuste de sincronización de la letra."
        false
    }

    val equalizerAvailable: Boolean get() = player != null
    private var filterJob: Job? = null

    init {
        runCatching {
            DesktopPreferences.migrateLegacyEqualizerIfNeeded(
                legacyAudioStore = audioSettings,
                legacyLayoutStore = com.marco.nuvox.data.KeyValueStores.get(dataDir, "desktop_layout")
            )
        }
    }

    fun applyAudioFilters(immediate: Boolean = false) {
        val engine = player ?: return
        filterJob?.cancel()
        filterJob = scope.launch {
            if (!immediate) delay(50L)
            val filter = desktopAudioFilters(
                state = DesktopPreferences.equalizerState,
                normalize = DesktopLayoutPreferences.normalizeVolume
            )
            if (!withContext(audioDispatcher) { engine.setEqualizer(filter) }) {
                message = "El motor de audio no pudo aplicar los filtros."
                recordDesktopDiagnostic("libmpv rechazó los filtros de audio: $filter")
            }
        }
    }

    private fun updateEqualizerSetting(immediate: Boolean, update: () -> Unit) {
        try {
            update()
            applyAudioFilters(immediate = immediate)
        } catch (_: java.io.IOException) {
            val error = "No se pudo guardar el ajuste del ecualizador."
            if (message != error) message = error
        }
    }

    fun setEqualizerEnabled(enabled: Boolean) = updateEqualizerSetting(immediate = true) {
        DesktopPreferences.updateEqualizerEnabled(enabled)
    }

    fun selectEqualizerPreset(presetId: String) = updateEqualizerSetting(immediate = true) {
        DesktopPreferences.selectEqualizerPreset(presetId)
    }

    fun setEqualizerBand(index: Int, gain: Float) = updateEqualizerSetting(immediate = false) {
        DesktopPreferences.updateEqualizerBand(index, gain)
    }

    fun setEqualizerPreamp(preampDb: Float) = updateEqualizerSetting(immediate = false) {
        DesktopPreferences.updateEqualizerPreamp(preampDb)
    }

    fun setEqualizerAutoPreamp(enabled: Boolean) = updateEqualizerSetting(immediate = true) {
        DesktopPreferences.updateEqualizerAutoPreamp(enabled)
    }

    fun setEqualizerBassBoost(gainDb: Float) = updateEqualizerSetting(immediate = false) {
        DesktopPreferences.updateEqualizerBassBoost(gainDb)
    }

    fun setEqualizerStereoWidth(width: Float) = updateEqualizerSetting(immediate = false) {
        DesktopPreferences.updateEqualizerStereoWidth(width)
    }

    fun setVocalAttenuation(enabled: Boolean) = updateEqualizerSetting(immediate = true) {
        DesktopPreferences.updateEqualizerVocalAttenuation(enabled)
    }

    fun saveEqualizerProfile(name: String) = updateEqualizerSetting(immediate = false) {
        DesktopPreferences.saveCustomEqualizerProfile(name)
    }

    fun renameEqualizerProfile(id: String, newName: String) = updateEqualizerSetting(immediate = false) {
        DesktopPreferences.renameCustomEqualizerProfile(id, newName)
    }

    fun deleteEqualizerProfile(id: String) = updateEqualizerSetting(immediate = false) {
        DesktopPreferences.deleteCustomEqualizerProfile(id)
    }

    fun resetEqualizer() = updateEqualizerSetting(immediate = true) {
        DesktopPreferences.resetEqualizer()
    }

    var current by mutableStateOf<Song?>(null)
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var loading by mutableStateOf(false)
        private set
    var positionMs by mutableStateOf(0L)
        private set
    var lengthMs by mutableStateOf(0L)
        private set
    var volume by mutableStateOf(80f)
        private set
    var playbackSpeed by mutableStateOf(1f)
        private set
    var message by mutableStateOf<String?>(null)
        private set
    var source by mutableStateOf<PlaySource?>(null)
        private set

    var queue by mutableStateOf<List<Song>>(emptyList())
        private set
    var index by mutableStateOf(-1)
        private set
    var shuffle by mutableStateOf(false)
        private set
    var loop by mutableStateOf(Loop.OFF)
        private set
    var muted by mutableStateOf(false)
        private set
    private val history = ArrayDeque<Int>()
    private var attempts = 0
    private var job: Job? = null
    private var playbackJob: Job? = null
    private var sponsorJob: Job? = null
    private var segments = emptyList<com.marco.nuvox.data.SponsorSegment>()

    // Si se pidió arrancar un episodio desde una posición guardada, se aplica al empezar a sonar.
    private var pendingStartSeekMs: Long = 0L
    private var restoredQueuePaused = false
    private var lastProgressSaveAtMs: Long = 0L
    var isCurrentLive by mutableStateOf(false)
        private set

    // NUEVO (descargas): dice dónde está el archivo local de una canción descargada (o null).
    var localPathOf: ((String) -> String?)? = null
    private var usingLocal = false
    private var localFailedFor: String? = null

    // Motor HiFi FLAC con failover automático y telemetría real en vivo desde libmpv.
    private val hifiResolver = HiFiAudioResolver(
        customMirrorUrlProvider = { DesktopPreferences.customHiFiMirrorUrl }
    )
    private var usingHiFi = false
    private var hiFiFailedFor: String? = null

    suspend fun probeHiFiMirror(url: String): HiFiMirrorProbeResult =
        hifiResolver.probeMirror(url)

    suspend fun refreshHiFiMirrors(): Int {
        hifiResolver.clearCache()
        hiFiFailedFor = null
        return hifiResolver.refreshMirrors(forceRemoteFetch = true).size
    }

    fun onCustomHiFiMirrorChanged() {
        hifiResolver.clearCache()
        hifiResolver.clearMirrorCooldowns()
        hiFiFailedFor = null
    }
    private var baseAudioQualityInfo: AudioQualityInfo? = null
    var audioQualityInfo by mutableStateOf<AudioQualityInfo?>(null)
        private set
    var liveAudioTelemetry by mutableStateOf(LiveAudioTelemetry())
        private set

    // Temporizador de sueño: hora (epoch ms) en que se va a pausar, o modo "al terminar este tema".
    var sleepEndsAt by mutableStateOf<Long?>(null)
        private set
    var sleepStopAfterCurrent by mutableStateOf(false)
        private set
    private var sleepJob: Job? = null

    fun setSleepTimer(minutes: Int?, stopAfterCurrentTrack: Boolean = false) {
        sleepJob?.cancel()
        sleepStopAfterCurrent = stopAfterCurrentTrack
        if (stopAfterCurrentTrack) {
            sleepEndsAt = null
            return
        }
        if (minutes == null) {
            sleepEndsAt = null
            return
        }
        sleepEndsAt = System.currentTimeMillis() + minutes * 60_000L
        sleepJob = scope.launch {
            delay(minutes * 60_000L)
            audioCommand { setPaused(true) }
            sleepEndsAt = null
        }
    }

    fun setSpeed(speed: Float) {
        val clean = speed.coerceIn(0.5f, 2.5f)
        playbackSpeed = clean
        updatePositionAnchor(smoothPositionMs(), isPlaying)
        audioCommand { setSpeed(clean) }
    }

    fun seekBy(deltaMs: Long) {
        val len = lengthMs
        val target = if (len > 0L) (positionMs + deltaMs).coerceIn(0L, len) else (positionMs + deltaMs).coerceAtLeast(0L)
        seekTo(target)
    }

    init {
        message = engine.exceptionOrNull()?.message
        engine.exceptionOrNull()?.let { recordDesktopDiagnostic("No se pudo iniciar el motor de audio", it) }
    }

    private suspend fun monitorPlayback(p: MpvPlayer) {
        var ready = false
        while (currentCoroutineContext().isActive) {
            val poll = p.pollPlayback(
                ready = ready,
                segments = DesktopSponsorBlock.selectedSegments(segments),
                sponsorBlockEnabled = DesktopSponsorBlock.enabled,
                measureAudioTelemetry = true
            )
            when (poll.event) {
                MpvPlayer.Event.READY -> {
                    ready = true
                    loading = false
                    pendingStartSeekMs = 0
                }
                MpvPlayer.Event.FINISHED -> {
                    finishListening()
                    isPlaying = false
                    loading = false
                    val doneSong = current
                    if (doneSong?.isPodcastEpisode == true) appScope.launch {
                        try {
                            EpisodeProgressStore.markFinished(dataDir, doneSong.videoId)
                        } catch (_: java.io.IOException) {
                            message = "No se pudo guardar el progreso del episodio."
                        }
                    }
                    if (sleepStopAfterCurrent) sleepStopAfterCurrent = false else next(true)
                    return
                }
                else -> Unit
            }
            poll.status?.let { status ->
                val wasPlaying = isPlaying
                isPlaying = !status.paused && !status.buffering
                if (isPlaying != wasPlaying) trackListening(isPlaying)
                val telemetry = LiveAudioTelemetry.fromMpvStatus(status)
                liveAudioTelemetry = telemetry
                if (telemetry.audioCodecName != null || telemetry.audioSampleRateHz != null || telemetry.audioBitrateKbps != null) {
                    audioQualityInfo = AudioQualityInfo.mergeWithLiveDecoder(
                        base = baseAudioQualityInfo,
                        liveCodec = telemetry.audioCodecName,
                        liveSampleRateHz = telemetry.audioSampleRateHz,
                        liveBitDepth = inferBitDepthFromMpvFormat(telemetry.audioFormat),
                        liveBitrateKbps = telemetry.audioBitrateKbps,
                        liveChannels = telemetry.audioChannelCount,
                        defaultSourceName = if (usingLocal) "Archivo local" else "YouTube Music"
                    )
                }
                if (!usingLocal && (status.isLive || status.partiallySeekable)) {
                    isCurrentLive = true
                }
                if (isCurrentLive || current?.isLiveStream == true) {
                    positionMs = 0L
                    lengthMs = 0L
                    updatePositionAnchor(0L, false, status.sampledAtNanos)
                } else {
                    positionMs = status.positionMs
                    updatePositionAnchor(status.positionMs, isPlaying, status.sampledAtNanos)
                    if (status.durationMs > 0) lengthMs = status.durationMs
                    saveCurrentEpisodeProgress(force = wasPlaying && !isPlaying)
                }
            }
            delay(if (syncedLyricsVisible) 100L else MPV_POLL_INTERVAL_MS)
        }
    }

    private fun saveCurrentEpisodeProgress(force: Boolean) {
        val song = current ?: return
        if (isCurrentLive || song.isLiveStream) return
        val now = System.currentTimeMillis()
        if (!force && now - lastProgressSaveAtMs < 4_500L) return
        val pos = positionMs
        val rawDur = if (lengthMs > 0L) lengthMs else song.durationSec * 1000L
        // EpisodeProgressStore exige MIN_DURATION_MS (10 min); si un episodio registrado dura menos
        // o aún no informó duración, usamos al menos MIN_DURATION_MS si está marcado como podcast.
        val effectiveDur = when {
            rawDur >= EpisodeProgressStore.MIN_DURATION_MS -> rawDur
            song.isPodcastEpisode && rawDur > 0L -> rawDur.coerceAtLeast(EpisodeProgressStore.MIN_DURATION_MS)
            song.isPodcastEpisode -> EpisodeProgressStore.MIN_DURATION_MS
            else -> rawDur
        }
        if (effectiveDur <= 0L || pos < EpisodeProgressStore.MIN_SAVE_POSITION_MS) return
        lastProgressSaveAtMs = now
        appScope.launch {
            try {
                if (song.isPodcastEpisode) {
                    EpisodeProgressStore.registerPodcastEpisodes(dataDir, listOf(song.videoId))
                }
                EpisodeProgressStore.save(
                    context = dataDir,
                    videoId = song.videoId,
                    positionMs = pos,
                    durationMs = effectiveDur,
                    title = song.title,
                    channel = song.artist,
                    thumbnailUrl = song.thumbnail
                )
            } catch (e: java.io.IOException) {
                val error = "No se pudo guardar el progreso del episodio."
                if (message != error) message = error
            } catch (e: Exception) {
            }
        }
    }

    fun playQueue(songs: List<Song>, start: Int, from: PlaySource? = null, startPositionMs: Long = 0L) {
        if (songs.isEmpty()) return
        saveCurrentEpisodeProgress(force = true)
        source = from
        history.clear()
        queue = songs
        index = start.coerceIn(0, songs.lastIndex)
        attempts = 0
        pendingStartSeekMs = startPositionMs.coerceAtLeast(0L)
        startCurrent()
    }

    /** Reproduce un episodio de podcast reanudando automáticamente si tenía progreso sin terminar. */
    fun playPodcastEpisode(
        episodes: List<Song>,
        startIndex: Int,
        from: PlaySource,
        resumeIfAvailable: Boolean = true
    ) {
        val target = episodes.getOrNull(startIndex) ?: return
        val saved = EpisodeProgressStore.get(dataDir, target.videoId)
        val resumeMs = if (resumeIfAvailable && saved != null && !saved.isFinished && saved.positionMs > 5_000L) {
            saved.positionMs
        } else 0L
        playQueue(episodes, startIndex, from, startPositionMs = resumeMs)
    }

    /** Reproduce una sola canción y, en segundo plano, le suma canciones relacionadas a la cola. */
    fun playWithRelated(song: Song, startPositionMs: Long = 0L) {
        playQueue(listOf(song), 0, PlaySource("Canciones relacionadas"), startPositionMs)
        scope.launch {
            val related: List<Song> = try {
                val seed = song.asSearchResult()
                SimilarSongsEngine.generate(dataDir, seed, limit = 22).map { r ->
                    Song(r.videoId, r.title, r.artist, r.thumbnail, r.duration, toFav = { r.toFavoriteSong() })
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emptyList()
            }
            if (current?.videoId == song.videoId && queue.size == 1) {
                queue = queue + related
            }
        }
    }

    // Las canciones que vienen de Inicio no traen cómo guardarse como favoritas:
    // se busca la misma canción para poder usar el corazón de la barra.
    private fun resolveFavorite(song: Song) {
        scope.launch {
            try {
                val hits = YTMusicApi.searchSongs("${song.title} ${song.artist}")
                val hit = hits.firstOrNull { it.videoId == song.videoId } ?: hits.firstOrNull()
                if (hit != null && current?.videoId == song.videoId) {
                    current = current?.copy(toFav = { hit.toFavoriteSong() })
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
            }
        }
    }

    private var heardMillis = 0L
    private var segmentStart = 0L
    var statsVersion by mutableStateOf(0)
        private set

    @Synchronized private fun trackListening(playing: Boolean) {
        val now = System.nanoTime()
        if (segmentStart != 0L) heardMillis += (now - segmentStart) / 1_000_000L
        segmentStart = if (playing) now else 0L
    }

    @Synchronized private fun finishListening() {
        trackListening(false)
        val song = current
        val threshold = if (lengthMs > 0L) minOf(30_000L, lengthMs / 2) else 30_000L
        if (song != null && heardMillis >= threshold && heardMillis > 0) {
            PlayStatsStore.recordPlay(song.videoId, song.title, song.artist, song.thumbnail, heardMillis)
            statsVersion++
        }
        heardMillis = 0
    }

    private fun startCurrent() {
        finishListening()
        val song = queue.getOrNull(index) ?: return
        restoredQueuePaused = false
        playbackJob?.cancel()
        audioCommand { stop() }
        isPlaying = false
        if (current?.videoId != song.videoId || attempts == 0) {
            sponsorJob?.cancel()
            segments = emptyList()
            sponsorJob = scope.launch { segments = DesktopSponsorBlock.segments(song.videoId) }
        }
        current = song
        if (attempts == 0) {
            scope.launch {
                try {
                    RecentsStore.addRecent(
                        dataDir,
                        RecentSong(song.videoId, song.title, song.artist, song.thumbnail, System.currentTimeMillis())
                    )
                    if (song.isPodcastEpisode) {
                        EpisodeProgressStore.registerPodcastEpisodes(dataDir, listOf(song.videoId))
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                }
            }
            if (song.toFav == null) resolveFavorite(song)
        }
        loading = player != null
        message = engine.exceptionOrNull()?.message
        isCurrentLive = song.isLiveStream
        if (song.isLiveStream) pendingStartSeekMs = 0L
        positionMs = pendingStartSeekMs
        updatePositionAnchor(pendingStartSeekMs, false)
        lengthMs = if (song.isLiveStream) 0L else song.durationSec * 1000L
        liveAudioTelemetry = LiveAudioTelemetry()
        baseAudioQualityInfo = null
        audioQualityInfo = null
        usingHiFi = false
        job?.cancel()
        if (player == null) return
        job = scope.launch {
            // Si la canción está descargada y el archivo existe, suena el archivo local (anda sin internet).
            val local: String? = if (localFailedFor == song.videoId) null else localPathOf?.invoke(song.videoId)
            var initialQuality: AudioQualityInfo? = null
            var resolvedHiFi = false
            val url: String? = if (local != null) {
                initialQuality = withContext(Dispatchers.IO) { inspectLocalFileQuality(File(local)) }
                null
            } else {
                try {
                    val allowHiFi = DesktopPreferences.preferHiFiFlac &&
                        !song.isLiveStream &&
                        !song.isPodcastEpisode &&
                        hiFiFailedFor != song.videoId
                    if (allowHiFi) {
                        val resolved = hifiResolver.resolve(
                            request = HiFiTrackRequest(
                                videoId = song.videoId,
                                title = song.title,
                                artist = song.artist,
                                durationSec = song.durationSec
                            ),
                            preferHiFi = true,
                            fallbackQuality = DesktopPreferences.audioQuality
                        )
                        initialQuality = resolved?.quality
                        resolvedHiFi = resolved != null && !resolved.isFallback
                        resolved?.url
                    } else {
                        val ytUrl = YTMusicApi.getAudioUrl(song.videoId, DesktopPreferences.audioQuality)
                        if (ytUrl != null) {
                            initialQuality = AudioQualityInfo.fromYouTubeStreamUrl(ytUrl)
                        }
                        ytUrl
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    null
                }
            }
            val p = player ?: return@launch
            val input = local?.let { File(it).absolutePath } ?: url
            if (input == null) {
                loading = false
                message = "No se pudo obtener el audio de esta canción."
                return@launch
            }
            usingLocal = local != null
            usingHiFi = !usingLocal && resolvedHiFi
            baseAudioQualityInfo = initialQuality
            audioQualityInfo = initialQuality
            val liveStream = !usingLocal && (song.isLiveStream || YTMusicApi.isLiveStreamUrl(input))
            if (liveStream) {
                isCurrentLive = true
                pendingStartSeekMs = 0L
                positionMs = 0L
                lengthMs = 0L
            }
            playbackJob = scope.launch {
                try {
                    val start = if (liveStream) 0L else pendingStartSeekMs
                    val level = volume
                    withContext(audioDispatcher) {
                        p.setVolume(level)
                        p.load(input, startMs = start, live = liveStream)
                    }
                    monitorPlayback(p)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    com.marco.nuvox.util.PlatformLog.w("DesktopAudio", "Falló la reproducción", e)
                    recordDesktopDiagnostic("Falló la reproducción de audio", e)
                    onStreamError()
                }
            }
        }
    }

    private fun inspectLocalFileQuality(file: File): AudioQualityInfo {
        val detected = AudioContainerInspector.detect(file)
        if (detected == AudioContainerFormat.FLAC) {
            val header = runCatching {
                file.inputStream().use { input ->
                    val buf = ByteArray(42)
                    val read = input.read(buf)
                    if (read > 0) buf.copyOf(read) else ByteArray(0)
                }
            }.getOrDefault(ByteArray(0))
            val info = AudioQualityInfo.parseFlacStreamInfo(header)
            if (info != null) {
                return AudioQualityInfo.classify(
                    codec = "FLAC",
                    sampleRateHz = info.sampleRateHz,
                    bitDepth = info.bitDepth,
                    channels = info.channels,
                    sourceName = "Archivo local",
                    isVerifiedLossless = true
                )
            }
        }
        val codec = when (detected) {
            AudioContainerFormat.WEBM, AudioContainerFormat.OGG -> "OPUS"
            AudioContainerFormat.M4A, AudioContainerFormat.AAC -> "AAC"
            AudioContainerFormat.MP3 -> "MP3"
            AudioContainerFormat.WAV -> "PCM"
            AudioContainerFormat.FLAC -> "FLAC"
            null -> "AUDIO"
        }
        return AudioQualityInfo.classify(
            codec = codec,
            sourceName = "Archivo local",
            isVerifiedLossless = false
        )
    }

    private fun onStreamError() {
        val song = current ?: return
        if (usingLocal) {
            // El archivo descargado falló (borrado o dañado): se prueba por internet.
            usingLocal = false
            localFailedFor = song.videoId
            startCurrent()
            return
        }
        if (usingHiFi) {
            // Si un stream HiFi FLAC falla al abrir en libmpv, failover transparente a YouTube Music.
            usingHiFi = false
            hiFiFailedFor = song.videoId
            startCurrent()
            return
        }
        if (attempts < 2) {
            attempts++
            // Igual que en Android: se avisa que la URL fue rechazada y se pide otra.
            YTMusicApi.reportAudioUrlRejected(song.videoId)
            startCurrent()
        } else {
            audioCommand { stop() }
            finishListening()
            loading = false
            isPlaying = false
            message = "No se pudo reproducir «${song.title}»."
        }
    }

    var onWatchPodcast: ((Song) -> Unit)? = null
    var onWatchSongVideo: ((Song) -> Unit)? = null
    var onOpenSongRoute: ((Route) -> Unit)? = null
    var songActionNotice by mutableStateOf<Notice?>(null)
        private set
    var generatingMix by mutableStateOf(false)
        private set

    fun clearSongActionNotice() {
        songActionNotice = null
    }

    fun startSmartMix(
        song: Song? = null,
        recents: List<Song> = emptyList(),
        favorites: List<Song> = emptyList(),
        recommendations: List<Song> = emptyList()
    ) {
        if (generatingMix || song?.isPodcastEpisode == true) return
        val oldTrackId = current?.videoId
        val oldIndex = index
        generatingMix = true
        val pending = Notice("Armando Mix Inteligente…", false)
        songActionNotice = pending
        scope.launch {
            try {
                val recentSeeds = recents.filterNot { it.isPodcastEpisode }.map(Song::asSearchResult)
                val favoriteSeeds = favorites.filterNot { it.isPodcastEpisode }.map(Song::asSearchResult)
                val discovery = recommendations.map(Song::asSearchResult).ifEmpty {
                    if (song == null && recentSeeds.isEmpty() && favoriteSeeds.isEmpty()) {
                        YTMusicApi.searchSongs("música popular")
                    } else emptyList()
                }
                val seed = song?.asSearchResult() ?: SimilarSongsEngine.smartMixSeed(recentSeeds, favoriteSeeds, discovery)
                if (seed == null) {
                    songActionNotice = Notice("Todavía no hay historial ni recomendaciones para armar un mix.", true)
                    return@launch
                }
                val fallback = if (song == null) recentSeeds + favoriteSeeds + discovery else emptyList()
                val related = try {
                    SimilarSongsEngine.generate(dataDir, seed, limit = 22)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (fallback.isEmpty()) throw e
                    emptyList()
                }
                val mix = SimilarSongsEngine.smartMixQueue(seed, related, fallback)
                if (mix.isEmpty()) {
                    songActionNotice = Notice("No se encontraron canciones suficientes para armar el Mix Inteligente.", true)
                } else if (current?.videoId == oldTrackId && index == oldIndex) {
                    val songs = mix.map { result ->
                        if (song != null && result.videoId == song.videoId) song else
                            Song(result.videoId, result.title, result.artist, result.thumbnail, result.duration,
                                toFav = { result.toFavoriteSong() }, durationText = result.durationText,
                                publishedText = result.publishedTime)
                    }
                    playQueue(songs, 0, PlaySource("Mix Inteligente", section = 0))
                    songActionNotice = Notice("Mix Inteligente · ${songs.size} canciones", false)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                songActionNotice = Notice("No se pudo armar el Mix Inteligente. Volvé a intentar.", true)
            } finally {
                generatingMix = false
                if (songActionNotice === pending) songActionNotice = null
            }
        }
    }

    fun generateMix(song: Song) {
        if (generatingMix || song.videoId.isBlank() || song.isPodcastEpisode) return
        generatingMix = true
        songActionNotice = Notice("Generando Mix de «${song.title}»…", false)
        scope.launch {
            try {
                val seed = song.asSearchResult()
                val related = SimilarSongsEngine.generateMixRelatedSongs(dataDir, seed)
                if (related.isEmpty()) {
                    songActionNotice = Notice("No se encontraron canciones relacionadas para este Mix.", true)
                    return@launch
                }
                val playlist = PlaylistsStore.createMixPlaylistFromSong(dataDir, seed, related)
                songActionNotice = Notice("Se guardó «${playlist.name}».", false)
                onOpenSongRoute?.invoke(Route.MyPlaylist(playlist.id))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                songActionNotice = Notice("No se pudo generar y guardar el Mix.", true)
            } finally {
                generatingMix = false
            }
        }
    }

    fun copySongLink(song: Song) {
        songActionNotice = try {
            Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(song.asTubeVideo().watchUrl), null)
            Notice("Enlace copiado.", false)
        } catch (_: Exception) {
            Notice("No se pudo copiar el enlace.", true)
        }
    }

    suspend fun videoResumePosition(videoId: String): Long {
        if (current?.videoId == videoId) {
            return if (isCurrentLive || current?.isLiveStream == true) 0L else positionMs
        }
        return withContext(Dispatchers.IO) {
            EpisodeProgressStore.get(dataDir, videoId)?.takeUnless { it.isFinished }?.positionMs ?: 0L
        }
    }

    fun resumeFromVideo(song: Song, position: Long, from: PlaySource) {
        val safePosition = if (song.isLiveStream) 0L else position
        val currentSong = current
        if (currentSong?.videoId != song.videoId) {
            if (song.isPodcastEpisode && !song.isLiveStream) playQueue(listOf(song), 0, from, safePosition)
            else playWithRelated(song, startPositionMs = safePosition)
            return
        }
        if (song.isPodcastEpisode && !currentSong.isPodcastEpisode && !song.isLiveStream) {
            current = song
            queue = queue.map { if (it.videoId == song.videoId) song else it }
        }
        val engine = player
        val activePlayback = playbackJob
        fun restartAtPosition() {
            attempts = 0
            pendingStartSeekMs = safePosition
            startCurrent()
        }
        if (engine == null || activePlayback?.isActive != true || song.isLiveStream || isCurrentLive) {
            if (song.isLiveStream || isCurrentLive) {
                if (engine != null && activePlayback?.isActive == true) {
                    audioCommand { setPaused(false) }
                    return
                }
            }
            restartAtPosition()
            return
        }
        scope.launch {
            val resumed = withContext(audioDispatcher) {
                if (!activePlayback.isActive || !engine.seek(safePosition)) false
                else {
                    engine.setPaused(false)
                    true
                }
            }
            if (playbackJob !== activePlayback || current?.videoId != song.videoId) return@launch
            if (resumed) {
                positionMs = safePosition
                saveCurrentEpisodeProgress(force = true)
            } else restartAtPosition()
        }
    }

    fun pauseForVideo() {
        job?.cancel()
        loading = false
        updatePositionAnchor(smoothPositionMs(), false)
        audioCommand { setPaused(true) }
    }

    fun togglePlay() {
        if (player == null || current == null) return
        if (playbackJob?.isActive == true) {
            val nextPlaying = !isPlaying
            updatePositionAnchor(smoothPositionMs(), nextPlaying)
            audioCommand { setPaused(!isPaused()) }
        } else if (!loading) {
            attempts = 0
            pendingStartSeekMs = if (restoredQueuePaused) positionMs else 0
            startCurrent()
        }
    }

    fun next(auto: Boolean = false) {
        if (queue.isEmpty()) return
        saveCurrentEpisodeProgress(force = true)
        if (auto && loop == Loop.ONE) {
            attempts = 0
            startCurrent()
            return
        }
        val target = when {
            shuffle && queue.size > 1 -> queue.indices.filter { it != index }.random()
            index + 1 < queue.size -> index + 1
            loop == Loop.ALL -> 0
            else -> -1
        }
        if (target < 0) {
            job?.cancel()
            playbackJob?.cancel()
            finishListening()
            audioCommand { stop() }
            isPlaying = false
            loading = false
        } else {
            if (shuffle) history.addLast(index)
            index = target
            attempts = 0
            pendingStartSeekMs = 0L
            startCurrent()
        }
    }

    fun previous() {
        if (positionMs > 3000) {
            seekTo(0)
            return
        }
        saveCurrentEpisodeProgress(force = true)
        when {
            shuffle && history.isNotEmpty() -> index = history.removeLast()
            index > 0 -> index--
            else -> {
                seekTo(0)
                return
            }
        }
        attempts = 0
        pendingStartSeekMs = 0L
        startCurrent()
    }

    fun jumpTo(i: Int) {
        if (i !in queue.indices) return
        saveCurrentEpisodeProgress(force = true)
        if (shuffle) history.addLast(index)
        index = i
        attempts = 0
        pendingStartSeekMs = 0L
        startCurrent()
    }

    /** Reordena un tema en la cola manteniendo `index` en el tema que está sonando. */
    fun moveQueueItem(from: Int, to: Int) {
        if (from !in queue.indices || to !in queue.indices || from == to) return
        fun movedIndex(position: Int): Int = when {
            position == from -> to
            from < position && to >= position -> position - 1
            from > position && to <= position -> position + 1
            else -> position
        }
        index = movedIndex(index)
        for (i in history.indices) history[i] = movedIndex(history[i])
        queue = queue.toMutableList().apply { add(to, removeAt(from)) }
    }

    /** Quita un tema de la cola. Si era el que estaba sonando, pasa al siguiente o frena. */
    fun removeQueueItem(targetIdx: Int) {
        if (targetIdx !in queue.indices) return
        if (queue.size == 1) {
            clearQueue()
            return
        }
        history.removeAll { it == targetIdx }
        for (i in history.indices) {
            if (history[i] > targetIdx) history[i] -= 1
        }
        queue = queue.toMutableList().apply { removeAt(targetIdx) }
        if (targetIdx == index) {
            saveCurrentEpisodeProgress(force = true)
            index = targetIdx.coerceAtMost(queue.lastIndex)
            attempts = 0
            pendingStartSeekMs = 0L
            startCurrent()
        } else if (targetIdx < index) {
            index -= 1
        }
    }

    /** Vacía la cola completa o deja únicamente la canción que está sonando. */
    fun clearQueue(keepCurrent: Boolean = false) {
        if (keepCurrent && current != null) {
            queue = listOf(current!!)
            index = 0
            history.clear()
        } else {
            saveCurrentEpisodeProgress(force = true)
            job?.cancel()
            playbackJob?.cancel()
            sponsorJob?.cancel()
            audioCommand { stop() }
            isPlaying = false
            loading = false
            queue = emptyList()
            current = null
            index = -1
            positionMs = 0L
            lengthMs = 0L
            history.clear()
        }
    }

    fun toggleShuffle() {
        shuffle = !shuffle
    }

    fun cycleLoop() {
        loop = when (loop) {
            Loop.OFF -> Loop.ALL
            Loop.ALL -> Loop.ONE
            Loop.ONE -> Loop.OFF
        }
    }

    fun toggleMute() {
        muted = !muted
        val mute = muted
        audioCommand { setMute(mute) }
    }

    fun enqueue(song: Song) {
        if (queue.isEmpty()) playQueue(listOf(song), 0, PlaySource("Cola")) else queue = queue + song
    }

    fun playNext(song: Song) {
        if (queue.isEmpty()) {
            playQueue(listOf(song), 0, PlaySource("Cola"))
        } else {
            val insertAt = index + 1
            for (i in history.indices) {
                if (history[i] >= insertAt) history[i] += 1
            }
            queue = queue.toMutableList().apply { add(insertAt, song) }
        }
    }

    fun seekTo(ms: Long) {
        val target = ms.coerceAtLeast(0L)
        audioCommand { seek(target) }
        positionMs = target
        updatePositionAnchor(target, isPlaying)
        saveCurrentEpisodeProgress(force = true)
    }

    fun setVolumeLevel(v: Float) {
        volume = v
        audioCommand { setVolume(v) }
    }

    fun restoreQueue() {
        val snapshot = audioSettings.getString("queueSnapshot") ?: return
        runCatching {
            val data = JSONObject(snapshot)
            val items = data.getJSONArray("songs")
            val restored = List(items.length()) { index ->
                val entry = items.getJSONObject(index)
                val id = entry.getString("id")
                val title = entry.getString("title")
                val artist = entry.optString("artist")
                val thumb = entry.optString("thumb")
                require(id.isNotBlank())
                Song(id, title, artist, thumb, entry.optInt("duration").coerceAtLeast(0),
                    toFav = { FavoriteSong(id, title, artist, thumb, System.currentTimeMillis()) },
                    isPodcastEpisode = entry.optBoolean("podcast"),
                    podcastBrowseId = entry.optString("podcastChannel").takeIf(String::isNotBlank),
                    description = entry.optString("description").takeIf(String::isNotBlank),
                    publishedText = entry.optString("published").takeIf(String::isNotBlank),
                    durationText = entry.optString("durationText").takeIf(String::isNotBlank),
                    isLive = entry.optBoolean("live"))
            }
            val selected = data.optInt("index", -1)
            val song = restored.getOrNull(selected) ?: return
            queue = restored
            index = selected
            current = song
            isCurrentLive = song.isLiveStream
            positionMs = if (song.isLiveStream) 0L else data.optLong("position").coerceAtLeast(0)
            lengthMs = if (song.isLiveStream) 0L else maxOf(song.durationSec * 1000L, data.optLong("duration"), positionMs)
            shuffle = data.optBoolean("shuffle")
            loop = Loop.entries.firstOrNull { it.name == data.optString("loop") } ?: Loop.OFF
            source = data.optString("source").takeIf(String::isNotBlank)?.let {
                PlaySource(it, data.optInt("sourceSection", -1).takeIf { section -> section in 0..5 })
            }
            restoredQueuePaused = true
        }
    }

    private fun saveQueue() {
        runCatching {
            audioSettings.edit {
                if (!DesktopLayoutPreferences.restoreSession || queue.isEmpty()) {
                    remove("queueSnapshot")
                } else {
                    val songs = JSONArray()
                    queue.forEach { song ->
                        songs.put(JSONObject().put("id", song.videoId).put("title", song.title)
                            .put("artist", song.artist).put("thumb", song.thumbnail).put("duration", song.durationSec)
                            .put("podcast", song.isPodcastEpisode).put("podcastChannel", song.podcastBrowseId)
                            .put("description", song.description).put("published", song.publishedText)
                            .put("durationText", song.durationText).put("live", song.isLiveStream))
                    }
                    val liveQueue = isCurrentLive || current?.isLiveStream == true
                    putString("queueSnapshot", JSONObject().put("songs", songs).put("index", index)
                        .put("position", if (liveQueue) 0L else positionMs)
                        .put("duration", if (liveQueue) 0L else lengthMs)
                        .put("shuffle", shuffle).put("loop", loop.name)
                        .put("source", source?.label).put("sourceSection", source?.section).toString())
                }
            }
        }
    }

    fun release() {
        saveQueue()
        job?.cancel()
        playbackJob?.cancel()
        sponsorJob?.cancel()
        sleepJob?.cancel()
        finishListening()
        saveCurrentEpisodeProgress(force = true)
        try {
            player?.close()
        } catch (_: Throwable) {
        }
    }
}

// ───────────────────────────── Imágenes remotas ─────────────────────────────

private val http = OkHttpClient()

private val imageCache = LinkedHashMap<String, ImageBitmap>(64, 0.75f, true)
private var imageCacheLimit = 96L * 1024 * 1024
private val ImageBitmap.memoryBytes get() = width.toLong() * height * 4

internal fun desktopImageCacheBytes(): Long = synchronized(imageCache) { imageCache.values.sumOf { it.memoryBytes } }

private fun trimImageCache() {
    var bytes = imageCache.values.sumOf { it.memoryBytes }
    val entries = imageCache.entries.iterator()
    while (imageCache.size > 200 || bytes > imageCacheLimit) {
        bytes -= entries.next().value.memoryBytes
        entries.remove()
    }
}

private fun updateDesktopImageCacheLimit(mebibytes: Int) = synchronized(imageCache) {
    imageCacheLimit = mebibytes.toLong() * 1024 * 1024
    trimImageCache()
}

@Composable
internal fun rememberRemoteImage(url: String): ImageBitmap? {
    var bmp by remember(url) { mutableStateOf(synchronized(imageCache) { imageCache[url] }) }
    LaunchedEffect(url) {
        if (bmp == null && url.isNotBlank()) {
            bmp = withContext(Dispatchers.IO) { loadImage(url) }
        }
    }
    return bmp
}

@Composable
internal fun RemoteImage(
    url: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    val bmp = rememberRemoteImage(url)
    Box(modifier.background(CardBg), contentAlignment = Alignment.Center) {
        if (bmp != null) {
            Image(
                bitmap = bmp,
                contentDescription = null,
                contentScale = contentScale,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            DesktopIcon(Icons.Filled.MusicNote, null, Modifier.size(20.dp), tint = Muted)
        }
    }
}

internal data class PlaybackArtwork(val bitmap: ImageBitmap?, val title: String?)

@Composable
private fun rememberPlaybackArtwork(song: Song?): PlaybackArtwork {
    val url = song?.thumbnail.orEmpty()
    val title = song?.title
    var artwork by remember {
        mutableStateOf(PlaybackArtwork(synchronized(imageCache) { imageCache[url] }, title))
    }
    LaunchedEffect(url, title) {
        val bitmap = if (url.isBlank()) null else withContext(Dispatchers.IO) { loadImage(url) }
        artwork = PlaybackArtwork(bitmap, title)
    }
    return artwork
}

@Composable
private fun PlaybackCover(
    artwork: PlaybackArtwork,
    modifier: Modifier,
    panoramic: Boolean = false,
    featured: Boolean = false
) {
    val palette = LocalDesktopPalette.current
    val shape = if (featured) palette.panelShape else palette.artworkShape
    val reducedMotion = DesktopLayoutPreferences.reduceMotion
    AnimatedContent(
        targetState = artwork,
        modifier = modifier
            .clip(shape)
            .background(CardBg),
        transitionSpec = {
            if (reducedMotion) (fadeIn(tween(0)) togetherWith fadeOut(tween(0))) else when (palette) {
                DesktopPalette.NIGHT ->
                    (slideInHorizontally(tween(260)) { it / 4 } + fadeIn(tween(240))) togetherWith
                        (slideOutHorizontally(tween(260)) { -it / 4 } + fadeOut(tween(210)))
                DesktopPalette.VIOLET ->
                    (scaleIn(tween(360), initialScale = 0.90f) + fadeIn(tween(340))) togetherWith fadeOut(tween(280))
                DesktopPalette.OCEAN ->
                    (slideInVertically(tween(330)) { it / 5 } + fadeIn(tween(300))) togetherWith
                        (slideOutVertically(tween(300)) { -it / 5 } + fadeOut(tween(260)))
            }
        },
        label = "Portada"
    ) { frame ->
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val bitmap = frame.bitmap
            if (bitmap == null) {
                DesktopIcon(Icons.Filled.MusicNote, null, Modifier.size(if (featured) 64.dp else 24.dp), tint = Green)
            } else {
                if (panoramic) {
                    Image(bitmap, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alpha = 0.32f)
                    Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Bg, Color.Transparent, Bg))))
                }
                Image(
                    bitmap,
                    contentDescription = frame.title?.let { "Portada de $it" },
                    modifier = Modifier.fillMaxSize().padding(if (panoramic) 12.dp else 0.dp),
                    contentScale = if (panoramic) ContentScale.Fit else ContentScale.Crop
                )
            }
        }
    }
}

// ───────────────────────────── Piezas comunes ─────────────────────────────

internal suspend fun clearDesktopCache() {
    synchronized(imageCache) { imageCache.clear() }
    DesktopDiscoveryCache.clear()
    YTMusicApi.clearAudioUrlCache()
    desktopLyricsTranslator.clearCache()
}

private fun loadImage(url: String): ImageBitmap? {
    synchronized(imageCache) { imageCache[url] }?.let { return it }
    return try {
        val fixed = if (url.startsWith("//")) "https:$url" else url
        val bytes = http.newCall(Request.Builder().url(fixed).build()).execute().use { r ->
            if (r.isSuccessful) r.body?.bytes() else null
        }
        bytes?.let { SkiaImage.makeFromEncoded(it).toComposeImageBitmap() }
            ?.also { bitmap ->
                synchronized(imageCache) {
                    if (bitmap.memoryBytes <= imageCacheLimit) imageCache[url] = bitmap
                    trimImageCache()
                }
            }
    } catch (e: Exception) {
        null
    }
}

/** Promedio de color de la portada, oscurecido para que el texto blanco se lea bien encima. */
private fun dominantColor(bmp: ImageBitmap): Color {
    val pm = bmp.toPixelMap()
    val stepX = (pm.width / 24).coerceAtLeast(1)
    val stepY = (pm.height / 24).coerceAtLeast(1)
    var r = 0f
    var g = 0f
    var b = 0f
    var n = 0
    var y = 0
    while (y < pm.height) {
        var x = 0
        while (x < pm.width) {
            val c = pm[x, y]
            r += c.red
            g += c.green
            b += c.blue
            n++
            x += stepX
        }
        y += stepY
    }
    if (n == 0) return Color(0xFF1B3A52)
    return Color(r / n * 0.55f, g / n * 0.55f, b / n * 0.55f)
}

@Composable
internal fun rememberCoverTint(artwork: ImageBitmap?): Color {
    val base = lerp(CardBg, Green, 0.12f)
    if (DesktopLayoutPreferences.reduceMotion) return base
    var coverColor by remember(artwork) { mutableStateOf<Color?>(null) }
    LaunchedEffect(artwork) {
        if (artwork != null) {
            coverColor = withContext(Dispatchers.Default) { dominantColor(artwork) }
        }
    }
    val tint by animateColorAsState(coverColor?.let { lerp(base, it, 0.5f) } ?: base, tween(500))
    return tint
}

private fun clock(ms: Long): String = java.text.SimpleDateFormat("HH:mm").format(java.util.Date(ms))

@Composable
private fun NuvoxTheme(palette: DesktopPalette, content: @Composable () -> Unit) {
    val light = when (DesktopLayoutPreferences.colorMode) {
        DesktopColorMode.DARK -> false
        DesktopColorMode.LIGHT -> true
        DesktopColorMode.SYSTEM -> !androidx.compose.foundation.isSystemInDarkTheme()
    }
    val foreground = if (light) Color(0xFF16211B) else Color.White
    val background = if (light) Color(0xFFF8FAF8) else palette.bg
    val rail = if (light) Color(0xFFEDF2EE) else palette.rail
    val card = if (light) Color(0xFFE6EDE8) else palette.card
    val accent = if (light) lerp(palette.accent, Color.Black, .58f) else palette.accent
    val muted = if (light) Color(0xFF46554C) else palette.muted
    val accentSurface = lerp(card, accent, if (light) .14f else .20f)
    val base = if (light) androidx.compose.material3.lightColorScheme() else darkColorScheme()
    MaterialTheme(
        colorScheme = base.copy(
            primary = accent,
            onPrimary = if (light) Color.White else Color.Black,
            primaryContainer = accentSurface,
            onPrimaryContainer = foreground,
            secondary = muted,
            onSecondary = background,
            secondaryContainer = accentSurface,
            onSecondaryContainer = foreground,
            background = background,
            onBackground = foreground,
            surface = background,
            onSurface = foreground,
            surfaceVariant = card,
            onSurfaceVariant = muted,
            surfaceTint = accent,
            surfaceContainerLowest = if (light) Color(0xFFE8EEEA) else lerp(rail, Color.Black, 0.22f),
            surfaceContainerLow = rail,
            surfaceContainer = card,
            surfaceContainerHigh = lerp(card, muted, 0.10f),
            surfaceContainerHighest = lerp(card, muted, 0.18f),
            outline = lerp(card, muted, 0.58f),
            outlineVariant = lerp(card, muted, 0.24f),
            error = if (light) Color(0xFFAB2424) else ErrorRed
        ),
        shapes = androidx.compose.material3.Shapes(
            extraSmall = RoundedCornerShape(palette.artworkCorner / 2),
            small = palette.artworkShape,
            medium = palette.panelShape,
            large = palette.panelShape,
            extraLarge = RoundedCornerShape(palette.corner + 6.dp)
        )
    ) {
        CompositionLocalProvider(LocalDesktopPalette provides palette, LocalContentColor provides foreground, content = content)
    }
}

/** Carga algo asíncrono y muestra ruedita / error / contenido. Se recarga si cambia [key]. */
@Composable
internal fun <T> Loader(key: Any, load: suspend () -> T, content: @Composable (T) -> Unit) {
    var state by remember(key) { mutableStateOf<Result<T>?>(null) }
    LaunchedEffect(key) {
        state = try {
            Result.success(load())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    val s = state
    when {
        s == null -> CircularProgressIndicator(color = Green)
        s.isFailure -> Text("No se pudo cargar: ${s.exceptionOrNull()?.message}", color = ErrorRed)
        else -> content(s.getOrThrow())
    }
}

internal fun fmt(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60)
}

@Composable
internal fun BackBar(title: String, onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) {
            DesktopIcon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
        }
        Text(title, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    Spacer(Modifier.height(8.dp))
}

@Composable
internal fun MediaCard(
    title: String,
    subtitle: String,
    thumbnail: String,
    wide: Boolean = false,
    round: Boolean = false,
    big: Boolean = false,
    songForMenu: Song? = null,
    player: PlayerController? = null,
    featured: Boolean = false,
    quickPlay: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    val palette = LocalDesktopPalette.current
    val panoramic = palette == DesktopPalette.OCEAN && !round
    val isWide = wide || panoramic
    val framed = palette == DesktopPalette.VIOLET
    val w = when {
        featured -> 250.dp
        panoramic -> if (big) 300.dp else 224.dp
        isWide -> if (big) 304.dp else 240.dp
        framed -> if (big) 218.dp else 172.dp
        else -> if (big) 190.dp else 152.dp
    }
    val h = if (featured) 188.dp else if (isWide) (w * 0.56f) else w
    val shape = if (featured) RoundedCornerShape(16.dp) else palette.panelShape
    Column(
        Modifier.width(w).clip(shape)
            .background(if (framed || featured) CardBg else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(if (framed && !featured) 9.dp else 0.dp)
    ) {
        Box(Modifier.fillMaxWidth().height(if (framed) h - 18.dp else h).clip(shape)) {
            RemoteImage(
                thumbnail,
                Modifier.fillMaxSize().clip(if (round) CircleShape else if (featured) shape else palette.artworkShape)
            )
            if (panoramic || featured) {
                Box(
                    Modifier.fillMaxSize().background(
                        if (featured) Brush.verticalGradient(
                            0.20f to Color.Transparent,
                            0.42f to Color(0x33000000),
                            0.58f to Color(0xB8000000),
                            0.79f to Color(0xEB050906),
                            1f to Color(0xFC050906)
                        ) else Brush.verticalGradient(listOf(Color.Transparent, Color(0x25000000), Color(0xEC07110B)))
                    )
                )
                Column(Modifier.align(Alignment.BottomStart).padding(start = 14.dp, bottom = 14.dp,
                    end = if (quickPlay != null) 56.dp else 14.dp)) {
                    Text(title, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (subtitle.isNotBlank()) Text(subtitle, color = Color(0xFFDBE5DD), fontSize = 12.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (quickPlay != null) {
                IconButton(quickPlay, Modifier.align(Alignment.BottomEnd).padding(8.dp).size(38.dp)
                    .clip(CircleShape).background(Green)) {
                    DesktopIcon(Icons.Filled.PlayArrow, "Reproducir $title", tint = MaterialTheme.colorScheme.onPrimary)
                }
            }
            if (songForMenu != null && player != null) {
                Box(Modifier.align(Alignment.TopEnd).padding(6.dp)) {
                    SongOptionsMenu(songForMenu, player) { openMenu ->
                        Box(
                            Modifier.size(30.dp).clip(CircleShape).background(Color(0xAA000000))
                                .clickable(role = Role.Button, onClick = openMenu),
                            contentAlignment = Alignment.Center
                        ) {
                            DesktopIcon(Icons.Filled.MoreVert, "Opciones de canción", Modifier.size(18.dp), tint = Color.White)
                        }
                    }
                }
            }
        }
        if (!panoramic && !featured) {
            Spacer(Modifier.height(8.dp))
            Text(title, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(subtitle, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp)
        }
    }
}

@Composable
internal fun SongRow(
    song: Song,
    number: Int?,
    isCurrent: Boolean,
    isFav: Boolean,
    onToggleFav: (() -> Unit)?,
    player: PlayerController? = null,
    onRemove: ((Song) -> Unit)? = null,
    onClick: () -> Unit
) {
    val downloads = LocalDownloads.current
    val podcasts = LocalPodcasts.current
    val epProgress = podcasts?.progressOf(song.videoId)
    val palette = LocalDesktopPalette.current
    Column(
        Modifier
            .fillMaxWidth()
            .clip(palette.panelShape)
            .background(if (isCurrent) MaterialTheme.colorScheme.primaryContainer else CardBg)
            .clickable(onClick = onClick)
            .padding(if (palette == DesktopPalette.NIGHT) 7.dp else 11.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (number != null) {
                Text("$number", color = Muted, modifier = Modifier.width(32.dp), fontSize = 14.sp)
            }
            val coverSize = if (palette == DesktopPalette.NIGHT) 42.dp else 52.dp
            val coverWidth = if (palette == DesktopPalette.OCEAN) 68.dp else coverSize
            RemoteImage(song.thumbnail, Modifier.size(coverWidth, coverSize).clip(palette.artworkShape))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    song.title,
                    fontWeight = FontWeight.Bold,
                    color = if (isCurrent) Green else TextMain,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(song.artist, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (song.durationSec > 0) Text(fmt(song.durationSec * 1000L), color = Muted, fontSize = 13.sp)
            else if (!song.durationText.isNullOrBlank()) Text(song.durationText, color = Muted, fontSize = 13.sp)
            if (downloads != null) {
                if (downloads.isDownloading(song.videoId)) {
                    CircularProgressIndicator(Modifier.padding(horizontal = 8.dp).size(16.dp), color = Green, strokeWidth = 2.dp)
                } else if (downloads.isDownloaded(song.videoId)) {
                    DesktopIcon(
                        Icons.Filled.DownloadDone,
                        contentDescription = "Descargada",
                        tint = Green,
                        modifier = Modifier.padding(horizontal = 8.dp).size(18.dp)
                    )
                }
            }
            if (onToggleFav != null) {
                IconButton(onClick = onToggleFav) {
                    DesktopIcon(
                        if (isFav) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = "Favorito",
                        tint = if (isFav) Green else Muted
                    )
                }
            }
            if (player != null) {
                SongOptionsMenu(song, player, onRemove) { openMenu ->
                    IconButton(onClick = openMenu) {
                        DesktopIcon(Icons.Filled.MoreVert, contentDescription = "Opciones de canción", tint = Muted)
                    }
                }
            }
        }
        if (epProgress != null && epProgress.fraction > 0f) {
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .weight(1f)
                        .height(4.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color(0xFF383838))
                ) {
                    Box(
                        Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(epProgress.fraction.coerceIn(0f, 1f))
                            .background(Green)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    if (epProgress.isFinished) "Terminado"
                    else "Quedan ${fmt(epProgress.remainingMs)}",
                    color = if (epProgress.isFinished) Green else Muted,
                    fontSize = 11.sp
                )
            }
        }
    }
}

@Composable
internal fun SongOptionsMenu(
    song: Song,
    player: PlayerController,
    onRemove: ((Song) -> Unit)? = null,
    trigger: @Composable (openMenu: () -> Unit) -> Unit
) {
    val downloads = LocalDownloads.current
    val podcasts = LocalPodcasts.current
    val progress = podcasts?.progressOf(song.videoId)
    val isEpisode = song.isPodcastEpisode || progress != null
    val hasVideo = song.videoId.isNotBlank()
    val hasArtist = !isEpisode && song.artist.isNotBlank()
    var expanded by remember(song.videoId) { mutableStateOf(false) }
    var addToPlaylist by remember(song.videoId) { mutableStateOf(false) }
    var requestedAlbum by remember(song.videoId) { mutableStateOf(false) }
    var album by remember(song.videoId) { mutableStateOf<SongAlbumInfo?>(null) }
    LaunchedEffect(song.videoId, requestedAlbum, isEpisode) {
        if (requestedAlbum && !isEpisode && hasVideo) {
            album = YTMusicApi.getSongAlbum(song.videoId)?.takeIf { it.browseId.isNotBlank() }
        }
    }
    if (addToPlaylist) AddToPlaylistDialog(song) { addToPlaylist = false }

    Box {
        trigger {
            requestedAlbum = true
            expanded = true
        }
        val dismiss = { expanded = false }
        DropdownMenu(expanded = expanded, onDismissRequest = dismiss) {
            SongMenuItem("Reproducir siguiente", Icons.Filled.SkipNext, dismiss) { player.playNext(song) }
            SongMenuItem("Agregar a la cola", Icons.AutoMirrored.Filled.QueueMusic, dismiss) { player.enqueue(song) }
            HorizontalDivider()
            if (song.toFav != null) {
                SongMenuItem("Agregar a una playlist", Icons.AutoMirrored.Filled.PlaylistAdd, dismiss) {
                    addToPlaylist = true
                }
            }
            if (!isEpisode && hasVideo) {
                SongMenuItem("Mix Inteligente", Icons.Rounded.AutoAwesome, dismiss, enabled = !player.generatingMix) {
                    player.startSmartMix(song)
                }
                SongMenuItem("Crear playlist Mix", Icons.AutoMirrored.Filled.PlaylistAdd, dismiss, enabled = !player.generatingMix) {
                    player.generateMix(song)
                }
            }
            if (downloads != null) {
                val downloaded = downloads.isDownloaded(song.videoId)
                val busy = downloads.isDownloading(song.videoId)
                SongMenuItem(
                    if (busy) "Descargando…" else if (downloaded) "Quitar descarga" else "Descargar",
                    if (downloaded) Icons.Filled.DownloadDone else Icons.Filled.Download,
                    dismiss,
                    enabled = !busy
                ) {
                    if (downloaded) downloads.remove(song.videoId) else downloads.download(song)
                }
            }
            if (isEpisode && podcasts != null) {
                val inLater = podcasts.isLater(song.videoId)
                SongMenuItem(
                    if (inLater) "Quitar de más tarde" else "Guardar episodio para más tarde",
                    if (inLater) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                    dismiss
                ) { podcasts.toggleLater(song.copy(isPodcastEpisode = true)) }
                if (progress != null && !progress.isFinished) {
                    SongMenuItem("Marcar como terminado", Icons.Filled.Check, dismiss) { podcasts.markFinished(song.videoId) }
                }
            }
            if (onRemove != null) {
                SongMenuItem("Quitar de esta lista", Icons.Filled.Delete, dismiss) { onRemove(song) }
            }
            if (hasArtist || hasVideo) {
                HorizontalDivider()
                if (hasArtist) {
                    SongMenuItem("Ir al artista", Icons.Filled.Person, dismiss) {
                        player.onOpenSongRoute?.invoke(Route.Artist(song.artist))
                    }
                }
                album?.takeUnless { isEpisode }?.let { info ->
                    SongMenuItem("Ir al álbum", Icons.Filled.Album, dismiss) {
                        player.onOpenSongRoute?.invoke(Route.Album(info.browseId, info.title, info.artist, info.thumbnail, info.artist))
                    }
                }
                if (hasVideo) {
                    SongMenuItem("Ver video en Tube", Icons.Filled.VideoLibrary, dismiss) {
                        if (isEpisode) player.onWatchPodcast?.invoke(song) else player.onWatchSongVideo?.invoke(song)
                    }
                    SongMenuItem("Copiar enlace", Icons.Filled.Link, dismiss) { player.copySongLink(song) }
                }
            }
        }
    }
}

@Composable
private fun SongMenuItem(
    label: String,
    icon: ImageVector,
    dismiss: () -> Unit,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    DropdownMenuItem(
        text = { Text(label) },
        leadingIcon = { Icon(icon, contentDescription = null) },
        enabled = enabled,
        onClick = {
            dismiss()
            onClick()
        }
    )
}

@Composable
internal fun SongList(
    songs: List<Song>,
    player: PlayerController,
    favs: FavoritesController,
    source: PlaySource,
    numbered: Boolean = false,
    onRemove: ((Song) -> Unit)? = null
) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        itemsIndexed(songs) { i, song ->
            SongRow(
                song = song,
                number = if (numbered) i + 1 else null,
                isCurrent = player.current?.videoId == song.videoId,
                isFav = favs.isFav(song.videoId),
                onToggleFav = favs.toggleOf(song), player = player, onRemove = onRemove
            ) { player.playQueue(songs, i, source) }
        }
    }
}

internal fun togglePartyWindowPlacement(current: WindowPlacement): WindowPlacement =
    if (current == WindowPlacement.Fullscreen) WindowPlacement.Floating else WindowPlacement.Fullscreen

internal fun resolveDesktopWindowPlacement(
    current: WindowPlacement,
    partyMode: Boolean,
    tubeFullscreen: Boolean,
    restoredPlacement: WindowPlacement = WindowPlacement.Floating
): WindowPlacement = when {
    tubeFullscreen -> WindowPlacement.Fullscreen
    !partyMode && current == WindowPlacement.Fullscreen ->
        if (restoredPlacement == WindowPlacement.Fullscreen) WindowPlacement.Floating else restoredPlacement
    else -> current
}

@Composable
private fun Modifier.bottomScrollFade(enabled: Boolean, canScrollForward: Boolean): Modifier {
    if (!enabled) return this
    val reducedMotion = DesktopLayoutPreferences.reduceMotion
    val fadeAlpha by animateFloatAsState(
        targetValue = if (canScrollForward) 1f else 0f,
        animationSpec = tween(if (reducedMotion) 0 else 220),
        label = "ScrollBottomFade"
    )
    if (fadeAlpha <= 0.01f) return this
    return this
        .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
        .drawWithContent {
            drawContent()
            val fadeHeight = 40.dp.toPx().coerceAtMost(size.height * 0.25f)
            if (fadeHeight > 0f) {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color.Black, Color.Black.copy(alpha = 1f - 0.90f * fadeAlpha)),
                        startY = size.height - fadeHeight,
                        endY = size.height
                    ),
                    topLeft = Offset(0f, size.height - fadeHeight),
                    size = Size(size.width, fadeHeight),
                    blendMode = BlendMode.DstIn
                )
            }
        }
}

private data class PartyAmbientColors(val topTint: Color, val midTint: Color, val bottomTint: Color, val glowTint: Color)

@Composable
private fun rememberPartyAmbientColors(artwork: ImageBitmap?): PartyAmbientColors {
    val reducedMotion = DesktopLayoutPreferences.reduceMotion
    val baseTop = lerp(CardBg, Green, 0.16f)
    val baseGlow = lerp(Green, TextMain, 0.15f)
    var coverColor by remember { mutableStateOf<Color?>(null) }
    LaunchedEffect(artwork) {
        coverColor = if (artwork == null) {
            null
        } else {
            withContext(Dispatchers.Default) { dominantColor(artwork) }
        }
    }
    val targetTop = coverColor?.let { lerp(baseTop, it, 0.65f) } ?: baseTop
    val targetMid = lerp(Bg, targetTop, 0.42f)
    val targetBottom = lerp(RailBg, targetTop, 0.16f)
    val targetGlow = coverColor?.let { lerp(it, Green, 0.26f) } ?: baseGlow
    val duration = if (reducedMotion) 0 else 750
    val top by animateColorAsState(targetTop, tween(duration), label = "PartyTopTint")
    val mid by animateColorAsState(targetMid, tween(duration), label = "PartyMidTint")
    val bottom by animateColorAsState(targetBottom, tween(duration), label = "PartyBottomTint")
    val glow by animateColorAsState(targetGlow, tween(duration), label = "PartyGlowTint")
    return PartyAmbientColors(top, mid, bottom, glow)
}

@Composable
private fun PartyScreen(
    player: PlayerController,
    isFullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    onExit: () -> Unit
) {
    val artwork = rememberPlaybackArtwork(player.current)
    val ambient = rememberPartyAmbientColors(artwork.bitmap)
    val palette = LocalDesktopPalette.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val radialRadius = with(LocalDensity.current) {
            (maxOf(maxWidth, maxHeight).toPx() * 0.90f).coerceAtLeast(750f)
        }
        val background = when (palette) {
            DesktopPalette.NIGHT -> Brush.verticalGradient(listOf(ambient.topTint, ambient.midTint, ambient.bottomTint))
            DesktopPalette.VIOLET -> Brush.radialGradient(
                listOf(ambient.topTint, ambient.midTint, ambient.bottomTint),
                radius = radialRadius
            )
            DesktopPalette.OCEAN -> Brush.horizontalGradient(listOf(ambient.bottomTint, ambient.midTint, ambient.topTint))
        }
        val wide = maxWidth >= 760.dp
        val showFullscreenLabel = maxWidth >= 620.dp
        val queueWidth = (maxWidth * 0.34f).coerceIn(300.dp, 420.dp)
        val fullscreenLabel = if (isFullscreen) "Salir de pantalla completa" else "Pantalla completa"
        Column(
            Modifier.fillMaxSize().background(background).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DesktopIcon(Icons.Filled.AutoAwesome, contentDescription = null, tint = Green)
                Text("Modo Fiesta", Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
                OutlinedButton(
                    onClick = onToggleFullscreen,
                    modifier = Modifier.semantics { contentDescription = fullscreenLabel }
                ) {
                    DesktopIcon(
                        if (isFullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    if (showFullscreenLabel) {
                        Spacer(Modifier.width(6.dp))
                        Text(fullscreenLabel)
                    }
                }
                OutlinedButton(onClick = onExit) {
                    DesktopIcon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Salir de Fiesta")
                }
            }
            if (wide) {
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    val sideModifier = Modifier.width(queueWidth).fillMaxHeight()
                    if (palette == DesktopPalette.OCEAN) PartySidePanel(player, sideModifier)
                    PartyNowPlaying(player, artwork, ambient.glowTint, onExit, Modifier.weight(1f).fillMaxHeight())
                    if (palette != DesktopPalette.OCEAN) PartySidePanel(player, sideModifier)
                }
            } else {
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    PartyNowPlaying(player, artwork, ambient.glowTint, onExit, Modifier.fillMaxWidth().height(560.dp))
                    PartySidePanel(player, Modifier.fillMaxWidth().height(420.dp))
                }
            }
        }
    }
}

@Composable
private fun PartySidePanel(player: PlayerController, modifier: Modifier = Modifier) {
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Cola de reproducción, 1 = Letra sincronizada
    val palette = LocalDesktopPalette.current
    val reducedMotion = DesktopLayoutPreferences.reduceMotion
    val outline = MaterialTheme.colorScheme.outlineVariant
    Column(
        modifier
            .clip(palette.panelShape)
            .background(RailBg.copy(alpha = 0.84f))
            .border(1.dp, outline.copy(alpha = 0.55f), palette.panelShape)
    ) {
        BoxWithConstraints(
            Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 4.dp)
        ) {
            val fullLabels = maxWidth >= 324.dp
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(CardBg.copy(alpha = 0.72f))
                    .border(1.dp, outline.copy(alpha = 0.45f), CircleShape)
                    .padding(4.dp)
                    .selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                PartyPanelTab(
                    selected = selectedTab == 0,
                    icon = Icons.AutoMirrored.Filled.QueueMusic,
                    label = if (fullLabels) "Cola de reproducción" else "Cola",
                    fullDescription = "Cola de reproducción",
                    modifier = Modifier.weight(1f),
                    onClick = { selectedTab = 0 }
                )
                PartyPanelTab(
                    selected = selectedTab == 1,
                    icon = Icons.Filled.Mic,
                    label = if (fullLabels) "Letra sincronizada" else "Letra",
                    fullDescription = "Letra sincronizada",
                    modifier = Modifier.weight(1f),
                    onClick = { selectedTab = 1 }
                )
            }
        }
        AnimatedContent(
            targetState = selectedTab,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            transitionSpec = {
                if (reducedMotion) fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                else fadeIn(tween(180)) togetherWith fadeOut(tween(140))
            },
            label = "PartySidePanelTab"
        ) { tab ->
            when (tab) {
                0 -> QueuePanel(
                    player = player,
                    modifier = Modifier.fillMaxSize(),
                    showHeader = false,
                    transparentBackground = true,
                    fadeBottom = true
                )
                else -> LyricsPanel(
                    player = player,
                    modifier = Modifier.fillMaxSize(),
                    showHeader = false,
                    transparentBackground = true,
                    fadeBottom = true
                )
            }
        }
    }
}

@Composable
private fun PartyPanelTab(
    selected: Boolean,
    icon: ImageVector,
    label: String,
    fullDescription: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier
            .clip(CircleShape)
            .background(if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .semantics { contentDescription = fullDescription }
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
    ) {
        DesktopIcon(
            icon,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = if (selected) Green else Muted
        )
        Text(
            label,
            color = if (selected) TextMain else Muted,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun PartyNowPlaying(
    player: PlayerController,
    artwork: PlaybackArtwork,
    glowTint: Color,
    onExit: () -> Unit,
    modifier: Modifier
) {
    val song = player.current
    val palette = LocalDesktopPalette.current
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        if (song == null) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                DesktopIcon(Icons.Filled.MusicNote, contentDescription = null, tint = Green, modifier = Modifier.size(56.dp))
                Text("Elegí una canción para empezar", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                Button(onClick = onExit) { Text("Volver a Nuvox") }
            }
        } else {
            val panoramic = palette == DesktopPalette.OCEAN
            val coverSize = minOf(maxWidth - 48.dp, (maxHeight - 332.dp).coerceAtLeast(144.dp), 380.dp)
                .coerceAtLeast(0.dp)
            val coverWidth = if (panoramic) (coverSize * 1.65f).coerceAtMost(maxWidth - 48.dp).coerceAtLeast(0.dp) else coverSize
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .padding(14.dp)
                        .drawBehind {
                            val pad = 32.dp.toPx()
                            val radius = maxOf(size.width, size.height) * 0.64f
                            if (radius > 0f) {
                                drawRect(
                                    brush = Brush.radialGradient(
                                        colors = listOf(
                                            glowTint.copy(alpha = 0.44f),
                                            glowTint.copy(alpha = 0.16f),
                                            Color.Transparent
                                        ),
                                        center = center,
                                        radius = radius
                                    ),
                                    topLeft = Offset(-pad, -pad),
                                    size = Size(size.width + 2f * pad, size.height + 2f * pad)
                                )
                            }
                        }
                        .shadow(
                            elevation = 24.dp,
                            shape = palette.panelShape,
                            clip = false,
                            ambientColor = glowTint,
                            spotColor = glowTint
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    PlaybackCover(artwork, Modifier.size(coverWidth, coverSize), panoramic = panoramic, featured = true)
                }
                Column(
                    Modifier.widthIn(max = 580.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    var showPipelineOverlay by remember { mutableStateOf(false) }
                    Text(
                        song.title,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (song.artist.isNotBlank()) {
                        Text(song.artist, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    AudioQualitySummaryBadge(
                        quality = player.audioQualityInfo,
                        onClick = { showPipelineOverlay = true },
                        compact = false,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                    player.message?.let { Text(it, color = ErrorRed) }
                    if (showPipelineOverlay) {
                        DesktopAudioPipelineOverlay(
                            songTitle = song.title,
                            songArtist = song.artist,
                            quality = player.audioQualityInfo,
                            telemetry = player.liveAudioTelemetry,
                            equalizerState = DesktopPreferences.equalizerState,
                            customProfiles = DesktopPreferences.equalizerCustomProfiles,
                            normalizeVolume = DesktopLayoutPreferences.normalizeVolume,
                            onDismiss = { showPipelineOverlay = false }
                        )
                    }
                }
                PlaybackProgress(player, Modifier.widthIn(max = 500.dp).fillMaxWidth())
                PartyControls(player)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(onClick = player::toggleMute) {
                        DesktopIcon(
                            if (player.muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = if (player.muted) "Activar sonido" else "Silenciar",
                            tint = if (player.muted) Green else Muted
                        )
                    }
                    SlimSlider(
                        value = player.volume,
                        onValueChange = player::setVolumeLevel,
                        valueRange = 0f..100f,
                        trackHeight = 4.dp,
                        thumbRadius = 5.dp,
                        scrollStep = 5f,
                        modifier = Modifier.width(124.dp).semantics { contentDescription = "Volumen" }
                    )
                }
            }
        }
    }
}

@Composable
private fun PartyControls(player: PlayerController) {
    val palette = LocalDesktopPalette.current
    Row(
        Modifier.clip(palette.panelShape).background(CardBg.copy(alpha = 0.72f)).padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = player::toggleShuffle) {
            DesktopIcon(
                Icons.Filled.Shuffle,
                contentDescription = if (player.shuffle) "Desactivar aleatorio" else "Activar aleatorio",
                tint = if (player.shuffle) Green else Muted
            )
        }
        IconButton(onClick = player::previous, enabled = !player.loading) {
            DesktopIcon(Icons.Filled.SkipPrevious, contentDescription = "Anterior", modifier = Modifier.size(30.dp))
        }
        Button(
            onClick = player::togglePlay,
            enabled = !player.loading,
            modifier = Modifier.size(64.dp),
            shape = palette.artworkShape,
            contentPadding = PaddingValues(0.dp)
        ) {
            if (player.loading) {
                CircularProgressIndicator(Modifier.size(26.dp), color = Green, strokeWidth = 2.dp)
            } else {
                DesktopIcon(
                    if (player.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (player.isPlaying) "Pausar" else "Reproducir",
                    modifier = Modifier.size(36.dp)
                )
            }
        }
        IconButton(onClick = { player.next() }) {
            DesktopIcon(Icons.Filled.SkipNext, contentDescription = "Siguiente", modifier = Modifier.size(30.dp))
        }
        IconButton(onClick = player::cycleLoop) {
            DesktopIcon(
                if (player.loop == Loop.ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                contentDescription = when (player.loop) {
                    Loop.OFF -> "Repetición desactivada"
                    Loop.ALL -> "Repetir cola"
                    Loop.ONE -> "Repetir canción"
                },
                tint = if (player.loop == Loop.OFF) Muted else Green
            )
        }
    }
}

@Composable
private fun PlaybackProgress(player: PlayerController, modifier: Modifier = Modifier) {
    val duration = player.lengthMs
    val canSeek = duration > 0 && !player.loading && player.current != null
    var drag by remember(player.current, player.index) { mutableStateOf<Float?>(null) }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        val elapsed = drag?.let { (it * duration).toLong() } ?: player.positionMs
        Text(fmt(elapsed), fontSize = 12.sp, color = Muted)
        SlimSlider(
            value = if (canSeek) drag ?: (player.positionMs.toFloat() / duration).coerceIn(0f, 1f) else 0f,
            onValueChange = { drag = it },
            onValueChangeFinished = {
                if (canSeek) drag?.let { player.seekTo((it * duration).toLong()) }
                drag = null
            },
            enabled = canSeek,
            trackHeight = 4.dp,
            thumbRadius = 6.dp,
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                .semantics { contentDescription = "Posición de reproducción" }
        )
        Text(if (duration > 0) fmt(duration) else "–:––", fontSize = 12.sp, color = Muted)
    }
}

@Composable
internal fun PlayButton(text: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)
    ) {
        DesktopIcon(Icons.Filled.PlayArrow, contentDescription = null)
        Spacer(Modifier.width(6.dp))
        Text(text, fontWeight = FontWeight.Bold)
    }
}

// ───────────────────────────── Estructura general ─────────────────────────────

@Composable
private fun App(
    owner: java.awt.Window,
    player: PlayerController,
    favs: FavoritesController,
    account: AccountController,
    selectedPalette: DesktopPalette,
    paletteError: Boolean,
    onPalette: (DesktopPalette) -> Unit,
    selectedLogo: DesktopLogo,
    logoError: Boolean,
    onLogo: (DesktopLogo) -> Unit,
    partyMode: Boolean,
    onPartyMode: (Boolean) -> Unit,
    isFullscreen: Boolean = false,
    onToggleFullscreen: () -> Unit = {},
    tubeFullscreen: Boolean = false,
    onTubeFullscreen: (Boolean) -> Unit = {},
    onToggleMiniPlayer: () -> Unit = {},
    focusSearchTick: Int,
    navigationShortcut: DesktopShortcut?,
    onShortcutHandled: () -> Unit,
    resetResult: DesktopResetResult?,
    onFactoryReset: (Boolean, List<DesktopResetDownload>) -> String?,
) {
    var showAccount by remember { mutableStateOf(false) }
    var showConnectDialog by remember { mutableStateOf(false) }
    val connectScope = rememberCoroutineScope()
    val connectController = remember(player) { DesktopConnectController(player, connectScope) }
    DisposableEffect(connectController) { onDispose { connectController.close() } }
    var showWelcomeCover by remember {
        mutableStateOf(
            shouldShowWelcomeCover(
                hasSeen = DesktopPreferences.hasSeenWelcomeCover,
                showOnStartup = DesktopPreferences.showWelcomeOnStartup
            )
        )
    }
    var welcomeShowOnStartup by remember { mutableStateOf(DesktopPreferences.showWelcomeOnStartup) }
    var resetNotice by remember { mutableStateOf(resetResult?.let { Notice(it.message, it.failures > 0) }) }
    StartupUpdateNotice(
        dataDir,
        UpdatePlatform.DESKTOP,
        System.getProperty("nuvox.desktop.version"),
        visible = !showAccount && !showWelcomeCover
    )
    var panel by remember { mutableStateOf(0) } // 0 = nada, 1 = cola, 2 = letra
    var section by remember { mutableStateOf(DesktopLayoutPreferences.lastSection.takeIf { DesktopLayoutPreferences.restoreSession } ?: 0) }
    var stack by remember { mutableStateOf<List<Route>>(emptyList()) }
    val sidebarMode = DesktopLayoutPreferences.sidebarMode
    val musicSidebar = remember(sidebarMode) { DesktopSidebarState() }
    val tubeSidebar = remember(sidebarMode) { DesktopSidebarState() }
    val history = remember { mutableStateListOf<Pair<Int, List<Route>>>() }
    val forward = remember { mutableStateListOf<Pair<Int, List<Route>>>() }
    fun navigate(destination: Int, routes: List<Route> = emptyList()) {
        if (section == destination && stack == routes) return
        history.add(section to stack)
        forward.clear()
        section = destination
        stack = routes
    }
    fun traverse(from: MutableList<Pair<Int, List<Route>>>, to: MutableList<Pair<Int, List<Route>>>): Boolean {
        val (destination, routes) = from.lastOrNull() ?: return false
        from.removeAt(from.lastIndex)
        to.add(section to stack)
        section = destination
        stack = routes
        return true
    }
    LaunchedEffect(navigationShortcut) {
        val command = navigationShortcut ?: return@LaunchedEffect
        command.section?.let { navigate(it) }
        if (command == DesktopShortcut.SIDEBAR) {
            when {
                section == 4 && stack.isEmpty() -> tubeSidebar.toggle()
                section in 0..3 -> { musicSidebar.toggle(); panel = 0 }
            }
        }
        onShortcutHandled()
    }
    val open: (Route) -> Unit = { navigate(section, stack + it) }
    val back: () -> Unit = {
        val previous = history.lastOrNull()
        if (previous != null) traverse(history, forward) else stack = stack.dropLast(1)
    }
    LaunchedEffect(DesktopLayoutPreferences.restoreSession) {
        if (DesktopLayoutPreferences.restoreSession) {
            snapshotFlow { section }.collect { DesktopLayoutPreferences.saveLastSection(it) }
        }
    }

    // Buscador global (siempre arriba). Al buscar, se va a la sección Buscar y se ejecuta la búsqueda.
    val downloads = LocalDownloads.current
    val focusManager = LocalFocusManager.current
    val musicSearch = remember { GlobalSearchState() }
    val tubeSearch = remember { GlobalSearchState() }
    val searchState = if (section == 4 && stack.isEmpty()) tubeSearch else musicSearch
    val searchHistory by remember { SearchHistoryStore.getRecentSearches(dataDir) }.collectAsState(initial = emptyList())
    var pendingSearch by remember { mutableStateOf<PendingSearch?>(null) }
    var pendingTubeSearch by remember { mutableStateOf<PendingSearch?>(null) }
    var searchSeq by remember { mutableStateOf(0) }
    var handledSearchFocus by remember { mutableIntStateOf(0) }
    val tubeState = account.tubeState
    val watchVideo by rememberUpdatedState<(Song) -> Unit>({ song ->
        val originSection = section
        val originStack = stack
        player.pauseForVideo()
        searchState.listOpen = false
        tubeState.videoRequest = TubeVideoRequest(
            song.asTubeVideo(),
            onBack = { section = originSection; stack = originStack },
            onAudio = { videoPosition ->
                player.resumeFromVideo(song, videoPosition, PlaySource(song.artist, originSection, originStack.lastOrNull()))
            }
        )
        section = 4
        stack = emptyList()
    })
    DisposableEffect(player) {
        player.onWatchPodcast = { watchVideo(it.copy(isPodcastEpisode = true)) }
        player.onWatchSongVideo = { watchVideo(it) }
        player.onOpenSongRoute = open
        onDispose {
            player.onWatchPodcast = null
            player.onWatchSongVideo = null
            player.onOpenSongRoute = null
        }
    }
    var tubeWatching by remember { mutableStateOf(false) }
    var karaokeMode by remember { mutableStateOf(false) }
    var expandedPlayer by remember { mutableStateOf(false) }
    var spotifyImportLink by remember { mutableStateOf<String?>(null) }
    spotifyImportLink?.let { link ->
        PlaylistImportDialog(
            context = dataDir,
            initialLink = link,
            startImmediately = link.isNotBlank(),
            dialogModifier = Modifier.widthIn(min = 520.dp, max = 720.dp),
            existingDownloads = downloads?.items,
            coverImage = { url, mod -> RemoteImage(url, mod) },
            onDownloadSelected = { preview, selected, subfolder ->
                downloads?.startLinkBatchDownload(preview, selected, subfolder)
                navigate(2, listOf(Route.Downloads))
            },
            onDismiss = { spotifyImportLink = null }
        )
    }
    val submitSearch: (String) -> Unit = { q ->
        val text = q.trim()
        if (text.isNotEmpty()) {
            searchState.text = text
            searchState.listOpen = false
            if (section == 4 && stack.isEmpty()) {
                searchSeq += 1
                pendingTubeSearch = PendingSearch(text, searchSeq)
            } else if (MediaLinkImporter.detectLink(text) != null) {
                spotifyImportLink = text
            } else {
                searchSeq += 1
                pendingSearch = PendingSearch(text, searchSeq)
                navigate(1)
            }
        }
    }

    if (partyMode) {
        PartyScreen(
            player = player,
            isFullscreen = isFullscreen,
            onToggleFullscreen = onToggleFullscreen,
            onExit = { onPartyMode(false) }
        )
        return
    }

    val tubeVisible = section == 4 && stack.isEmpty()
    val tubeWatchVisible = tubeWatching && tubeVisible
    val tubeFullVisible = tubeFullscreen && tubeWatchVisible
    LaunchedEffect(tubeFullscreen, tubeVisible) {
        if (tubeFullscreen && !tubeVisible) onTubeFullscreen(false)
    }
    LaunchedEffect(player.current == null, tubeWatchVisible) {
        if (player.current == null || tubeWatchVisible) expandedPlayer = false
    }
    LaunchedEffect(focusSearchTick) {
        if (focusSearchTick != handledSearchFocus) {
            if (tubeWatching && section == 4) navigate(1)
            else if (!tubeVisible && (section != 1 || stack.isNotEmpty())) navigate(1)
        }
    }
    val artwork = rememberPlaybackArtwork(player.current)
    val tint = rememberCoverTint(artwork.bitmap)
    if (karaokeMode) {
        DesktopKaraokeScreen(
            player = player,
            artwork = artwork.bitmap,
            onExit = { karaokeMode = false }
        )
        return
    }
    val palette = LocalDesktopPalette.current
    val dismissWelcomeCover: (Boolean) -> Unit = { openImport ->
        runCatching {
            DesktopPreferences.updateWelcomeCover(
                hasSeen = true,
                showOnStartup = welcomeShowOnStartup
            )
        }
        showWelcomeCover = false
        if (openImport) spotifyImportLink = ""
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(Bg)
        .then(if (DesktopLayoutPreferences.thinWindowBorder && !tubeFullVisible) Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant) else Modifier)
        .onPreviewKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            if (showWelcomeCover) {
                return@onPreviewKeyEvent when (event.key) {
                    Key.Escape, Key.Enter, Key.NumPadEnter -> {
                        dismissWelcomeCover(false)
                        true
                    }
                    else -> false
                }
            }
            when {
                expandedPlayer && event.key == Key.Escape -> { expandedPlayer = false; true }
                event.isAltPressed && event.key == Key.DirectionLeft -> traverse(history, forward)
                event.isAltPressed && event.key == Key.DirectionRight -> traverse(forward, history)
                event.isCtrlPressed && event.key == Key.Four -> { onPartyMode(true); true }
                event.isCtrlPressed && event.key == Key.Seven -> { navigate(1); true }
                else -> false
            }
        }
    ) {
        val libraryWidth = (maxWidth * 0.21f).coerceIn(150.dp, 264.dp)
        val detailWidth = (maxWidth * 0.27f).coerceIn(220.dp, 355.dp)
        val contentInset = if (maxWidth >= 1000.dp) 24.dp else 12.dp
        val musicPanelVisible = section in 0..3 && (panel == 0 || maxWidth >= 900.dp)
        Column(Modifier.fillMaxSize()) {
            if (!tubeWatchVisible) DesktopTopBar(
                section, account, onAccount = { showAccount = true },
                onParty = { searchState.listOpen = false; onPartyMode(true) },
                onSelect = { navigate(it) },
                onDownloads = { navigate(2, listOf(Route.Downloads)) },
                onImportLink = { spotifyImportLink = "" },
                connectEnabled = connectController.enabled,
                connectCount = connectController.sessions.size,
                onConnect = { showConnectDialog = true }
            ) {
                GlobalSearchBar(
                    state = searchState,
                    focusTick = focusSearchTick.takeIf { it != handledSearchFocus },
                    onFocusHandled = { handledSearchFocus = it },
                    onFocusGained = {
                        if (!tubeVisible && (section != 1 || stack.isNotEmpty())) {
                            navigate(1)
                        }
                    },
                    onBrowseClick = if (tubeVisible) null else {
                        {
                            musicSearch.text = ""
                            musicSearch.listOpen = false
                            pendingSearch = null
                            focusManager.clearFocus()
                            navigate(1)
                        }
                    },
                    onSubmit = submitSearch,
                    placeholder = if (tubeVisible) "Buscar en Tube" else "Buscar música, podcasts, audiolibros…",
                    onClear = {
                        if (tubeVisible) {
                            searchSeq += 1
                            pendingTubeSearch = PendingSearch("", searchSeq)
                        } else {
                            pendingSearch = null
                            if (section != 1 || stack.isNotEmpty()) navigate(1)
                        }
                    }
                )
            }
            Row(Modifier.weight(1f).fillMaxWidth()) {
                if (musicPanelVisible) {
                    DesktopContextPanel(libraryWidth, musicSidebar) { modifier ->
                        PlaylistsPanel(
                            favs = favs,
                            account = account,
                            modifier = modifier,
                            open = { route -> navigate(section, listOf(route)) },
                            onImportSpotify = { spotifyImportLink = "" },
                            goLiked = { navigate(2) }
                        )
                    }
                }
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(
                            when (palette) {
                                DesktopPalette.NIGHT -> Brush.verticalGradient(listOf(RailBg, Bg), endY = 340f)
                                DesktopPalette.VIOLET -> Brush.radialGradient(listOf(tint, Bg), radius = 840f)
                                DesktopPalette.OCEAN -> Brush.horizontalGradient(listOf(tint, Bg))
                            }
                        )
                ) {
                    Column(
                        Modifier.fillMaxSize()
                            .then(if (tubeVisible) Modifier.background(if (tubeFullVisible) Color.Black else Bg) else Modifier)
                            .padding(
                                horizontal = if (tubeFullVisible) 0.dp else contentInset,
                                vertical = if (tubeFullVisible) 0.dp else 16.dp
                            )
                    ) {
                        if (!tubeWatchVisible) {
                            resetNotice?.let { NoticeBar(it, autoDismiss = false) { resetNotice = null } }
                            downloads?.notice?.let { n -> NoticeBar(n) { downloads.clearNotice() } }
                            player.songActionNotice?.let { NoticeBar(it, onClose = player::clearSongActionNotice) }
                            if (!tubeVisible) Spacer(Modifier.height(16.dp))
                        }
                        Box(Modifier.weight(1f).fillMaxWidth()) {
                            val route = stack.lastOrNull()
                            if (route != null) {
                                key(route) {
                                    DetailHost(
                                        route = route,
                                        player = player,
                                        favs = favs,
                                        account = account,
                                        open = open,
                                        back = back,
                                        onOpenLogin = { showAccount = true },
                                        onImportLink = { spotifyImportLink = "" }
                                    )
                                }
                            } else {
                                when (section) {
                                    0 -> key(account.version) {
                                        HomeScreen(player, favs, open) { navigate(it) }
                                    }
                                    1 -> DesktopSearchScreen(
                                        player = player,
                                        favs = favs,
                                        open = open,
                                        goSection = { navigate(it) },
                                        searchState = musicSearch,
                                        pending = pendingSearch,
                                        onImportSpotify = { spotifyImportLink = it },
                                        onPendingConsumed = { pendingSearch = null }
                                    )
                                    5 -> {
                                        val tubeDownloads = remember(tubeState.revision) { tubeState.library.downloads() }
                                        val downloadPaths = downloads?.items.orEmpty().map { it.localPath } +
                                            tubeDownloads.mapNotNull { it.localPath }
                                        val canDelete = downloads?.pending.isNullOrEmpty() && tubeState.pending.isEmpty() &&
                                            downloads?.isDownloaded(player.current?.videoId.orEmpty()) != true
                                        DesktopSettings(
                                            dir = dataDir,
                                            equalizerAvailable = player.equalizerAvailable,
                                            equalizerState = DesktopPreferences.equalizerState,
                                            equalizerCustomProfiles = DesktopPreferences.equalizerCustomProfiles,
                                            onEqualizerEnabled = player::setEqualizerEnabled,
                                            onEqualizerPreset = player::selectEqualizerPreset,
                                            onBandChange = player::setEqualizerBand,
                                            onEqualizerPreamp = player::setEqualizerPreamp,
                                            onEqualizerAutoPreamp = player::setEqualizerAutoPreamp,
                                            onEqualizerBassBoost = player::setEqualizerBassBoost,
                                            onEqualizerStereoWidth = player::setEqualizerStereoWidth,
                                            onEqualizerVocalAttenuation = player::setVocalAttenuation,
                                            onSaveEqualizerProfile = player::saveEqualizerProfile,
                                            onRenameEqualizerProfile = player::renameEqualizerProfile,
                                            onDeleteEqualizerProfile = player::deleteEqualizerProfile,
                                            onResetEqualizer = player::resetEqualizer,
                                            selectedPalette = selectedPalette,
                                            paletteError = paletteError,
                                            onPalette = onPalette,
                                            selectedLogo = selectedLogo,
                                            logoError = logoError,
                                            onLogo = onLogo,
                                            onImportSpotify = { spotifyImportLink = "" },
                                            onShowWelcomeCover = {
                                                welcomeShowOnStartup = DesktopPreferences.showWelcomeOnStartup
                                                showWelcomeCover = true
                                            },
                                            downloadPaths = downloadPaths, canDeleteDownloads = canDelete,
                                            onDeleteDownloads = {
                                                if (canDelete) {
                                                    downloads?.removeAll()
                                                    tubeDownloads.forEach(tubeState::delete)
                                                }
                                            },
                                            factoryResetReady = !account.busy && downloads?.pending.isNullOrEmpty() && tubeState.pending.isEmpty(),
                                            onFactoryReset = { include ->
                                                val files = downloads?.items.orEmpty().map { DesktopResetDownload(it.videoId, it.localPath) } +
                                                    tubeDownloads.mapNotNull { video -> video.localPath?.let { DesktopResetDownload(video.id, it) } }
                                                onFactoryReset(include, files)
                                            },
                                            onProbeHiFiMirror = player::probeHiFiMirror,
                                            onRefreshHiFiMirrors = player::refreshHiFiMirrors,
                                            onCustomHiFiMirrorChanged = player::onCustomHiFiMirrorChanged,
                                            accountContent = {
                                                AccountSettingsContent(account) { showAccount = true }
                                            }
                                        )
                                    }
                                    4 -> TubeDesktop(tubeState, owner, onWatching = { tubeWatching = it },
                                        onVideo = player::pauseForVideo, resumePosition = player::videoResumePosition,
                                        onAudio = { video, position, podcast ->
                                            val isPodcast = podcast || EpisodeProgressStore.get(dataDir, video.id) != null
                                            player.resumeFromVideo(video.asDesktopSong(isPodcast), position, PlaySource("Nuvox Tube", section = 4))
                                        }, onDownloadAudio = { downloads?.download(it.asDesktopSong()) },
                                        sidebar = tubeSidebar, pendingSearch = pendingTubeSearch, onSearchConsumed = { pendingTubeSearch = null },
                                        onQueryCleared = { tubeSearch.text = "" },
                                        isFullScreen = tubeFullscreen, onFullScreenChange = onTubeFullscreen,
                                        onMiniPlayer = onToggleMiniPlayer)
                                    2 -> LibraryScreen(player, favs, open)
                                    else -> key(account.version) { DesktopExploreScreen(player, open) }
                                }
                            }
                        }
                    }
                    // Desplegable del buscador: va DESPUÉS del contenido para dibujarse encima.
                    if (!tubeWatchVisible && !tubeVisible && !(section == 1 && stack.isEmpty())) SearchSuggestions(searchState, searchHistory) { q ->
                        focusManager.clearFocus()
                        submitSearch(q)
                    }
                }
                if (!tubeWatchVisible) when (panel) {
                    1 -> QueuePanel(player, Modifier.width(detailWidth).fillMaxHeight())
                    2 -> LyricsPanel(
                        player = player,
                        modifier = Modifier.width(detailWidth).fillMaxHeight(),
                        onOpenKaraoke = { karaokeMode = true }
                    )
                }
            }
            if (!tubeWatchVisible && showAccount) AccountDialog(account) { showAccount = false }
            if (!tubeWatchVisible && showConnectDialog) {
                DesktopConnectDialog(controller = connectController) { showConnectDialog = false }
            }
            if (!tubeWatchVisible && player.current != null) PlayerBar(
                player = player,
                favs = favs,
                artwork = artwork,
                panel = panel,
                onPanel = { panel = if (panel == it) 0 else it },
                onExpand = { expandedPlayer = true },
                onOpenKaraoke = { karaokeMode = true },
                onOpenRoute = { r -> navigate(section, listOf(r)) },
                connectEnabled = connectController.enabled,
                connectCount = connectController.sessions.size,
                onOpenConnect = { showConnectDialog = true }
            ) { src ->
                when {
                    src.route != null -> navigate(src.section ?: section, listOf(src.route))
                    src.section != null -> navigate(src.section)
                }
            }
        }
        val reducedMotion = DesktopLayoutPreferences.reduceMotion
        AnimatedVisibility(
            visible = expandedPlayer && !tubeWatchVisible && player.current != null,
            enter = if (reducedMotion) fadeIn(tween(0)) else slideInVertically(tween(260)) { it / 5 } + fadeIn(tween(220)),
            exit = if (reducedMotion) fadeOut(tween(0)) else slideOutVertically(tween(220)) { it / 5 } + fadeOut(tween(180))
        ) {
            DesktopExpandedPlayer(
                player = player,
                favs = favs,
                artwork = artwork,
                initialSideTab = if (panel == 1) ExpandedPlayerSideTab.QUEUE else ExpandedPlayerSideTab.LYRICS,
                onCollapse = { expandedPlayer = false },
                onOpenKaraoke = { karaokeMode = true },
                onOpenRoute = { r -> navigate(section, listOf(r)) },
                onSourceClick = { src ->
                    when {
                        src.route != null -> navigate(src.section ?: section, listOf(src.route))
                        src.section != null -> navigate(src.section)
                    }
                }
            )
        }
        if (showWelcomeCover) {
            val welcomeFocus = remember { FocusRequester() }
            LaunchedEffect(Unit) { welcomeFocus.requestFocus() }
            WelcomeCoverScreen(
                config = remember { nuvoxDesktopWelcomeConfig(System.getProperty("nuvox.desktop.version")) },
                logo = {
                    Image(
                        painter = BitmapPainter(useResource(selectedLogo.resource, ::loadImageBitmap)),
                        contentDescription = "Logo de Nuvox",
                        modifier = Modifier.size(68.dp)
                    )
                },
                showOnStartup = welcomeShowOnStartup,
                onShowOnStartupChange = { welcomeShowOnStartup = it },
                onPrimaryAction = { dismissWelcomeCover(false) },
                onSecondaryAction = { dismissWelcomeCover(true) },
                modifier = Modifier
                    .fillMaxSize()
                    .focusRequester(welcomeFocus)
                    .focusable()
            )
        }
    }
}

// ───────────────────────────── Panel izquierdo: Playlists + Álbumes + Más tarde + Liked YT ─────────────────────────────

private fun songCountLabel(count: Int) = "$count ${if (count == 1) "canción" else "canciones"}"

@Composable
private fun PlaylistsPanel(
    favs: FavoritesController,
    account: AccountController,
    modifier: Modifier,
    open: (Route) -> Unit,
    onImportSpotify: () -> Unit,
    goLiked: () -> Unit
) {
    val playlists by remember { PlaylistsStore.getPlaylists(dataDir) }.collectAsState(initial = emptyList())
    val savedAlbums by remember { AlbumsStore.getSavedAlbums(dataDir) }.collectAsState(initial = emptyList())
    val podcasts = LocalPodcasts.current
    val laterCount = podcasts?.laterEpisodes?.size ?: 0

    var leftTab by remember { mutableStateOf(0) } // 0 = Playlists, 1 = Álbumes
    var filter by remember { mutableStateOf("") }
    var creating by remember { mutableStateOf(false) }
    var playlistActions by remember { mutableStateOf(false) }
    var toRename by remember { mutableStateOf<Playlist?>(null) }
    var toDelete by remember { mutableStateOf<Playlist?>(null) }

    Column(modifier.background(RailBg).padding(12.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(CardBg)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf("Playlists" to playlists.size, "Álbumes" to savedAlbums.size).forEachIndexed { idx, (label, count) ->
                val active = leftTab == idx
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (active) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                        .clickable { leftTab = idx }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        if (count > 0) "$label ($count)" else label,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = if (active) Green else Muted
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))

        if (leftTab == 0) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    Modifier.weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(CardBg)
                        .clickable(role = Role.Button) { creating = true }
                        .padding(horizontal = 7.dp, vertical = 11.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DesktopIcon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Nueva playlist", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
                Box {
                    IconButton(onClick = { playlistActions = true }, modifier = Modifier.size(32.dp)) {
                        DesktopIcon(Icons.Filled.MoreVert, contentDescription = "Opciones de playlists")
                    }
                    DropdownMenu(expanded = playlistActions, onDismissRequest = { playlistActions = false }) {
                        DropdownMenuItem(
                            text = { Text("Importar playlist") },
                            leadingIcon = { DesktopIcon(Icons.Filled.Link, contentDescription = null) },
                            onClick = {
                                playlistActions = false
                                onImportSpotify()
                            }
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = filter,
                onValueChange = { filter = it },
                placeholder = { Text("Filtrar playlists") },
                singleLine = true,
                shape = RoundedCornerShape(50),
                colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = Color.Transparent,
                    focusedBorderColor = Green, unfocusedContainerColor = Bg, focusedContainerColor = Bg),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            val filtered = remember(playlists, filter) {
                playlists.filter { it.name.contains(filter, ignoreCase = true) }
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                item {
                    PanelItem(
                        thumbnail = null,
                        title = "Canciones favoritas",
                        subtitle = songCountLabel(favs.songs.size),
                        badgeColor = Green,
                        badgeIcon = Icons.Filled.Favorite,
                        onClick = goLiked
                    )
                }
                item {
                    PanelItem(
                        thumbnail = null,
                        title = "Tus Me gusta (YT Music)",
                        subtitle = if (account.loggedIn) "Sincronizado con tu cuenta" else "Conectá tu cuenta para verlas",
                        badgeColor = Color(0xFFE8115B),
                        badgeIcon = Icons.Filled.Favorite,
                        badgeIconTint = Color.White,
                        onClick = { open(Route.YtLikedSongs) }
                    )
                }
                item {
                    PanelItem(
                        thumbnail = null,
                        title = "Episodios para más tarde",
                        subtitle = if (laterCount == 0) "Guardá episodios acá" else "$laterCount ${if (laterCount == 1) "episodio" else "episodios"}",
                        badgeColor = Color(0xFF1E3264),
                        badgeIcon = Icons.Filled.Bookmark,
                        badgeIconTint = Color.White,
                        onClick = { open(Route.LaterEpisodes) }
                    )
                }
                itemsIndexed(filtered) { _, pl ->
                    val realIdx = playlists.indexOfFirst { it.id == pl.id }
                    PlaylistPanelRow(
                        playlist = pl,
                        canMoveUp = realIdx > 0,
                        canMoveDown = realIdx in 0 until playlists.lastIndex,
                        onMoveUp = { movePlaylistInStore(pl.id, -1) },
                        onMoveDown = { movePlaylistInStore(pl.id, +1) },
                        onRename = { toRename = pl },
                        onDelete = { toDelete = pl },
                        onClick = { open(Route.MyPlaylist(pl.id)) }
                    )
                }
            }
        } else {
            OutlinedTextField(
                value = filter,
                onValueChange = { filter = it },
                placeholder = { Text("Filtrar álbumes") },
                singleLine = true,
                shape = RoundedCornerShape(50),
                colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = Color.Transparent,
                    focusedBorderColor = Green, unfocusedContainerColor = Bg, focusedContainerColor = Bg),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            val filteredAlbums = remember(savedAlbums, filter) {
                savedAlbums.filter {
                    it.title.contains(filter, ignoreCase = true) ||
                        it.artist.contains(filter, ignoreCase = true)
                }
            }
            if (filteredAlbums.isEmpty()) {
                Text(
                    if (savedAlbums.isEmpty())
                        "Todavía no guardaste álbumes. Entrá a cualquier álbum y tocá «Guardar álbum»."
                    else "Ningún álbum coincide con «$filter».",
                    color = Muted,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(8.dp)
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(filteredAlbums) { alb ->
                        PanelItem(
                            thumbnail = alb.thumbnail,
                            title = alb.title,
                            subtitle = alb.artist.ifBlank { songCountLabel(alb.songs.size) },
                            badgeColor = CardBg,
                            badgeIcon = Icons.Filled.Album,
                            onDelete = {
                                appScope.launch {
                                    try {
                                        AlbumsStore.removeAlbum(dataDir, alb.id)
                                    } catch (e: Exception) {
                                    }
                                }
                            }
                        ) {
                            open(Route.Album(alb.id, alb.title, alb.artist, alb.thumbnail, alb.artist))
                        }
                    }
                }
            }
        }
    }

    if (creating) {
        NameDialog(
            title = "Nueva playlist",
            confirm = "Crear",
            initialValue = "",
            onConfirm = { name ->
                creating = false
                appScope.launch {
                    try {
                        PlaylistsStore.createPlaylist(dataDir, name)
                    } catch (e: Exception) {
                    }
                }
            },
            onDismiss = { creating = false }
        )
    }
    toRename?.let { pl ->
        NameDialog(
            title = "Renombrar playlist",
            confirm = "Guardar",
            initialValue = pl.name,
            onConfirm = { newName ->
                toRename = null
                renamePlaylistInStore(pl.id, newName)
            },
            onDismiss = { toRename = null }
        )
    }
    toDelete?.let { pl ->
        DeleteLocalPlaylistDialog(pl, onDismiss = { toDelete = null })
    }
}

@Composable
private fun DeleteLocalPlaylistDialog(playlist: Playlist, onDismiss: () -> Unit, onDeleted: () -> Unit = {}) {
    val scope = rememberCoroutineScope()
    var deleting by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { if (!deleting) onDismiss() },
        containerColor = CardBg,
        title = { Text("¿Eliminar playlist?", fontWeight = FontWeight.ExtraBold) },
        text = {
            Text(
                if (failed) "No se pudo eliminar «${playlist.name}»."
                else "Se va a eliminar «${playlist.name}» con sus ${playlist.songs.size} canciones.",
                color = Muted
            )
        },
        confirmButton = {
            TextButton(enabled = !deleting, onClick = {
                deleting = true
                scope.launch {
                    try {
                        PlaylistsStore.deletePlaylist(dataDir, playlist.id)
                        onDismiss()
                        onDeleted()
                    } catch (e: java.io.IOException) {
                        failed = true
                    } finally {
                        deleting = false
                    }
                }
            }) { Text("Eliminar", color = ErrorRed) }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !deleting) { Text("Cancelar") } }
    )
}

@Composable
private fun YtLikedSongsScreen(
    player: PlayerController,
    favs: FavoritesController,
    account: AccountController,
    onOpenLogin: () -> Unit,
    onBack: () -> Unit
) {
    var importedBanner by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        BackBar("Volver", onBack)
        if (!account.loggedIn) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(CardBg)
                    .padding(24.dp)
            ) {
                Text("Tus Me gusta de YouTube Music", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(8.dp))
                Text(
                    "Conectá tu cuenta de Google para cargar automáticamente la playlist «Tus Me gusta» (LM) de YouTube Music.",
                    color = Muted
                )
                Spacer(Modifier.height(14.dp))
                Button(
                    onClick = onOpenLogin,
                    colors = ButtonDefaults.buttonColors(containerColor = Green, contentColor = Color.Black)
                ) {
                    DesktopIcon(Icons.Filled.AccountCircle, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Conectar cuenta", fontWeight = FontWeight.Bold)
                }
            }
            return@Column
        }

        Loader(account.version, {
            val primary = YTMusicApi.getAlbumTracks("VLLM", "")
            val tracks = if (primary.isNotEmpty()) primary else YTMusicApi.getAlbumTracks("LM", "")
            tracks.map { t ->
                Song(
                    videoId = t.videoId,
                    title = t.title,
                    artist = t.artist,
                    thumbnail = t.thumbnail,
                    durationSec = t.duration,
                    toFav = { t.toFavoriteSong() }
                )
            }
        }) { songs ->
            val from = PlaySource("Tus Me gusta (YT Music)", route = Route.YtLikedSongs)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Tus Me gusta (YT Music)", fontSize = 34.sp, fontWeight = FontWeight.ExtraBold)
                    Text("${songs.size} canciones en tu cuenta de YouTube Music", color = Muted)
                }
                if (songs.isNotEmpty()) {
                    PlayButton("Reproducir") { player.playQueue(songs, 0, from) }
                    Spacer(Modifier.width(10.dp))
                    Button(
                        onClick = {
                            favs.importAll(songs)
                            importedBanner = true
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = CardBg, contentColor = TextMain)
                    ) {
                        DesktopIcon(Icons.Filled.Favorite, contentDescription = null, tint = Green, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (importedBanner) "Importadas a Favoritos" else "Importar a Favoritos", fontWeight = FontWeight.Bold)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            if (songs.isEmpty()) {
                Text(
                    "No se encontraron canciones en «Tus Me gusta» o la sesión expiró. Probá tocar «Cuenta → Recargar feed personalizado».",
                    color = Muted
                )
            } else {
                SongList(songs, player, favs, from, numbered = true)
            }
        }
    }
}

@Composable
private fun PlaylistPanelRow(
    playlist: Playlist,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onClick: () -> Unit
) {
    var menu by remember { mutableStateOf(false) }
    val thumb = playlist.songs.firstOrNull()?.thumbnail
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(46.dp).clip(RoundedCornerShape(8.dp)).background(CardBg),
            contentAlignment = Alignment.Center
        ) {
            if (!thumb.isNullOrBlank()) {
                RemoteImage(thumb, Modifier.fillMaxSize())
            } else {
                DesktopIcon(Icons.Filled.LibraryMusic, contentDescription = null, tint = Muted)
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(playlist.name, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(songCountLabel(playlist.songs.size), color = Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box {
            IconButton(onClick = { menu = true }, modifier = Modifier.size(30.dp)) {
                DesktopIcon(Icons.Filled.MoreVert, contentDescription = "Opciones de playlist", tint = Muted, modifier = Modifier.size(18.dp))
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text("Renombrar") },
                    leadingIcon = { DesktopIcon(Icons.Filled.Edit, contentDescription = null) },
                    onClick = { menu = false; onRename() }
                )
                DropdownMenuItem(
                    text = { Text("Subir") },
                    leadingIcon = { DesktopIcon(Icons.Filled.ArrowUpward, contentDescription = null) },
                    enabled = canMoveUp,
                    onClick = { menu = false; onMoveUp() }
                )
                DropdownMenuItem(
                    text = { Text("Bajar") },
                    leadingIcon = { DesktopIcon(Icons.Filled.ArrowDownward, contentDescription = null) },
                    enabled = canMoveDown,
                    onClick = { menu = false; onMoveDown() }
                )
                DropdownMenuItem(
                    text = { Text("Eliminar", color = ErrorRed) },
                    leadingIcon = { DesktopIcon(Icons.Filled.Delete, contentDescription = null, tint = ErrorRed) },
                    onClick = { menu = false; onDelete() }
                )
            }
        }
    }
}

@Composable
private fun PanelItem(
    thumbnail: String?,
    title: String,
    subtitle: String,
    badgeColor: Color = CardBg,
    badgeIcon: ImageVector = Icons.Filled.LibraryMusic,
    badgeIconTint: Color = Color.Black,
    onDelete: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(46.dp).clip(RoundedCornerShape(8.dp)).background(badgeColor),
            contentAlignment = Alignment.Center
        ) {
            if (!thumbnail.isNullOrBlank()) {
                RemoteImage(thumbnail, Modifier.fillMaxSize())
            } else {
                DesktopIcon(
                    badgeIcon,
                    contentDescription = null,
                    tint = if (badgeColor == CardBg) Muted else badgeIconTint
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, color = Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (onDelete != null) {
            IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                DesktopIcon(Icons.Filled.Delete, contentDescription = "Eliminar", tint = Muted, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun NameDialog(
    title: String,
    confirm: String,
    initialValue: String = "",
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember(initialValue) { mutableStateOf(initialValue) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardBg,
        title = { Text(title, fontWeight = FontWeight.ExtraBold) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                placeholder = { Text("Nombre de la playlist") }
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name.trim()) }, enabled = name.isNotBlank()) {
                Text(confirm, color = Green)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
internal fun AddToPlaylistDialog(song: Song, onClose: () -> Unit) {
    val playlists by remember { PlaylistsStore.getPlaylists(dataDir) }.collectAsState(initial = emptyList())
    var creatingNew by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val favorite = remember(song) {
        song.toFav?.invoke()
            ?: FavoriteSong(song.videoId, song.title, song.artist, song.thumbnail, System.currentTimeMillis())
    }

    fun save(action: suspend () -> String?) {
        if (saving) return
        saving = true
        status = null
        scope.launch {
            try {
                val message = action()
                if (message == null) onClose() else status = message
            } catch (e: java.io.IOException) {
                status = "No se pudo guardar la playlist."
            } finally {
                saving = false
            }
        }
    }

    if (creatingNew) {
        NameDialog(
            title = "Nueva playlist",
            confirm = "Crear y agregar",
            onConfirm = { name ->
                creatingNew = false
                save {
                    PlaylistsStore.createLocalPlaylist(dataDir, name, listOf(favorite))
                    null
                }
            },
            onDismiss = { creatingNew = false }
        )
        return
    }

    AlertDialog(
        onDismissRequest = { if (!saving) onClose() },
        containerColor = CardBg,
        title = { Text("Agregar a playlist", fontWeight = FontWeight.ExtraBold) },
        text = {
            Column {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF2A2A2A))
                        .clickable(enabled = !saving) { creatingNew = true }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DesktopIcon(Icons.Filled.Add, contentDescription = null, tint = Green, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Nueva playlist…", fontWeight = FontWeight.Bold, color = Green)
                }
                Spacer(Modifier.height(8.dp))
                status?.let { Text(it, color = Muted) }
                if (playlists.isEmpty()) {
                    Text("Todavía no tenés playlists creadas.", color = Muted)
                } else {
                    LazyColumn(Modifier.heightIn(max = 300.dp)) {
                        items(playlists, key = { it.id }) { pl ->
                            val alreadyAdded = pl.songs.any { it.videoId == song.videoId }
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(enabled = !saving && !alreadyAdded) {
                                        save {
                                            when (PlaylistsStore.addSongsToPlaylist(dataDir, pl.id, listOf(favorite))) {
                                                null -> "La playlist ya no existe."
                                                0 -> "La canción ya está en la playlist."
                                                else -> null
                                            }
                                        }
                                    }
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(pl.name, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    if (alreadyAdded) "Ya agregada" else "${pl.songs.size}",
                                    color = Muted,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onClose, enabled = !saving) { Text("Cancelar") } }
    )
}

@Composable
private fun MyPlaylistScreen(route: Route.MyPlaylist, player: PlayerController, favs: FavoritesController, onBack: () -> Unit) {
    var loaded by remember { mutableStateOf(false) }
    val playlists by remember {
        PlaylistsStore.getPlaylists(dataDir).onEach { loaded = true }
    }.collectAsState(initial = emptyList())
    val pl = playlists.firstOrNull { it.id == route.id }
    val songs = remember(pl) { pl?.songs?.map { it.toSong() } ?: emptyList() }
    var renaming by remember(route.id) { mutableStateOf(false) }
    var playlistToDelete by remember(route.id) { mutableStateOf<Playlist?>(null) }

    playlistToDelete?.let { playlist ->
        DeleteLocalPlaylistDialog(playlist, onDismiss = { playlistToDelete = null }, onDeleted = onBack)
    }

    Column(Modifier.fillMaxSize()) {
        BackBar("Volver", onBack)
        if (pl == null) {
            if (loaded) Text("Esta playlist ya no existe.", color = Muted) else CircularProgressIndicator(color = Green)
        } else {
            val from = PlaySource(pl.name, route = route)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(pl.name, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${pl.songs.size} canciones", color = Muted)
                }
                TextButton(onClick = { renaming = true }) {
                    DesktopIcon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Renombrar")
                }
                TextButton(onClick = { playlistToDelete = pl }) {
                    Text("Eliminar playlist", color = ErrorRed)
                }
                Spacer(Modifier.width(8.dp))
                if (songs.isNotEmpty()) PlayButton("Reproducir") { player.playQueue(songs, 0, from) }
            }
            Spacer(Modifier.height(12.dp))
            if (songs.isEmpty()) {
                Text("Esta playlist está vacía. Agregá canciones desde el menú ⋮ de cualquier canción o tarjeta.", color = Muted)
            } else {
                SongList(songs, player, favs, from, onRemove = { s ->
                    appScope.launch {
                        try {
                            PlaylistsStore.removeSongFromPlaylist(dataDir, pl.id, s.videoId)
                        } catch (e: Exception) {
                        }
                    }
                })
            }
            if (renaming) {
                NameDialog(
                    title = "Renombrar playlist",
                    confirm = "Guardar",
                    initialValue = pl.name,
                    onConfirm = { newName ->
                        renaming = false
                        renamePlaylistInStore(pl.id, newName)
                    },
                    onDismiss = { renaming = false }
                )
            }
        }
    }
}

// ───────────────────────────── Cola de reproducción avanzada (Lote C) ─────────────────────────────

@Composable
internal fun QueuePanel(
    player: PlayerController,
    modifier: Modifier,
    showHeader: Boolean = true,
    transparentBackground: Boolean = false,
    fadeBottom: Boolean = true
) {
    var saveAsPlaylistDialog by remember { mutableStateOf(false) }
    var savedBanner by remember { mutableStateOf(false) }
    val queue = player.queue
    val index = player.index
    val outline = MaterialTheme.colorScheme.outlineVariant
    val palette = LocalDesktopPalette.current
    val rowShape = palette.panelShape
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = index.coerceAtLeast(0))

    Column(
        modifier
            .then(if (transparentBackground) Modifier else Modifier.background(RailBg))
            .padding(16.dp)
    ) {
        if (showHeader) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                DesktopIcon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = null, tint = Green)
                Spacer(Modifier.width(8.dp))
                Text("Cola de reproducción", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(4.dp))
        }
        if (queue.isEmpty()) {
            Text("La cola está vacía.", color = Muted)
        } else {
            val count = if (queue.size == 1) "1 tema" else "${queue.size} temas"
            Text(
                count + (player.source?.let { " · ${it.label}" } ?: ""),
                color = Muted,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { saveAsPlaylistDialog = true }, modifier = Modifier.weight(1f)) {
                    Text(if (savedBanner) "Playlist guardada" else "Guardar como playlist", fontSize = 12.sp)
                }
                TextButton(onClick = { player.clearQueue(keepCurrent = false) }) {
                    Text("Vaciar", color = ErrorRed, fontSize = 12.sp)
                }
            }
            LaunchedEffect(index) {
                if (index in queue.indices && listState.layoutInfo.visibleItemsInfo.none { it.index == index }) {
                    listState.scrollToItem(index)
                }
            }
            LazyColumn(
                Modifier.weight(1f).bottomScrollFade(fadeBottom, listState.canScrollForward),
                state = listState,
                contentPadding = PaddingValues(bottom = if (fadeBottom) 16.dp else 0.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                itemsIndexed(queue) { i, song ->
                    val current = i == index
                    Row(
                        Modifier.fillMaxWidth().clip(rowShape)
                            .background(if (current) MaterialTheme.colorScheme.primaryContainer else CardBg)
                            .border(1.dp, if (current) Green.copy(alpha = 0.45f) else outline, rowShape),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            Modifier.weight(1f)
                                .clickable(role = Role.Button, onClickLabel = "Reproducir") { player.jumpTo(i) }
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val coverWidth = if (palette == DesktopPalette.OCEAN) 52.dp else 40.dp
                            RemoteImage(song.thumbnail, Modifier.size(coverWidth, 40.dp).clip(palette.artworkShape))
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    song.title,
                                    color = if (current) Green else TextMain,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val detail = listOfNotNull("Tema actual".takeIf { current }, song.artist.takeIf { it.isNotBlank() })
                                if (detail.isNotEmpty()) {
                                    Text(
                                        detail.joinToString(" · "),
                                        color = Muted,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        IconButton(
                            onClick = { player.moveQueueItem(i, i - 1) },
                            enabled = i > 0,
                            modifier = Modifier.size(32.dp)
                        ) {
                            DesktopIcon(Icons.Filled.ArrowUpward, "Subir en la cola", modifier = Modifier.size(16.dp))
                        }
                        IconButton(
                            onClick = { player.moveQueueItem(i, i + 1) },
                            enabled = i < queue.lastIndex,
                            modifier = Modifier.size(32.dp)
                        ) {
                            DesktopIcon(Icons.Filled.ArrowDownward, "Bajar en la cola", modifier = Modifier.size(16.dp))
                        }
                        IconButton(onClick = { player.removeQueueItem(i) }, modifier = Modifier.size(32.dp)) {
                            DesktopIcon(Icons.Filled.Close, "Quitar de la cola", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }

    if (saveAsPlaylistDialog) {
        val defaultName = player.source?.label?.let { "Cola: $it" } ?: "Mi cola"
        NameDialog(
            title = "Guardar cola como playlist",
            confirm = "Guardar",
            initialValue = defaultName,
            onConfirm = { name ->
                saveAsPlaylistDialog = false
                saveSongsAsNewPlaylist(name, player.queue)
                savedBanner = true
            },
            onDismiss = { saveAsPlaylistDialog = false }
        )
    }
}

@Composable
internal fun LyricsPanel(
    player: PlayerController,
    modifier: Modifier,
    showHeader: Boolean = true,
    transparentBackground: Boolean = false,
    fadeBottom: Boolean = false,
    onOpenKaraoke: (() -> Unit)? = null
) {
    val song = player.current
    val target = DesktopLayoutPreferences.lyricsLanguage
    val artwork = if (!transparentBackground && DesktopLayoutPreferences.lyricsArtwork) {
        rememberRemoteImage(song?.thumbnail.orEmpty())
    } else null
    val background = if (artwork != null) lerp(RailBg, rememberCoverTint(artwork), .25f) else RailBg
    val defaultOffset = DesktopPreferences.lyricsOffsetMs
    var offsetMs by remember(player, song?.videoId, defaultOffset) {
        mutableLongStateOf(song?.let { player.lyricsOffsetMs(it.videoId) } ?: 0L)
    }
    var savedOffsetTick by remember(song?.videoId) { mutableIntStateOf(0) }
    var savedOffsetNotice by remember(song?.videoId) { mutableStateOf(false) }
    var showCandidateDialog by remember(song?.videoId) { mutableStateOf(false) }
    var manualVersion by remember(song?.videoId) { mutableIntStateOf(0) }

    LaunchedEffect(savedOffsetTick) {
        if (savedOffsetTick > 0) {
            savedOffsetNotice = true
            delay(2_000L)
            savedOffsetNotice = false
        }
    }

    Column(
        modifier
            .then(if (transparentBackground) Modifier else Modifier.background(background))
            .padding(16.dp)
    ) {
        if (showHeader) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("Letra", Modifier.weight(1f), fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                if (song != null && onOpenKaraoke != null) {
                    TextButton(
                        onClick = onOpenKaraoke,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Filled.Fullscreen, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Modo Karaoke", fontSize = 12.sp, maxLines = 1)
                    }
                }
            }
        }
        if (song == null) {
            Spacer(Modifier.height(12.dp))
            Text("Poné una canción para ver su letra.", color = Muted)
        } else {
            val seconds = (player.lengthMs / 1_000).toInt().takeIf { it > 0 } ?: song.durationSec.takeIf { it > 0 }
            if (showCandidateDialog) {
                DesktopLyricsCandidateDialog(
                    rawTitle = song.title,
                    rawArtist = song.artist,
                    durationSeconds = seconds,
                    videoId = song.videoId,
                    onSelect = { candidate ->
                        LyricsRepository.selectManualLyrics(
                            videoId = song.videoId,
                            title = song.title,
                            artist = song.artist,
                            durationSeconds = seconds,
                            chosen = candidate.result
                        )
                        manualVersion++
                        showCandidateDialog = false
                    },
                    onDismiss = { showCandidateDialog = false }
                )
            }
            Text(
                "${song.title} · ${song.artist}",
                color = Muted,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                DesktopLyricsOffsetBar(
                    offsetMs = offsetMs,
                    onAdjust = { delta ->
                        val next = (offsetMs + delta).coerceIn(
                            DesktopPreferences.LYRICS_OFFSET_MIN_MS,
                            DesktopPreferences.LYRICS_OFFSET_MAX_MS
                        )
                        if (player.saveLyricsOffset(song.videoId, next)) {
                            offsetMs = next
                            savedOffsetTick++
                        }
                    },
                    onReset = {
                        if (player.saveLyricsOffset(song.videoId, 0L)) {
                            offsetMs = 0L
                            savedOffsetTick++
                        }
                    },
                    savedNoticeVisible = savedOffsetNotice
                )
                TextButton(
                    onClick = { showCandidateDialog = true },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Icon(Icons.Filled.SwapHoriz, null, Modifier.size(15.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("Otra letra", fontSize = 11.sp, maxLines = 1)
                }
            }
            Spacer(Modifier.height(6.dp))
            var retry by remember(song.videoId) { mutableIntStateOf(0) }
            var mode by remember(song.videoId) { mutableStateOf(LyricsDisplayMode.ORIGINAL) }
            var source by remember(song.videoId) { mutableStateOf<String?>(null) }
            var retryTranslation by remember(song.videoId) { mutableIntStateOf(0) }
            Loader(Triple(song.videoId, seconds, retry + manualVersion * 1000), {
                LyricsRepository.fetchLyrics(
                    song.title,
                    song.artist,
                    null,
                    seconds,
                    song.videoId
                )
            }) { res ->
                val hasLyrics = res is LyricsResult.Synced || res is LyricsResult.PlainOnly
                val requested = hasLyrics && mode != LyricsDisplayMode.ORIGINAL
                var translated by remember(song.videoId, res, source, target, requested, retryTranslation) {
                    mutableStateOf<LyricsTranslationResult?>(null)
                }
                LaunchedEffect(song.videoId, res, source, target, requested, retryTranslation) {
                    if (requested) translated = desktopLyricsTranslator.translate(res, source, target)
                }
                val translation = (translated as? LyricsTranslationResult.Ready)?.translation
                if (hasLyrics) {
                    Row(
                        Modifier.fillMaxWidth().padding(bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        DesktopLyricsStatusBadge(
                            granularity = res.syncGranularity(),
                            source = res.sourceLabel()
                        )
                        if (!showHeader && onOpenKaraoke != null) {
                            TextButton(
                                onClick = onOpenKaraoke,
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Icon(Icons.Filled.Fullscreen, null, Modifier.size(15.dp))
                                Spacer(Modifier.width(3.dp))
                                Text("Karaoke", fontSize = 11.sp)
                            }
                        }
                    }
                    DesktopLyricsControls(
                        desktopLyricsTranslator.languages, mode, source, target, translated,
                        onMode = { mode = it }, onSource = { source = it },
                        onTarget = { DesktopLayoutPreferences.lyricsLanguage = it },
                        onRetry = { retryTranslation++ }
                    )
                }
                when (res) {
                    is LyricsResult.Synced -> key(song.videoId, manualVersion) {
                        SyncedLyrics(res.lines, player, offsetMs, mode, translation, fadeBottom = fadeBottom)
                    }
                    is LyricsResult.PlainOnly -> {
                        val plainState = rememberLazyListState()
                        LazyColumn(
                            modifier = Modifier.bottomScrollFade(fadeBottom, plainState.canScrollForward),
                            state = plainState,
                            contentPadding = PaddingValues(bottom = if (fadeBottom) 20.dp else 0.dp)
                        ) {
                            item {
                                val text = remember(res, translation, mode) {
                                    translation?.displayPlain(res.text, mode) ?: res.text
                                }
                                Text(text, fontSize = DesktopLayoutPreferences.lyricsSize.sp,
                                    lineHeight = (DesktopLayoutPreferences.lyricsSize * 1.4).sp, fontFamily = desktopLyricsFont())
                            }
                        }
                    }
                    is LyricsResult.NotFound -> Text("No se encontró la letra de esta canción.", color = Muted)
                    is LyricsResult.Error -> {
                        Text(res.message, color = ErrorRed)
                        TextButton(onClick = { retry++ }) { Text("Reintentar") }
                    }
                }
            }
        }
    }
}

private fun desktopLyricsFont(): FontFamily = when (DesktopLayoutPreferences.lyricsFont) {
    "Serif" -> FontFamily.Serif
    "Monoespaciada" -> FontFamily.Monospace
    else -> FontFamily.Default
}

@Composable
private fun SyncedLyrics(
    lines: List<LyricLine>,
    player: PlayerController,
    offsetMs: Long,
    mode: LyricsDisplayMode,
    translation: TranslatedLyrics?,
    fadeBottom: Boolean = false
) {
    DisposableEffect(player) {
        player.syncedLyricsVisible = true
        onDispose { player.syncedLyricsVisible = false }
    }
    var smoothPosMs by remember(player, lines) { mutableLongStateOf(player.smoothPositionMs()) }
    LaunchedEffect(player, lines, player.isPlaying) {
        if (!player.isPlaying) {
            smoothPosMs = player.smoothPositionMs()
        } else {
            while (true) {
                withFrameNanos {
                    smoothPosMs = player.smoothPositionMs()
                }
            }
        }
    }
    LaunchedEffect(player.positionMs) {
        if (!player.isPlaying) smoothPosMs = player.positionMs
    }

    val effectivePosMs = smoothPosMs + offsetMs
    val active = LyricsRepository.currentLineIndex(lines, effectivePosMs)
    val gaps = remember(lines) { LyricsRepository.detectInstrumentalGaps(lines) }
    val activeGap = LyricsRepository.activeInstrumentalGap(gaps, effectivePosMs)
    val state = rememberLazyListState()
    val reducedMotion = DesktopLayoutPreferences.reduceMotion
    LaunchedEffect(lines, active) {
        val index = (active - 2).coerceAtLeast(0)
        if (reducedMotion) state.scrollToItem(index) else state.animateScrollToItem(index)
    }
    val fontFamily = desktopLyricsFont()
    val accent = Green
    val textMain = TextMain
    LazyColumn(
        modifier = Modifier.bottomScrollFade(fadeBottom, state.canScrollForward),
        state = state,
        contentPadding = PaddingValues(bottom = if (fadeBottom) 20.dp else 0.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (activeGap != null && activeGap.afterLineIndex == -1) {
            item(key = "panel-intro-gap") {
                val prog = ((effectivePosMs - activeGap.startMs).toFloat() /
                    (activeGap.endMs - activeGap.startMs).coerceAtLeast(1L)).coerceIn(0f, 1f)
                InstrumentalInterludeDots(progress = prog, activeColor = accent, dotSize = 8.dp)
            }
        }
        itemsIndexed(lines) { i, line ->
            val isActive = i == active
            val isPast = active >= 0 && i < active
            val translatedLine = translation?.displayLine(line.text, i, LyricsDisplayMode.TRANSLATED)
            val primaryText = when (mode) {
                LyricsDisplayMode.TRANSLATED -> translatedLine?.takeIf { it.isNotBlank() } ?: line.text
                else -> line.text
            }
            val secondaryText = if (mode == LyricsDisplayMode.BILINGUAL) {
                translatedLine?.takeIf { it.isNotBlank() && it != line.text }
            } else null

            SyllableSyncedLyricRow(
                line = line,
                displayText = primaryText,
                secondaryTranslation = secondaryText,
                currentPositionMs = effectivePosMs,
                isActive = isActive,
                isPast = isPast,
                fontSize = DesktopLayoutPreferences.lyricsSize.sp,
                fontFamily = fontFamily,
                activeColor = textMain,
                inactiveColor = textMain,
                centerAligned = false,
                emphasizeActiveWord = false,
                onClick = {
                    val position = (line.timeMs - offsetMs).coerceAtLeast(0L)
                    player.seekTo(if (player.lengthMs > 0L) position.coerceAtMost(player.lengthMs) else position)
                },
                modifier = if (isActive || reducedMotion) Modifier else Modifier.blur(0.8.dp)
            )
            if (activeGap != null && activeGap.afterLineIndex == i) {
                val prog = ((effectivePosMs - activeGap.startMs).toFloat() /
                    (activeGap.endMs - activeGap.startMs).coerceAtLeast(1L)).coerceIn(0f, 1f)
                InstrumentalInterludeDots(progress = prog, activeColor = accent, dotSize = 8.dp)
            }
        }
    }
}

@Composable
private fun DesktopTopBar(
    selected: Int,
    account: AccountController,
    onAccount: () -> Unit,
    onParty: () -> Unit,
    onSelect: (Int) -> Unit,
    onDownloads: () -> Unit,
    onImportLink: () -> Unit = {},
    connectEnabled: Boolean = false,
    connectCount: Int = 0,
    onConnect: () -> Unit = {},
    search: @Composable () -> Unit
) {
    val destinations = listOf(0 to "Inicio", 3 to "Explorar", 4 to "Tube", -1 to "Fiesta", 5 to "Ajustes")
    val tabs: @Composable (Modifier) -> Unit = { modifier ->
        Row(modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
            if (DesktopLayoutPreferences.showBrand) {
                Text("Nuvox", Modifier.padding(end = 14.dp), color = Green, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold)
            }
            destinations.forEach { (id, label) ->
                val active = id == selected
                Text(
                    label,
                    Modifier.clip(CircleShape)
                        .background(if (active) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                        .semantics { this.selected = active }
                        .clickable(role = Role.Tab) { if (id == -1) onParty() else onSelect(id) }
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                    color = if (active) Green else Muted,
                    style = MaterialTheme.typography.labelLarge, maxLines = 1
                )
            }
        }
    }
    val quickActions: @Composable () -> Unit = {
        var quickMenu by remember { mutableStateOf(false) }
        if (DesktopLayoutPreferences.showQuickActions) {
            DesktopConnectButton(enabled = connectEnabled, connectedCount = connectCount, onClick = onConnect)
            TopBarAction(Icons.Filled.Link, "Importar link", onImportLink)
            TopBarAction(Icons.Filled.LibraryMusic, "Biblioteca") { onSelect(2) }
            TopBarAction(Icons.Filled.Download, "Descargas", onDownloads)
        } else {
            DesktopConnectButton(enabled = connectEnabled, connectedCount = connectCount, onClick = onConnect)
            Box {
                TopBarAction(Icons.Filled.MoreVert, "Accesos rápidos") { quickMenu = true }
                DropdownMenu(quickMenu, { quickMenu = false }) {
                    DropdownMenuItem({ Text("Nuvox Connect") }, { quickMenu = false; onConnect() })
                    DropdownMenuItem({ Text("Importar link") }, { quickMenu = false; onImportLink() })
                    DropdownMenuItem({ Text("Biblioteca") }, { quickMenu = false; onSelect(2) })
                    DropdownMenuItem({ Text("Descargas") }, { quickMenu = false; onDownloads() })
                }
            }
        }
        IconButton(onAccount, Modifier.size(38.dp).semantics {
            contentDescription = account.displayName?.let { "Cuenta de $it" } ?: "Cuenta de YouTube"
        }) {
            if (account.loggedIn) AccountAvatar(account.displayPhoto,
                account.displayName?.firstOrNull()?.uppercase(), Modifier.size(26.dp))
            else DesktopIcon(Icons.Filled.AccountCircle, null, Modifier.size(20.dp), tint = Muted)
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth().background(RailBg).padding(horizontal = 16.dp, vertical = 8.dp)) {
        if (maxWidth >= 1060.dp) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                tabs(Modifier.weight(1f))
                Box(Modifier.weight(1f).padding(horizontal = 12.dp)) { search() }
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    quickActions()
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    tabs(Modifier.weight(1f))
                    quickActions()
                }
                Box(Modifier.align(Alignment.CenterHorizontally).widthIn(max = 540.dp)) { search() }
            }
        }
    }
}

@Composable
private fun TopBarAction(icon: ImageVector, label: String, action: () -> Unit) {
    IconButton(action, Modifier.size(34.dp)) {
        DesktopIcon(icon, label, Modifier.size(18.dp), tint = Muted)
    }
}

@Composable
private fun DesktopContextPanel(width: androidx.compose.ui.unit.Dp, sidebar: DesktopSidebarState, content: @Composable (Modifier) -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    SideEffect { sidebar.hovered = hovered }
    DisposableEffect(sidebar) { onDispose { sidebar.hovered = false } }
    val expanded = sidebar.isExpanded(hovered)
    Column(
        Modifier.width(if (expanded) width else 44.dp).fillMaxHeight()
            .background(RailBg).hoverable(interaction)
    ) {
        TopBarAction(Icons.Filled.Menu, if (expanded) "Contraer biblioteca" else "Expandir biblioteca") {
            sidebar.toggle()
        }
        Box(Modifier.fillMaxWidth().weight(1f)) {
            content(Modifier.fillMaxHeight().layout { measurable, constraints ->
                val panelWidth = width.roundToPx()
                val placeable = measurable.measure(constraints.copy(minWidth = panelWidth, maxWidth = panelWidth))
                layout(panelWidth.coerceIn(constraints.minWidth, constraints.maxWidth), placeable.height) {
                    if (expanded) placeable.placeRelative(0, 0)
                }
            })
        }
    }
}

// ───────────────────────────── Detalle de la ruta activa ─────────────────────────────

@Composable
private fun DetailHost(
    route: Route,
    player: PlayerController,
    favs: FavoritesController,
    account: AccountController,
    open: (Route) -> Unit,
    back: () -> Unit,
    onOpenLogin: () -> Unit,
    onImportLink: () -> Unit = {}
) {
    when (route) {
        is Route.Album -> AlbumScreen(route, player, favs, back)
        is Route.Artist -> ArtistScreen(route, player, favs, open, back)
        is Route.MoodsHome -> MoodsHomeScreen(open, back)
        is Route.Mood -> MoodPlaylistsScreen(route, player, open, back)
        is Route.Chart -> ChartScreen(route, player, open, back)
        is Route.History -> HistoryScreen(player, favs, back)
        is Route.MyPlaylist -> MyPlaylistScreen(route, player, favs, back)
        is Route.Downloads -> DownloadsScreen(player, favs, back, onImportLink)
        is Route.Section -> SectionScreen(route, player, open, back)
        is Route.Podcast -> PodcastChannelScreen(route, player, favs, back)
        is Route.PodcastsExplore -> DesktopPodcastsExploreScreen(player, favs, open, back)
        is Route.PodcastRanking -> DesktopPodcastRankingScreen(open, back)
        is Route.PodcastNew -> DesktopPodcastNewScreen(player, favs, open, back)
        is Route.PodcastCategory -> PodcastCategoryScreen(route, open, back)
        is Route.AudiobooksExplore -> DesktopAudiobooksExploreScreen(player, favs, open, back)
        is Route.AudiobookCategory -> DesktopAudiobookCategoryScreen(route, player, favs, back)
        is Route.LiveSessions -> DesktopLiveSessionsScreen(player, favs, open, back)
        is Route.LaterEpisodes -> LaterEpisodesScreen(player, favs, open, back)
        is Route.YtLikedSongs -> YtLikedSongsScreen(player, favs, account, onOpenLogin, back)
    }
}

/** Qué pasa al tocar una tarjeta de Inicio / Explorar. */
internal fun openCard(card: CardUi, player: PlayerController, open: (Route) -> Unit) {
    when {
        card.moodCategory != null -> open(Route.Mood(card.moodCategory))
        card.id.startsWith("MPSP") || card.type.contains("PODCAST", ignoreCase = true) ->
            open(Route.Podcast(card.id, card.title, card.subtitle, card.thumbnail))
        card.type == "SONG" ->
            player.playWithRelated(
                Song(
                    videoId = card.id,
                    title = card.title,
                    artist = card.subtitle,
                    thumbnail = card.thumbnail,
                    durationSec = 0,
                    toFav = { FavoriteSong(card.id, card.title, card.subtitle, card.thumbnail, System.currentTimeMillis()) }
                )
            )
        card.type == "ALBUM" || card.type == "PLAYLIST" ->
            open(Route.Album(card.id, card.title, card.subtitle, card.thumbnail, ""))
        card.type == "ARTIST" -> open(Route.Artist(card.title))
    }
}

/** Si la tarjeta es una canción reproducible, arma su Song para el menú ⋮ (agregar a playlist, cola, descarga). */
private fun cardSongOrNull(card: CardUi): Song? =
    if (card.type == "SONG" && card.id.isNotBlank()) {
        Song(
            videoId = card.id,
            title = card.title,
            artist = card.subtitle,
            thumbnail = card.thumbnail,
            durationSec = 0,
            toFav = { FavoriteSong(card.id, card.title, card.subtitle, card.thumbnail, System.currentTimeMillis()) }
        )
    } else null

// ───────────────────────────── Buscador global ─────────────────────────────

@Composable
private fun GlobalSearchBar(
    state: GlobalSearchState,
    focusTick: Int?,
    onFocusHandled: (Int) -> Unit,
    onFocusGained: () -> Unit = {},
    onBrowseClick: (() -> Unit)? = null,
    onSubmit: (String) -> Unit,
    placeholder: String,
    onClear: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }

    // Ctrl+Espacio (lo detecta la ventana) sube focusTick: se toma el foco y se abre el desplegable.
    LaunchedEffect(focusTick) {
        if (focusTick != null) {
            try {
                focusRequester.requestFocus()
            } catch (e: Exception) {
            }
            state.listOpen = true
            onFocusHandled(focusTick)
        }
    }

    val searchShape = CircleShape
    Row(
        Modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(searchShape)
            .background(CardBg)
            .then(if (focused) Modifier.border(1.dp, Green, searchShape) else Modifier)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton({
            if (state.text.isBlank()) {
                focusRequester.requestFocus()
                onFocusGained()
            } else {
                focusManager.clearFocus()
                onSubmit(state.text)
            }
        }, Modifier.size(28.dp)) {
            DesktopIcon(Icons.Filled.Search, contentDescription = "Buscar", tint = Muted, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(4.dp))
        BasicTextField(
            value = state.text,
            onValueChange = {
                state.text = it
                state.listOpen = true
            },
            singleLine = true,
            textStyle = TextStyle(color = TextMain, fontSize = 15.sp),
            cursorBrush = SolidColor(Green),
            modifier = Modifier
                .weight(1f)
                .focusRequester(focusRequester)
                .onFocusChanged { st ->
                    focused = st.isFocused
                    if (st.isFocused) {
                        state.listOpen = true
                        onFocusGained()
                    } else {
                        // Pequeña demora para que un clic en una sugerencia llegue a registrarse.
                        scope.launch {
                            delay(250)
                            if (!focused) state.listOpen = false
                        }
                    }
                }
                .onKeyEvent { ev ->
                    when {
                        ev.type == KeyEventType.KeyUp && ev.key == Key.Enter -> {
                            focusManager.clearFocus()
                            onSubmit(state.text)
                            true
                        }
                        ev.type == KeyEventType.KeyDown && ev.key == Key.Escape -> {
                            state.listOpen = false
                            focusManager.clearFocus()
                            true
                        }
                        else -> false
                    }
                },
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (state.text.isEmpty()) {
                        Text(placeholder, color = Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    inner()
                }
            }
        )
        if (state.text.isNotEmpty()) {
            IconButton(onClick = { state.text = ""; onClear() }, modifier = Modifier.size(28.dp)) {
                DesktopIcon(Icons.Filled.Close, contentDescription = "Borrar", tint = Muted, modifier = Modifier.size(18.dp))
            }
        } else {
            DesktopLayoutPreferences.shortcuts.chord(DesktopShortcut.SEARCH)?.let { shortcut ->
                Text(shortcut.label, color = Muted, fontSize = 10.sp, maxLines = 1)
            }
        }
        if (onBrowseClick != null) {
            Spacer(Modifier.width(4.dp))
            IconButton(onClick = onBrowseClick, modifier = Modifier.size(28.dp)) {
                DesktopIcon(Icons.Filled.Explore, contentDescription = "Explorar categorías", tint = Muted, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun SearchSuggestions(state: GlobalSearchState, history: List<String>, onPick: (String) -> Unit) {
    val typed = state.text.trim()
    val matches = (
        if (typed.isEmpty()) history
        else history.filter { it.contains(typed, ignoreCase = true) && !it.equals(typed, ignoreCase = true) }
        ).take(6)
    if (!state.listOpen || (matches.isEmpty() && typed.isEmpty())) return
    Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 540.dp).fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(CardBg)
                .padding(vertical = 6.dp)
        ) {
            val detected = remember(typed) { MediaLinkImporter.detectLink(typed) }
            if (detected != null) {
                SuggestionRow(
                    Icons.Filled.Link,
                    "Importar / descargar ${detected.kind.displayName.lowercase()} de ${detected.platform.displayName}"
                ) { onPick(typed) }
            } else if (typed.isNotEmpty()) {
                SuggestionRow(Icons.Filled.Search, "Buscar «$typed»") { onPick(typed) }
            }
            matches.forEach { q -> SuggestionRow(Icons.Filled.History, q) { onPick(q) } }
        }
    }
}

@Composable
private fun SuggestionRow(icon: ImageVector, text: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        DesktopIcon(icon, contentDescription = null, tint = Muted, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(12.dp))
        Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun NoticeBar(n: Notice, autoDismiss: Boolean = true, onClose: () -> Unit) {
    if (autoDismiss) {
        LaunchedEffect(n) {
            delay(if (n.error) 9000L else 4500L)
            onClose()
        }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 10.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (n.error) Color(0xFF3A1E1E) else Color(0xFF1E3A2A))
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        DesktopIcon(
            if (n.error) Icons.Filled.Close else Icons.Filled.CheckCircle,
            contentDescription = null,
            tint = if (n.error) ErrorRed else Green,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(10.dp))
        Text(n.text, modifier = Modifier.weight(1f), fontSize = 13.sp)
        IconButton(onClick = onClose, modifier = Modifier.size(28.dp)) {
            DesktopIcon(Icons.Filled.Close, contentDescription = "Cerrar", tint = Muted, modifier = Modifier.size(16.dp))
        }
    }
}

// ───────────────────────────── Inicio ─────────────────────────────

@Composable
private fun HomeScreen(
    player: PlayerController,
    favs: FavoritesController,
    open: (Route) -> Unit,
    goSection: (Int) -> Unit
) {
    val downloads = LocalDownloads.current
    val podcasts = LocalPodcasts.current
    var reload by remember { mutableStateOf(0) }
    var tab by remember { mutableStateOf(0) } // 0 = Música, 1 = Podcasts, 2 = Recientes
    val recents by remember { RecentsStore.getRecents(dataDir) }.collectAsState(initial = emptyList())
    val recentSongs = remember(recents) { recents.map { it.toSong() } }
    val fromRecents = PlaySource("Historial", route = Route.History)
    val feed by produceState<Result<List<SectionUi>>?>(null, reload) {
        try {
            value = Result.success(YTMusicApi.getHomeFeedCached(forceRefresh = reload > 0).map { it.toUi() })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            value = Result.failure(e)
        }
    }
    val sections = feed?.getOrNull().orEmpty()
    val featured = remember(sections) { pickMadeForYou(sections) }

    if (tab == 1) {
        Column(Modifier.fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Inicio", fontSize = 34.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { podcasts?.refreshLatestEpisodes() }) {
                    DesktopIcon(Icons.Filled.Refresh, contentDescription = "Actualizar podcasts")
                }
            }
            Spacer(Modifier.height(16.dp))
            HomeChips(tab) { tab = it }
            Spacer(Modifier.height(16.dp))
            PodcastsHomeTab(player, favs, open)
        }
        return
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(28.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Inicio", fontSize = 34.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { reload++ }) { DesktopIcon(Icons.Filled.Refresh, contentDescription = "Actualizar") }
            }
        }
        item { HomeChips(tab) { tab = it } }
        when (tab) {
            0 -> {
                item(key = "smart-mix") {
                    Button(
                        onClick = {
                            val episodes = podcasts?.progressMap.orEmpty()
                            val recommendations = sections.flatMap { section -> section.cards.mapNotNull(::cardSongOrNull) }
                            player.startSmartMix(
                                recents = recentSongs.filterNot { episodes.containsKey(it.videoId) },
                                favorites = favs.songs.filterNot { episodes.containsKey(it.videoId) },
                                recommendations = recommendations
                            )
                        },
                        enabled = !player.generatingMix
                    ) {
                        if (player.generatingMix) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        else Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (player.generatingMix) "Armando Mix Inteligente…" else "Mix Inteligente")
                    }
                }
                item(key = "featured") {
                    when {
                        featured != null -> MadeForYou(featured, player, { openCard(it, player, open) },
                            { open(Route.Section(featured.title, featured.cards)) }, { surprise(sections, player, open) })
                        feed == null -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Hecho para vos", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                        }
                        else -> Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("No hay recomendaciones disponibles.", color = Muted)
                            TextButton({ reload++ }) { Text("Actualizar") }
                        }
                    }
                }
                if (DesktopLayoutPreferences.showHomeShortcuts) item {
                    QuickAccessRow(
                        listOf(
                            Access("Biblioteca", "Tus favoritos", Icons.Filled.LibraryMusic) { goSection(2) },
                            Access("Explorar", "Charts y estados de ánimo", Icons.Filled.Explore) { goSection(3) },
                            Access("Historial", "${recents.size} reproducidas", Icons.Filled.History) { open(Route.History) },
                            Access("Descargas", "${downloads?.items?.size ?: 0} canciones", Icons.Filled.Download) { open(Route.Downloads) }
                        )
                    )
                }
                if (DesktopLayoutPreferences.showHomeRecents && recents.isNotEmpty()) {
                    item { RecentlyPlayed(recents, player) { open(Route.History) } }
                }
                items(sections.filter { it !== featured }) { section ->
                    SectionRow(section, player = player, onShowAll = { open(Route.Section(section.title, section.cards)) }) {
                        openCard(it, player, open)
                    }
                }
            }
            else -> {
                // En Recientes mostramos también los episodios de podcast con avance guardado
                val inProgressEpisodes = podcasts?.progressMap?.entries
                    ?.filter { !it.value.title.isNullOrBlank() && !it.value.isFinished }
                    ?.sortedByDescending { it.value.updatedAtMs }
                    .orEmpty()
                if (inProgressEpisodes.isNotEmpty()) {
                    item {
                        Text("Continuar escuchando (Podcasts)", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                        Spacer(Modifier.height(8.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            inProgressEpisodes.take(6).forEach { (videoId, prog) ->
                                val epSong = Song(
                                    videoId = videoId,
                                    title = prog.title ?: "Episodio",
                                    artist = prog.channel ?: "Podcast",
                                    thumbnail = prog.thumbnailUrl ?: "",
                                    durationSec = (prog.durationMs / 1000L).toInt(),
                                    toFav = {
                                        FavoriteSong(
                                            videoId,
                                            prog.title ?: "Episodio",
                                            prog.channel ?: "Podcast",
                                            prog.thumbnailUrl ?: "",
                                            System.currentTimeMillis()
                                        )
                                    },
                                    isPodcastEpisode = true
                                )
                                SongRow(
                                    song = epSong,
                                    number = null,
                                    isCurrent = player.current?.videoId == videoId,
                                    isFav = favs.isFav(videoId),
                                    onToggleFav = favs.toggleOf(epSong),
                                    player = player
                                ) {
                                    player.playPodcastEpisode(listOf(epSong), 0, PlaySource("Continuar escuchando"))
                                }
                            }
                        }
                    }
                }
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Reproducido recientemente",
                            fontSize = 24.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.weight(1f)
                        )
                        if (recentSongs.isNotEmpty()) {
                            PlayButton("Reproducir") { player.playQueue(recentSongs, 0, fromRecents) }
                            Spacer(Modifier.width(8.dp))
                        }
                        TextButton(onClick = { open(Route.History) }) { Text("Mostrar todo", color = Muted) }
                    }
                }
                if (recentSongs.isEmpty()) {
                    item { Text("Todavía no escuchaste nada.", color = Muted) }
                } else {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            recentSongs.take(30).forEachIndexed { i, song ->
                                SongRow(
                                    song = song,
                                    number = null,
                                    isCurrent = player.current?.videoId == song.videoId,
                                    isFav = favs.isFav(song.videoId),
                                    onToggleFav = favs.toggleOf(song),
                                    player = player
                                ) { player.playQueue(recentSongs, i, fromRecents) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeChips(selected: Int, onSelect: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("Música", "Podcasts", "Recientes").forEachIndexed { i, label ->
            val on = selected == i
            Box(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (on) Green else CardBg)
                    .clickable { onSelect(i) }
                    .padding(horizontal = 18.dp, vertical = 9.dp)
            ) {
                Text(label, fontWeight = FontWeight.Bold,
                    color = if (on) MaterialTheme.colorScheme.onPrimary else TextMain)
            }
        }
    }
}

// ───────────────────────────── Podcasts: Inicio, Canal, Explorar, Categorías y Más tarde ─────────────────────────────

@Composable
private fun PodcastsHomeTab(
    player: PlayerController,
    favs: FavoritesController,
    open: (Route) -> Unit
) {
    val podcasts = LocalPodcasts.current ?: return
    var subTab by remember { mutableStateOf(0) } // 0 = Seguidos, 1 = Nuevos episodios, 2 = Descubrir
    var searchQuery by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<PodcastResult>?>(null) }
    var searching by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun runPodcastSearch(q: String) {
        val clean = q.trim()
        if (clean.isEmpty()) {
            searchResults = null
            return
        }
        scope.launch {
            searching = true
            try {
                searchResults = PodcastDiscovery.searchPodcasts(clean)
            } catch (e: Exception) {
                searchResults = emptyList()
            } finally {
                searching = false
            }
        }
    }

    LaunchedEffect(Unit) {
        if (podcasts.followed.isNotEmpty() && podcasts.latestEpisodes.isEmpty() && !podcasts.loadingLatest) {
            podcasts.refreshLatestEpisodes()
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                "Seguidos (${podcasts.followed.size})",
                "Nuevos episodios",
                "Descubrir"
            ).forEachIndexed { idx, label ->
                val active = subTab == idx
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (active) Green else CardBg)
                        .clickable { subTab = idx }
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text(label, fontWeight = FontWeight.Bold, color = if (active) Color.Black else Color.White, fontSize = 13.sp)
                }
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { open(Route.LaterEpisodes) }) {
                DesktopIcon(Icons.Filled.Bookmark, contentDescription = null, tint = Green, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Más tarde (${podcasts.laterEpisodes.size})", color = TextMain)
            }
            TextButton(onClick = { open(Route.PodcastsExplore) }) {
                DesktopIcon(Icons.Filled.Explore, contentDescription = null, tint = Green, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Categorías", color = TextMain)
            }
        }
        Spacer(Modifier.height(14.dp))

        when (subTab) {
            0 -> {
                if (podcasts.followed.isEmpty()) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(CardBg)
                            .padding(24.dp),
                        horizontalAlignment = Alignment.Start
                    ) {
                        Text("Todavía no seguís ningún podcast", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Explorá programas por categoría o buscá tus podcasts favoritos para seguirlos y ver sus episodios nuevos acá.",
                            color = Muted
                        )
                        Spacer(Modifier.height(14.dp))
                        Button(
                            onClick = { subTab = 2 },
                            colors = ButtonDefaults.buttonColors(containerColor = Green, contentColor = Color.Black)
                        ) {
                            DesktopIcon(Icons.Filled.Podcasts, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Descubrir podcasts", fontWeight = FontWeight.Bold)
                        }
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(185.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        gridItems(podcasts.followed) { pod ->
                            MediaCard(
                                title = pod.title,
                                subtitle = pod.subtitle,
                                thumbnail = pod.thumbnail
                            ) {
                                open(Route.Podcast(pod.browseId, pod.title, pod.subtitle, pod.thumbnail))
                            }
                        }
                    }
                }
            }
            1 -> {
                if (podcasts.followed.isEmpty()) {
                    Text(
                        "Seguí al menos un podcast en «Descubrir» para ver sus episodios más recientes acá.",
                        color = Muted
                    )
                } else if (podcasts.loadingLatest && podcasts.latestEpisodes.isEmpty()) {
                    CircularProgressIndicator(color = Green)
                } else if (podcasts.latestEpisodes.isEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("No se encontraron episodios recientes.", color = Muted)
                        Spacer(Modifier.width(12.dp))
                        TextButton(onClick = { podcasts.refreshLatestEpisodes() }) {
                            Text("Reintentar", color = Green)
                        }
                    }
                } else {
                    val allSongs = remember(podcasts.latestEpisodes) {
                        podcasts.latestEpisodes.map { item ->
                            item.episode.toSong(item.podcastTitle, item.podcastBrowseId, item.podcastThumbnail)
                        }
                    }
                    val from = PlaySource("Nuevos episodios")
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
                        itemsIndexed(podcasts.latestEpisodes) { idx, item ->
                            val epSong = allSongs[idx]
                            PodcastEpisodeCard(
                                episode = item.episode,
                                song = epSong,
                                podcastTitle = item.podcastTitle,
                                isCurrent = player.current?.videoId == epSong.videoId,
                                isPlaying = player.isPlaying && player.current?.videoId == epSong.videoId,
                                player = player,
                                favs = favs,
                                onOpenChannel = {
                                    open(Route.Podcast(item.podcastBrowseId, item.podcastTitle, "", item.podcastThumbnail))
                                },
                                onPlay = {
                                    player.playPodcastEpisode(allSongs, idx, from, resumeIfAvailable = true)
                                }
                            )
                        }
                    }
                }
            }
            else -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Buscar podcasts por nombre o tema…") },
                        singleLine = true,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .weight(1f)
                            .onKeyEvent {
                                if (it.key == Key.Enter && it.type == KeyEventType.KeyUp) {
                                    runPodcastSearch(searchQuery); true
                                } else false
                            }
                    )
                    Spacer(Modifier.width(10.dp))
                    Button(
                        onClick = { runPodcastSearch(searchQuery) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                        modifier = Modifier.height(54.dp)
                    ) {
                        Text("Buscar", fontWeight = FontWeight.Bold)
                    }
                    if (searchResults != null) {
                        Spacer(Modifier.width(8.dp))
                        TextButton(onClick = { searchQuery = ""; searchResults = null }) {
                            Text("Limpiar", color = Muted)
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))

                when {
                    searching -> CircularProgressIndicator(color = Green)
                    searchResults != null -> {
                        val list = searchResults.orEmpty()
                        if (list.isEmpty()) {
                            Text("No se encontraron podcasts para «$searchQuery».", color = Muted)
                        } else {
                            LazyVerticalGrid(
                                columns = GridCells.Adaptive(185.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                gridItems(list) { pod ->
                                    PodcastResultCard(pod) {
                                        open(Route.Podcast(pod.browseId, pod.title, pod.subtitle, pod.thumbnail))
                                    }
                                }
                            }
                        }
                    }
                    else -> {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(20.dp), modifier = Modifier.fillMaxSize()) {
                            item {
                                Text("Categorías de podcasts", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                                Spacer(Modifier.height(10.dp))
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    items(SearchDiscoveryCatalog.podcastSpotlightCategories) { cat ->
                                        SpotifyCategoryTile(
                                            title = cat.title,
                                            colorArgb = cat.colorArgb,
                                            icon = Icons.Filled.Mic,
                                            height = 84.dp,
                                            modifier = Modifier.width(185.dp),
                                            onClick = { open(Route.PodcastCategory(cat.title, cat.query, cat.colorArgb)) }
                                        )
                                    }
                                }
                            }
                            item {
                                Loader(Unit, {
                                    val ideas = PodcastDiscovery.getPodcastIdeas()
                                    if (ideas.isNotEmpty()) ideas else coroutineScopeFallbackIdeas()
                                }) { sections ->
                                    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                                        sections.forEach { sec ->
                                            Column {
                                                Text(sec.title, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                                                Spacer(Modifier.height(10.dp))
                                                LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                                    items(sec.podcasts) { pod ->
                                                        PodcastResultCard(pod) {
                                                            open(Route.Podcast(pod.browseId, pod.title, pod.subtitle, pod.thumbnail))
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private suspend fun coroutineScopeFallbackIdeas(): List<PodcastIdeaSection> = withContext(Dispatchers.IO) {
    val queries = listOf(
        "Populares en Argentina" to "podcast argentino",
        "Historia y cultura" to "historia argentina podcast",
        "Tecnología y ciencia" to "tecnología ciencia podcast español"
    )
    queries.mapNotNull { (title, q) ->
        val list = try {
            PodcastDiscovery.searchPodcasts(q)
        } catch (e: Exception) {
            emptyList()
        }
        if (list.isNotEmpty()) PodcastIdeaSection(title, list) else null
    }
}

@Composable
internal fun PodcastResultCard(pod: PodcastResult, onClick: () -> Unit) {
    val podcasts = LocalPodcasts.current
    val following = podcasts?.isFollowing(pod.browseId) == true
    Column(Modifier.width(175.dp).clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick)) {
        Box(Modifier.size(175.dp)) {
            RemoteImage(pod.thumbnail, Modifier.fillMaxSize().clip(MaterialTheme.shapes.small))
            if (podcasts != null) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(50))
                        .background(if (following) Green else Color(0xCC000000))
                        .clickable {
                            podcasts.toggleFollow(pod.browseId, pod.title, pod.subtitle, pod.thumbnail)
                        }
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        if (following) "Siguiendo" else "+ Seguir",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (following) Color.Black else Color.White
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(pod.title, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(pod.subtitle, color = Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun PodcastEpisodeCard(
    episode: PodcastEpisode,
    song: Song,
    podcastTitle: String,
    isCurrent: Boolean,
    isPlaying: Boolean,
    player: PlayerController,
    favs: FavoritesController,
    onOpenChannel: (() -> Unit)? = null,
    onPlay: () -> Unit
) {
    val podcasts = LocalPodcasts.current
    val downloads = LocalDownloads.current
    val progress = podcasts?.progressOf(song.videoId)
    val inLater = podcasts?.isLater(song.videoId) == true
    val isFav = favs.isFav(song.videoId)
    var menu by remember { mutableStateOf(false) }
    var addDialog by remember { mutableStateOf(false) }
    if (addDialog) AddToPlaylistDialog(song) { addDialog = false }

    ContextMenuArea(items = {
        listOf(
            ContextMenuItem("Ver video") { player.onWatchPodcast?.invoke(song) },
            ContextMenuItem("Reproducir audio") { onPlay() }
        )
    }) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(CardBg)
                .clickable(onClick = onPlay)
                .padding(14.dp)
        ) {
            Row(verticalAlignment = Alignment.Top) {
                RemoteImage(song.thumbnail, Modifier.size(76.dp).clip(MaterialTheme.shapes.small))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        episode.title,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 16.sp,
                        color = if (isCurrent) Green else Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    val metaParts = buildList {
                        if (podcastTitle.isNotBlank()) add(podcastTitle)
                        episode.publishedText?.takeIf { it.isNotBlank() }?.let { add(it) }
                        episode.durationText?.takeIf { it.isNotBlank() }?.let { add(it) }
                    }
                    if (metaParts.isNotEmpty()) {
                        Text(
                            metaParts.joinToString(" · "),
                            color = if (onOpenChannel != null) Green else Muted,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = if (onOpenChannel != null) Modifier.clickable { onOpenChannel() } else Modifier
                        )
                    }
                    episode.description?.takeIf { it.isNotBlank() }?.let { desc ->
                        Spacer(Modifier.height(6.dp))
                        Text(desc, color = Muted, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
                Spacer(Modifier.width(10.dp))
                IconButton(onClick = { podcasts?.toggleLater(song) }) {
                    DesktopIcon(
                        if (inLater) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                        contentDescription = "Para más tarde",
                        tint = if (inLater) Green else Muted
                    )
                }
                Box {
                    IconButton(onClick = { menu = true }) {
                        DesktopIcon(Icons.Filled.MoreVert, contentDescription = "Más opciones", tint = Muted)
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text("Ver video") },
                            onClick = { menu = false; player.onWatchPodcast?.invoke(song) }
                        )
                        DropdownMenuItem(
                            text = { Text("Reproducir desde el principio") },
                            onClick = {
                                menu = false
                                player.playQueue(listOf(song), 0, PlaySource(podcastTitle), startPositionMs = 0L)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Reproducir a continuación") },
                            onClick = { menu = false; player.playNext(song) }
                        )
                        DropdownMenuItem(
                            text = { Text("Agregar a la cola") },
                            onClick = { menu = false; player.enqueue(song) }
                        )
                        DropdownMenuItem(
                            text = { Text(if (inLater) "Quitar de «Más tarde»" else "Guardar para más tarde") },
                            onClick = { menu = false; podcasts?.toggleLater(song) }
                        )
                        if (progress != null && !progress.isFinished) {
                            DropdownMenuItem(
                                text = { Text("Marcar como terminado") },
                                onClick = { menu = false; podcasts.markFinished(song.videoId) }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(if (isFav) "Quitar de favoritos" else "Agregar a favoritos") },
                            onClick = { menu = false; favs.toggleOf(song)?.invoke() }
                        )
                        DropdownMenuItem(
                            text = { Text("Agregar a una playlist") },
                            onClick = { menu = false; addDialog = true }
                        )
                        if (downloads != null) {
                            val isDl = downloads.isDownloaded(song.videoId)
                            val busy = downloads.isDownloading(song.videoId)
                            DropdownMenuItem(
                                text = { Text(if (busy) "Descargando…" else if (isDl) "Quitar descarga" else "Descargar episodio") },
                                enabled = !busy,
                                onClick = {
                                    menu = false
                                    if (isDl) downloads.remove(song.videoId) else downloads.download(song)
                                }
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = {
                        if (isCurrent) player.togglePlay() else onPlay()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isCurrent) Green else Color.White,
                        contentColor = Color.Black
                    ),
                    modifier = Modifier.height(34.dp)
                ) {
                    DesktopIcon(
                        if (isCurrent && isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    val label = when {
                        isCurrent && isPlaying -> "Pausar"
                        isCurrent -> "Continuar"
                        progress != null && !progress.isFinished && progress.positionMs > 5_000L ->
                            "Reanudar (${fmt(progress.positionMs)})"
                        else -> "Reproducir"
                    }
                    Text(label, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
                TextButton({ player.onWatchPodcast?.invoke(song) }) { Text("Ver video") }
                if (progress != null && progress.fraction > 0f) {
                    Spacer(Modifier.width(14.dp))
                    Box(
                        Modifier
                            .weight(1f)
                            .height(5.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color(0xFF383838))
                    ) {
                        Box(
                            Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(progress.fraction.coerceIn(0f, 1f))
                                .background(Green)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    if (progress.isFinished) {
                        DesktopIcon(Icons.Filled.CheckCircle, contentDescription = null, tint = Green, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Terminado", color = Green, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    } else {
                        Text("Quedan ${fmt(progress.remainingMs)}", color = Muted, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun PodcastChannelScreen(
    r: Route.Podcast,
    player: PlayerController,
    favs: FavoritesController,
    onBack: () -> Unit
) {
    val podcasts = LocalPodcasts.current
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize()) {
        BackBar("Podcast", onBack)
        Loader(r.browseId, { YTMusicApi.getPodcastChannelDetails(r.browseId) }) { details: PodcastChannelDetails? ->
            if (details == null) {
                Text("No se pudo cargar este programa de podcast.", color = Muted)
            } else {
                var episodes by remember(details) { mutableStateOf(details.episodes) }
                var nextToken by remember(details) { mutableStateOf(details.continuationToken) }
                var loadingMore by remember { mutableStateOf(false) }

                val title = details.name.ifBlank { r.title.ifBlank { "Podcast" } }
                val thumb = details.thumbnail.ifBlank { r.thumbnail }
                val following = podcasts?.isFollowing(r.browseId) == true

                LaunchedEffect(episodes, thumb) {
                    podcasts?.registerEpisodes(episodes.map { it.videoId })
                    if (following && thumb.isNotBlank()) {
                        podcasts?.updateThumbnail(r.browseId, thumb)
                    }
                }

                val songs = remember(episodes, title, thumb) {
                    episodes.map { it.toSong(title, r.browseId, thumb) }
                }
                val from = PlaySource(title, route = r)

                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
                    item {
                        Row(Modifier.padding(bottom = 12.dp), verticalAlignment = Alignment.Bottom) {
                            RemoteImage(thumb, Modifier.size(180.dp).clip(MaterialTheme.shapes.small))
                            Spacer(Modifier.width(24.dp))
                            Column(Modifier.weight(1f)) {
                                Text(title, fontSize = 32.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                if (r.subtitle.isNotBlank()) Text(r.subtitle, color = Muted)
                                Text("${episodes.size}${if (nextToken != null) "+" else ""} episodios", color = Muted)
                                Spacer(Modifier.height(14.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (songs.isNotEmpty()) {
                                        PlayButton("Reproducir último") {
                                            player.playPodcastEpisode(songs, 0, from, resumeIfAvailable = true)
                                        }
                                    }
                                    if (podcasts != null) {
                                        Button(
                                            onClick = {
                                                podcasts.toggleFollow(r.browseId, title, r.subtitle, thumb)
                                            },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = if (following) Green else CardBg,
                                                contentColor = if (following) Color.Black else Color.White
                                            )
                                        ) {
                                            DesktopIcon(
                                                if (following) Icons.Filled.Check else Icons.Filled.Add,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(if (following) "Siguiendo" else "Seguir podcast", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (songs.isEmpty()) {
                        item { Text("No se encontraron episodios en este canal.", color = Muted) }
                    }
                    itemsIndexed(episodes) { idx, ep ->
                        val epSong = songs[idx]
                        PodcastEpisodeCard(
                            episode = ep,
                            song = epSong,
                            podcastTitle = title,
                            isCurrent = player.current?.videoId == epSong.videoId,
                            isPlaying = player.isPlaying && player.current?.videoId == epSong.videoId,
                            player = player,
                            favs = favs,
                            onPlay = {
                                player.playPodcastEpisode(songs, idx, from, resumeIfAvailable = true)
                            }
                        )
                    }
                    if (nextToken != null) {
                        item {
                            Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                                if (loadingMore) {
                                    CircularProgressIndicator(color = Green)
                                } else {
                                    Button(
                                        onClick = {
                                            val tok = nextToken ?: return@Button
                                            scope.launch {
                                                loadingMore = true
                                                try {
                                                    val page = YTMusicApi.getPodcastEpisodesPage(tok)
                                                    if (page != null) {
                                                        val existingIds = episodes.map { it.videoId }.toSet()
                                                        val newOnes = page.episodes.filterNot { it.videoId in existingIds }
                                                        episodes = episodes + newOnes
                                                        nextToken = page.continuationToken
                                                    } else {
                                                        nextToken = null
                                                    }
                                                } catch (e: Exception) {
                                                } finally {
                                                    loadingMore = false
                                                }
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = CardBg, contentColor = TextMain)
                                    ) {
                                        Text("Cargar más episodios", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PodcastCategoryScreen(r: Route.PodcastCategory, open: (Route) -> Unit, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        BackBar(r.title, onBack)
        Loader(r.query, { PodcastDiscovery.searchPodcasts(r.query) }) { list ->
            if (list.isEmpty()) {
                Text("No se encontraron podcasts para «${r.title}».", color = Muted)
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(185.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    gridItems(list) { pod ->
                        PodcastResultCard(pod) {
                            open(Route.Podcast(pod.browseId, pod.title, pod.subtitle, pod.thumbnail))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LaterEpisodesScreen(
    player: PlayerController,
    favs: FavoritesController,
    open: (Route) -> Unit,
    onBack: () -> Unit
) {
    val podcasts = LocalPodcasts.current
    val items = podcasts?.laterEpisodes.orEmpty()
    val songs = remember(items) { items.map { it.toSong() } }
    val from = PlaySource("Episodios para más tarde", route = Route.LaterEpisodes)

    LaunchedEffect(songs) {
        podcasts?.registerEpisodes(songs.map { it.videoId })
    }

    Column(Modifier.fillMaxSize()) {
        BackBar("Volver", onBack)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Episodios para más tarde", fontSize = 34.sp, fontWeight = FontWeight.ExtraBold)
                Text("${items.size} episodios guardados", color = Muted)
            }
            if (songs.isNotEmpty()) {
                PlayButton("Reproducir todo") {
                    player.playPodcastEpisode(songs, 0, from, resumeIfAvailable = true)
                }
                Spacer(Modifier.width(8.dp))
                TextButton(onClick = { podcasts?.clearAllLater() }) {
                    Text("Vaciar lista", color = ErrorRed)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        if (items.isEmpty()) {
            Text(
                "No tenés episodios guardados para más tarde. Usá el ícono de marcador o el menú ⋮ en cualquier episodio de podcast.",
                color = Muted
            )
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
                itemsIndexed(items) { idx, item ->
                    val epSong = songs[idx]
                    PodcastEpisodeCard(
                        episode = PodcastEpisode(
                            videoId = item.videoId,
                            title = item.title,
                            description = item.description,
                            durationText = item.durationText,
                            publishedText = item.publishedText,
                            thumbnail = item.thumbnail
                        ),
                        song = epSong,
                        podcastTitle = item.podcastName,
                        isCurrent = player.current?.videoId == epSong.videoId,
                        isPlaying = player.isPlaying && player.current?.videoId == epSong.videoId,
                        player = player,
                        favs = favs,
                        onOpenChannel = item.podcastBrowseId?.let { id ->
                            { open(Route.Podcast(id, item.podcastName, "", item.thumbnail)) }
                        },
                        onPlay = {
                            player.playPodcastEpisode(songs, idx, from, resumeIfAvailable = true)
                        }
                    )
                }
            }
        }
    }
}

/** La sección que mejor sirve como "Hecho para vos": mixes / selecciones / recomendados, o la primera. */
private fun pickMadeForYou(sections: List<SectionUi>): SectionUi? {
    val keys = listOf("mix", "hecho para", "para ti", "para vos", "selecciones", "recomend", "descubr")
    for (k in keys) {
        sections.firstOrNull { it.title.contains(k, ignoreCase = true) && it.cards.isNotEmpty() }?.let { return it }
    }
    return sections.firstOrNull { it.cards.isNotEmpty() }
}

/** "Sorprendeme": arma una selección al azar con lo que trae Inicio y la reproduce. */
private fun surprise(sections: List<SectionUi>, player: PlayerController, open: (Route) -> Unit) {
    val cards = sections.flatMap { it.cards }
    val songs = cards.filter { it.type == "SONG" }.distinctBy { it.id }
    when {
        songs.size >= 3 -> {
            val picks = songs.shuffled().take(25).map {
                Song(
                    it.id,
                    it.title,
                    it.subtitle,
                    it.thumbnail,
                    0,
                    toFav = { FavoriteSong(it.id, it.title, it.subtitle, it.thumbnail, System.currentTimeMillis()) }
                )
            }
            player.playQueue(picks, 0, PlaySource("Sorpresa"))
        }
        songs.isNotEmpty() -> {
            val c = songs.random()
            player.playWithRelated(
                Song(
                    c.id,
                    c.title,
                    c.subtitle,
                    c.thumbnail,
                    0,
                    toFav = { FavoriteSong(c.id, c.title, c.subtitle, c.thumbnail, System.currentTimeMillis()) }
                )
            )
        }
        else -> cards.filter { it.type == "ALBUM" || it.type == "PLAYLIST" }
            .randomOrNull()
            ?.let { openCard(it, player, open) }
    }
}

@Composable
private fun MadeForYou(
    section: SectionUi,
    player: PlayerController,
    onCard: (CardUi) -> Unit,
    onShowAll: () -> Unit,
    onSurprise: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val state = rememberLazyListState()
    val reduced = DesktopLayoutPreferences.reduceMotion
    fun move(distance: Float) {
        scope.launch { if (reduced) state.scrollBy(distance) else state.animateScrollBy(distance) }
    }
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Hecho para vos", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
            TextButton(onClick = onShowAll) { Text("Mostrar todo", color = Muted) }
            IconButton(onClick = { move(-800f) }) {
                DesktopIcon(Icons.Filled.ChevronLeft, contentDescription = "Anterior")
            }
            IconButton(onClick = { move(800f) }) {
                DesktopIcon(Icons.Filled.ChevronRight, contentDescription = "Siguiente")
            }
        }
        Spacer(Modifier.height(10.dp))
        LazyRow(
            state = state,
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            items(section.cards) { card ->
                val song = cardSongOrNull(card)
                MediaCard(card.title, card.subtitle, card.thumbnail, songForMenu = song, player = player,
                    featured = true, quickPlay = song?.let { { player.playWithRelated(it) } }) {
                    onCard(card)
                }
            }
            item { SurpriseCard(onSurprise) }
        }
    }
}

@Composable
private fun SurpriseCard(onClick: () -> Unit) {
    val palette = LocalDesktopPalette.current
    val panoramic = palette == DesktopPalette.OCEAN
    Box(
        Modifier
            .width(if (panoramic) 218.dp else 190.dp)
            .height(if (panoramic) 168.dp else 190.dp)
            .clip(palette.panelShape)
            .background(Brush.linearGradient(listOf(lerp(Green, CardBg, 0.72f), CardBg)))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, palette.panelShape)
            .clickable(onClick = onClick)
            .padding(18.dp)
    ) {
        DesktopIcon(
            Icons.Filled.AutoAwesome,
            contentDescription = null,
            tint = Green,
            modifier = Modifier.size(34.dp).align(Alignment.TopStart)
        )
        Column(Modifier.align(Alignment.BottomStart)) {
            Text("Sorprendeme", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
            Text("Escuchá una selección al azar", fontSize = 12.sp, color = Muted)
        }
    }
}

@Composable
private fun QuickAccessRow(items: List<Access>) {
    val palette = LocalDesktopPalette.current
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items.forEach { a ->
            Row(
                Modifier
                    .width(if (palette == DesktopPalette.NIGHT) 158.dp else 178.dp)
                    .clip(palette.panelShape)
                    .background(CardBg)
                    .clickable(onClick = a.onClick)
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DesktopIcon(a.icon, contentDescription = null, tint = Green, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(a.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(a.subtitle, color = Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun RecentlyPlayed(recents: List<RecentSong>, player: PlayerController, onMore: () -> Unit) {
    val palette = LocalDesktopPalette.current
    val songs = remember(recents) { recents.take(8).map { it.toSong() } }
    val from = PlaySource("Historial", route = Route.History)
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Reproducido recientemente", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
            TextButton(onClick = onMore) { Text("Mostrar todo", color = Muted) }
        }
        Spacer(Modifier.height(8.dp))
        songs.chunked(2).forEachIndexed { rowIdx, pair ->
            Row(
                Modifier.fillMaxWidth().padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                pair.forEachIndexed { j, song ->
                    val i = rowIdx * 2 + j
                    Row(
                        Modifier
                            .weight(1f)
                            .clip(palette.panelShape)
                            .background(CardBg)
                            .clickable { player.playQueue(songs, i, from) }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val width = if (palette == DesktopPalette.OCEAN) 64.dp else 46.dp
                        RemoteImage(song.thumbnail, Modifier.size(width, 46.dp).clip(palette.artworkShape))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(song.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(song.artist, color = Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        DesktopIcon(
                            Icons.Filled.PlayArrow,
                            contentDescription = "Reproducir",
                            tint = if (player.current?.videoId == song.videoId) Green else TextMain
                        )
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun HistoryScreen(player: PlayerController, favs: FavoritesController, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val recents by remember { RecentsStore.getRecents(dataDir) }.collectAsState(initial = emptyList())
    val songs = remember(recents) { recents.map { it.toSong() } }
    val from = PlaySource("Historial", route = Route.History)
    Column(Modifier.fillMaxSize()) {
        BackBar("Volver", onBack)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Historial", fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
            if (songs.isNotEmpty()) {
                PlayButton("Reproducir") { player.playQueue(songs, 0, from) }
                Spacer(Modifier.width(8.dp))
                TextButton(onClick = {
                    scope.launch {
                        try {
                            RecentsStore.clearRecents(dataDir)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                        }
                    }
                }) { Text("Borrar", color = ErrorRed) }
            }
        }
        Spacer(Modifier.height(8.dp))
        if (songs.isEmpty()) {
            Text("Todavía no escuchaste nada.", color = Muted)
        } else {
            SongList(songs, player, favs, from)
        }
    }
}

@Composable
internal fun SectionsView(
    sections: List<SectionUi>,
    player: PlayerController? = null,
    onShowAll: ((SectionUi) -> Unit)? = null,
    onCard: (CardUi) -> Unit
) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        items(sections) { sec ->
            SectionRow(sec, player = player, onShowAll = onShowAll?.let { f -> { f(sec) } }, onClick = onCard)
        }
    }
}

@Composable
private fun SectionRow(
    section: SectionUi,
    player: PlayerController? = null,
    onShowAll: (() -> Unit)? = null,
    onClick: (CardUi) -> Unit
) {
    val scope = rememberCoroutineScope()
    val state = rememberLazyListState()
    val reduced = DesktopLayoutPreferences.reduceMotion
    fun move(distance: Float) {
        scope.launch { if (reduced) state.scrollBy(distance) else state.animateScrollBy(distance) }
    }

    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                section.title,
                fontSize = 24.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (onShowAll != null) {
                TextButton(onClick = onShowAll) { Text("Mostrar todo", color = Muted) }
            }
            IconButton(onClick = { move(-700f) }) {
                DesktopIcon(Icons.Filled.ChevronLeft, contentDescription = "Anterior")
            }
            IconButton(onClick = { move(700f) }) {
                DesktopIcon(Icons.Filled.ChevronRight, contentDescription = "Siguiente")
            }
        }
        Spacer(Modifier.height(8.dp))
        LazyRow(state = state, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            items(section.cards) { card ->
                FeedCard(card, Modifier.width(190.dp), player) { onClick(card) }
            }
        }
    }
}

@Composable
internal fun FeedCard(
    card: CardUi,
    moodModifier: Modifier,
    player: PlayerController?,
    big: Boolean = false,
    onClick: () -> Unit
) {
    val category = card.moodCategory
    if (category != null) {
        MoodCategoryCard(category, moodModifier, onClick)
    } else {
        MediaCard(
            title = card.title,
            subtitle = card.subtitle,
            thumbnail = card.thumbnail,
            wide = card.wide,
            round = card.type == "ARTIST",
            big = big,
            songForMenu = cardSongOrNull(card),
            player = player,
            onClick = onClick
        )
    }
}

// ───────────────────────────── Biblioteca (favoritos + álbumes + podcasts) ─────────────────────────────

@Composable
private fun SmartMusicLibrary(player: PlayerController, favs: FavoritesController) {
    var selected by remember { mutableStateOf("smart:most_played") }
    val recents by remember { RecentsStore.getRecents(dataDir) }.collectAsState(initial = emptyList())
    val smart = SmartPlaylistsProvider
    val songs = remember(selected, favs.songs, recents, player.statsVersion) {
        val favorites = favs.songs.mapNotNull { it.toFav?.invoke() }
        when (selected) {
            "smart:recently_added" -> smart.recentlyAdded(favorites).map { it.toSong() }
            "smart:recently_played" -> smart.recentlyPlayed(recents).map { it.toSong() }
            "smart:not_played_recently" -> smart.notPlayedRecently(favorites).map { it.toSong() }
            "smart:unplayed_favorites" -> smart.unplayedFavorites(favorites).map { it.toSong() }
            "smart:hidden_gems" -> smart.hiddenGems(favorites).map { it.toSong() }
            else -> {
                val stats = PlayStatsStore.getAll()
                val list = if (selected == "smart:weekly_heavy") smart.weeklyMostPlayed(stats) else smart.mostPlayed(stats)
                list.map { Song(it.videoId, it.title, it.artist, it.thumbnail, 0) }
            }
        }
    }
    val label = if (selected == "smart:most_played") "Más escuchadas" else smart.labelFor(selected)
    var menu by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { menu = true }) { Text("$label ▾") }
        DropdownMenu(menu, { menu = false }) {
            smart.SMART_PLAYLIST_IDS.forEach { id ->
                DropdownMenuItem(text = { Text(if (id == "smart:most_played") "Más escuchadas" else smart.labelFor(id)) },
                    onClick = { selected = id; menu = false })
            }
        }
    }
    if (songs.isEmpty()) Text("Todavía no hay canciones para esta lista.", color = Muted)
    else SongList(songs, player, favs, PlaySource(label, section = 2), numbered = true)
}

@Composable
private fun LibraryScreen(player: PlayerController, favs: FavoritesController, open: (Route) -> Unit) {
    val savedAlbums by remember { AlbumsStore.getSavedAlbums(dataDir) }.collectAsState(initial = emptyList())
    val podcasts = LocalPodcasts.current
    var libTab by remember { mutableStateOf(0) } // 0 = Favoritos, 1 = Álbumes, 2 = Podcasts seguidos

    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Tu biblioteca", fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
            if (libTab == 0 && favs.songs.isNotEmpty()) {
                PlayButton("Reproducir todo") {
                    player.playQueue(favs.songs, 0, PlaySource("Tu biblioteca", section = 2))
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                "Canciones favoritas (${favs.songs.size})",
                "Álbumes (${savedAlbums.size})",
                "Podcasts (${podcasts?.followed?.size ?: 0})",
                "Listas inteligentes"
            ).forEachIndexed { idx, label ->
                val active = libTab == idx
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (active) Color.White else CardBg)
                        .clickable { libTab = idx }
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text(label, fontWeight = FontWeight.Bold, color = if (active) Color.Black else Color.White, fontSize = 13.sp)
                }
            }
        }
        Spacer(Modifier.height(14.dp))

        when (libTab) {
            3 -> SmartMusicLibrary(player, favs)
            0 -> {
                if (favs.songs.isEmpty()) {
                    Text(
                        "Todavía no tenés favoritos. Tocá el corazón de una canción para guardarla acá.",
                        color = Muted
                    )
                } else {
                    SongList(favs.songs, player, favs, PlaySource("Tu biblioteca", section = 2), numbered = true)
                }
            }
            1 -> {
                if (savedAlbums.isEmpty()) {
                    Text("Todavía no guardaste álbumes.", color = Muted)
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(180.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        gridItems(savedAlbums) { alb ->
                            MediaCard(alb.title, alb.artist, alb.thumbnail) {
                                open(Route.Album(alb.id, alb.title, alb.artist, alb.thumbnail, alb.artist))
                            }
                        }
                    }
                }
            }
            else -> {
                val followed = podcasts?.followed.orEmpty()
                if (followed.isEmpty()) {
                    Text("Todavía no seguís ningún podcast.", color = Muted)
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(180.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        gridItems(followed) { pod ->
                            MediaCard(pod.title, pod.subtitle, pod.thumbnail) {
                                open(Route.Podcast(pod.browseId, pod.title, pod.subtitle, pod.thumbnail))
                            }
                        }
                    }
                }
            }
        }
    }
}

// ───────────────────────────── Detalle: álbum / playlist ─────────────────────────────

@Composable
private fun AlbumScreen(r: Route.Album, player: PlayerController, favs: FavoritesController, onBack: () -> Unit) {
    val savedAlbums by remember { AlbumsStore.getSavedAlbums(dataDir) }.collectAsState(initial = emptyList())
    val isAlbumSaved = remember(savedAlbums, r.browseId) { AlbumsStore.isSaved(savedAlbums, r.browseId) }

    Column(Modifier.fillMaxSize()) {
        BackBar("Volver", onBack)
        Loader(r, {
            val loadedTracks = YTMusicApi.getAlbumTracks(r.browseId, r.artist).map { t ->
                Song(
                    t.videoId,
                    t.title,
                    t.artist.ifBlank { r.artist },
                    t.thumbnail.ifBlank { r.thumbnail },
                    t.duration,
                    toFav = { t.toFavoriteSong() }
                )
            }
            if (loadedTracks.isNotEmpty()) loadedTracks
            else {
                savedAlbums.firstOrNull { it.id == r.browseId }?.songs?.map { it.toSong() }.orEmpty()
            }
        }) { songs ->
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                item {
                    Row(Modifier.padding(bottom = 16.dp), verticalAlignment = Alignment.Bottom) {
                        RemoteImage(r.thumbnail, Modifier.size(190.dp).clip(MaterialTheme.shapes.small))
                        Spacer(Modifier.width(24.dp))
                        Column {
                            Text(r.title, fontSize = 32.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            if (r.subtitle.isNotBlank()) Text(r.subtitle, color = Muted)
                            Text("${songs.size} canciones", color = Muted)
                            Spacer(Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (songs.isNotEmpty()) {
                                    PlayButton("Reproducir") { player.playQueue(songs, 0, PlaySource(r.title, route = r)) }
                                }
                                Button(
                                    onClick = {
                                        val favSongs = songs.map { s ->
                                            s.toFav?.invoke()
                                                ?: FavoriteSong(s.videoId, s.title, s.artist, s.thumbnail, System.currentTimeMillis())
                                        }
                                        val albumObj = SavedAlbum(
                                            id = r.browseId,
                                            title = r.title,
                                            artist = r.artist.ifBlank { r.subtitle },
                                            thumbnail = r.thumbnail,
                                            songs = favSongs,
                                            savedAt = System.currentTimeMillis()
                                        )
                                        appScope.launch {
                                            try {
                                                AlbumsStore.toggleAlbumSaved(dataDir, albumObj)
                                            } catch (e: Exception) {
                                            }
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (isAlbumSaved) Green else CardBg,
                                        contentColor = if (isAlbumSaved) Color.Black else Color.White
                                    )
                                ) {
                                    DesktopIcon(
                                        if (isAlbumSaved) Icons.Filled.Check else Icons.Filled.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (isAlbumSaved) "En tu biblioteca" else "Guardar álbum", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
                if (songs.isEmpty()) {
                    item { Text("No se encontraron canciones para este elemento.", color = Muted) }
                }
                itemsIndexed(songs) { i, song ->
                    SongRow(
                        song = song,
                        number = i + 1,
                        isCurrent = player.current?.videoId == song.videoId,
                        isFav = favs.isFav(song.videoId),
                        onToggleFav = favs.toggleOf(song), player = player
                    ) { player.playQueue(songs, i, PlaySource(r.title, route = r)) }
                }
            }
        }
    }
}

// ───────────────────────────── Detalle: artista ─────────────────────────────

@Composable
private fun ArtistScreen(
    r: Route.Artist,
    player: PlayerController,
    favs: FavoritesController,
    open: (Route) -> Unit,
    onBack: () -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        BackBar("Volver", onBack)
        Loader(r, { YTMusicApi.getArtistDetails(r.name) }) { d ->
            if (d == null) {
                Text("No se encontró información de este artista.", color = Muted)
            } else {
                val top = d.topSongs.map { s ->
                    Song(s.videoId, s.title, s.artist.ifBlank { d.name }, s.thumbnail, s.duration, toFav = { s.toFavoriteSong() })
                }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        Row(Modifier.padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            RemoteImage(d.thumbnail, Modifier.size(160.dp).clip(CircleShape))
                            Spacer(Modifier.width(24.dp))
                            Column {
                                Text(d.name, fontSize = 36.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                d.listenersText?.let { Text(it, color = Muted) }
                                d.subscriberCount?.let { Text("$it seguidores", color = Muted) }
                                Spacer(Modifier.height(12.dp))
                                if (top.isNotEmpty()) PlayButton("Reproducir") { player.playQueue(top, 0, PlaySource(d.name, route = r)) }
                            }
                        }
                    }
                    d.bio?.takeIf { it.isNotBlank() }?.let { bio ->
                        item {
                            Text(bio, color = Muted, maxLines = 4, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(bottom = 12.dp))
                        }
                    }
                    if (top.isNotEmpty()) {
                        item { Text("Canciones populares", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(vertical = 8.dp)) }
                        itemsIndexed(top) { i, song ->
                            SongRow(
                                song = song,
                                number = i + 1,
                                isCurrent = player.current?.videoId == song.videoId,
                                isFav = favs.isFav(song.videoId),
                                onToggleFav = favs.toggleOf(song), player = player
                            ) { player.playQueue(top, i, PlaySource(d.name, route = r)) }
                        }
                    }
                    if (d.albums.isNotEmpty()) {
                        item {
                            AlbumsRow("Álbumes", d.albums.map { Triple(it.title, it.subtitle, it.thumbnail) }) { idx ->
                                val a = d.albums[idx]
                                open(Route.Album(a.browseId, a.title, a.subtitle, a.thumbnail, d.name))
                            }
                        }
                    }
                    if (d.singles.isNotEmpty()) {
                        item {
                            AlbumsRow("Sencillos", d.singles.map { Triple(it.title, it.subtitle, it.thumbnail) }) { idx ->
                                val a = d.singles[idx]
                                open(Route.Album(a.browseId, a.title, a.subtitle, a.thumbnail, d.name))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AlbumsRow(title: String, entries: List<Triple<String, String, String>>, onClick: (Int) -> Unit) {
    Column(Modifier.padding(top = 20.dp)) {
        Text(title, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(8.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            itemsIndexed(entries) { i, e -> MediaCard(e.first, e.second, e.third) { onClick(i) } }
        }
    }
}

// ───────────────────────────── Descargas / Mostrar todo ─────────────────────────────

@Composable
private fun DownloadsScreen(
    player: PlayerController,
    favs: FavoritesController,
    onBack: () -> Unit,
    onImportLink: () -> Unit = {}
) {
    val downloads = LocalDownloads.current
    var confirmAll by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        BackBar("Volver", onBack)
        if (downloads == null) {
            Text("Las descargas no están disponibles.", color = Muted)
            return@Column
        }
        val batch by downloads.batchState.collectAsState()
        val songs = remember(downloads.items) { downloads.items.map { it.toSong() } }
        val from = PlaySource("Descargas", route = Route.Downloads)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                Text("Descargas", fontSize = 34.sp, fontWeight = FontWeight.ExtraBold)
                Text("${songs.size} canciones · suenan sin internet", color = Muted)
            }
            Button(
                onClick = onImportLink,
                colors = ButtonDefaults.buttonColors(containerColor = Green, contentColor = Color.Black)
            ) {
                DesktopIcon(Icons.Filled.Link, null, Modifier.size(18.dp), tint = Color.Black)
                Spacer(Modifier.width(6.dp))
                Text("Descargar por link", fontWeight = FontWeight.Bold)
            }
            if (songs.isNotEmpty()) {
                PlayButton("Reproducir todo") { player.playQueue(songs, 0, from) }
                TextButton(onClick = { confirmAll = true }) { Text("Borrar todo", color = ErrorRed) }
            }
        }
        if (batch.hasBanner) {
            Spacer(Modifier.height(12.dp))
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(CardBg)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(Modifier.weight(1f)) {
                        if (batch.batchTitle.isNotBlank()) {
                            Text(
                                batch.batchTitle,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(batch.summaryText(), color = Muted, fontSize = 13.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (batch.isRunning) {
                            OutlinedButton(onClick = { downloads.cancelBatchDownload() }) {
                                Text("Cancelar lote", color = ErrorRed)
                            }
                        } else {
                            if (batch.failedItems.isNotEmpty()) {
                                Button(
                                    onClick = { downloads.retryFailedBatchDownloads() },
                                    colors = ButtonDefaults.buttonColors(containerColor = Green, contentColor = Color.Black)
                                ) {
                                    Text("Reintentar fallidas (${batch.failedItems.size})", fontWeight = FontWeight.Bold)
                                }
                            }
                            TextButton(onClick = { downloads.dismissBatchSummary() }) {
                                Text("Ocultar")
                            }
                        }
                    }
                }
                if (batch.totalCount > 0) {
                    val progressFraction = ((batch.completedCount + batch.failedItems.size).toFloat() / batch.totalCount)
                        .coerceIn(0f, 1f)
                    LinearProgressIndicator(
                        progress = { progressFraction },
                        modifier = Modifier.fillMaxWidth(),
                        color = Green
                    )
                }
                if (batch.activeTracks.isNotEmpty()) {
                    Text(
                        text = "En curso: " + batch.activeTracks.joinToString(" · ") { it.title },
                        color = Muted,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (batch.failedItems.isNotEmpty() && !batch.isRunning) {
                    val sampleErrors = batch.failedItems.take(3).joinToString(" · ") { "${it.track.title}: ${it.error}" }
                    Text(
                        text = sampleErrors,
                        color = ErrorRed,
                        fontSize = 12.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        if (downloads.pending.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Text("Descargando…", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            downloads.pending.forEach { s ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RemoteImage(s.thumbnail, Modifier.size(40.dp).clip(MaterialTheme.shapes.small))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(s.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(s.artist, color = Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    CircularProgressIndicator(Modifier.size(20.dp), color = Green, strokeWidth = 2.dp)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        if (songs.isEmpty()) {
            Text(
                "Todavía no descargaste nada. Usá el menú ⋮ de una canción (o el botón de descarga de la barra) y elegí «Descargar».",
                color = Muted
            )
        } else {
            SongList(songs, player, favs, from)
        }
    }
    if (confirmAll) {
        AlertDialog(
            onDismissRequest = { confirmAll = false },
            containerColor = CardBg,
            title = { Text("¿Borrar todas las descargas?", fontWeight = FontWeight.ExtraBold) },
            text = { Text("Se borran los archivos de la PC. Las canciones siguen disponibles por internet.", color = Muted) },
            confirmButton = {
                TextButton(onClick = {
                    confirmAll = false
                    downloads?.removeAll()
                }) { Text("Borrar", color = ErrorRed) }
            },
            dismissButton = { TextButton(onClick = { confirmAll = false }) { Text("Cancelar") } }
        )
    }
}

@Composable
private fun SectionScreen(r: Route.Section, player: PlayerController, open: (Route) -> Unit, onBack: () -> Unit) {
    val wide = r.cards.any { it.wide }
    Column(Modifier.fillMaxSize()) {
        BackBar(r.title, onBack)
        LazyVerticalGrid(
            columns = GridCells.Adaptive(if (wide) 280.dp else 190.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            gridItems(r.cards) { card ->
                FeedCard(card, Modifier.fillMaxWidth(), player) { openCard(card, player, open) }
            }
        }
    }
}

// ───────────────────────────── Explorar ─────────────────────────────

@Composable
private fun ChartScreen(r: Route.Chart, player: PlayerController, open: (Route) -> Unit, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        BackBar(r.title, onBack)
        Loader(r, { YTMusicApi.getChartsFeed(r.browseId, r.params).map { it.toUi() } }) { sections ->
            if (sections.isEmpty()) {
                Text("No hay contenido para mostrar acá todavía.", color = Muted)
            } else {
                SectionsView(
                    sections,
                    player = player,
                    onShowAll = { open(Route.Section(it.title, it.cards)) }
                ) { openCard(it, player, open) }
            }
        }
    }
}

@Composable
private fun MoodsHomeScreen(open: (Route) -> Unit, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        BackBar("Estados de ánimo y géneros", onBack)
        Loader(Unit, { DesktopDiscoveryCache.getMoodSections() }) { sections ->
            LazyVerticalGrid(
                columns = GridCells.Adaptive(210.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                sections.forEach { sec ->
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Text(sec.title, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 12.dp))
                    }
                    gridItems(sec.categories) { category ->
                        MoodCategoryCard(category, Modifier.fillMaxWidth()) { open(Route.Mood(category)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun MoodCategoryCard(category: MoodGenreCategory, modifier: Modifier, onClick: () -> Unit) {
    DesktopMoodCategoryTile(category, modifier, onClick)
}

@Composable
private fun MoodPlaylistsScreen(
    r: Route.Mood,
    player: PlayerController,
    open: (Route) -> Unit,
    onBack: () -> Unit
) {
    val category = r.category
    val scope = rememberCoroutineScope()
    var playingAll by remember { mutableStateOf(false) }
    val heroColor = Color(SearchDiscoveryCatalog.resolveMoodAccentColor(category.title, category.colorArgb) or 0xFF000000L)

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(170.dp)
                .background(Brush.verticalGradient(listOf(heroColor.copy(alpha = 0.45f), Color.Transparent)))
        )
        Column(Modifier.fillMaxSize()) {
            BackBar(category.title, onBack)
            Loader(category, {
                YTMusicApi.getMoodCategoryPlaylists(params = category.params, browseId = category.browseId)
            }) { list ->
                if (list.isNotEmpty()) {
                    Row(
                        Modifier.fillMaxWidth().padding(bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Selección de ${category.title}", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        PlayButton(if (playingAll) "Cargando…" else "Reproducir todo") {
                            if (!playingAll) {
                                playingAll = true
                                scope.launch {
                                    val tracks = withContext(Dispatchers.IO) {
                                        list.take(4).flatMap { pl ->
                                            runCatching { YTMusicApi.getAlbumTracks(pl.browseId, "Varios artistas") }.getOrDefault(emptyList())
                                        }.distinctBy { it.videoId }.map { it.toDesktopSong() }
                                    }
                                    playingAll = false
                                    if (tracks.isNotEmpty()) {
                                        player.playQueue(tracks, 0, PlaySource(category.title, route = r))
                                    }
                                }
                            }
                        }
                    }
                }
                if (list.isEmpty()) {
                    Text("No se encontraron playlists para esta categoría.", color = Muted)
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(175.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        gridItems(list) { p ->
                            MediaCard(p.title, p.subtitle, p.thumbnail) {
                                open(Route.Album(p.browseId, p.title, p.subtitle, p.thumbnail, ""))
                            }
                        }
                    }
                }
            }
        }
    }
}

// ───────────────────────────── Barra de reproducción avanzada (Lote C) ─────────────────────────────

private fun formatSpeedPill(v: Float): String =
    if (v == v.toInt().toFloat()) "${v.toInt()}x" else "${v}x"

@Composable
private fun PlayerBar(
    player: PlayerController,
    favs: FavoritesController,
    artwork: PlaybackArtwork,
    panel: Int,
    onPanel: (Int) -> Unit,
    onExpand: () -> Unit = {},
    onOpenKaraoke: () -> Unit = {},
    onOpenRoute: (Route) -> Unit,
    connectEnabled: Boolean = false,
    connectCount: Int = 0,
    onOpenConnect: () -> Unit = {},
    onSourceClick: (PlaySource) -> Unit
) {
    val song = player.current ?: return
    val compact = DesktopLayoutPreferences.compactPlayer
    val isFav = favs.isFav(song.videoId)
    val toggleFavorite = favs.toggleOf(song)
    val downloads = LocalDownloads.current
    val podcasts = LocalPodcasts.current
    val podcast = song.isPodcastEpisode || podcasts?.progressOf(song.videoId) != null
    var menu by remember { mutableStateOf(false) }
    var speedMenu by remember { mutableStateOf(false) }
    var sleepMenu by remember { mutableStateOf(false) }
    var showEqualizerDialog by remember { mutableStateOf(false) }
    var showPipelineOverlay by remember { mutableStateOf(false) }
    var songForPlaylist by remember { mutableStateOf<Song?>(null) }
    songForPlaylist?.let { selected -> AddToPlaylistDialog(selected) { songForPlaylist = null } }
    if (showPipelineOverlay) {
        DesktopAudioPipelineOverlay(
            songTitle = song.title,
            songArtist = song.artist,
            quality = player.audioQualityInfo,
            telemetry = player.liveAudioTelemetry,
            equalizerState = DesktopPreferences.equalizerState,
            customProfiles = DesktopPreferences.equalizerCustomProfiles,
            normalizeVolume = DesktopLayoutPreferences.normalizeVolume,
            onDismiss = { showPipelineOverlay = false }
        )
    }
    if (showEqualizerDialog && player.equalizerAvailable) {
        DesktopEqualizerDialog(
            state = DesktopPreferences.equalizerState,
            customProfiles = DesktopPreferences.equalizerCustomProfiles,
            onEnabledChange = player::setEqualizerEnabled,
            onSelectPreset = player::selectEqualizerPreset,
            onBandChange = player::setEqualizerBand,
            onPreampChange = player::setEqualizerPreamp,
            onAutoPreampChange = player::setEqualizerAutoPreamp,
            onBassBoostChange = player::setEqualizerBassBoost,
            onStereoWidthChange = player::setEqualizerStereoWidth,
            onVocalAttenuationChange = player::setVocalAttenuation,
            onSaveProfile = player::saveEqualizerProfile,
            onRenameProfile = player::renameEqualizerProfile,
            onDeleteProfile = player::deleteEqualizerProfile,
            onReset = player::resetEqualizer,
            onDismiss = { showEqualizerDialog = false }
        )
    }

    val info: @Composable (Modifier) -> Unit = { modifier ->
        val route = song.podcastBrowseId?.let { Route.Podcast(it, song.artist, "", song.thumbnail) }
            ?: song.artist.takeIf(String::isNotBlank)?.let { Route.Artist(it) }
        Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PlaybackCover(
                artwork,
                Modifier
                    .size(if (compact) 36.dp else 46.dp)
                    .clickable(onClickLabel = "Expandir reproductor", onClick = onExpand)
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    song.title,
                    Modifier.clickable(onClickLabel = "Expandir reproductor", onClick = onExpand),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(player.message ?: song.artist,
                    Modifier.clickable(enabled = route != null && player.message == null) { route?.let(onOpenRoute) },
                    color = if (player.message != null) MaterialTheme.colorScheme.error else Muted,
                    style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                AudioQualitySummaryBadge(
                    quality = player.audioQualityInfo,
                    onClick = { showPipelineOverlay = true },
                    compact = true
                )
            }
            PlayerIcon(Icons.Filled.KeyboardArrowUp, "Expandir reproductor", false, onExpand)
        }
    }

    val transport: @Composable (Modifier) -> Unit = { modifier ->
        Row(modifier, horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            PlayerIcon(Icons.Filled.Shuffle, "Aleatorio", player.shuffle, player::toggleShuffle)
            PlayerIcon(Icons.Filled.SkipPrevious, "Anterior", action = player::previous)
            IconButton(player::togglePlay, Modifier.padding(horizontal = 3.dp).size(if (compact) 36.dp else 42.dp)
                .clip(CircleShape).background(Green), enabled = !player.loading) {
                if (player.loading) CircularProgressIndicator(Modifier.size(16.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
                else DesktopIcon(if (player.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    if (player.isPlaying) "Pausar" else "Reproducir", tint = MaterialTheme.colorScheme.onPrimary)
            }
            PlayerIcon(Icons.Filled.SkipNext, "Siguiente") { player.next() }
            PlayerIcon(if (player.loop == Loop.ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                "Repetir", player.loop != Loop.OFF, player::cycleLoop)
        }
    }
    val secondary: @Composable (Modifier, Boolean) -> Unit = { modifier, wide ->
        Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.End) {
            if (player.equalizerAvailable) {
                val eqActive = DesktopPreferences.equalizerState.isProcessingActive
                Box {
                    PlayerIcon(
                        icon = Icons.Filled.GraphicEq,
                        label = if (eqActive) "Ecualizador (activo)" else "Ecualizador",
                        active = showEqualizerDialog || eqActive
                    ) { showEqualizerDialog = !showEqualizerDialog }
                    if (eqActive) {
                        Box(
                            Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 4.dp, end = 4.dp)
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(Green)
                        )
                    }
                }
            }
            DesktopConnectButton(enabled = connectEnabled, connectedCount = connectCount, onClick = onOpenConnect)
            PlayerIcon(Icons.Filled.Mic, "Letra", panel == 2) { onPanel(2) }
            PlayerIcon(Icons.Filled.Fullscreen, "Modo Karaoke", false, onOpenKaraoke)
            PlayerIcon(Icons.AutoMirrored.Filled.QueueMusic, "Cola", panel == 1) { onPanel(1) }
            if (downloads != null) {
                val downloaded = downloads.isDownloaded(song.videoId)
                if (downloads.isDownloading(song.videoId)) {
                    Box(Modifier.size(30.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(Modifier.size(15.dp), strokeWidth = 2.dp)
                    }
                } else {
                    PlayerIcon(if (downloaded) Icons.Filled.DownloadDone else Icons.Filled.Download,
                        if (downloaded) "Quitar descarga" else "Descargar", downloaded) {
                        if (downloaded) downloads.remove(song.videoId) else downloads.download(song)
                    }
                }
            }
            Box {
                var volumeMenu by remember { mutableStateOf(false) }
                PlayerIcon(if (player.muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                    if (wide) "Silenciar o activar sonido" else "Volumen", player.muted) {
                    if (wide) player.toggleMute() else volumeMenu = true
                }
                DropdownMenu(volumeMenu, { volumeMenu = false }) {
                    SlimSlider(
                        value = player.volume,
                        onValueChange = player::setVolumeLevel,
                        valueRange = 0f..100f,
                        trackHeight = 3.dp,
                        thumbRadius = 5.dp,
                        scrollStep = 5f,
                        modifier = Modifier.width(136.dp).padding(horizontal = 10.dp)
                            .semantics { contentDescription = "Volumen" }
                    )
                    DropdownMenuItem({ Text(if (player.muted) "Activar sonido" else "Silenciar") }, { player.toggleMute() })
                }
            }
            if (wide) SlimSlider(
                value = player.volume,
                onValueChange = player::setVolumeLevel,
                valueRange = 0f..100f,
                trackHeight = 3.dp,
                thumbRadius = 5.dp,
                scrollStep = 5f,
                modifier = Modifier.width(74.dp).semantics { contentDescription = "Volumen" }
            )
            Box {
                PlayerIcon(Icons.Filled.MoreVert, "Más controles") { menu = true }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem({ Text(if (isFav) "Quitar de favoritos" else "Agregar a favoritos") }, {
                        menu = false
                        toggleFavorite?.invoke()
                    }, enabled = toggleFavorite != null)
                    DropdownMenuItem({ Text("Agregar a playlist") }, { menu = false; songForPlaylist = song })
                    if (podcast) DropdownMenuItem({ Text("Ver video") }, { menu = false; player.onWatchPodcast?.invoke(song) })
                    player.source?.takeIf { it.route != null || it.section != null }?.let { source ->
                        DropdownMenuItem({ Text("Ir a ${source.label}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            { menu = false; onSourceClick(source) })
                    }
                    DropdownMenuItem({ Text("Retroceder 10 segundos") }, { menu = false; player.seekBy(-10_000L) })
                    DropdownMenuItem({ Text("Avanzar 30 segundos") }, { menu = false; player.seekBy(30_000L) })
                    DropdownMenuItem({ Text("Velocidad ${formatSpeedPill(player.playbackSpeed)}") }, { menu = false; speedMenu = true })
                    DropdownMenuItem({ Text("Temporizador de sueño") }, { menu = false; sleepMenu = true })
                    if (!podcast && song.videoId.isNotBlank()) DropdownMenuItem(
                        { Text(if (player.generatingMix) "Armando Mix Inteligente…" else "Mix Inteligente") },
                        { menu = false; player.startSmartMix(song) }, enabled = !player.generatingMix,
                        leadingIcon = { Icon(Icons.Rounded.AutoAwesome, contentDescription = null) })
                    DropdownMenuItem({ Text("Crear playlist Mix") },
                        { menu = false; player.generateMix(song) }, enabled = !podcast && !player.generatingMix && song.videoId.isNotBlank())
                }
                DropdownMenu(speedMenu, { speedMenu = false }) {
                    listOf(.75f, 1f, 1.25f, 1.5f, 2f).forEach { speed ->
                        DropdownMenuItem({ Text(formatSpeedPill(speed), color = if (player.playbackSpeed == speed) Green else TextMain) },
                            { speedMenu = false; player.setSpeed(speed) })
                    }
                }
                DropdownMenu(sleepMenu, { sleepMenu = false }) {
                    val end = player.sleepEndsAt
                    if (end != null || player.sleepStopAfterCurrent) {
                        Text(if (end != null) "Se pausa a las ${clock(end)}" else "Se pausa al terminar esta pista",
                            Modifier.padding(horizontal = 12.dp, vertical = 8.dp), color = Green)
                        DropdownMenuItem({ Text("Desactivar temporizador") }, {
                            sleepMenu = false
                            player.setSleepTimer(null)
                        })
                    }
                    listOf(15, 30, 45, 60).forEach { minutes ->
                        DropdownMenuItem({ Text("Pausar en $minutes minutos") }, { sleepMenu = false; player.setSleepTimer(minutes) })
                    }
                    DropdownMenuItem({ Text("Al terminar esta pista") }, { sleepMenu = false; player.setSleepTimer(null, true) })
                }
            }
        }
    }

    BoxWithConstraints(Modifier.fillMaxWidth().background(RailBg)) {
        val wide = maxWidth >= 760.dp
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = if (compact) 2.dp else 6.dp)) {
            PlayerProgressLine(player)
            if (wide) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    info(Modifier.weight(1f))
                    transport(Modifier.weight(1f))
                    secondary(Modifier.weight(1f), true)
                }
            } else {
                info(Modifier.fillMaxWidth())
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                    transport(Modifier)
                    Spacer(Modifier.width(10.dp))
                    secondary(Modifier, false)
                }
            }
            if (DesktopLayoutPreferences.extraPlayerControls) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (toggleFavorite != null) {
                        PlayerIcon(if (isFav) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, "Favorito", isFav, toggleFavorite)
                    }
                    PlayerIcon(Icons.AutoMirrored.Filled.PlaylistAdd, "Agregar a playlist") { songForPlaylist = song }
                    TextButton({ player.seekBy(-10_000L) }) { Text("−10 s") }
                    TextButton({ player.seekBy(30_000L) }) { Text("+30 s") }
                    TextButton({ speedMenu = true }) { Text(formatSpeedPill(player.playbackSpeed)) }
                    TextButton({ sleepMenu = true }) { Text("Temporizador") }
                    if (podcast) TextButton({ player.onWatchPodcast?.invoke(song) }) { Text("Ver video") }
                    if (!podcast && song.videoId.isNotBlank()) {
                        TextButton({ player.startSmartMix(song) }, enabled = !player.generatingMix) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (player.generatingMix) "Armando mix…" else "Mix Inteligente")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerIcon(icon: ImageVector, label: String, active: Boolean = false, action: () -> Unit) {
    IconButton(action, Modifier.size(30.dp)) { DesktopIcon(icon, label, Modifier.size(18.dp), tint = if (active) Green else Muted) }
}

@Composable
private fun PlayerProgressLine(player: PlayerController) {
    val duration = player.lengthMs
    val canSeek = duration > 0 && !player.loading
    var drag by remember(player.current, player.index) { mutableStateOf<Float?>(null) }
    val fraction = if (canSeek) drag ?: (player.positionMs.toFloat() / duration).coerceIn(0f, 1f) else 0f
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(fmt(drag?.let { (it * duration).toLong() } ?: player.positionMs), fontSize = 10.sp, color = Muted)
        SlimSlider(
            value = fraction,
            onValueChange = { drag = it },
            onValueChangeFinished = {
                if (canSeek) drag?.let { player.seekTo((it * duration).toLong()) }
                drag = null
            },
            enabled = canSeek,
            trackHeight = 3.dp,
            thumbRadius = 5.dp,
            inactiveColor = CardBg,
            showThumbAlways = false,
            modifier = Modifier.weight(1f)
                .semantics { contentDescription = "Posición de reproducción" }
        )
        Text(if (duration > 0) fmt(duration) else "–:––", fontSize = 10.sp, color = Muted)
    }
}
