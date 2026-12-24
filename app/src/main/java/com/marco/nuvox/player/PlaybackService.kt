package com.marco.nuvox.player

import android.app.PendingIntent
import android.content.Intent
import android.media.AudioManager
import android.os.SystemClock
import android.util.Log
import android.widget.Toast
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.Tracks
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.extractor.metadata.id3.InternalFrame
import androidx.media3.extractor.metadata.id3.TextInformationFrame
import androidx.media3.extractor.metadata.vorbis.VorbisComment
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.marco.nuvox.MainActivity
import com.marco.nuvox.data.AppSettings
import com.marco.nuvox.data.EpisodeProgressStore
import com.marco.nuvox.data.NuvoxLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private const val TAG = "PlaybackService"

// Reanudar donde se dejó (handoff 50): última canción y segundo guardados.
private const val RESUME_PREFS = "nuvox_resume"
private const val K_RESUME_ID = "media_id"
private const val K_RESUME_POS = "position_ms"
private const val RESUME_SAVE_INTERVAL_MS = 5_000L
private const val RESUME_MIN_POSITION_MS = 2_000L
private const val RESUME_LOG_TAG = "NuvoxResume"

// Progreso por episodio (handoff 52): al reproducir un episodio largo que ya
// tenía avance guardado (y no terminado), arranca desde ahí en vez de desde 0.
private const val RESUME_EPISODE_PROGRESS = true
private const val EPISODE_RESUME_MAX_START_MS = 2_000L

// FIX handoff 59: ítems que nunca llegan a sonar (transmisiones en vivo, o
// sin respuesta) dejaban el reproductor en BUFFERING para siempre, sin error.
private const val STALL_TIMEOUT_MS = 15_000L
private const val STALL_MAX_START_POSITION_MS = 1_000L
private const val MAX_CONSECUTIVE_SKIPS = 3

private const val NEXT_TRACK_PRELOAD_US = 2_000_000L
private const val CROSSFADE_STEP_MS = 40L
private const val CROSSFADE_PRELOAD_LEAD_MS = 6_000L
private const val CROSSFADE_POLL_MS = 80L
private const val MIN_OVERLAP_MS = 800L

/** Foto de los ajustes de reproducción que el servicio aplica (viene de AppSettings). */
private data class AppliedPlayback(
    val speed: Float,
    val skipSilence: Boolean,
    val resumeOnHeadphones: Boolean,
    val autoplay: Boolean,
    val gaplessPlayback: Boolean,
    val crossfadeSeconds: Int,
    val volumeNormalization: Boolean,
)

private data class PreparedStandbySpec(
    val nextIndex: Int,
    val nextMediaId: String,
    val queueSize: Int,
    val shuffleEnabled: Boolean,
    val repeatMode: Int,
)

private fun MediaItem.progressTitle(): String? =
    mediaMetadata.title?.toString()?.takeIf { it.isNotBlank() }

private fun MediaItem.progressChannel(): String? =
    (mediaMetadata.artist ?: mediaMetadata.albumArtist ?: mediaMetadata.albumTitle)
        ?.toString()?.takeIf { it.isNotBlank() }

private fun MediaItem.progressThumbnail(): String? =
    mediaMetadata.artworkUri?.toString()?.takeIf { it.isNotBlank() }

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private var mediaSession: MediaSession? = null
    private lateinit var exoPlayer: ExoPlayer
    private var standbyExoPlayer: ExoPlayer? = null
    private lateinit var sessionSourceFactory: MediaSource.Factory
    private var sharedAudioSessionId: Int = C.AUDIO_SESSION_ID_UNSET

    private val musicAudioAttributes = AudioAttributes.Builder()
        .setUsage(C.USAGE_MEDIA)
        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
        .build()

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var headphonesResume: HeadphonesResumeController
    private val equalizer = EqualizerController()
    private var appliedSettings: AppliedPlayback? = null
    private var removeSettingsListener: (() -> Unit)? = null
    private var consecutiveUnplayableSkips = 0

    // Reanudación: lo guardado se lee una vez al crear el servicio. Mientras
    // pendingResumeId no sea null, no se guarda nada (para no pisar el valor).
    private var pendingResumeId: String? = null
    private var pendingResumePositionMs: Long = 0L

    // Gapless & Crossfade real superpuesto (doble reproductor con sesión de audio compartida):
    private var crossfadeMonitorJob: Job? = null
    private var activeOverlapJob: Job? = null
    private var resumeSaveJob: Job? = null
    private var bufferingJob: Job? = null
    private var standbyPreparedSpec: PreparedStandbySpec? = null
    private var isSwappingCrossfadeDeck = false
    private var fadeVolume = 1f
    private var trackGain = 1f

    private val mainPlayerListener = object : Player.Listener {
        override fun onPlayerError(error: PlaybackException) {
            cancelCrossfadeAndRestoreVolume()
            Log.e(
                TAG,
                "Error de reproducción: código=${error.errorCodeName} mensaje=${error.message}",
                error
            )
        }

        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            if (audioSessionId > 0 && audioSessionId != C.AUDIO_SESSION_ID_UNSET) {
                sharedAudioSessionId = audioSessionId
                equalizer.attach(audioSessionId)
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (isSwappingCrossfadeDeck) return
            val id = mediaItem?.mediaId
            if (id.isNullOrEmpty()) return

            cancelCrossfadeAndRestoreVolume()
            trackGain = 1f
            fadeVolume = 1f
            applyVolume()

            onTrackBecameActive(mediaItem, reason)
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int
        ) {
            if (isSwappingCrossfadeDeck) return
            val oldId = oldPosition.mediaItem?.mediaId
            val newId = newPosition.mediaItem?.mediaId
            if (oldId == newId &&
                (reason == Player.DISCONTINUITY_REASON_SEEK ||
                    reason == Player.DISCONTINUITY_REASON_SEEK_ADJUSTMENT)
            ) {
                cancelCrossfadeAndRestoreVolume()
                updateTransitions()
                return
            }
            if (oldId.isNullOrEmpty()) return
            if (oldId == newId) return
            if (reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION) {
                EpisodeProgressStore.markFinished(this@PlaybackService, oldId)
            } else {
                val oldItem = oldPosition.mediaItem
                EpisodeProgressStore.save(
                    this@PlaybackService,
                    oldId,
                    oldPosition.positionMs,
                    C.TIME_UNSET,
                    oldItem?.progressTitle(),
                    oldItem?.progressChannel(),
                    oldItem?.progressThumbnail()
                )
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            resumeSaveJob?.cancel()
            resumeSaveJob = if (isPlaying) serviceScope.launch {
                while (isActive) {
                    delay(RESUME_SAVE_INTERVAL_MS)
                    saveResumePosition()
                }
            } else null
            if (!isPlaying) {
                if (!exoPlayer.playWhenReady) {
                    cancelCrossfadeAndRestoreVolume()
                }
                saveResumePosition()
            }
        }

        override fun onTracksChanged(tracks: Tracks) {
            trackGain = extractReplayGain(tracks)
            applyVolume()
        }

        override fun onEvents(player: Player, events: Player.Events) {
            if (isSwappingCrossfadeDeck) return
            if (events.contains(Player.EVENT_TIMELINE_CHANGED) ||
                events.contains(Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED) ||
                events.contains(Player.EVENT_REPEAT_MODE_CHANGED)
            ) {
                invalidatePreparedStandby()
            }
            if (events.containsAny(
                    Player.EVENT_IS_PLAYING_CHANGED, Player.EVENT_PLAY_WHEN_READY_CHANGED,
                    Player.EVENT_POSITION_DISCONTINUITY, Player.EVENT_MEDIA_ITEM_TRANSITION,
                    Player.EVENT_TIMELINE_CHANGED, Player.EVENT_PLAYBACK_PARAMETERS_CHANGED,
                    Player.EVENT_REPEAT_MODE_CHANGED, Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED
                )
            ) {
                updateTransitions()
            }
        }
    }

    private val stallWatchListener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            bufferingJob?.cancel()
            bufferingJob = null
            if (playbackState == Player.STATE_READY && !exoPlayer.isCurrentMediaItemLive) {
                consecutiveUnplayableSkips = 0
            }
            if (playbackState == Player.STATE_BUFFERING) {
                val idAlIniciar = exoPlayer.currentMediaItem?.mediaId
                bufferingJob = serviceScope.launch {
                    var sinAvanzar = 0
                    while (isActive) {
                        delay(3_000L)
                        val colgado = exoPlayer.playWhenReady &&
                            exoPlayer.currentPosition <= STALL_MAX_START_POSITION_MS
                        sinAvanzar = if (colgado) sinAvanzar + 3 else 0
                        if (sinAvanzar * 1_000L >= STALL_TIMEOUT_MS &&
                            exoPlayer.currentMediaItem?.mediaId == idAlIniciar
                        ) {
                            skipUnplayable("sin respuesta tras $sinAvanzar s")
                            break
                        }
                    }
                }
            }
        }

        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            if (exoPlayer.isCurrentMediaItemLive) {
                skipUnplayable("transmisión en vivo")
            }
        }
    }

    override fun onCreate() {
        super.onCreate()

        AppSettings.init(this)
        val smartCacheDataSourceFactory = SmartAudioCacheDataSource.Factory(this)

        val failFastPolicy = object : DefaultLoadErrorHandlingPolicy() {
            override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
                val e = loadErrorInfo.exception
                if (e is HttpDataSource.InvalidResponseCodeException &&
                    (e.responseCode == 403 || e.responseCode == 404 || e.responseCode == 410 || e.responseCode == 416)
                ) {
                    return C.TIME_UNSET
                }
                return super.getRetryDelayMsFor(loadErrorInfo)
            }
        }

        val mediaSourceFactory = DefaultMediaSourceFactory(smartCacheDataSourceFactory)
            .setLoadErrorHandlingPolicy(failFastPolicy)
        sessionSourceFactory = object : MediaSource.Factory by mediaSourceFactory {
            override fun createMediaSource(mediaItem: MediaItem): MediaSource {
                val uri = mediaItem.localConfiguration?.uri
                return if (uri?.scheme == PlaybackQueue.NUVOX_URI_SCHEME && uri.authority == EXPLORE_VIDEO_AUTHORITY) {
                    ExploreVideoMediaSource(mediaItem, this@PlaybackService, serviceScope, mediaSourceFactory)
                } else {
                    mediaSourceFactory.createMediaSource(mediaItem)
                }
            }
        }

        val audioManager = getSystemService(AUDIO_SERVICE) as? AudioManager
        sharedAudioSessionId = runCatching { audioManager?.generateAudioSessionId() }
            .getOrNull()
            ?.takeIf { it > 0 }
            ?: C.AUDIO_SESSION_ID_UNSET

        exoPlayer = buildDeckPlayer(handleAudioFocus = true)

        getSharedPreferences(RESUME_PREFS, MODE_PRIVATE).let { prefs ->
            pendingResumeId = prefs.getString(K_RESUME_ID, null)?.takeIf { it.isNotEmpty() }
            pendingResumePositionMs = prefs.getLong(K_RESUME_POS, 0L)
        }
        NuvoxLog.d(RESUME_LOG_TAG, "guardado id=$pendingResumeId pos=$pendingResumePositionMs")

        attachActiveListeners(exoPlayer)
        equalizer.attach(exoPlayer.audioSessionId)

        headphonesResume = HeadphonesResumeController(this, exoPlayer).also { it.start() }

        applySettings(currentSettings())
        removeSettingsListener = AppSettings.addListener {
            serviceScope.launch { applySettings(currentSettings()) }
        }

        serviceScope.launch {
            PlaybackQueue.autoplayEnabledFlow.collect { AppSettings.updateAutoplay(it) }
        }

        serviceScope.launch {
            EqualizerSettingsRepository.get(this@PlaybackService).flow.collect { equalizer.apply(it) }
        }

        val sessionActivityIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            0,
            sessionActivityIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        mediaSession = MediaSession.Builder(this, exoPlayer)
            .setSessionActivity(sessionActivityPendingIntent)
            .build()
        PlaybackQueue.registerServicePlayer(exoPlayer)
    }

    private fun buildDeckPlayer(handleAudioFocus: Boolean): ExoPlayer {
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(15_000, 30_000, 1_000, 1_500)
            .build()

        val player = ExoPlayer.Builder(this)
            .setLoadControl(loadControl)
            .setMediaSourceFactory(sessionSourceFactory)
            .setAudioAttributes(musicAudioAttributes, handleAudioFocus)
            .setHandleAudioBecomingNoisy(handleAudioFocus)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()

        if (sharedAudioSessionId > 0 && sharedAudioSessionId != C.AUDIO_SESSION_ID_UNSET) {
            runCatching { player.audioSessionId = sharedAudioSessionId }
        } else if (player.audioSessionId > 0 && player.audioSessionId != C.AUDIO_SESSION_ID_UNSET) {
            sharedAudioSessionId = player.audioSessionId
        }

        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
            .build()
        return player
    }

    private fun getOrCreateStandbyPlayer(): ExoPlayer {
        standbyExoPlayer?.let { return it }
        return buildDeckPlayer(handleAudioFocus = false).also { standbyExoPlayer = it }
    }

    private fun attachActiveListeners(player: ExoPlayer) {
        player.addListener(mainPlayerListener)
        player.addListener(stallWatchListener)
    }

    private fun detachActiveListeners(player: ExoPlayer) {
        bufferingJob?.cancel()
        bufferingJob = null
        player.removeListener(mainPlayerListener)
        player.removeListener(stallWatchListener)
    }

    private fun extractReplayGain(tracks: Tracks): Float {
        val tag = tracks.groups.firstNotNullOfOrNull { group ->
            if (group.type != C.TRACK_TYPE_AUDIO) return@firstNotNullOfOrNull null
            (0 until group.length).firstNotNullOfOrNull { i ->
                group.getTrackFormat(i).metadata?.takeIf { group.isTrackSelected(i) }?.let { metadata ->
                    (0 until metadata.length()).firstNotNullOfOrNull { index ->
                        when (val entry = metadata[index]) {
                            is VorbisComment -> entry.value.takeIf { entry.key.equals("REPLAYGAIN_TRACK_GAIN", true) }
                            is TextInformationFrame -> entry.values.firstOrNull()
                                ?.takeIf { entry.description.equals("REPLAYGAIN_TRACK_GAIN", true) }
                            is InternalFrame -> entry.text.takeIf { entry.description.equals("REPLAYGAIN_TRACK_GAIN", true) }
                            else -> null
                        }
                    }
                }
            }
        }
        return replayGainVolume(tag)
    }

    private fun onTrackBecameActive(mediaItem: MediaItem, reason: Int) {
        val id = mediaItem.mediaId
        if (id.isEmpty()) return

        var resumedFromSaved = false
        val target = pendingResumeId
        if (target != null) {
            val position = pendingResumePositionMs
            pendingResumeId = null
            val canResume = id == target &&
                reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED &&
                position >= RESUME_MIN_POSITION_MS &&
                !exoPlayer.isPlaying
            NuvoxLog.d(
                RESUME_LOG_TAG,
                "primera canción id=$id guardada=$target pos=$position reason=$reason -> reanuda=$canResume"
            )
            if (canResume) {
                exoPlayer.seekTo(position)
                resumedFromSaved = true
            }
        }

        if (!resumedFromSaved &&
            RESUME_EPISODE_PROGRESS &&
            reason != Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT
        ) {
            val progress = EpisodeProgressStore.get(this, id)
            if (progress != null &&
                !progress.isFinished &&
                progress.positionMs >= EpisodeProgressStore.MIN_SAVE_POSITION_MS &&
                exoPlayer.currentPosition < EPISODE_RESUME_MAX_START_MS
            ) {
                NuvoxLog.d(
                    RESUME_LOG_TAG,
                    "episodio id=$id con avance guardado pos=${progress.positionMs} -> seekTo"
                )
                exoPlayer.seekTo(progress.positionMs)
            }
        }

        val title = mediaItem.progressTitle()
        val channel = mediaItem.progressChannel()
        val thumbnail = mediaItem.progressThumbnail()
        NuvoxLog.d(
            RESUME_LOG_TAG,
            "metadatos id=$id título=$title canal=$channel miniatura=${thumbnail != null}"
        )
        EpisodeProgressStore.updateMetadata(this, id, title, channel, thumbnail)
        saveResumePosition()
    }

    private fun updateTransitions() {
        val crossfadeSec = AppSettings.crossfadeSeconds
        val preload = if (AppSettings.gaplessPlayback && crossfadeSec == 0 && exoPlayer.isPlaying) {
            NEXT_TRACK_PRELOAD_US
        } else {
            C.TIME_UNSET
        }
        if (exoPlayer.preloadConfiguration.targetPreloadDurationUs != preload) {
            exoPlayer.preloadConfiguration = ExoPlayer.PreloadConfiguration(preload)
        }

        crossfadeMonitorJob?.cancel()
        crossfadeMonitorJob = null

        if (!exoPlayer.isPlaying) {
            if (!exoPlayer.playWhenReady) {
                cancelCrossfadeAndRestoreVolume()
            }
            return
        }

        val duration = exoPlayer.duration
        val overlapMs = crossfadeOverlapMillis(
            seconds = crossfadeSec,
            durationMs = duration,
            live = exoPlayer.isCurrentMediaItemLive,
            repeatsTrack = exoPlayer.repeatMode == Player.REPEAT_MODE_ONE
        )
        if (overlapMs == 0L || !exoPlayer.hasNextMediaItem()) {
            invalidatePreparedStandby()
            return
        }

        val currentUri = exoPlayer.currentMediaItem?.localConfiguration?.uri
        if (currentUri?.authority == EXPLORE_VIDEO_AUTHORITY) {
            invalidatePreparedStandby()
            return
        }

        val expectedIndex = exoPlayer.currentMediaItemIndex
        val expectedMediaId = exoPlayer.currentMediaItem?.mediaId ?: return

        crossfadeMonitorJob = serviceScope.launch {
            while (isActive &&
                exoPlayer.isPlaying &&
                exoPlayer.currentMediaItemIndex == expectedIndex &&
                exoPlayer.currentMediaItem?.mediaId == expectedMediaId
            ) {
                val totalDur = exoPlayer.duration
                if (totalDur <= 0L) break
                val speed = exoPlayer.playbackParameters.speed.toDouble().coerceAtLeast(0.25)
                val remainingWallMs = ((totalDur - exoPlayer.currentPosition) / speed).toLong()

                val preloadThresholdMs = overlapMs + CROSSFADE_PRELOAD_LEAD_MS
                if (remainingWallMs > preloadThresholdMs) {
                    val waitMs = (remainingWallMs - preloadThresholdMs).coerceAtMost(2_000L)
                    delay(waitMs.coerceAtLeast(CROSSFADE_POLL_MS))
                    continue
                }

                // Ventana de precarga silenciosa en el reproductor secundario
                val standby = prepareStandbyForNextTrack()
                if (standby == null) {
                    break
                }

                if (remainingWallMs <= overlapMs && activeOverlapJob?.isActive != true) {
                    if (standby.playbackState == Player.STATE_READY && remainingWallMs >= MIN_OVERLAP_MS) {
                        val actualOverlapMs = remainingWallMs.coerceIn(MIN_OVERLAP_MS, overlapMs)
                        startOverlappingCrossfade(standby, actualOverlapMs)
                        break
                    } else if (remainingWallMs < MIN_OVERLAP_MS) {
                        // La red no llegó a tiempo para superponer: dejamos transición normal limpia
                        invalidatePreparedStandby()
                        break
                    }
                }

                delay(CROSSFADE_POLL_MS)
            }
        }
    }

    private fun prepareStandbyForNextTrack(): ExoPlayer? {
        val nextIndex = exoPlayer.nextMediaItemIndex
        if (nextIndex == C.INDEX_UNSET || nextIndex !in 0 until exoPlayer.mediaItemCount) return null
        if (nextIndex == exoPlayer.currentMediaItemIndex && exoPlayer.mediaItemCount <= 1) return null

        val nextItem = exoPlayer.getMediaItemAt(nextIndex)
        if (nextItem.localConfiguration?.uri?.authority == EXPLORE_VIDEO_AUTHORITY) return null

        val desiredSpec = PreparedStandbySpec(
            nextIndex = nextIndex,
            nextMediaId = nextItem.mediaId,
            queueSize = exoPlayer.mediaItemCount,
            shuffleEnabled = exoPlayer.shuffleModeEnabled,
            repeatMode = exoPlayer.repeatMode
        )

        val standby = getOrCreateStandbyPlayer()
        if (standbyPreparedSpec == desiredSpec &&
            standby.playbackState != Player.STATE_IDLE &&
            standby.playerError == null
        ) {
            return standby
        }

        val allItems = List(exoPlayer.mediaItemCount) { idx -> exoPlayer.getMediaItemAt(idx) }
        val startPositionMs = if (RESUME_EPISODE_PROGRESS) {
            val saved = EpisodeProgressStore.get(this, nextItem.mediaId)
            if (saved != null && !saved.isFinished && saved.positionMs >= EpisodeProgressStore.MIN_SAVE_POSITION_MS) {
                saved.positionMs
            } else 0L
        } else 0L

        standby.pause()
        standby.pauseAtEndOfMediaItems = false
        standby.setAudioAttributes(musicAudioAttributes, /* handleAudioFocus = */ false)
        standby.setHandleAudioBecomingNoisy(false)
        standby.volume = 0f
        standby.playWhenReady = false
        standby.playbackParameters = exoPlayer.playbackParameters
        standby.skipSilenceEnabled = exoPlayer.skipSilenceEnabled
        standby.repeatMode = exoPlayer.repeatMode
        standby.shuffleModeEnabled = exoPlayer.shuffleModeEnabled
        standby.setMediaItems(allItems, nextIndex, startPositionMs)
        runCatching { standby.setShuffleOrder(exoPlayer.shuffleOrder) }
        standby.prepare()

        standbyPreparedSpec = desiredSpec
        NuvoxLog.d(TAG, "Crossfade: precargando siguiente pista index=$nextIndex id=${nextItem.mediaId}")
        return standby
    }

    private fun startOverlappingCrossfade(incoming: ExoPlayer, overlapDurationMs: Long) {
        crossfadeMonitorJob?.cancel()
        crossfadeMonitorJob = null
        activeOverlapJob?.cancel()
        activeOverlapJob = null

        val outgoing = exoPlayer
        val outgoingBaseGain = if (AppSettings.volumeNormalization) trackGain else 1f
        val outgoingMediaId = outgoing.currentMediaItem?.mediaId
        if (!outgoingMediaId.isNullOrEmpty()) {
            EpisodeProgressStore.markFinished(this, outgoingMediaId)
        }

        isSwappingCrossfadeDeck = true
        try {
            detachActiveListeners(outgoing)

            // Evita que el reproductor saliente pase solo a la siguiente canción mientras termina su cola de audio
            outgoing.repeatMode = Player.REPEAT_MODE_OFF
            outgoing.pauseAtEndOfMediaItems = true
            outgoing.setAudioAttributes(musicAudioAttributes, /* handleAudioFocus = */ false)
            outgoing.setHandleAudioBecomingNoisy(false)

            incoming.pauseAtEndOfMediaItems = false
            incoming.playbackParameters = outgoing.playbackParameters
            incoming.skipSilenceEnabled = outgoing.skipSilenceEnabled
            incoming.setAudioAttributes(musicAudioAttributes, /* handleAudioFocus = */ true)
            incoming.setHandleAudioBecomingNoisy(true)

            exoPlayer = incoming
            standbyExoPlayer = outgoing
            standbyPreparedSpec = null

            trackGain = extractReplayGain(incoming.currentTracks)
            fadeVolume = 0f
            applyVolume()

            attachActiveListeners(incoming)
            incoming.play()

            headphonesResume.updatePlayer(incoming)
            PlaybackQueue.registerServicePlayer(incoming)
            mediaSession?.player = incoming

            incoming.currentMediaItem?.let { item ->
                pendingResumeId = null
                EpisodeProgressStore.updateMetadata(
                    this,
                    item.mediaId,
                    item.progressTitle(),
                    item.progressChannel(),
                    item.progressThumbnail()
                )
            }
            saveResumePosition()
        } finally {
            isSwappingCrossfadeDeck = false
        }

        NuvoxLog.d(TAG, "Crossfade real iniciado (${overlapDurationMs} ms) -> id=${incoming.currentMediaItem?.mediaId}")

        activeOverlapJob = serviceScope.launch {
            val startedAt = SystemClock.elapsedRealtime()
            try {
                while (isActive) {
                    if (!exoPlayer.playWhenReady) {
                        break
                    }
                    val elapsed = (SystemClock.elapsedRealtime() - startedAt).coerceAtLeast(0L)
                    val progress = (elapsed.toDouble() / overlapDurationMs.toDouble()).coerceIn(0.0, 1.0)

                    fadeVolume = equalPowerFadeIn(progress)
                    applyVolume()

                    val outVol = (outgoingBaseGain * equalPowerFadeOut(progress)).coerceIn(0f, 1f)
                    if (outgoing.playbackState != Player.STATE_IDLE &&
                        outgoing.playbackState != Player.STATE_ENDED &&
                        outgoing.isPlaying
                    ) {
                        outgoing.volume = outVol
                    }

                    if (progress >= 1.0) break
                    delay(CROSSFADE_STEP_MS)
                }
            } finally {
                resetStandbyDeck(outgoing)
                if (exoPlayer === incoming) {
                    fadeVolume = 1f
                    applyVolume()
                    updateTransitions()
                }
            }
        }
    }

    private fun invalidatePreparedStandby() {
        standbyPreparedSpec = null
        if (activeOverlapJob?.isActive != true) {
            standbyExoPlayer?.let(::resetStandbyDeck)
        }
    }

    private fun resetStandbyDeck(deck: ExoPlayer?) {
        if (deck == null || deck === exoPlayer) return
        runCatching {
            deck.volume = 0f
            deck.playWhenReady = false
            deck.pause()
            deck.stop()
            deck.clearMediaItems()
            deck.pauseAtEndOfMediaItems = false
        }
    }

    private fun applyVolume() {
        val base = if (AppSettings.volumeNormalization) trackGain else 1f
        exoPlayer.volume = (base * fadeVolume).coerceIn(0f, 1f)
    }

    private fun cancelCrossfadeAndRestoreVolume() {
        crossfadeMonitorJob?.cancel()
        crossfadeMonitorJob = null
        activeOverlapJob?.cancel()
        activeOverlapJob = null
        standbyPreparedSpec = null
        resetStandbyDeck(standbyExoPlayer)
        fadeVolume = 1f
        applyVolume()
    }

    private fun skipUnplayable(motivo: String) {
        val item = exoPlayer.currentMediaItem ?: return
        val nombre = item.progressTitle() ?: item.mediaId
        consecutiveUnplayableSkips++
        Log.w(TAG, "se omite id=${item.mediaId} motivo=$motivo (racha=$consecutiveUnplayableSkips)")
        Toast.makeText(this, "No se puede reproducir: $nombre ($motivo)", Toast.LENGTH_LONG).show()
        if (consecutiveUnplayableSkips >= MAX_CONSECUTIVE_SKIPS || !exoPlayer.hasNextMediaItem()) {
            exoPlayer.stop()
            consecutiveUnplayableSkips = 0
        } else {
            exoPlayer.seekToNextMediaItem()
        }
    }

    private fun saveResumePosition() {
        val item = exoPlayer.currentMediaItem ?: return
        if (item.mediaId.isEmpty()) return
        if (pendingResumeId != null) return

        saveEpisodeProgress(item)

        val position = if (exoPlayer.playbackState == Player.STATE_ENDED) {
            0L
        } else {
            exoPlayer.currentPosition.coerceAtLeast(0L)
        }
        getSharedPreferences(RESUME_PREFS, MODE_PRIVATE).edit()
            .putString(K_RESUME_ID, item.mediaId)
            .putLong(K_RESUME_POS, position)
            .apply()
    }

    private fun saveEpisodeProgress(item: MediaItem) {
        if (exoPlayer.playbackState == Player.STATE_ENDED) {
            EpisodeProgressStore.markFinished(this, item.mediaId)
        } else {
            EpisodeProgressStore.save(
                this,
                item.mediaId,
                exoPlayer.currentPosition.coerceAtLeast(0L),
                exoPlayer.duration,
                item.progressTitle(),
                item.progressChannel(),
                item.progressThumbnail()
            )
        }
    }

    private fun currentSettings() = AppliedPlayback(
        speed = AppSettings.playbackSpeed,
        skipSilence = AppSettings.skipSilence,
        resumeOnHeadphones = AppSettings.resumeOnHeadphones,
        autoplay = AppSettings.autoplay,
        gaplessPlayback = AppSettings.gaplessPlayback,
        crossfadeSeconds = AppSettings.crossfadeSeconds,
        volumeNormalization = AppSettings.volumeNormalization,
    )

    private fun applySettings(s: AppliedPlayback) {
        val prev = appliedSettings
        if (prev == null || prev.speed != s.speed) {
            exoPlayer.setPlaybackSpeed(s.speed)
        }
        if (prev == null || prev.skipSilence != s.skipSilence) {
            exoPlayer.setSkipSilenceEnabled(s.skipSilence)
        }
        if (prev == null || prev.autoplay != s.autoplay) {
            PlaybackQueue.setAutoplayEnabled(s.autoplay)
        }
        if (s.crossfadeSeconds <= 0 && (prev == null || prev.crossfadeSeconds > 0)) {
            cancelCrossfadeAndRestoreVolume()
        }
        headphonesResume.enabled = s.resumeOnHeadphones
        appliedSettings = s
        if (prev?.volumeNormalization != s.volumeNormalization) applyVolume()
        if (prev?.gaplessPlayback != s.gaplessPlayback || prev?.crossfadeSeconds != s.crossfadeSeconds) {
            updateTransitions()
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        saveResumePosition()
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        saveResumePosition()
        cancelCrossfadeAndRestoreVolume()
        removeSettingsListener?.invoke()
        removeSettingsListener = null
        headphonesResume.release()
        equalizer.release()
        serviceScope.cancel()
        detachActiveListeners(exoPlayer)
        PlaybackQueue.detachPlayer(exoPlayer)
        exoPlayer.release()
        standbyExoPlayer?.release()
        standbyExoPlayer = null
        mediaSession?.release()
        mediaSession = null
        super.onDestroy()
    }
}
