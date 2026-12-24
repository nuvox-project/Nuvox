package com.marco.nuvox.player

import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheSpan
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.cache.ContentMetadataMutations
import androidx.media3.datasource.cache.DefaultContentMetadata
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

class AudioDiskCacheTest {

    companion object {
        private fun newCacheSpan(key: String, position: Long, length: Long, lastTouchMs: Long): CacheSpan {
            val ctor = CacheSpan::class.java.declaredConstructors.first {
                it.parameterTypes.size == 5 &&
                    it.parameterTypes[0] == String::class.java &&
                    it.parameterTypes[1] == Long::class.javaPrimitiveType &&
                    it.parameterTypes[2] == Long::class.javaPrimitiveType &&
                    it.parameterTypes[3] == Long::class.javaPrimitiveType
            }
            ctor.isAccessible = true
            return ctor.newInstance(key, position, length, lastTouchMs, null) as CacheSpan
        }
    }

    private class FakeMedia3Cache(
        private val evictor: ConfigurableLruCacheEvictor? = null
    ) {
        val spansByKey = LinkedHashMap<String, MutableList<CacheSpan>>()
        val metadataByKey = HashMap<String, DefaultContentMetadata>()
        val removedKeys = mutableListOf<String>()

        fun putSpan(key: String, position: Long, length: Long, touchMs: Long): CacheSpan {
            val span = newCacheSpan(key, position, length, touchMs)
            spansByKey.getOrPut(key) { mutableListOf() }.add(span)
            evictor?.onSpanAdded(asCache(), span)
            return span
        }

        fun setTotalLength(key: String, totalBytes: Long) {
            val current = metadataByKey[key] ?: DefaultContentMetadata.EMPTY
            metadataByKey[key] = current.copyWithMutationsApplied(
                ContentMetadataMutations.setContentLength(ContentMetadataMutations(), totalBytes)
            )
        }

        fun totalBytes(): Long = spansByKey.values.flatten().sumOf { it.length }

        fun asCache(): Cache {
            return Proxy.newProxyInstance(
                Cache::class.java.classLoader,
                arrayOf(Cache::class.java)
            ) { proxy, method, args ->
                val cacheSelf = proxy as Cache
                when (method.name) {
                    "removeSpan" -> {
                        val span = args[0] as CacheSpan
                        spansByKey[span.key]?.remove(span)
                        evictor?.onSpanRemoved(cacheSelf, span)
                        Unit
                    }
                    "removeResource" -> {
                        val key = args[0] as String
                        removedKeys += key
                        val existing = spansByKey.remove(key).orEmpty().toList()
                        existing.forEach { evictor?.onSpanRemoved(cacheSelf, it) }
                        metadataByKey.remove(key)
                        Unit
                    }
                    "getContentMetadata" -> {
                        val key = args[0] as String
                        metadataByKey[key] ?: DefaultContentMetadata.EMPTY
                    }
                    "applyContentMetadataMutations" -> {
                        val key = args[0] as String
                        val mutations = args[1] as ContentMetadataMutations
                        val current = metadataByKey[key] ?: DefaultContentMetadata.EMPTY
                        metadataByKey[key] = current.copyWithMutationsApplied(mutations)
                        Unit
                    }
                    "getCachedBytes" -> {
                        val key = args[0] as String
                        spansByKey[key]?.sumOf { it.length } ?: 0L
                    }
                    "isCached" -> {
                        val key = args[0] as String
                        val pos = args[1] as Long
                        val len = args[2] as Long
                        val cachedLen = spansByKey[key]
                            ?.filter { it.position >= pos }
                            ?.sumOf { it.length } ?: 0L
                        cachedLen >= len
                    }
                    "getKeys" -> spansByKey.keys.toSet()
                    else -> when (method.returnType) {
                        Boolean::class.javaPrimitiveType -> false
                        Int::class.javaPrimitiveType -> 0
                        Long::class.javaPrimitiveType -> 0L
                        else -> null
                    }
                }
            } as Cache
        }
    }

    @Test
    fun cacheKeyAndUrlHelpersIdentifyStreamsAccurately() {
        assertEquals("nuvox-audio:abc123:HIGH", AudioDiskCache.buildCacheKey("abc123", AudioQuality.HIGH))
        assertEquals("nuvox-audio:abc123:DATA_SAVER", AudioDiskCache.buildCacheKey("abc123", AudioQuality.DATA_SAVER))

        assertEquals(
            "140",
            AudioDiskCache.extractItag("https://rr3---sn.googlevideo.com/videoplayback?expire=199&itag=140&c=ANDROID_VR")
        )
        assertNull(AudioDiskCache.extractItag("https://rr3---sn.googlevideo.com/videoplayback?expire=199"))

        assertTrue(AudioDiskCache.isLiveStreamUrl("https://manifest.googlevideo.com/api/manifest/hls_variant/id/1.m3u8"))
        assertTrue(AudioDiskCache.isLiveStreamUrl("https://example.test/live.mpd"))
        assertFalse(AudioDiskCache.isLiveStreamUrl("https://rr2---sn.googlevideo.com/videoplayback?itag=251"))

        assertTrue(
            PlaybackChunkedHttpDataSource.userAgentForStreamUrl("https://rr1.googlevideo.com/videoplayback?c=ANDROID_VR")
                .contains("youtube.vr.oculus")
        )
        assertTrue(
            PlaybackChunkedHttpDataSource.userAgentForStreamUrl("https://rr1.googlevideo.com/videoplayback?c=IOS")
                .contains("com.google.ios.youtube")
        )
    }

    @Test
    fun configurableLruEvictorTrimsOldestSpansAndReactsInRealTimeToLowerLimit() {
        val evictor = ConfigurableLruCacheEvictor(initialMaxBytes = 300L)
        val fake = FakeMedia3Cache(evictor)
        val cache = fake.asCache()

        val s1 = fake.putSpan("song-1", 0L, 100L, touchMs = 1_000L)
        fake.putSpan("song-2", 0L, 100L, touchMs = 2_000L)
        fake.putSpan("song-3", 0L, 100L, touchMs = 3_000L)
        assertEquals(300L, fake.totalBytes())

        // Tocar song-1 la vuelve la más reciente; al agregar song-4 debe expulsarse song-2
        val s1Touched = newCacheSpan("song-1", 0L, 100L, lastTouchMs = 4_000L)
        fake.spansByKey["song-1"]!!.apply {
            remove(s1)
            add(s1Touched)
        }
        evictor.onSpanTouched(cache, s1, s1Touched)

        fake.putSpan("song-4", 0L, 100L, touchMs = 5_000L)
        assertEquals(300L, fake.totalBytes())
        assertTrue(fake.spansByKey["song-2"].isNullOrEmpty())
        assertFalse(fake.spansByKey["song-1"].isNullOrEmpty())

        // Bajar el límite en caliente a 150 B recorta de inmediato los tramos más viejos (song-3 y song-1)
        evictor.updateMaxBytes(150L, cache)
        assertEquals(100L, fake.totalBytes())
        assertFalse(fake.spansByKey["song-4"].isNullOrEmpty())
    }

    @Test
    fun detectsCompleteCacheAndEvictsOnlyMismatchedPartialItag() {
        val fake = FakeMedia3Cache()
        val cache = fake.asCache()
        val key = AudioDiskCache.buildCacheKey("vid-99", AudioQuality.HIGH)

        fake.putSpan(key, 0L, 500L, touchMs = 100L)
        fake.setTotalLength(key, 1_000L)
        assertFalse(AudioDiskCache.isCompletelyCached(cache, key))

        // Mismo itag conserva los 500 bytes ya descargados
        AudioDiskCache.preparePartialCacheForItag(cache, key, "251")
        AudioDiskCache.preparePartialCacheForItag(cache, key, "251")
        assertTrue(fake.removedKeys.isEmpty())
        assertEquals(500L, cache.getCachedBytes(key, 0L, ContentMetadata.getContentLength(cache.getContentMetadata(key))))

        // Si cambia el itag (ej. 251 WebM -> 140 M4A) sobre una caché parcial, descarta el tramo incompatible
        AudioDiskCache.preparePartialCacheForItag(cache, key, "140")
        assertEquals(listOf(key), fake.removedKeys)

        // Cuando están todos los bytes hasta totalLength, isCompletelyCached da true (0 red requerida)
        fake.putSpan(key, 0L, 1_200L, touchMs = 200L)
        fake.setTotalLength(key, 1_200L)
        assertTrue(AudioDiskCache.isCompletelyCached(cache, key))
    }
}
