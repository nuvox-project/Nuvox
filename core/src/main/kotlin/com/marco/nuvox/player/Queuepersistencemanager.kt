package com.marco.nuvox.player

import com.marco.nuvox.data.QueueStore
import com.marco.nuvox.data.SearchResult
import com.marco.nuvox.util.PlatformLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicInteger

/**
 * Responsable ÚNICAMENTE de persistir el estado de la cola a disco (SRP).
 *
 * - Serializa escrituras mediante un único consumidor sobre un Channel CONFLATED
 *   con debounce para coalescer ráfagas de cambios (reordenamientos, skips rápidos).
 * - Separa cambios de cursor/modos (currentIndex, shuffle, repeat) de cambios
 *   estructurales en la lista de canciones: avanzar una canción en una cola de
 *   2.000 pistas actualiza solo las claves livianas sin re-serializar las 2.000 entradas.
 */
class QueuePersistenceManager(
    private val context: Any,
    scope: CoroutineScope,
    private val debounceMillis: Long = 300L,
    private val fullWriter: suspend (List<SearchResult>, Int, Boolean, RepeatMode) -> Unit = { queue, index, shuffle, repeat ->
        QueueStore.save(context, queue, index, shuffle, repeat)
    },
    private val cursorWriter: suspend (List<SearchResult>, Int, Boolean, RepeatMode) -> Unit = { queue, index, shuffle, repeat ->
        QueueStore.saveCursor(context, index, shuffle, repeat, fallbackQueue = queue)
    }
) {
    private data class Snapshot(
        val queue: List<SearchResult>,
        val currentIndex: Int,
        val shuffleEnabled: Boolean,
        val repeatMode: RepeatMode
    )

    private val mailbox = Channel<Snapshot>(capacity = Channel.CONFLATED)

    @Volatile
    private var lastPersistedQueue: List<SearchResult>? = null

    internal val fullWriteCount = AtomicInteger(0)
    internal val cursorWriteCount = AtomicInteger(0)

    init {
        scope.launch(Dispatchers.IO) {
            for (snapshot in mailbox) {
                if (debounceMillis > 0L) {
                    delay(debounceMillis)
                }
                writeToDisk(latestPending(snapshot))
            }
        }
    }

    private fun latestPending(initial: Snapshot): Snapshot =
        mailbox.tryReceive().getOrNull() ?: initial

    /**
     * Registra la lista recién restaurada de disco como base conocida para que el
     * primer avance de pista posterior al arranque tampoco reescriba todo el JSON.
     */
    fun seedRestoredQueue(queue: List<SearchResult>) {
        lastPersistedQueue = queue
    }

    private suspend fun writeToDisk(snapshot: Snapshot) {
        try {
            val previousQueue = lastPersistedQueue
            val sameQueue = previousQueue != null &&
                (previousQueue === snapshot.queue || previousQueue == snapshot.queue)
            if (sameQueue) {
                cursorWriter(
                    snapshot.queue,
                    snapshot.currentIndex,
                    snapshot.shuffleEnabled,
                    snapshot.repeatMode
                )
                cursorWriteCount.incrementAndGet()
            } else {
                fullWriter(
                    snapshot.queue,
                    snapshot.currentIndex,
                    snapshot.shuffleEnabled,
                    snapshot.repeatMode
                )
                lastPersistedQueue = snapshot.queue
                fullWriteCount.incrementAndGet()
            }
        } catch (e: Exception) {
            PlatformLog.e("NuvoxPlayback", "No se pudo persistir la cola: ${e.message}")
        }
    }

    /**
     * No suspende y no bloquea al llamador: se puede invocar desde cualquier
     * hilo o callback del Player.
     */
    fun requestSave(
        queue: List<SearchResult>,
        currentIndex: Int,
        shuffleEnabled: Boolean,
        repeatMode: RepeatMode
    ) {
        mailbox.trySend(Snapshot(queue, currentIndex, shuffleEnabled, repeatMode))
    }
}
