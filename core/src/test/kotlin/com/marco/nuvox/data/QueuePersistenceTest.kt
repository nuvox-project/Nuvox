package com.marco.nuvox.data

import com.marco.nuvox.player.QueuePersistenceManager
import com.marco.nuvox.player.RepeatMode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.ClassRule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class QueuePersistenceTest {
    companion object {
        @ClassRule
        @JvmField
        val files = TemporaryFolder()
    }

    private fun sampleSong(index: Int, explicit: Boolean = false) = SearchResult(
        videoId = "vid-$index",
        title = "Canción $index",
        artist = "Artista $index",
        duration = 210,
        thumbnail = "https://img.test/$index.jpg",
        views = "1M",
        durationText = "3:30",
        publishedTime = "hace 1 año",
        isExplicit = explicit
    )

    @Test
    fun preservesExplicitFlagAndReadsLegacyRecordsWithoutExplicitField() = runBlocking {
        val storeDir = files.newFolder("queue-explicit")
        val tracks = listOf(
            sampleSong(1, explicit = true),
            sampleSong(2, explicit = false)
        )

        QueueStore.save(
            context = storeDir,
            queue = tracks,
            currentIndex = 0,
            shuffleEnabled = true,
            repeatMode = RepeatMode.REPEAT_QUEUE
        )

        val restored = QueueStore.restore(storeDir)
        assertNotNull(restored)
        assertEquals(2, restored!!.queue.size)
        assertTrue(restored.queue[0].isExplicit)
        assertFalse(restored.queue[1].isExplicit)

        val legacyJson = """
            [
              {
                "videoId": "legacy-1",
                "title": "Tema viejo",
                "artist": "Artista",
                "thumbnail": "",
                "duration": 180,
                "durationText": "3:00",
                "publishedTime": "",
                "views": ""
              }
            ]
        """.trimIndent()
        val decodedLegacy = QueueStore.decodeQueueJson(legacyJson)
        assertNotNull(decodedLegacy)
        assertEquals(1, decodedLegacy!!.size)
        assertFalse(decodedLegacy.first().isExplicit)
    }

    @Test
    fun advancingTrackIn2000SongQueueUpdatesCursorWithoutRewritingFullJson() = runBlocking {
        val storeDir = files.newFolder("queue-2000")
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val largeQueue = List(2_000) { idx -> sampleSong(idx, explicit = idx % 2 == 0) }
            val manager = QueuePersistenceManager(
                context = storeDir,
                scope = scope,
                debounceMillis = 15L
            )

            manager.requestSave(largeQueue, currentIndex = 0, shuffleEnabled = false, repeatMode = RepeatMode.OFF)
            withTimeout(3_000) {
                while (manager.fullWriteCount.get() < 1) delay(10)
            }

            // Avanzamos varias canciones sin modificar la lista de 2.000 pistas
            manager.requestSave(largeQueue, currentIndex = 1, shuffleEnabled = false, repeatMode = RepeatMode.OFF)
            delay(40)
            manager.requestSave(largeQueue, currentIndex = 2, shuffleEnabled = true, repeatMode = RepeatMode.REPEAT_ONE)
            withTimeout(3_000) {
                while (manager.cursorWriteCount.get() < 2) delay(10)
            }

            assertEquals(1, manager.fullWriteCount.get())
            assertTrue(manager.cursorWriteCount.get() >= 2)

            val restored = QueueStore.restore(storeDir)
            assertNotNull(restored)
            assertEquals(2_000, restored!!.queue.size)
            assertEquals(2, restored.currentIndex)
            assertTrue(restored.shuffleEnabled)
            assertEquals(RepeatMode.REPEAT_ONE, restored.repeatMode)
            assertTrue(restored.queue[0].isExplicit)
            assertFalse(restored.queue[1].isExplicit)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun blockedWriteNeverOverwritesNewerQueueSelection() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val firstWriteStarted = CompletableDeferred<Unit>()
        val unblockFirstWrite = CompletableDeferred<Unit>()
        val persistedStates = mutableListOf<Pair<List<String>, Int>>()

        try {
            val manager = QueuePersistenceManager(
                context = Unit,
                scope = scope,
                debounceMillis = 0L,
                fullWriter = { queue, index, _, _ ->
                    val ids = queue.map { it.videoId }
                    if (ids.firstOrNull() == "vid-old") {
                        firstWriteStarted.complete(Unit)
                        unblockFirstWrite.await()
                    }
                    synchronized(persistedStates) {
                        persistedStates += ids to index
                    }
                },
                cursorWriter = { queue, index, _, _ ->
                    synchronized(persistedStates) {
                        persistedStates += queue.map { it.videoId } to index
                    }
                }
            )

            val oldQueue = listOf(SearchResult("vid-old", "Vieja", "Artista", 100, "", "", "1:40", ""))
            val newQueue = listOf(
                sampleSong(10, explicit = true),
                sampleSong(11, explicit = false),
                sampleSong(12, explicit = true)
            )

            manager.requestSave(oldQueue, currentIndex = 0, shuffleEnabled = false, repeatMode = RepeatMode.OFF)
            withTimeout(3_000) { firstWriteStarted.await() }

            // Mientras la primera escritura está bloqueada, el usuario cambia la cola y mueve el índice varias veces
            manager.requestSave(newQueue, currentIndex = 0, shuffleEnabled = false, repeatMode = RepeatMode.OFF)
            manager.requestSave(newQueue, currentIndex = 1, shuffleEnabled = false, repeatMode = RepeatMode.OFF)
            manager.requestSave(newQueue, currentIndex = 2, shuffleEnabled = true, repeatMode = RepeatMode.REPEAT_QUEUE)

            unblockFirstWrite.complete(Unit)
            withTimeout(3_000) {
                while (synchronized(persistedStates) { persistedStates.lastOrNull()?.second != 2 }) {
                    delay(10)
                }
            }

            val finalSaved = synchronized(persistedStates) { persistedStates.last() }
            assertEquals(listOf("vid-10", "vid-11", "vid-12"), finalSaved.first)
            assertEquals(2, finalSaved.second)
        } finally {
            scope.cancel()
        }
    }
}
