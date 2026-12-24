package com.marco.nuvoxtube

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MimeTypes
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy.LoadErrorInfo
import com.marco.nuvox.data.DownloadsStore
import com.marco.nuvox.data.SponsorSegment
import com.marco.nuvox.data.SubtitlePlaybackTrack
import com.marco.nuvox.data.VideoPlaybackSources
import com.marco.nuvox.data.YTMusicApi
import com.marco.nuvox.data.fetchSponsorBlockSegments
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import java.io.File
import java.io.IOException
import kotlin.coroutines.coroutineContext

internal enum class ExternalPlayback { OPENED, UNAVAILABLE, SUPERSEDED }

data class PlayerUiState(
    val video: TubeVideo? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val qualityHeight: Int = TubePlayerController.DEFAULT_QUALITY,
    val audioOnly: Boolean = false,
    val subtitlesEnabled: Boolean = false,
    val hasSubtitles: Boolean = false,
    val playbackSpeed: Float = 1f,
    val autoplay: Boolean = true,
    val hasNext: Boolean = false,
    val advancing: Boolean = false,
    val isMuted: Boolean = false,
    val error: String? = null
) {
    val qualityLabel: String get() = "${qualityHeight}p"

    /** Sólo los errores de reproducción se pueden reintentar. */
    val canRetry: Boolean
        get() = error != null && (
            error.startsWith("No se pudo") ||
                error.startsWith("Este video no tiene un stream")
            )
}

/**
 * Controlador único de `ExoPlayer` para la pantalla expandida y el MiniPlayer.
 *
 * La UI nunca toca el player directamente: observa [state] y llama a los
 * métodos de esta clase. Al cambiar de calidad o activar "Solo Audio" se vuelve
 * a preparar la fuente conservando `currentPosition` y el estado play/pause.
 */
@OptIn(UnstableApi::class)
class TubePlayerController internal constructor(private val context: Context) {

    private val settings = TubeSettings(context)

    internal val player: ExoPlayer = ExoPlayer.Builder(context.applicationContext)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build(),
            /* handleAudioFocus = */ true
        )
        .setHandleAudioBecomingNoisy(true)
        .setWakeMode(C.WAKE_MODE_NETWORK)
        .setLoadControl(
            DefaultLoadControl.Builder()
                .setBufferDurationsMsForStreaming(20_000, 60_000, 1_500, 3_000)
                .setPrioritizeTimeOverSizeThresholdsForStreaming(true)
                .build()
        )
        .build()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(PlayerUiState(
        qualityHeight = settings.quality,
        audioOnly = settings.audioOnly,
        playbackSpeed = settings.speed,
        autoplay = settings.autoplay
    ))
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    private var activeVideo: TubeVideo? = null
    private val playedIds = mutableSetOf<String>()
    private var feedRecommendations = emptyList<TubeVideo>()
    private var videoRecommendations = emptyList<TubeVideo>()
    private var recommendationsEnabled = true
    private var recommendationsJob: Job? = null
    private val _recommendations = MutableStateFlow<List<TubeVideo>>(emptyList())
    internal val recommendations = _recommendations.asStateFlow()
    private var playlistQueue: TubeLinkedPlaylist? = null
    private val _playingPlaylist = MutableStateFlow<TubeLink.Playlist?>(null)
    internal val playingPlaylist = _playingPlaylist.asStateFlow()
    private var advanceJob: Job? = null
    private var externalOpenCount = 0
    private var loadJob: Job? = null
    private var prefetchJob: Job? = null
    private var prefetchKey: SourceKey? = null
    private var playbackTiming: PlaybackTiming? = null
    private var volumeBeforeMute = 1f
    private var sponsorBlockJob: Job? = null
    private var sponsorSegments = emptyList<SponsorSegment>()
    /** Fuentes de la última carga, para poder reintentar con otro stream. */
    private var loadedSources: VideoPlaybackSources? = null
    private var loadedQuality = settings.quality
    private var usedProgressiveFallback = false
    private var usedFreshRetry = false
    /** La fuente que está sonando ya es el stream progresivo (no el merge). */
    private var currentSourceIsProgressive = true
    private var startupWatchdogJob: Job? = null
    internal var playbackRevision = 0L
        private set

    private data class SourceKey(val videoId: String, val height: Int, val audioOnly: Boolean)
    private data class PlaybackTiming(
        val videoId: String,
        val operation: String,
        val started: Long,
        var prepared: Long? = null
    )
    private val sourcesCache =
        object : LinkedHashMap<SourceKey, Pair<VideoPlaybackSources, Long>>(8, 0.75f, true) {
            override fun removeEldestEntry(
                eldest: MutableMap.MutableEntry<SourceKey, Pair<VideoPlaybackSources, Long>>?
            ) = size > 8
        }

    private fun httpFactory() = DefaultHttpDataSource.Factory()
        .setUserAgent(USER_AGENT)
        .setDefaultRequestProperties(mapOf("Referer" to "https://www.youtube.com/"))

    private val httpDataSourceFactory = httpFactory()
        .setAllowCrossProtocolRedirects(true)
        .setConnectTimeoutMs(15_000)
        .setReadTimeoutMs(20_000)

    private val linkProbeFactory = httpFactory()
        .setConnectTimeoutMs(4_000)
        .setReadTimeoutMs(4_000)

    /**
     * Fábrica que además procesa `MediaItem.SubtitleConfiguration`, cosa que
     * `ProgressiveMediaSource.Factory` por sí sola ignora.
     */
    private val mediaSourceFactory = DefaultMediaSourceFactory(
        DefaultDataSource.Factory(context.applicationContext, DataSource.Factory {
            ChunkedHttpDataSource(httpDataSourceFactory.createDataSource())
        })
    ).setLoadErrorHandlingPolicy(object : DefaultLoadErrorHandlingPolicy() {
        override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorInfo): Long {
            // Para los demás errores de red, Media3 reintenta la carga con backoff.
            if (loadErrorInfo.exception.isForbidden()) return C.TIME_UNSET
            return super.getRetryDelayMsFor(loadErrorInfo)
        }
    })

    init {
        player.setPlaybackSpeed(settings.speed)
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _state.update { it.copy(isPlaying = isPlaying) }
            }

            override fun onVolumeChanged(volume: Float) {
                _state.update { it.copy(isMuted = volume == 0f) }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    startupWatchdogJob?.cancel()
                    logPlaybackReady()
                }
                val resolving = playbackState == Player.STATE_IDLE && loadedSources == null && loadJob?.isActive == true
                _state.update {
                    it.copy(isBuffering = playbackState == Player.STATE_BUFFERING || resolving)
                }
                if (playbackState == Player.STATE_ENDED && player.playWhenReady &&
                    player.currentMediaItem?.mediaId == activeVideo?.id
                ) {
                    advance(automatic = true)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                val video = activeVideo
                val sources = loadedSources
                if (sources == null && loadJob?.isActive == true) return
                val position = player.currentPosition.coerceAtLeast(0L)
                val autoPlay = player.playWhenReady
                val forbidden = error.isForbidden()

                // Un 403 puede afectar a todas las URLs de la misma extracción.
                // En ese caso se renuevan antes de probar el progresivo.
                val canFallback = video != null &&
                    sources != null &&
                    !usedProgressiveFallback && (!forbidden || usedFreshRetry) &&
                    !_state.value.audioOnly &&
                    !currentSourceIsProgressive &&
                    sources.progressiveUrl != null

                if (canFallback) {
                    usedProgressiveFallback = true
                    android.util.Log.w(
                        "NuvoxPlayer",
                        "Falló el stream adaptativo (${error.errorCodeName}); " +
                            "reintentando el progresivo ya cargado"
                    )
                    _state.update { it.copy(error = null, isBuffering = true) }
                    applySources(
                        video = video,
                        sources = sources,
                        startPositionMs = position,
                        autoPlay = autoPlay,
                        forceProgressive = true
                    )
                    return
                }

                // Una extracción fresca por reproducción, conservando la pista elegida.
                if (video != null && sources != null && !usedFreshRetry) {
                    usedFreshRetry = true
                    android.util.Log.w(
                        "NuvoxPlayer",
                        "Error de reproducción (${error.errorCodeName}); re-extrayendo fuentes"
                    )
                    if (forbidden && _state.value.audioOnly) YTMusicApi.reportAudioUrlRejected(video.id)
                    invalidateSources(video.id)
                    _state.update { it.copy(error = null, isBuffering = true, subtitlesEnabled = false) }
                    load(
                        video = video,
                        startPositionMs = position,
                        autoPlay = autoPlay,
                        forceProgressive = currentSourceIsProgressive,
                        useCache = false
                    )
                    return
                }

                _state.update {
                    it.copy(
                        isBuffering = false,
                        error = "No se pudo reproducir el stream (${error.errorCodeName})."
                    )
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                val hasText = tracks.groups.any { group ->
                    group.type == C.TRACK_TYPE_TEXT && group.isSupported
                }
                _state.update { it.copy(hasSubtitles = hasText) }
            }
        })

        // Progreso real del reproductor para la barra y el texto de tiempo.
        scope.launch {
            while (isActive) {
                activeVideo?.takeIf { player.currentMediaItem?.mediaId == it.id }?.let { video ->
                    if (settings.sponsorBlockEnabled) updateSponsorBlock(video.id)
                    _state.update {
                        it.copy(
                            positionMs = player.currentPosition.coerceAtLeast(0L),
                            durationMs = player.duration.takeIf { d -> d > 0 } ?: it.durationMs
                        )
                    }
                }
                delay(500)
            }
        }
    }

    fun play(video: TubeVideo, startPositionMs: Long = 0L) {
        playSelected(video, startPositionMs, "play", SystemClock.elapsedRealtime())
    }

    private fun playSelected(video: TubeVideo, startPositionMs: Long, operation: String, started: Long) {
        advanceJob?.cancel()
        setPlaylist(null)
        selectVideo(video, startPositionMs, video.downloadedAudioOnly ?: _state.value.audioOnly)
        playbackTiming = PlaybackTiming(video.id, operation, started)
        load(video, startPositionMs = startPositionMs, autoPlay = true)
    }

    internal fun playShort(video: TubeVideo) {
        if (activeVideo?.id == video.id) return
        val started = SystemClock.elapsedRealtime()
        playSelected(video, 0L, "playShort", started)
    }

    internal fun toggleMute() {
        if (player.volume == 0f) {
            player.volume = volumeBeforeMute
        } else {
            volumeBeforeMute = player.volume
            player.volume = 0f
        }
    }

    internal fun prefetch(video: TubeVideo) {
        val state = _state.value
        val key = SourceKey(video.id, state.qualityHeight, video.downloadedAudioOnly ?: state.audioOnly)
        if (prefetchKey == key) return
        cancelPrefetch()
        if (video.id == activeVideo?.id || cachedSources(key) != null) return

        prefetchKey = key
        prefetchJob = scope.launch(Dispatchers.IO) {
            try {
                if (video.isDownloaded || DownloadsStore.getDownloads(context).first().any {
                        it.videoId == video.id && File(it.localPath).isFile
                    }) return@launch
                obtainSources(video.id, useCache = true, audioOnly = key.audioOnly, height = key.height, prefetch = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.w("NuvoxPlayer", "No se pudieron precargar fuentes de ${video.id}", e)
            }
        }
    }

    internal fun cancelPrefetch() {
        prefetchJob?.cancel()
        prefetchJob = null
        prefetchKey = null
    }

    private fun preparePlayback(video: TubeVideo) {
        playbackTiming?.takeIf { it.videoId == video.id }?.prepared = SystemClock.elapsedRealtime()
        player.prepare()
    }

    private fun logPlaybackReady() {
        val timing = playbackTiming ?: return
        val prepared = timing.prepared ?: return
        if (player.currentMediaItem?.mediaId != timing.videoId) return
        playbackTiming = null
        val ready = SystemClock.elapsedRealtime()
        android.util.Log.d(
            "NuvoxPerf",
            "${timing.operation} state=READY videoId=${timing.videoId} " +
                "totalMs=${ready - timing.started} prepareMs=${ready - prepared}"
        )
    }

    internal fun updateFeedRecommendations(videos: List<TubeVideo>, enabled: Boolean) {
        feedRecommendations = videos
        recommendationsEnabled = enabled
        publishRecommendations()
    }

    private fun publishRecommendations() {
        val currentId = activeVideo?.id
        _recommendations.value = if (recommendationsEnabled && currentId != null) {
            videoRecommendations.ifEmpty { feedRecommendations }.filter { it.id != currentId }.distinctBy { it.id }
        } else emptyList()
        updateHasNext()
    }

    internal fun updatePlaylist(playlist: TubeLinkedPlaylist) {
        if (playlist.target.id != _playingPlaylist.value?.id) return
        if (playlist.videos.size < (playlistQueue?.videos?.size ?: 0)) return
        playlistQueue = playlist
        updateHasNext()
    }

    internal fun loadedPlaylist(target: TubeLink.Playlist): TubeLinkedPlaylist? =
        playlistQueue?.takeIf { it.target.id == target.id }?.copy(target = target)

    private fun setPlaylist(target: TubeLink.Playlist?) {
        if (playlistQueue?.target?.id != target?.id) playlistQueue = null
        _playingPlaylist.value = target
    }

    fun setAutoplay(enabled: Boolean) {
        settings.autoplay = enabled
        _state.update { it.copy(autoplay = enabled) }
    }

    fun skipNext() = advance(automatic = false)

    private fun updateHasNext() {
        val current = activeVideo
        val target = _playingPlaylist.value
        val queue = playlistQueue
        val hasNext = current != null && (
            (target != null && (queue == null || queue.nextPage != null ||
                playlistPosition(queue.videos, current.id, target.index) in 0 until queue.videos.lastIndex)) ||
                nextRecommendation(_recommendations.value, current.id, playedIds) != null
            )
        _state.update { it.copy(hasNext = hasNext) }
    }

    private fun advance(automatic: Boolean) {
        val current = activeVideo ?: return
        if (externalOpenCount > 0 || advanceJob?.isActive == true || !_state.value.hasNext ||
            (automatic && (!recommendationsEnabled || !_state.value.autoplay))
        ) return
        val revision = playbackRevision
        val target = _playingPlaylist.value
        advanceJob = scope.launch {
            _state.update { it.copy(advancing = true) }
            try {
                // Leave the Media3 callback before changing its current source.
                yield()
                if (playbackRevision != revision) return@launch
                val queued = target?.let { findNextInPlaylist(it, current.id) }
                if (playbackRevision != revision || (automatic &&
                        (!recommendationsEnabled || !_state.value.autoplay ||
                            player.playbackState != Player.STATE_ENDED))) return@launch

                val next = if (queued == null) {
                    val recommendation = nextRecommendation(_recommendations.value, current.id, playedIds)
                        ?: return@launch
                    setPlaylist(null)
                    recommendation
                } else {
                    val (position, video) = queued
                    setPlaylist(target.copy(index = position + 1))
                    video
                }
                selectVideo(next, 0L, _state.value.audioOnly)
                load(next, startPositionMs = 0L, autoPlay = true)
            } catch (e: IOException) {
                android.util.Log.w("NuvoxPlayer", "No se pudo avanzar en la playlist", e)
                if (!automatic) Toast.makeText(context, "No se pudo cargar el siguiente video de la playlist.", Toast.LENGTH_SHORT).show()
            } finally {
                _state.update { it.copy(advancing = false) }
            }
        }
    }

    private suspend fun findNextInPlaylist(target: TubeLink.Playlist, currentId: String): Pair<Int, TubeVideo>? {
        var queue = loadedPlaylist(target) ?: loadExternalLink { linkedPlaylist(target) }
            ?: throw IOException("No se pudo cargar la playlist")
        val seenPages = mutableSetOf<List<Any?>>()
        repeat(20) {
            updatePlaylist(queue)
            val position = playlistPosition(queue.videos, currentId, target.index)
            if (position >= 0) queue.videos.getOrNull(position + 1)?.let { return position + 1 to it }
            val cursor = queue.nextPage ?: return null
            if (!seenPages.add(listOf(cursor.url, cursor.id, cursor.ids, cursor.body?.toList()))) {
                throw IOException("La playlist repitió el cursor de paginación")
            }
            queue = loadExternalLink { moreLinkedPlaylist(queue) }
                ?: throw IOException("No se pudo cargar la siguiente página de la playlist")
        }
        throw IOException("No se encontró el siguiente video en las páginas de la playlist")
    }

    internal fun canLikePlayingVideo(id: String): Boolean =
        activeVideo?.id == id && player.currentMediaItem?.mediaId == id &&
            player.playerError == null && player.playbackState in listOf(Player.STATE_READY, Player.STATE_ENDED)

    private fun selectVideo(video: TubeVideo, startPositionMs: Long, audioOnly: Boolean) {
        if (player.currentMediaItem?.mediaId != video.id) {
            player.pause()
            player.stop()
            player.clearMediaItems()
        }
        playbackTiming = null
        resetSponsorBlock()
        activeVideo = video
        playedIds.add(video.id)
        recommendationsJob?.cancel()
        videoRecommendations = emptyList()
        usedProgressiveFallback = false
        usedFreshRetry = false
        _state.update {
            it.copy(
                video = video,
                audioOnly = audioOnly,
                error = null,
                positionMs = startPositionMs,
                durationMs = video.durationSeconds * 1000L
            )
        }
        publishRecommendations()
        recommendationsJob = scope.launch {
            videoRecommendations = try {
                runInterruptible(Dispatchers.IO) { YouTubeSearchApi.relatedVideos(video.id) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.w("NuvoxPlayer", "No se pudieron cargar los videos relacionados", e)
                emptyList()
            }
            publishRecommendations()
            if (player.playbackState == Player.STATE_ENDED && player.playWhenReady &&
                player.currentMediaItem?.mediaId == video.id
            ) advance(automatic = true)
        }
    }

    internal suspend fun playExternal(
        video: TubeVideo,
        link: TubeLink.Video,
        revision: Long,
        canCommit: () -> Boolean
    ): ExternalPlayback {
        advanceJob?.cancel()
        externalOpenCount++
        return try {
            openExternal(video, link, revision, canCommit)
        } finally {
            externalOpenCount--
        }
    }

    private suspend fun openExternal(
        video: TubeVideo,
        link: TubeLink.Video,
        revision: Long,
        canCommit: () -> Boolean
    ): ExternalPlayback {
        fun current() = playbackRevision == revision && canCommit()
        if (!current()) return ExternalPlayback.SUPERSEDED
        val audioOnly = link.music || _state.value.audioOnly
        val height = _state.value.qualityHeight
        val sources = obtainSources(video.id, useCache = true, audioOnly = audioOnly, height = height)
            ?: return if (current()) ExternalPlayback.UNAVAILABLE else ExternalPlayback.SUPERSEDED
        val preferred = chooseTubeStreams(sources, audioOnly, height, forceProgressive = false)
            ?: return ExternalPlayback.UNAVAILABLE
        val fallback = chooseTubeStreams(sources, audioOnly, height, forceProgressive = true)
        val choice = when {
            probeStreams(preferred) -> preferred
            fallback != null && fallback != preferred && current() && probeStreams(fallback) -> fallback
            else -> null
        }
        coroutineContext.ensureActive()
        if (!current()) return ExternalPlayback.SUPERSEDED
        if (choice == null) {
            invalidateSources(video.id)
            return ExternalPlayback.UNAVAILABLE
        }
        val prepared = buildMediaSource(sources, video, choice, audioOnly)
        val maxPosition = video.durationSeconds.takeIf { it > 0 }?.let { it * 1_000L } ?: Long.MAX_VALUE
        val startMs = link.startMs.coerceAtMost(maxPosition)
        loadJob?.cancel()
        playbackRevision++
        setPlaylist(link.playlist)
        selectVideo(video, startMs, audioOnly)
        _state.update { it.copy(isBuffering = true, subtitlesEnabled = false, hasSubtitles = false) }
        loadedSources = sources
        usedProgressiveFallback = choice != preferred
        startMediaSource(video, prepared, choice, startMs, autoPlay = true, forceProgressive = choice != preferred)
        return ExternalPlayback.OPENED
    }

    private suspend fun probeStreams(choice: TubeStreamChoice): Boolean = runInterruptible(Dispatchers.IO) {
        listOfNotNull(choice.primary, choice.audio).all { url ->
            val uri = Uri.parse(url)
            if (uri.scheme != "https" || uri.host.isNullOrBlank()) return@all false
            val source = linkProbeFactory.createDataSource()
            try {
                source.open(DataSpec.Builder().setUri(uri).setLength(1).build())
                val contentType = source.responseHeaders.entries.firstOrNull { it.key.equals("Content-Type", true) }
                    ?.value?.firstOrNull()?.substringBefore(';')?.trim()?.lowercase()
                contentType?.startsWith("text/") != true &&
                    contentType != "application/json" && source.read(ByteArray(1), 0, 1) == 1
            } catch (_: IOException) {
                false
            } finally {
                runCatching { source.close() }
            }
        }
    }

    /** Reintento manual desde el aviso de error. Ignora la caché de fuentes. */
    fun retry() {
        val video = activeVideo ?: return
        usedProgressiveFallback = false
        usedFreshRetry = false
        invalidateSources(video.id)
        load(
            video = video,
            startPositionMs = player.currentPosition.coerceAtLeast(0L),
            autoPlay = true,
            useCache = false
        )
    }

    fun togglePlayPause() {
        if (activeVideo == null) return
        if (player.playbackState == Player.STATE_IDLE) {
            activeVideo?.let { load(it, player.currentPosition, autoPlay = true) }
            return
        }
        if (player.isPlaying) player.pause() else player.play()
    }

    fun seekBy(deltaMs: Long) {
        if (activeVideo == null) return
        val duration = player.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
        val target = (player.currentPosition + deltaMs).coerceIn(0L, duration)
        player.seekTo(target)
        _state.update { it.copy(positionMs = target) }
    }

    /** Salto directo desde la barra de progreso. */
    fun seekTo(positionMs: Long) {
        if (activeVideo == null) return
        val duration = player.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
        val target = positionMs.coerceIn(0L, duration)
        player.seekTo(target)
        _state.update { it.copy(positionMs = target) }
    }

    /**
     * Activa/desactiva la pista de subtítulos. Si el stream no trae ninguna,
     * avisa en `state.error` en vez de fingir que el botón funcionó.
     */
    fun toggleSubtitles() {
        if (activeVideo == null) return
        val hasText = player.currentTracks.groups.any { group ->
            group.type == C.TRACK_TYPE_TEXT && group.isSupported
        }
        if (!hasText) {
            _state.update {
                it.copy(error = "Este video no tiene subtítulos disponibles.")
            }
            return
        }

        val enable = !_state.value.subtitlesEnabled
        player.trackSelectionParameters = player.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !enable)
            .build()
        _state.update { it.copy(subtitlesEnabled = enable, error = null) }
    }

    fun setQuality(height: Int) {
        require(height in QUALITY_OPTIONS)
        val current = _state.value
        if (height == current.qualityHeight) return
        settings.quality = height
        _state.update { it.copy(qualityHeight = height) }
        val video = activeVideo ?: return
        if (current.audioOnly) return
        if (loadedSources == null) {
            if (video.localPath != null && player.playbackState == Player.STATE_READY) return
            load(video, startPositionMs = player.currentPosition, autoPlay = player.playWhenReady)
            return
        }

        playbackRevision++
        loadJob?.cancel()
        loadJob = scope.launch {
            val sources = obtainSources(video.id, useCache = true, audioOnly = false, height = height)
            val choice = sources?.let { chooseTubeStreams(it, false, height, forceProgressive = false) }
            if (sources == null || choice == null) {
                settings.quality = loadedQuality
                _state.update { it.copy(qualityHeight = loadedQuality, error = "No se pudo cambiar la calidad del video.") }
                return@launch
            }
            val mediaSource = buildMediaSource(sources, video, choice, audioOnly = false)
            loadedSources = sources
            usedProgressiveFallback = false
            usedFreshRetry = false
            _state.update { it.copy(error = null) }
            startMediaSource(video, mediaSource, choice, player.currentPosition, player.playWhenReady, false)
        }
    }

    fun toggleAudioOnly() {
        setAudioOnly(!_state.value.audioOnly)
    }

    fun setAudioOnly(enabled: Boolean) {
        if (enabled == _state.value.audioOnly) return
        settings.audioOnly = enabled
        _state.update { it.copy(audioOnly = enabled) }
        activeVideo?.let { video ->
            load(video, startPositionMs = player.currentPosition, autoPlay = player.playWhenReady)
        }
    }

    /** Velocidad de reproducción (0.5x a 2x). */
    fun setPlaybackSpeed(speed: Float) {
        require(speed in TubeSettings.SPEED_OPTIONS)
        if (speed == _state.value.playbackSpeed) return
        settings.speed = speed
        _state.update { it.copy(playbackSpeed = speed) }
        player.setPlaybackSpeed(speed)
    }

    private fun updateSponsorBlock(videoId: String) {
        if (sponsorBlockJob == null) {
            sponsorBlockJob = scope.launch {
                sponsorSegments = fetchSponsorBlockSegments(videoId)
            }
        }
        if (!player.isPlaying || !player.isCurrentMediaItemSeekable ||
            player.currentMediaItem?.mediaId != videoId
        ) return

        val position = player.currentPosition
        val segment = sponsorSegments.asSequence()
            .filter { position >= it.startMs && position < it.endMs }
            .maxByOrNull { it.endMs } ?: return
        val duration = player.duration
        if (duration > 0 && position >= duration) return
        seekTo(segment.endMs)
        Toast.makeText(context, "SponsorBlock: ${segment.spanishLabel()}", Toast.LENGTH_SHORT).show()
    }

    private fun resetSponsorBlock() {
        sponsorBlockJob?.cancel()
        sponsorBlockJob = null
        sponsorSegments = emptyList()
    }

    fun stop() {
        cancelPrefetch()
        playbackTiming = null
        resetSponsorBlock()
        playbackRevision++
        advanceJob?.cancel()
        recommendationsJob?.cancel()
        setPlaylist(null)
        loadJob?.cancel()
        startupWatchdogJob?.cancel()
        activeVideo = null
        videoRecommendations = emptyList()
        _recommendations.value = emptyList()
        loadedSources = null
        usedProgressiveFallback = false
        usedFreshRetry = false
        currentSourceIsProgressive = true
        player.stop()
        player.clearMediaItems()
        player.setPlaybackSpeed(settings.speed)
        _state.value = PlayerUiState(
            qualityHeight = settings.quality,
            audioOnly = settings.audioOnly,
            playbackSpeed = settings.speed,
            autoplay = settings.autoplay,
            isMuted = player.volume == 0f
        )
    }

    internal fun release() {
        cancelPrefetch()
        playbackTiming = null
        resetSponsorBlock()
        playbackRevision++
        loadJob?.cancel()
        startupWatchdogJob?.cancel()
        scope.cancel()
        player.release()
        activeVideo = null
        loadedSources = null
        synchronized(sourcesCache) { sourcesCache.clear() }
    }

    private fun load(
        video: TubeVideo,
        startPositionMs: Long,
        autoPlay: Boolean,
        forceProgressive: Boolean = false,
        useCache: Boolean = true
    ) {
        playbackRevision++
        loadJob?.cancel()
        startupWatchdogJob?.cancel()
        if (!forceProgressive) usedProgressiveFallback = false
        loadedSources = null
        _state.update {
            it.copy(
                isBuffering = true,
                error = null,
                subtitlesEnabled = false,
                hasSubtitles = false
            )
        }

        val state = _state.value
        val key = SourceKey(video.id, state.qualityHeight, state.audioOnly)
        val pendingPrefetch = if (useCache && video.localPath == null && prefetchKey == key) {
            // Al llegar al Short, la carga activa toma la consulta que ya estaba en vuelo.
            prefetchJob.also {
                prefetchJob = null
                prefetchKey = null
            }
        } else null

        loadJob = scope.launch {
            if (pendingPrefetch != null) {
                try {
                    pendingPrefetch.join()
                } finally {
                    pendingPrefetch.cancel()
                }
            }
            // Si el video está descargado localmente, se reproduce directamente desde el archivo
            val localPath = video.localPath ?: withContext(Dispatchers.IO) {
                DownloadsStore.getDownloads(context).first().firstOrNull {
                    it.videoId == video.id && (it.isVideo || state.audioOnly) && File(it.localPath).isFile
                }?.localPath
            }
            if (localPath != null) {
                val preferred = withContext(Dispatchers.IO) {
                    val audioOnly = _state.value.audioOnly
                    val requestedFile = File(localPath).takeIf { it.isFile }
                    val requestedAudio = video.downloadedAudioOnly ?: com.marco.nuvox.data.AudioContainerFormat.entries.any {
                        localPath.endsWith(".${it.extension}", ignoreCase = true)
                    }
                    if (requestedAudio == audioOnly && requestedFile != null) {
                        requestedFile
                    } else {
                        val alternate = DownloadsStore.getDownloads(context).first()
                            .firstOrNull { it.videoId == video.id && it.isVideo == !audioOnly }
                            ?.localPath?.let(::File)?.takeIf { it.isFile }
                        alternate ?: requestedFile?.takeIf { audioOnly }
                    }
                }
                if (preferred != null) {
                    android.util.Log.d("NuvoxPlayer", "Reproduciendo archivo descargado local: ${preferred.absolutePath}")
                    currentSourceIsProgressive = true
                    val mediaSource = createSource(Uri.fromFile(preferred).toString(), video)
                    player.setMediaSource(mediaSource, startPositionMs.coerceAtLeast(0L))
                    preparePlayback(video)
                    player.playWhenReady = autoPlay
                    _state.update {
                        it.copy(
                            isBuffering = false,
                            error = null,
                            durationMs = player.duration.takeIf { d -> d > 0 } ?: it.durationMs
                        )
                    }
                    return@launch
                }
            }

            val sources = obtainSources(video.id, useCache = useCache)

            if (sources == null) {
                loadedSources = null
                _state.update {
                    it.copy(
                        isBuffering = false,
                        error = "No se encontró una fuente disponible para este video. Tocá para reintentar."
                    )
                }
                return@launch
            }

            loadedSources = sources
            applySources(video, sources, startPositionMs, autoPlay, forceProgressive)
        }
    }

    /**
     * Extrae (o reutiliza) los streams del video. YouTube a veces falla una
     * vez por límite de peticiones; por eso se reintenta una vez antes de
     * rendirse.
     */
    private suspend fun obtainSources(
        videoId: String,
        useCache: Boolean,
        audioOnly: Boolean = _state.value.audioOnly,
        height: Int = _state.value.qualityHeight,
        prefetch: Boolean = false
    ): VideoPlaybackSources? {
        val started = SystemClock.elapsedRealtime()
        val key = SourceKey(videoId, height, audioOnly)
        val cached = if (useCache) cachedSources(key) else null
        try {
            return cached ?: extractSources(key, attempts = if (prefetch) 1 else SOURCE_ATTEMPTS)
        } finally {
            android.util.Log.d(
                "NuvoxPerf",
                "obtainSources videoId=$videoId cacheHit=${cached != null} prefetch=$prefetch " +
                    "cancelled=${!coroutineContext.isActive} ms=${SystemClock.elapsedRealtime() - started}"
            )
        }
    }

    private fun cachedSources(key: SourceKey): VideoPlaybackSources? = synchronized(sourcesCache) {
        sourcesCache[key]?.takeIf { SystemClock.elapsedRealtime() - it.second < SOURCE_CACHE_MS }?.first
    }

    private suspend fun extractSources(key: SourceKey, attempts: Int): VideoPlaybackSources? {
        val (videoId, height, audioOnly) = key
        repeat(attempts) { attempt ->
            val sources = if (audioOnly) {
                val audioUrl = YTMusicApi.getAudioUrl(videoId)
                    ?: YTMusicApi.getVideoSources(videoId, 360)?.audioUrl
                audioUrl?.let {
                    VideoPlaybackSources(
                        progressiveUrl = it,
                        videoOnlyUrl = null,
                        videoOnlyHeight = null,
                        audioUrl = it
                    )
                }
            } else {
                YTMusicApi.getVideoSources(videoId, height)
            }

            if (sources != null) {
                coroutineContext.ensureActive()
                synchronized(sourcesCache) {
                    sourcesCache[key] = sources to SystemClock.elapsedRealtime()
                }
                return sources
            }

            if (attempt < attempts - 1) {
                android.util.Log.w(
                    "NuvoxPlayer",
                    "Extracción sin fuentes para $videoId (intento ${attempt + 1}); reintentando"
                )
                delay(1_000L)
            }
        }
        return null
    }

    private fun invalidateSources(videoId: String) {
        synchronized(sourcesCache) {
            sourcesCache.keys.removeAll { it.videoId == videoId }
        }
    }

    private fun applySources(
        video: TubeVideo,
        sources: VideoPlaybackSources,
        startPositionMs: Long,
        autoPlay: Boolean,
        forceProgressive: Boolean
    ) {
        startupWatchdogJob?.cancel()
        val current = _state.value
        val choice = chooseTubeStreams(sources, current.audioOnly, current.qualityHeight, forceProgressive)
        if (choice == null) {
            currentSourceIsProgressive = true
            _state.update {
                it.copy(
                    isBuffering = false,
                    error = "Este video no tiene un stream reproducible."
                )
            }
            return
        }
        val mediaSource = buildMediaSource(sources, video, choice, current.audioOnly)
        startMediaSource(video, mediaSource, choice, startPositionMs, autoPlay, forceProgressive)
    }

    private fun startMediaSource(
        video: TubeVideo,
        mediaSource: MediaSource,
        choice: TubeStreamChoice,
        startPositionMs: Long,
        autoPlay: Boolean,
        forceProgressive: Boolean
    ) {
        startupWatchdogJob?.cancel()
        currentSourceIsProgressive = choice.progressive
        loadedQuality = _state.value.qualityHeight
        if (loadedSources?.isLive == true) {
            player.setMediaSource(mediaSource)
        } else {
            player.setMediaSource(mediaSource, startPositionMs.coerceAtLeast(0L))
        }
        preparePlayback(video)
        player.playWhenReady = autoPlay

        // Sólo vigilar el arranque del merge. STATE_READY cancela este plazo.
        if (!currentSourceIsProgressive && !forceProgressive && !_state.value.audioOnly) {
            startupWatchdogJob = scope.launch {
                delay(MERGED_START_TIMEOUT_MS)
                val stillSame = activeVideo?.id == video.id
                if (!stillSame || usedProgressiveFallback) return@launch
                if (!player.playWhenReady) return@launch
                if (player.playbackState != Player.STATE_BUFFERING) return@launch

                val cached = loadedSources
                if (cached?.progressiveUrl != null) {
                    usedProgressiveFallback = true
                    android.util.Log.w(
                        "NuvoxPlayer",
                        "El stream adaptativo no arrancó en ${MERGED_START_TIMEOUT_MS} ms; " +
                            "usando el progresivo"
                    )
                    _state.update { it.copy(isBuffering = true) }
                    applySources(
                        video = video,
                        sources = cached,
                        startPositionMs = player.currentPosition.coerceAtLeast(0L),
                        autoPlay = true,
                        forceProgressive = true
                    )
                }
            }
        }
    }

    private fun buildMediaSource(
        sources: VideoPlaybackSources,
        video: TubeVideo,
        choice: TubeStreamChoice,
        audioOnly: Boolean
    ): MediaSource {
        val mime = when (choice.primary) {
            sources.hlsUrl -> MimeTypes.APPLICATION_M3U8
            sources.dashUrl -> MimeTypes.APPLICATION_MPD
            else -> null
        }
        val primary = createSource(choice.primary, video, if (audioOnly) emptyList() else sources.subtitles, mime)
        return choice.audio?.let { MergingMediaSource(primary, createSource(it, video)) } ?: primary
    }

    private fun createSource(
        url: String,
        video: TubeVideo,
        subtitles: List<SubtitlePlaybackTrack> = emptyList(),
        mime: String? = null
    ): MediaSource {
        val metadata = MediaMetadata.Builder()
            .setTitle(video.title)
            .setArtist(video.channel)
            .setArtworkUri(video.thumbnail.takeIf { it.isNotBlank() }?.let { Uri.parse(it) })
            .build()

        val builder = MediaItem.Builder()
            .setMediaId(video.id)
            .setUri(url)
            .setMediaMetadata(metadata)

        if (mime != null) builder.setMimeType(mime)
        if (subtitles.isNotEmpty()) {
            builder.setSubtitleConfigurations(
                subtitles.map { track ->
                    MediaItem.SubtitleConfiguration.Builder(Uri.parse(track.url))
                        .setMimeType(track.mimeType)
                        .setLanguage(track.languageTag)
                        .setLabel(track.label)
                        .build()
                }
            )
        }

        return mediaSourceFactory.createMediaSource(builder.build())
    }

    companion object {
        const val DEFAULT_QUALITY = 720
        val QUALITY_OPTIONS = listOf(360, 480, 720, 1080)

        /** Las URLs de YouTube caducan; 5 minutos es un margen seguro. */
        private const val SOURCE_CACHE_MS = 5 * 60_000L
        private const val SOURCE_ATTEMPTS = 2

        /** Si el merge no arranca en este tiempo, se usa el progresivo. */
        private const val MERGED_START_TIMEOUT_MS = 5_000L

        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
    }
}

private fun Throwable.isForbidden(): Boolean =
    generateSequence(this) { it.cause }.any { it is InvalidResponseCodeException && it.responseCode == 403 }
