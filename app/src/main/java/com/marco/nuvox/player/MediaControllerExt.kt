package com.marco.nuvox.player

import android.content.ComponentName
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ExecutionException
import kotlin.coroutines.resume

// La pantalla y el widget se conectan en el hilo principal. Cada conexión tiene un único dueño.
internal suspend fun withPlaybackController(
    context: Context,
    connected: suspend (MediaController, CompletableDeferred<Unit>) -> Unit
) {
    val disconnected = CompletableDeferred<Unit>()
    val future = try {
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        MediaController.Builder(context, token)
            .setListener(object : MediaController.Listener {
                override fun onDisconnected(controller: MediaController) {
                    disconnected.complete(Unit)
                }
            })
            .buildAsync()
    } catch (_: IllegalArgumentException) {
        return
    } catch (_: SecurityException) {
        return
    }
    try {
        val controller = withTimeoutOrNull(8_000L) {
            suspendCancellableCoroutine<MediaController?> { continuation ->
                future.addListener({
                    if (!continuation.isActive) return@addListener
                    val result = try {
                        future.get()
                    } catch (_: CancellationException) {
                        null
                    } catch (_: ExecutionException) {
                        null
                    } catch (_: InterruptedException) {
                        Thread.currentThread().interrupt()
                        null
                    }
                    continuation.resume(result)
                }, ContextCompat.getMainExecutor(context))
            }
        } ?: return
        if (!controller.isConnected) return
        try {
            connected(controller, disconnected)
        } finally {
            PlaybackQueue.detachPlayer(controller)
        }
    } finally {
        MediaController.releaseFuture(future)
    }
}

@Composable
fun rememberMediaController(): State<MediaController?> {
    val app = LocalContext.current.applicationContext
    return produceState<MediaController?>(null, app) {
        // Reintento acotado si el servicio se desconecta o rechaza la primera conexión.
        repeat(2) { attempt ->
            if (attempt > 0) delay(1_000)
            try {
                withPlaybackController(app) { controller, disconnected ->
                    value = controller
                    disconnected.await()
                }
            } finally {
                value = null
            }
        }
    }
}
