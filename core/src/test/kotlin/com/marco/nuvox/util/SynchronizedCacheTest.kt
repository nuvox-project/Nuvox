package com.marco.nuvox.util

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class SynchronizedCacheTest {
    @Test fun expiredValueIsRefreshedOnlyOnceAcrossConcurrentCalls() = runBlocking {
        val cache = SynchronizedCache<String, Int>()
        cache.getOrPut("track") { 1 }
        val calls = AtomicInteger()
        val loading = CompletableDeferred<Unit>()
        val finish = CompletableDeferred<Unit>()

        withTimeout(5_000) {
            val requests = List(16) {
                async(Dispatchers.Default) {
                    cache.getOrPut("track", isValid = { it > 1 }) {
                        calls.incrementAndGet()
                        loading.complete(Unit)
                        finish.await()
                        2
                    }
                }
            }
            loading.await()
            finish.complete(Unit)
            assertEquals(List(16) { 2 }, requests.awaitAll())
            assertEquals(1, calls.get())
            assertEquals(0, cache.activeLockCount)
        }
    }

    @Test fun failedRefreshDoesNotReturnTheExpiredValue() = runBlocking {
        val cache = SynchronizedCache<String, Int>()
        cache.getOrPut("track") { 1 }
        assertNull(cache.getOrPut("track", isValid = { it > 1 }) { null })
        assertEquals(3, cache.getOrPut("track", isValid = { it > 1 }) { 3 })
        assertEquals(0, cache.activeLockCount)
    }

    @Test fun thousandsOfDistinctKeysBoundMemoryAndReleaseAllKeyMutexes() = runBlocking {
        val maxEntries = 64
        val cache = SynchronizedCache<String, Int>(maxEntries = maxEntries)

        withTimeout(5_000) {
            (1..3_000).map { idx ->
                async(Dispatchers.Default) {
                    cache.getOrPut("key-$idx") { idx }
                }
            }.awaitAll()
        }

        assertEquals(maxEntries, cache.size)
        assertEquals(0, cache.activeLockCount)

        // Las entradas más recientes permanecen accesibles sin recalcular
        var recomputed = false
        val latest = cache.getOrPut("key-3000") {
            recomputed = true
            -1
        }
        assertEquals(3_000, latest)
        assertTrue(!recomputed)
    }
}
