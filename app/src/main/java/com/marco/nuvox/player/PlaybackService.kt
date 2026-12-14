package com.marco.nuvox.player

import androidx.media3.exoplayer.DefaultLoadControl
import android.app.PendingIntent
import android.content.Intent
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
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.ResolvingDataSource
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
import java.io.IOException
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
// Poner en false para que solo se guarde y se muestre el avance, sin reanudar.
private const val RESUME_EPISODE_PROGRESS = true
private const val EPISODE_RESUME_MAX_START_MS = 2_000L

// FIX handoff 59: ítems que nunca llegan a sonar (transmisiones en vivo, o
// sin respuesta) dejaban el reproductor en BUFFERING para siempre, sin error.
// Si pasa STALL_TIMEOUT_MS en BUFFERING sin avanzar (posición <=
// STALL_MAX_START_POSITION_MS), o el ítem resulta ser una transmisión en vivo,
// se avisa con un Toast y se pasa al siguiente. MAX_CONSECUTIVE_SKIPS evita
// recorrer toda la cola omitiendo.
private const val STALL_TIMEOUT_MS = 15_000L
private const val STALL_MAX_START_POSITION_MS = 1_000L
private const val MAX_CONSECUTIVE_SKIPS = 3

private const val NEXT_TRACK_PRELOAD_US = 2_000_000L
private const val CROSSFADE_STEP_MS = 50L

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

// Datos para la pantalla "Recientes" (handoff 55): título, canal y miniatura
// salen del MediaMetadata del MediaItem. Si algún día el canal no aparece,
// revisar cómo PlaybackQueue arma el MediaMetadata (artist / albumArtist /
// albumTitle).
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

    // Gapless & Crossfade:
    private var fadeOutJob: Job? = null
    private var fadeInJob: Job? = null
    private var resumeSaveJob: Job? = null
    private var fadingOut = false
    private var pendingFadeInDurationMs: Long = 0L
    private var fadeVolume = 1f
    private var trackGain = 1f

    override fun onCreate() {
        super.onCreate()

        val httpDataSourceFactory = DefaultHttpDataSource.Factory()
            .setUserAgent("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")

        // Elige FileDataSource, AssetDataSource o el http factory de arriba
        // según el esquema de la URI YA RESUELTA (file:// o https://).
        val defaultDataSourceFactory = DefaultDataSource.Factory(this, httpDataSourceFactory)

        // Traduce nuestras URIs "nuvox://resolve/<videoId>" a la URL real
        // justo antes de que se abra la conexión/archivo.
        val resolvingDataSourceFactory = ResolvingDataSource.Factory(defaultDataSourceFactory) { dataSpec: DataSpec ->
            val uri = dataSpec.uri
            if (uri.scheme == PlaybackQueue.NUVOX_URI_SCHEME) {
                val videoId = uri.lastPathSegment
                    ?: throw IOException("URI de Nuvox sin videoId: $uri")
                val resolved = PlaybackQueue.resolveStreamUri(videoId)
                dataSpec.buildUpon().setUri(resolved).build()
            } else {
                dataSpec
            }
        }

        // FIX handoff 59: ante un 403/404/410 la URL de audio está rechazada y
        // reintentar la misma no sirve (antes tardaba ~3 s reabriéndola, lo que
        // se veía como "arranca-para"): el error sale enseida y
        // SkipBrokenItemPolicy pide otro stream.
        val failFastPolicy = object : DefaultLoadErrorHandlingPolicy() {
            override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
                val e = loadErrorInfo.exception
                if (e is HttpDataSource.InvalidResponseCodeException &&
                    (e.responseCode == 403 || e.responseCode == 404 || e.responseCode == 410)
                ) {
                    return C.TIME_UNSET
                }
                return super.getRetryDelayMsFor(loadErrorInfo)
            }
        }

        val mediaSourceFactory = DefaultMediaSourceFactory(resolvingDataSourceFactory)
            .setLoadErrorHandlingPolicy(failFastPolicy)
        val sessionSourceFactory = object : MediaSource.Factory by mediaSourceFactory {
            override fun createMediaSource(mediaItem: MediaItem): MediaSource {
                val uri = mediaItem.localConfiguration?.uri
                return if (uri?.scheme == PlaybackQueue.NUVOX_URI_SCHEME && uri.authority == EXPLORE_VIDEO_AUTHORITY) {
                    ExploreVideoMediaSource(mediaItem, this@PlaybackService, serviceScope, mediaSourceFactory)
                } else {
                    mediaSourceFactory.createMediaSource(mediaItem)
                }
            }
        }

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                15_000,
                30_000,
                1_000,
                1_500
            )
            .build()

        exoPlayer = ExoPlayer.Builder(this)
            .setLoadControl(loadControl)
            .setMediaSourceFactory(sessionSourceFactory)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                /* handleAudioFocus = */ true
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
            .build()

        // Lo último que sonaba (si hay), para reanudarlo cuando llegue la playlist.
        getSharedPreferences(RESUME_PREFS, MODE_PRIVATE).let { prefs ->
            pendingResumeId = prefs.getString(K_RESUME_ID, null)?.takeIf { it.isNotEmpty() }
            pendingResumePositionMs = prefs.getLong(K_RESUME_POS, 0L)
        }
        NuvoxLog.d(RESUME_LOG_TAG, "guardado id=$pendingResumeId pos=$pendingResumePositionMs")

        exoPlayer.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                cancelCrossfadeAndRestoreVolume()
                Log.e(
                    TAG,
                    "Error de reproducción: código=${error.errorCodeName} mensaje=${error.message}",
                    error
                )
            }

            // El Equalizer/BassBoost se cuelgan de la sesión de audio: si
            // ExoPlayer la cambia, hay que recrearlos sobre la nueva.
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                equalizer.attach(audioSessionId)
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val id = mediaItem?.mediaId
                if (id.isNullOrEmpty()) return

                val fadeInAfterTransition = pendingFadeInDurationMs.takeIf {
                    reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO && fadingOut
                } ?: 0L
                cancelCrossfadeAndRestoreVolume()
                trackGain = 1f
                pendingFadeInDurationMs = fadeInAfterTransition
                fadeVolume = if (fadeInAfterTransition > 0) transitionVolume(0.0) else 1f
                applyVolume()

                var resumedFromSaved = false
                val target = pendingResumeId
                if (target != null) {
                    // Primera canción que recibe el player desde que arrancó
                    // el servicio: se decide una sola vez si se reanuda.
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

                // Progreso por episodio: si este contenido largo ya tenía
                // avance guardado y no terminó, se arranca desde ahí. Se hace
                // ANTES de saveResumePosition() para no pisar el avance con 0.
                if (!resumedFromSaved &&
                    RESUME_EPISODE_PROGRESS &&
                    reason != Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT
                ) {
                    val progress = EpisodeProgressStore.get(this@PlaybackService, id)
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

                // Rellena título, canal y miniatura si el episodio ya tenía
                // avance de antes (no cambia posición ni fecha).
                val title = mediaItem.progressTitle()
                val channel = mediaItem.progressChannel()
                val thumbnail = mediaItem.progressThumbnail()
                NuvoxLog.d(
                    RESUME_LOG_TAG,
                    "metadatos id=$id título=$title canal=$channel miniatura=${thumbnail != null}"
                )
                EpisodeProgressStore.updateMetadata(this@PlaybackService, id, title, channel, thumbnail)

                saveResumePosition()
            }

            // Se deja un ítem por otro: se guarda el avance del que se deja
            // (o se lo marca terminado si pasó solo al siguiente).
            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int
            ) {
                val oldId = oldPosition.mediaItem?.mediaId
                val newId = newPosition.mediaItem?.mediaId
                // Si el usuario adelanta o retrocede manualmente dentro del mismo tema
                // mientras corría un fade-out, se cancela el fundido y se restaura el volumen.
                if (oldId == newId &&
                    (reason == Player.DISCONTINUITY_REASON_SEEK ||
                            reason == Player.DISCONTINUITY_REASON_SEEK_ADJUSTMENT)
                ) {
                    cancelCrossfadeAndRestoreVolume()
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
                if (!isPlaying) saveResumePosition()
            }

            override fun onTracksChanged(tracks: Tracks) {
                val tag = tracks.groups.firstNotNullOfOrNull { group ->
                    if (group.type != C.TRACK_TYPE_AUDIO) return@firstNotNullOfOrNull null
                    (0 until group.length).firstNotNullOfOrNull { i ->
                        group.getTrackFormat(i).metadata?.takeIf { group.isTrackSelected(i) }?.let { metadata ->
                            (0 until metadata.length()).firstNotNullOfOrNull { index ->
                                val entry = metadata[index]
                                when (entry) {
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
                trackGain = replayGainVolume(tag)
                applyVolume()
            }

            override fun onEvents(player: Player, events: Player.Events) {
                if (events.containsAny(
                        Player.EVENT_IS_PLAYING_CHANGED, Player.EVENT_PLAY_WHEN_READY_CHANGED,
                        Player.EVENT_POSITION_DISCONTINUITY, Player.EVENT_MEDIA_ITEM_TRANSITION,
                        Player.EVENT_TIMELINE_CHANGED, Player.EVENT_PLAYBACK_PARAMETERS_CHANGED,
                        Player.EVENT_REPEAT_MODE_CHANGED, Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED
                    )) {
                    updateTransitions()
                }
            }
        })

        exoPlayer.addListener(object : Player.Listener {
            // Mientras está en BUFFERING avisa cada 3 s (para ver si se queda
            // colgado sin tirar error).
            private var bufferingJob: Job? = null

            override fun onPlaybackStateChanged(playbackState: Int) {
                bufferingJob?.cancel()
                bufferingJob = null
                if (playbackState == Player.STATE_READY && !exoPlayer.isCurrentMediaItemLive) {
                    consecutiveUnplayableSkips = 0
                }
                if (playbackState == Player.STATE_BUFFERING) {
                    val idAlIniciar = exoPlayer.currentMediaItem?.mediaId
                    bufferingJob = serviceScope.launch {
                        var segundos = 0
                        var sinAvanzar = 0
                        while (isActive) {
                            delay(3_000L)
                            segundos += 3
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

            // FIX handoff 59: las transmisiones en vivo (ej. mixes 24/7) no llegan
            // a sonar con este reproductor (se quedan en BUFFERING o terminan a
            // los 2 s con una posición absurda): se omiten en cuanto se detectan.
            override fun onTimelineChanged(timeline: Timeline, reason: Int) {
                if (exoPlayer.isCurrentMediaItemLive) {
                    skipUnplayable("transmisión en vivo")
                }
            }
        })

        // Por si la sesión de audio ya existía antes de agregar el listener.
        equalizer.attach(exoPlayer.audioSessionId)

        headphonesResume = HeadphonesResumeController(this, exoPlayer).also { it.start() }

        // Ajustes de reproducción (AppSettings): se aplican al arrancar y
        // cada vez que cambia cualquiera. AppSettings.init es idempotente.
        AppSettings.init(this)
        applySettings(currentSettings())
        removeSettingsListener = AppSettings.addListener {
            // Puede llamarse desde cualquier hilo: se aplica en el principal,
            // que es donde vive el ExoPlayer.
            serviceScope.launch { applySettings(currentSettings()) }
        }

        // El switch "Reproducir automáticamente" del reproductor escribe en
        // PlaybackQueue: se refleja en AppSettings para que persista y se
        // vea en Ajustes. updateAutoplay ignora valores repetidos (sin ciclo).
        serviceScope.launch {
            PlaybackQueue.autoplayEnabledFlow.collect { AppSettings.updateAutoplay(it) }
        }

        // Ecualizador (DataStore propio).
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

    private fun updateTransitions() {
        val preload = if (AppSettings.gaplessPlayback && exoPlayer.isPlaying) NEXT_TRACK_PRELOAD_US else C.TIME_UNSET
        if (exoPlayer.preloadConfiguration.targetPreloadDurationUs != preload) {
            exoPlayer.preloadConfiguration = ExoPlayer.PreloadConfiguration(preload)
        }
        fadeOutJob?.cancel()
        fadeOutJob = null
        if (!exoPlayer.isPlaying) {
            if (!exoPlayer.playWhenReady) cancelCrossfadeAndRestoreVolume()
            return
        }
        if (pendingFadeInDurationMs > 0 && !fadingOut) startFadeIn()

        val duration = exoPlayer.duration
        val half = transitionHalfMillis(AppSettings.crossfadeSeconds, duration,
            exoPlayer.isCurrentMediaItemLive, exoPlayer.repeatMode == Player.REPEAT_MODE_ONE)
        if (half == 0L || !exoPlayer.hasNextMediaItem()) {
            if (fadingOut) cancelCrossfadeAndRestoreVolume()
            return
        }

        val index = exoPlayer.currentMediaItemIndex
        val speed = exoPlayer.playbackParameters.speed.toDouble()
        fadeOutJob = serviceScope.launch {
            val untilFade = ((duration - exoPlayer.currentPosition) / speed).toLong() - half
            if (untilFade > 0) delay(untilFade)
            while (isActive && exoPlayer.isPlaying && exoPlayer.currentMediaItemIndex == index) {
                val remaining = (exoPlayer.duration - exoPlayer.currentPosition) / speed
                if (remaining <= half) {
                    fadingOut = true
                    pendingFadeInDurationMs = half
                    fadeVolume = transitionVolume(remaining / half)
                    applyVolume()
                }
                delay(CROSSFADE_STEP_MS)
            }
        }
    }

    private fun startFadeIn() {
        if (fadeInJob?.isActive == true) return
        val duration = pendingFadeInDurationMs
        fadeInJob = serviceScope.launch {
            val startedAt = SystemClock.elapsedRealtime()
            while (isActive && exoPlayer.isPlaying) {
                val elapsed = SystemClock.elapsedRealtime() - startedAt
                fadeVolume = transitionVolume(elapsed.toDouble() / duration)
                applyVolume()
                if (elapsed >= duration) {
                    pendingFadeInDurationMs = 0
                    break
                }
                delay(CROSSFADE_STEP_MS)
            }
        }
    }

    private fun applyVolume() {
        val base = if (AppSettings.volumeNormalization) trackGain else 1f
        exoPlayer.volume = base * fadeVolume
    }

    private fun cancelCrossfadeAndRestoreVolume() {
        fadeOutJob?.cancel()
        fadeOutJob = null
        fadeInJob?.cancel()
        fadeInJob = null
        fadingOut = false
        pendingFadeInDurationMs = 0
        fadeVolume = 1f
        applyVolume()
    }


    /**
     * Omite el ítem actual cuando no puede sonar: avisa con un Toast y pasa al
     * siguiente (o frena si no hay más, o si ya se omitieron varios seguidos).
     */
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

    /** Guarda la canción actual y el segundo en el que va (y el avance del episodio). */
    private fun saveResumePosition() {
        val item = exoPlayer.currentMediaItem ?: return
        if (item.mediaId.isEmpty()) return
        // Todavía no se decidió si reanudar lo guardado: no pisarlo.
        if (pendingResumeId != null) return

        saveEpisodeProgress(item)

        // Si la canción terminó, se guarda desde el principio.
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

    /**
     * Avance del contenido actual junto con su título, canal y miniatura
     * (EpisodeProgressStore ignora lo que dura menos de 10 min).
     */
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

    /** Solo toca lo que cambió, para no pisar cambios hechos desde otro lado. */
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
        PlaybackQueue.detachPlayer(exoPlayer)
        exoPlayer.release()
        mediaSession?.release()
        mediaSession = null
        super.onDestroy()
    }
}
