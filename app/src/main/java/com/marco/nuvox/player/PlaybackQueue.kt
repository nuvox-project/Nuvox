package com.marco.nuvox.player

import android.content.Context
import android.net.Uri
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import com.marco.nuvox.data.AppSettings
import com.marco.nuvox.data.DownloadsStore
import com.marco.nuvox.data.QueueStore
import com.marco.nuvox.data.RecentSong
import com.marco.nuvox.data.RecentsStore
import com.marco.nuvox.data.SearchResult
import com.marco.nuvox.data.YTMusicApi
import com.marco.nuvox.data.deviceAudioUri
import com.marco.nuvox.data.songArtworkUri
import com.marco.nuvox.player.AudioQuality
import com.marco.nuvox.ui.NuvoxWidgetProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.IOException

object PlaybackQueue {

    const val NUVOX_URI_SCHEME = "nuvox"
    internal const val NUVOX_RESOLVE_AUTHORITY = "resolve"
    private const val NUVOX_URI_AUTHORITY = NUVOX_RESOLVE_AUTHORITY

    private const val EXTRA_DURATION = "nuvox.duration"
    private const val EXTRA_DURATION_TEXT = "nuvox.durationText"
    private const val EXTRA_PUBLISHED_TIME = "nuvox.publishedTime"
    private const val EXTRA_VIEWS = "nuvox.views"
    private const val EXTRA_IS_EXPLICIT = "nuvox.isExplicit"

    private const val AUDIO_RESOLUTION_TIMEOUT_MS = 12_000L

    private val _queue = MutableStateFlow<List<SearchResult>>(emptyList())
    val queueFlow: StateFlow<List<SearchResult>> = _queue.asStateFlow()

    private val _currentIndex = MutableStateFlow(-1)
    val currentIndexFlow: StateFlow<Int> = _currentIndex.asStateFlow()

    private val _shuffleEnabled = MutableStateFlow(false)
    val shuffleEnabledFlow: StateFlow<Boolean> = _shuffleEnabled.asStateFlow()

    private val _repeatMode = MutableStateFlow(RepeatMode.OFF)
    val repeatModeFlow: StateFlow<RepeatMode> = _repeatMode.asStateFlow()

    private val _autoplayEnabled = MutableStateFlow(true)
    val autoplayEnabledFlow: StateFlow<Boolean> = _autoplayEnabled.asStateFlow()

    fun setAutoplayEnabled(enabled: Boolean) {
        _autoplayEnabled.value = enabled
    }

    private val _isPlaying = MutableStateFlow(false)
    val isPlayingFlow: StateFlow<Boolean> = _isPlaying.asStateFlow()

    data class SourcePlaylistInfo(
        val playlistId: String,
        val title: String? = null,
        val artist: String? = null,
        val thumbnail: String? = null
    )

    private val _sourcePlaylist = MutableStateFlow<SourcePlaylistInfo?>(null)
    val sourcePlaylistFlow: StateFlow<SourcePlaylistInfo?> = _sourcePlaylist.asStateFlow()

    // Origen "pendiente": lo anota la pantalla de la playlist justo antes de iniciar la reproducción.
    // playFrom() lo confirma si es reciente; si no hay ninguno (la cola nace en Buscar, Inicio, etc.)
    // el origen anterior se descarta, así "Ir a la playlist" nunca apunta a una playlist equivocada.
    private var pendingSource: SourcePlaylistInfo? = null
    private var pendingSourceAtMs = 0L
    private const val SOURCE_PENDING_WINDOW_MS = 3_000L
    private const val SOURCE_PREFS = "nuvox_queue_source"

    fun setSourcePlaylist(
        playlistId: String?,
        title: String? = null,
        artist: String? = null,
        thumbnail: String? = null
    ) {
        val info = if (!playlistId.isNullOrBlank()) {
            SourcePlaylistInfo(playlistId, title, artist, thumbnail)
        } else {
            null
        }
        pendingSource = info
        pendingSourceAtMs = System.currentTimeMillis()
        _sourcePlaylist.value = info
        persistSourcePlaylist(info)
    }

    private fun consumePendingSource() {
        val pending = pendingSource
        val fresh = pending != null &&
            System.currentTimeMillis() - pendingSourceAtMs <= SOURCE_PENDING_WINDOW_MS
        val info = if (fresh) pending else null
        _sourcePlaylist.value = info
        persistSourcePlaylist(info)
    }

    private fun persistSourcePlaylist(info: SourcePlaylistInfo?) {
        val ctx = appContext ?: return
        val editor = ctx.getSharedPreferences(SOURCE_PREFS, Context.MODE_PRIVATE).edit()
        if (info == null) {
            editor.clear()
        } else {
            editor.putString("id", info.playlistId)
                .putString("title", info.title)
                .putString("artist", info.artist)
                .putString("thumb", info.thumbnail)
        }
        editor.apply()
    }

    private fun loadPersistedSourcePlaylist(): SourcePlaylistInfo? {
        val ctx = appContext ?: return null
        val prefs = ctx.getSharedPreferences(SOURCE_PREFS, Context.MODE_PRIVATE)
        val id = prefs.getString("id", null)
        if (id.isNullOrBlank()) return null
        return SourcePlaylistInfo(
            playlistId = id,
            title = prefs.getString("title", null),
            artist = prefs.getString("artist", null),
            thumbnail = prefs.getString("thumb", null)
        )
    }

    private var appContext: Context? = null

    private var servicePlayer: Player? = null
    private var attachedPlayer: Player? = null
    private var attachedListener: Player.Listener? = null
    private var pendingLoadingListener: Player.Listener? = null

    private val queueMutationLock = Any()
    private val restoreDone = CompletableDeferred<Unit>()

    private lateinit var persistence: QueuePersistenceManager
    private lateinit var errorPolicy: SkipBrokenItemPolicy

    private val persistenceScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val internalScope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())

    private var lastNotifiedMediaId: String? = null

    @Suppress("UNUSED_PARAMETER")
    fun init(
        context: Context,
        persistence: QueuePersistenceManager = QueuePersistenceManager(context.applicationContext, persistenceScope),
        smartRadio: SmartRadioProvider = SmartRadioProvider(),
        errorPolicy: SkipBrokenItemPolicy = SkipBrokenItemPolicy()
    ) {
        appContext = context.applicationContext
        this.persistence = persistence
        this.errorPolicy = errorPolicy
        restoreQueueFromDisk()
    }

    private var restoreStarted = false

    private fun restoreQueueFromDisk() {
        val ctx = appContext ?: return
        if (restoreStarted) return
        restoreStarted = true
        persistenceScope.launch {
            try {
                val restored = QueueStore.restore(ctx) ?: return@launch
                if (restored.queue.isEmpty()) return@launch

                val originalCurrentSong = restored.queue.getOrNull(restored.currentIndex)
                val dedupedQueue = restored.queue.distinctBy { it.videoId }
                val hadDuplicates = dedupedQueue.size != restored.queue.size

                val newCurrentIndex = if (originalCurrentSong != null) {
                    dedupedQueue.indexOfFirst { it.videoId == originalCurrentSong.videoId }
                        .takeIf { it >= 0 } ?: 0
                } else {
                    restored.currentIndex
                }

                val source = loadPersistedSourcePlaylist()
                withContext(Dispatchers.Main.immediate) {
                    val player = attachedPlayer
                    // Una elección del usuario durante la lectura tiene prioridad sobre el disco.
                    synchronized(queueMutationLock) {
                        if (_queue.value.isNotEmpty() || (player?.mediaItemCount ?: 0) > 0) return@withContext
                        _queue.value = dedupedQueue
                        _currentIndex.value = newCurrentIndex.coerceIn(-1, dedupedQueue.size - 1)
                        _shuffleEnabled.value = restored.shuffleEnabled
                        _repeatMode.value = restored.repeatMode
                        if (_sourcePlaylist.value == null) _sourcePlaylist.value = source
                    }
                    if (hadDuplicates) {
                        requestPersist()
                    } else if (::persistence.isInitialized) {
                        persistence.seedRestoredQueue(dedupedQueue)
                    }
                    if (player != null) {
                        player.shuffleModeEnabled = restored.shuffleEnabled
                        player.repeatMode = toExoRepeatMode(restored.repeatMode)
                        pushQueueStateIntoPlayer(player)
                    }
                    syncWidgetIfChanged()
                }
            } catch (e: Exception) {
                android.util.Log.e("NuvoxPlayback", "No se pudo restaurar la cola desde disco: ${e.message}")
            } finally {
                restoreDone.complete(Unit)
            }
        }
    }

    internal suspend fun awaitRestore() = restoreDone.await()

    suspend fun attachAndRestore(player: Player): Boolean {
        // Solo se consulta Recientes cuando la lectura terminó y la cola está vacía.
        awaitRestore()
        if (player is MediaController && !player.isConnected) return false
        ensureBound(player)
        syncWidgetIfChanged()
        return _queue.value.isNotEmpty() || player.mediaItemCount > 0
    }

    private fun requestPersist() {
        if (!::persistence.isInitialized) return
        persistence.requestSave(
            queue = _queue.value,
            currentIndex = _currentIndex.value,
            shuffleEnabled = _shuffleEnabled.value,
            repeatMode = _repeatMode.value
        )
    }

    private data class WidgetSnapshot(
        val title: String,
        val artist: String,
        val thumbnail: String,
        val isPlaying: Boolean
    )
    private var lastWidgetSnapshot: WidgetSnapshot? = null

    /**
     * Fuerza la actualización del Widget (para llamadores externos, p. ej. NuvoxWidgetProvider.onUpdate).
     */
    fun syncWidgetNow() = pushWidget(force = true)

    /**
     * Uso interno. Un cambio de canción dispara onTimelineChanged + onMediaItemTransition +
     * onPlaybackStateChanged + onIsPlayingChanged casi juntos; antes eso eran 4-6 actualizaciones
     * idénticas del widget (con su carátula). Ahora solo se empuja si algo visible cambió.
     */
    private fun syncWidgetIfChanged() = pushWidget(force = false)

    private fun pushWidget(force: Boolean) {
        val ctx = appContext ?: return
        val currentSong = _queue.value.getOrNull(_currentIndex.value)
            ?: attachedPlayer?.currentMediaItem?.let { toSearchResult(it) }
            ?: return

        val playing = attachedPlayer?.isPlaying ?: _isPlaying.value
        val artwork = songArtworkUri(ctx, currentSong.videoId, currentSong.thumbnail)?.toString().orEmpty()
        val snapshot = WidgetSnapshot(currentSong.title, currentSong.artist, artwork, playing)
        if (!force && snapshot == lastWidgetSnapshot) return
        lastWidgetSnapshot = snapshot

        NuvoxWidgetProvider.pushUpdate(
            context = ctx,
            title = currentSong.title,
            artist = currentSong.artist,
            thumbnail = artwork,
            isPlaying = playing
        )
    }

    internal enum class WidgetAction { PLAY_PAUSE, NEXT, PREVIOUS }

    internal suspend fun handleWidgetAction(context: Context, action: WidgetAction) {
        awaitRestore()
        val active = attachedPlayer ?: servicePlayer
        if (active != null) {
            applyWidgetAction(active, action)
        } else if (_queue.value.isNotEmpty()) {
            // La conexión despierta solo el servicio de Nuvox. El servicio conserva
            // el reproductor y sus listeners al liberar el controlador temporal.
            withPlaybackController(context) { controller, _ ->
                applyWidgetAction(attachedPlayer ?: servicePlayer ?: controller, action)
            }
        }
    }

    private fun applyWidgetAction(player: Player, action: WidgetAction) {
        ensureBound(player)
        if (player.mediaItemCount == 0) return
        when (action) {
            WidgetAction.PLAY_PAUSE -> {
                if (player.playWhenReady && player.playbackState != Player.STATE_ENDED) {
                    player.pause()
                    syncWidgetIfChanged()
                    return
                }
                if (player.playbackState == Player.STATE_ENDED) player.seekTo(0L)
            }
            WidgetAction.NEXT -> {
                if (player.hasNextMediaItem()) player.seekToNextMediaItem() else player.seekTo(0, 0L)
            }
            WidgetAction.PREVIOUS -> {
                if (player.hasPreviousMediaItem()) player.seekToPreviousMediaItem() else player.seekTo(0L)
            }
        }
        if (player.playbackState == Player.STATE_IDLE) player.prepare()
        player.play()
        syncQueueStateFromPlayer(player)
        syncWidgetIfChanged()
    }

    internal fun registerServicePlayer(player: Player) {
        val previous = servicePlayer
        servicePlayer = player
        if (previous != null && attachedPlayer === previous && attachedPlayer !== player) {
            ensureBound(player)
        }
    }

    internal fun detachPlayer(player: Player) {
        if (servicePlayer === player) servicePlayer = null
        if (attachedPlayer !== player) return
        unbind(player)
        val service = servicePlayer
        if (service != null) {
            ensureBound(service)
        } else {
            _isPlaying.value = false
            syncWidgetIfChanged()
        }
    }

    private fun unbind(player: Player) {
        attachedListener?.let(player::removeListener)
        pendingLoadingListener?.let(player::removeListener)
        attachedListener = null
        pendingLoadingListener = null
        attachedPlayer = null
    }

    private fun ensureBound(player: Player) {
        if (attachedPlayer === player && attachedListener != null) return
        attachedPlayer?.let(::unbind)

        val listener = object : Player.Listener {
            override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
                syncQueueStateFromPlayer(player)
                syncWidgetIfChanged()
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                syncCurrentIndexOrQueueFromPlayer(player, mediaItem)
                if (mediaItem != null && mediaItem.mediaId != lastNotifiedMediaId) {
                    lastNotifiedMediaId = mediaItem.mediaId
                    onSongBecameCurrent(toSearchResult(mediaItem), internalScope)
                }
                syncWidgetIfChanged()
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _isPlaying.value = isPlaying
                syncWidgetIfChanged()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    errorPolicy.onPlaybackReady(player.currentMediaItem?.mediaId)
                }
                syncWidgetIfChanged()
            }

            override fun onPlayerError(error: PlaybackException) {
                val failedIndex = player.currentMediaItemIndex
                android.util.Log.e(
                    "NuvoxPlayback",
                    "Error de reproducción en index=$failedIndex: ${error.errorCodeName} ${error.message}"
                )
                errorPolicy.onError(player, failedIndex, error)
            }
        }
        player.addListener(listener)
        attachedListener = listener
        attachedPlayer = player
        _isPlaying.value = player.isPlaying

        player.shuffleModeEnabled = _shuffleEnabled.value
        player.repeatMode = toExoRepeatMode(_repeatMode.value)

        if (player.mediaItemCount == 0 && _queue.value.isNotEmpty()) {
            pushQueueStateIntoPlayer(player)
        } else if (player.mediaItemCount > 0) {
            syncCurrentIndexOrQueueFromPlayer(player, player.currentMediaItem)
            val currentItem = player.currentMediaItem
            if (currentItem != null && currentItem.mediaId != lastNotifiedMediaId) {
                lastNotifiedMediaId = currentItem.mediaId
                onSongBecameCurrent(toSearchResult(currentItem), internalScope)
            }
        }
        syncWidgetIfChanged()
    }

    private fun pushQueueStateIntoPlayer(player: Player) {
        val songs = _queue.value
        if (songs.isEmpty()) return
        val items = songs.map { buildMediaItem(it) }
        val startIndex = _currentIndex.value.coerceIn(0, items.size - 1)
        player.setMediaItems(items, startIndex, 0L)
        player.prepare()
    }

    private fun syncCurrentIndexOrQueueFromPlayer(player: Player, currentItem: MediaItem?) {
        val count = player.mediaItemCount
        if (count == 0) return
        val index = player.currentMediaItemIndex.coerceIn(0, count - 1)
        var indexOnlyChanged = false
        var needsFullSync = false
        synchronized(queueMutationLock) {
            val knownQueue = _queue.value
            if (knownQueue.size == count &&
                (currentItem == null || knownQueue.getOrNull(index)?.videoId == currentItem.mediaId)
            ) {
                if (index != _currentIndex.value) {
                    _currentIndex.value = index
                    indexOnlyChanged = true
                }
            } else {
                needsFullSync = true
            }
        }
        if (needsFullSync) {
            syncQueueStateFromPlayer(player)
        } else if (indexOnlyChanged) {
            requestPersist()
        }
    }

    private fun syncQueueStateFromPlayer(player: Player) {
        val count = player.mediaItemCount
        if (count == 0) return
        val songs = (0 until count).map { toSearchResult(player.getMediaItemAt(it)) }
        val index = player.currentMediaItemIndex.coerceIn(0, songs.size - 1)
        var changed = false
        synchronized(queueMutationLock) {
            if (songs != _queue.value) { _queue.value = songs; changed = true }
            if (index != _currentIndex.value) { _currentIndex.value = index; changed = true }
        }
        // Antes se escribía a disco en cada evento del player aunque no hubiera cambios.
        if (changed) requestPersist()
    }

    private fun toExoRepeatMode(mode: RepeatMode): Int = when (mode) {
        RepeatMode.OFF -> Player.REPEAT_MODE_OFF
        RepeatMode.REPEAT_QUEUE -> Player.REPEAT_MODE_ALL
        RepeatMode.REPEAT_ONE -> Player.REPEAT_MODE_ONE
    }

    fun hasNext(): Boolean {
        attachedPlayer?.let { return it.hasNextMediaItem() }
        return computeNextIndexFallback() != null
    }

    fun hasPrevious(): Boolean {
        attachedPlayer?.let { return it.hasPreviousMediaItem() }
        return _currentIndex.value in _queue.value.indices && _currentIndex.value - 1 >= 0
    }

    private fun computeNextIndexFallback(): Int? {
        val queue = _queue.value
        if (queue.isEmpty()) return null
        val next = _currentIndex.value + 1
        return when {
            next < queue.size -> next
            _repeatMode.value == RepeatMode.REPEAT_QUEUE -> 0
            else -> null
        }
    }

    fun playFrom(
        songs: List<SearchResult>,
        startIndex: Int,
        player: Player,
        scope: CoroutineScope,
        asVideo: Boolean = false,
        onLoadingChange: (Boolean) -> Unit = {}
    ) {
        if (songs.isEmpty()) return
        consumePendingSource()
        ensureBound(player)
        synchronized(queueMutationLock) {
            _queue.value = songs
            _currentIndex.value = startIndex.coerceIn(0, songs.size - 1)
        }
        requestPersist()

        val items = if (asVideo) songs.map { buildMediaItem(it, videoPlaybackUri(it.videoId)) }
        else songs.map { buildMediaItem(it) }
        watchLoading(player, onLoadingChange)
        player.setMediaItems(items, _currentIndex.value, 0L)
        player.prepare()
        player.play()
        syncWidgetIfChanged()
    }

    internal fun reloadExploreVideo(player: Player, height: Int) {
        val index = player.currentMediaItemIndex
        val item = player.currentMediaItem ?: return
        val position = player.currentPosition.coerceAtLeast(0L)
        val uri = videoPlaybackUri(item.mediaId).buildUpon().appendQueryParameter("height", height.toString()).build()
        player.replaceMediaItem(index, item.buildUpon().setUri(uri).build())
        player.seekTo(index, position)
        player.prepare()
    }

    internal fun playExploreQueueAsAudio(player: Player) {
        val index = player.currentMediaItemIndex
        if (index !in 0 until player.mediaItemCount) return
        val position = player.currentPosition.coerceAtLeast(0L)
        val items = List(player.mediaItemCount) { positionInQueue ->
            val item = player.getMediaItemAt(positionInQueue)
            item.buildUpon().setUri(playbackUri(item.mediaId)).build()
        }
        player.setMediaItems(items, index, position)
        player.prepare()
        player.play()
    }

    private fun videoPlaybackUri(videoId: String): Uri =
        Uri.Builder().scheme(NUVOX_URI_SCHEME).authority(EXPLORE_VIDEO_AUTHORITY).appendPath(videoId).build()

    fun playNext(player: Player, scope: CoroutineScope, onLoadingChange: (Boolean) -> Unit = {}) {
        ensureBound(player)
        if (!player.hasNextMediaItem()) return
        watchLoading(player, onLoadingChange)
        player.seekToNextMediaItem()
        player.play()
        syncWidgetIfChanged()
    }

    fun playPrevious(player: Player, scope: CoroutineScope, onLoadingChange: (Boolean) -> Unit = {}) {
        ensureBound(player)
        if (!player.hasPreviousMediaItem()) return
        watchLoading(player, onLoadingChange)
        player.seekToPreviousMediaItem()
        player.play()
        syncWidgetIfChanged()
    }

    fun playAt(index: Int, player: Player, scope: CoroutineScope, onLoadingChange: (Boolean) -> Unit = {}) {
        ensureBound(player)
        if (index !in 0 until player.mediaItemCount) return
        watchLoading(player, onLoadingChange)
        player.seekTo(index, 0L)
        player.play()
        syncWidgetIfChanged()
    }

    private fun watchLoading(player: Player, onLoadingChange: (Boolean) -> Unit) {
        pendingLoadingListener?.let(player::removeListener)
        onLoadingChange(true)
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY || playbackState == Player.STATE_IDLE) {
                    onLoadingChange(false)
                    player.removeListener(this)
                    if (pendingLoadingListener === this) pendingLoadingListener = null
                }
            }
            override fun onPlayerError(error: PlaybackException) {
                onLoadingChange(false)
                player.removeListener(this)
                if (pendingLoadingListener === this) pendingLoadingListener = null
            }
        }
        pendingLoadingListener = listener
        player.addListener(listener)
    }

    fun toggleShuffle() {
        synchronized(queueMutationLock) {
            _shuffleEnabled.value = !_shuffleEnabled.value
            attachedPlayer?.shuffleModeEnabled = _shuffleEnabled.value
        }
        requestPersist()
    }

    fun cycleRepeatMode() {
        synchronized(queueMutationLock) {
            _repeatMode.value = when (_repeatMode.value) {
                RepeatMode.OFF -> RepeatMode.REPEAT_QUEUE
                RepeatMode.REPEAT_QUEUE -> RepeatMode.REPEAT_ONE
                RepeatMode.REPEAT_ONE -> RepeatMode.OFF
            }
            attachedPlayer?.repeatMode = toExoRepeatMode(_repeatMode.value)
        }
        requestPersist()
    }

    fun moveItem(from: Int, to: Int) {
        synchronized(queueMutationLock) {
            val player = attachedPlayer ?: return
            if (from !in 0 until player.mediaItemCount || to !in 0 until player.mediaItemCount || from == to) return
            player.moveMediaItem(from, to)
        }
    }

    fun removeAt(index: Int) {
        synchronized(queueMutationLock) {
            val player = attachedPlayer ?: return
            if (index !in 0 until player.mediaItemCount || index == player.currentMediaItemIndex) return
            player.removeMediaItem(index)
        }
    }

    fun insertNext(song: SearchResult): Boolean = addToQueue(listOf(song), next = true) != 0

    fun appendToQueue(song: SearchResult): Boolean = addToQueue(listOf(song), next = false) != 0

    fun addToQueue(songs: List<SearchResult>, next: Boolean): Int = synchronized(queueMutationLock) {
        val player = attachedPlayer
        val list = _queue.value
        val seen = list.mapTo(HashSet()) { it.videoId }
        val additions = songs.filter { it.videoId.isNotBlank() && seen.add(it.videoId) }
        if (additions.isEmpty()) return@synchronized 0

        if (player == null) {
            val current = _currentIndex.value
            val insertAt = if (next && current in list.indices) current + 1 else list.size
            _queue.value = list.toMutableList().apply { addAll(insertAt, additions) }
            requestPersist()
        } else {
            val insertAt = if (next) (player.currentMediaItemIndex + 1).coerceIn(0, player.mediaItemCount)
                else player.mediaItemCount
            player.addMediaItems(insertAt, additions.map(::buildMediaItem))
        }
        additions.size
    }


    fun clearQueue() {
        synchronized(queueMutationLock) {
            val player = attachedPlayer ?: run {
                val current = _queue.value.getOrNull(_currentIndex.value)
                _queue.value = if (current != null) listOf(current) else emptyList()
                _currentIndex.value = if (current != null) 0 else -1
                requestPersist()
                return
            }
            val current = player.currentMediaItemIndex
            if (current < 0) return
            if (current + 1 < player.mediaItemCount) {
                player.removeMediaItems(current + 1, player.mediaItemCount)
            }
            if (current > 0) {
                player.removeMediaItems(0, current)
            }
        }
    }

    /**
     * Inicia un mix con los relacionados y las señales de biblioteca local. Si la semilla ya está sonando,
     * no la reinicia desde 0:00: limpia el resto de la cola y agrega el mix detrás.
     */
    fun startMix(song: SearchResult, scope: CoroutineScope) {
        val player = attachedPlayer
        if (player != null) {
            val currentMediaId = player.currentMediaItem?.mediaId
            if (currentMediaId != song.videoId) {
                playFrom(listOf(song), 0, player, scope)
            } else {
                clearQueue()
            }
        } else {
            synchronized(queueMutationLock) {
                _queue.value = listOf(song)
                _currentIndex.value = 0
            }
            requestPersist()
        }
        fetchAndAppendSmartRadio(song, scope)
    }

    fun pausePlayback() {
        attachedPlayer?.pause()
        syncWidgetIfChanged()
    }

    internal suspend fun resolveConnectUri(videoId: String): Uri? =
        appContext?.let { resolveAudioUrl(it, videoId, cleanupMissingDownload = false) }?.let(Uri::parse)

    internal fun canOpenConnectTrack(player: Player): Boolean {
        val canEdit = if (player.mediaItemCount == 0) player.isCommandAvailable(Player.COMMAND_SET_MEDIA_ITEM)
        else player.isCommandAvailable(Player.COMMAND_CHANGE_MEDIA_ITEMS) &&
            player.isCommandAvailable(Player.COMMAND_SEEK_TO_MEDIA_ITEM)
        return canEdit && player.isCommandAvailable(Player.COMMAND_PREPARE) &&
            player.isCommandAvailable(Player.COMMAND_PLAY_PAUSE)
    }

    internal fun openConnectTrack(song: SearchResult, uri: Uri, player: Player, positionMs: Long, playing: Boolean): Boolean {
        if (!canOpenConnectTrack(player)) return false
        val empty = player.mediaItemCount == 0
        ensureBound(player)
        player.pause()
        if (empty) {
            player.setMediaItem(buildMediaItem(song, uri), positionMs)
        } else {
            val existing = (0 until player.mediaItemCount).firstOrNull { player.getMediaItemAt(it).mediaId == song.videoId }
            val index = existing ?: (player.currentMediaItemIndex + 1).coerceIn(0, player.mediaItemCount)
            if (existing == null) player.addMediaItem(index, buildMediaItem(song, uri))
            else player.replaceMediaItem(index, player.getMediaItemAt(index).buildUpon().setUri(uri).build())
            player.seekTo(index, positionMs)
        }
        player.prepare()
        if (playing) player.play()
        syncWidgetIfChanged()
        return true
    }

    internal fun buildMediaItem(song: SearchResult, uri: Uri = playbackUri(song.videoId)): MediaItem {
        val metadata = MediaMetadata.Builder()
            .setTitle(song.title)
            .setArtist(song.artist)
            .setArtworkUri(songArtworkUri(appContext, song.videoId, song.thumbnail))
            .setExtras(Bundle().apply {
                putInt(EXTRA_DURATION, song.duration)
                putString(EXTRA_DURATION_TEXT, song.durationText)
                putString(EXTRA_PUBLISHED_TIME, song.publishedTime)
                putString(EXTRA_VIEWS, song.views)
                putBoolean(EXTRA_IS_EXPLICIT, song.isExplicit)
            })
            .build()

        return MediaItem.Builder()
            .setMediaId(song.videoId)
            .setUri(if (PreviewFlacSource.enabled && uri.scheme == NUVOX_URI_SCHEME &&
                uri.authority == NUVOX_RESOLVE_AUTHORITY && uri.query == null
            ) uri.buildUpon()
                .appendQueryParameter("title", song.title)
                .appendQueryParameter("artist", song.artist)
                .appendQueryParameter("duration", song.duration.toString())
                .build() else uri)
            .setMediaMetadata(metadata)
            .build()
    }

    internal fun toSearchResult(item: MediaItem): SearchResult {
        val md = item.mediaMetadata
        val extras = md.extras
        return SearchResult(
            videoId = item.mediaId,
            title = md.title?.toString() ?: "",
            artist = md.artist?.toString() ?: "",
            thumbnail = md.artworkUri?.toString() ?: "",
            duration = extras?.getInt(EXTRA_DURATION) ?: 0,
            durationText = extras?.getString(EXTRA_DURATION_TEXT) ?: "",
            publishedTime = extras?.getString(EXTRA_PUBLISHED_TIME) ?: "",
            views = extras?.getString(EXTRA_VIEWS) ?: "",
            isExplicit = extras?.getBoolean(EXTRA_IS_EXPLICIT, false) ?: false
        )
    }

    internal fun playbackUri(videoId: String): Uri = deviceAudioUri(videoId)
        ?: Uri.Builder().scheme(NUVOX_URI_SCHEME).authority(NUVOX_URI_AUTHORITY).appendPath(videoId).build()

    internal fun findDownloadedOrDeviceUri(
        ctx: Context,
        videoId: String,
        cleanupMissingDownload: Boolean = true
    ): Uri? {
        deviceAudioUri(videoId)?.let { return it }
        return runBlocking(Dispatchers.IO) {
            val downloads = DownloadsStore.getDownloads(ctx).first()
            val downloadedSong = downloads.find { it.videoId == videoId && !it.isVideo }
                ?: downloads.find { it.videoId == videoId }
            if (downloadedSong != null) {
                val localFile = File(downloadedSong.localPath)
                if (localFile.exists()) {
                    Uri.fromFile(localFile)
                } else {
                    if (cleanupMissingDownload) {
                        DownloadsStore.removeDownload(ctx, videoId)
                    }
                    null
                }
            } else {
                null
            }
        }
    }

    internal fun currentStreamingQuality(ctx: Context): AudioQuality {
        val network = ctx.getSystemService(ConnectivityManager::class.java)
        val capabilities = network?.getNetworkCapabilities(network.activeNetwork)
        val unmetered = capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) == true
        val setting = if (unmetered) AppSettings.wifiStreamingQuality else AppSettings.mobileStreamingQuality
        return AudioQuality.valueOf(setting.name)
    }

    internal fun resolveRemoteStreamUri(videoId: String, quality: AudioQuality): Uri {
        val resolved = runBlocking(Dispatchers.IO) {
            withTimeoutOrNull(AUDIO_RESOLUTION_TIMEOUT_MS) {
                YTMusicApi.getAudioUrl(videoId, quality)
            }
        } ?: throw IOException("No se pudo resolver audio para videoId=$videoId (timeout o sin resultado)")
        return Uri.parse(resolved)
    }

    internal fun resolveStreamUri(videoId: String): Uri {
        // Las colas de versiones anteriores pueden tener la URI local envuelta en nuvox://resolve.
        deviceAudioUri(videoId)?.let { return it }
        val ctx = appContext ?: throw IOException("PlaybackQueue no inicializado (falta llamar a init())")
        findDownloadedOrDeviceUri(ctx, videoId)?.let { return it }
        return resolveRemoteStreamUri(videoId, currentStreamingQuality(ctx))
    }

    private suspend fun resolveAudioUrl(ctx: Context, videoId: String, cleanupMissingDownload: Boolean = true): String? {
        val downloads = DownloadsStore.getDownloads(ctx).first()
        val downloadedSong = downloads.find { it.videoId == videoId }

        if (downloadedSong != null) {
            val localFile = File(downloadedSong.localPath)
            if (localFile.exists()) {
                return Uri.fromFile(localFile).toString()
            } else if (cleanupMissingDownload) {
                DownloadsStore.removeDownload(ctx, videoId)
            }
        }

        return YTMusicApi.getAudioUrl(videoId, currentStreamingQuality(ctx))
    }

    private fun onSongBecameCurrent(song: SearchResult, scope: CoroutineScope) {
        val ctx = appContext ?: return
        android.util.Log.d("NuvoxPlayback", "Ahora sonando: \"${song.title}\" (index=${_currentIndex.value})")

        syncWidgetIfChanged()

        if (!AppSettings.incognitoMode) {
            scope.launch(Dispatchers.IO) {
                RecentsStore.addRecent(
                    ctx,
                    RecentSong(song.videoId, song.title, song.artist, song.thumbnail, System.currentTimeMillis())
                )
            }
        }

        if (_autoplayEnabled.value && _currentIndex.value >= _queue.value.size - 2) {
            fetchAndAppendSmartRadio(song, scope)
        }
    }

    private var smartRadioJob: Job? = null

    private fun fetchAndAppendSmartRadio(seed: SearchResult, scope: CoroutineScope) {
        val ctx = appContext ?: return
        smartRadioJob?.cancel()
        if (deviceAudioUri(seed.videoId) != null) return
        smartRadioJob = scope.launch {
            try {
                val currentQueue = _queue.value
                val existingIds = currentQueue.map { it.videoId }.toSet()
                val generated = SimilarSongsEngine.generate(ctx, seed, limit = 21,
                    useHistory = !AppSettings.incognitoMode, exclude = currentQueue)

                val toAppend = generated.filter {
                    it.videoId !in existingIds
                }
                if (toAppend.isEmpty()) return@launch

                synchronized(queueMutationLock) {
                    val player = attachedPlayer
                    if (player != null) {
                        // Una sola mutación de timeline (antes ~22, cada una con resync de cola,
                        // escritura a disco y push al widget) y chequeo de duplicados O(N) en vez de O(N²).
                        val present = HashSet<String>(player.mediaItemCount * 2)
                        for (i in 0 until player.mediaItemCount) present.add(player.getMediaItemAt(i).mediaId)
                        val newItems = toAppend.filter { present.add(it.videoId) }.map { buildMediaItem(it) }
                        if (newItems.isNotEmpty()) player.addMediaItems(newItems)
                    } else {
                        _queue.value = currentQueue + toAppend
                        requestPersist()
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.e("NuvoxSmartRadio", "Fallo generando radio inteligente: ${e.message}", e)
            }
        }
    }
}
