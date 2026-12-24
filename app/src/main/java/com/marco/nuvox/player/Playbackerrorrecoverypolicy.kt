package com.marco.nuvox.player

import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import com.marco.nuvox.data.YTMusicApi

/**
 * Política de recuperación ante errores de reproducción, separada de
 * PlaybackQueue (SRP) y expuesta como interfaz (OCP).
 */
interface PlaybackErrorRecoveryPolicy {
    fun onError(player: Player, failedIndex: Int, error: PlaybackException? = null)
    fun onPlaybackReady(currentMediaId: String? = null)
}

/**
 * Estrategia de recuperación de Nuvox:
 *  1. Ante un rechazo de stream o fallo recuperable del recurso (HTTP 403/404/410,
 *     timeout de CDN, rango inválido o contenedor malformado), reintenta la MISMA
 *     canción hasta [maxUrlRetries] veces pidiendo otro stream a YTMusicApi,
 *     respetando si el usuario dejó el reproductor en pausa (playWhenReady).
 *  2. Al lograr STATE_READY, limpia tanto los reintentos locales como el contador
 *     de rechazos de esa pista en YTMusicApi para no degradar futuras reproducciones.
 *  3. Si los reintentos se agotan, salta el ítem roto hasta [maxConsecutiveSkips]
 *     veces seguidas, manteniendo el estado playWhenReady previo.
 */
class SkipBrokenItemPolicy(
    private val maxConsecutiveSkips: Int = 3,
    private val maxUrlRetries: Int = 2,
    private val onStreamRejected: (String) -> Unit = { YTMusicApi.reportAudioUrlRejected(it) },
    private val onStreamRecovered: (String) -> Unit = { YTMusicApi.clearRejectedAudioAttempts(it) },
    private val onCacheInvalidated: (String) -> Unit = { AudioDiskCache.evictVideo(it) }
) : PlaybackErrorRecoveryPolicy {
    private var consecutiveErrors = 0
    private val urlRetries = LinkedHashMap<String, Int>()

    companion object {
        private const val MAX_TRACKED_RETRIES = 64

        internal fun isStreamSwitchableError(errorCode: Int): Boolean = when (errorCode) {
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
            PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE,
            PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED -> true
            else -> false
        }
    }

    override fun onPlaybackReady(currentMediaId: String?) {
        consecutiveErrors = 0
        urlRetries.clear()
        if (!currentMediaId.isNullOrBlank()) {
            onStreamRecovered(currentMediaId)
        }
    }

    override fun onError(player: Player, failedIndex: Int, error: PlaybackException?) {
        onErrorCode(player, failedIndex, error?.errorCode, error?.errorCodeName.orEmpty())
    }

    internal fun onErrorCode(
        player: Player,
        failedIndex: Int,
        errorCode: Int?,
        errorCodeName: String = ""
    ) {
        if (failedIndex !in 0 until player.mediaItemCount) return

        if (errorCode != null && isStreamSwitchableError(errorCode)) {
            val id = player.getMediaItemAt(failedIndex).mediaId
            val intentos = urlRetries[id] ?: 0
            if (id.isNotEmpty() && intentos < maxUrlRetries) {
                if (urlRetries.size >= MAX_TRACKED_RETRIES && !urlRetries.containsKey(id)) {
                    val eldest = urlRetries.entries.iterator().next().key
                    urlRetries.remove(eldest)
                }
                urlRetries[id] = intentos + 1
                runCatching {
                    android.util.Log.w(
                        "NuvoxPlayback",
                        "Stream falló ($errorCodeName) para id=$id: reintento ${intentos + 1}/$maxUrlRetries"
                    )
                }
                onCacheInvalidated(id)
                onStreamRejected(id)
                player.prepare()
                return
            }
        }

        consecutiveErrors++
        if (consecutiveErrors > maxConsecutiveSkips) {
            runCatching {
                android.util.Log.e(
                    "NuvoxPlayback",
                    "Se alcanzó el máximo de $maxConsecutiveSkips intentos de auto-skip, se abandona"
                )
            }
            return
        }
        if (player.mediaItemCount <= 1) return

        val shouldContinuePlaying = player.playWhenReady
        player.removeMediaItem(failedIndex)
        player.prepare()
        if (shouldContinuePlaying) {
            player.play()
        }
    }
}
