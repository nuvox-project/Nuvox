package com.marco.nuvox.player

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer

/** Ventana máxima entre la desconexión y la reconexión para reanudar sola. */
private const val MAX_GAP_MS = 10 * 60 * 1000L

private val HEADPHONE_TYPES: Set<Int> = buildSet {
    add(AudioDeviceInfo.TYPE_WIRED_HEADPHONES)
    add(AudioDeviceInfo.TYPE_WIRED_HEADSET)
    add(AudioDeviceInfo.TYPE_USB_HEADSET)
    add(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP)
    if (Build.VERSION.SDK_INT >= 28) add(AudioDeviceInfo.TYPE_HEARING_AID)
    if (Build.VERSION.SDK_INT >= 31) add(AudioDeviceInfo.TYPE_BLE_HEADSET)
}

/**
 * Reanuda SOLO si la música se pausó porque se desconectaron los auriculares
 * (PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY, requiere
 * setHandleAudioBecomingNoisy(true) en el ExoPlayer) y vuelve a conectarse un
 * dispositivo de salida dentro de [MAX_GAP_MS]. Una pausa manual limpia la marca.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class HeadphonesResumeController(
    context: Context,
    private var player: ExoPlayer,
) {
    private val audioManager =
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    /** Lo actualiza PlaybackService desde el ajuste del usuario. */
    var enabled: Boolean = false

    private var pausedByNoisyAt: Long? = null

    private val playerListener = object : Player.Listener {
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            pausedByNoisyAt =
                if (!playWhenReady &&
                    reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY
                ) SystemClock.elapsedRealtime() else null
        }
    }

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
            if (!enabled) return
            val pausedAt = pausedByNoisyAt ?: return
            if (SystemClock.elapsedRealtime() - pausedAt > MAX_GAP_MS) {
                pausedByNoisyAt = null
                return
            }
            if (addedDevices.none { it.isSink && it.type in HEADPHONE_TYPES }) return
            pausedByNoisyAt = null
            if (!player.playWhenReady) player.play()
        }
    }

    fun start() {
        player.addListener(playerListener)
        audioManager.registerAudioDeviceCallback(
            deviceCallback,
            Handler(Looper.getMainLooper())
        )
    }

    fun updatePlayer(nextPlayer: ExoPlayer) {
        if (player === nextPlayer) return
        player.removeListener(playerListener)
        player = nextPlayer
        player.addListener(playerListener)
    }

    fun release() {
        audioManager.unregisterAudioDeviceCallback(deviceCallback)
        player.removeListener(playerListener)
    }
}