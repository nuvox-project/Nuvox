package com.marco.nuvox.player

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class HiFiAudioResolverTest {

    private fun buildValidFlacHeader(
        sampleRateHz: Int = 48_000,
        channels: Int = 2,
        bitDepth: Int = 24,
        durationSec: Int = 240
    ): ByteArray {
        val header = ByteArray(42)
        header[0] = 'f'.code.toByte()
        header[1] = 'L'.code.toByte()
        header[2] = 'a'.code.toByte()
        header[3] = 'C'.code.toByte()
        // STREAMINFO block: type 0 (0x00), length 34 (0x000022)
        header[4] = 0x00
        header[5] = 0x00
        header[6] = 0x00
        header[7] = 34
        val totalSamples = sampleRateHz.toLong() * durationSec.toLong()
        val packed = ((sampleRateHz.toLong() and 0xFFFFFL) shl 44) or
            (((channels - 1).toLong() and 0x7L) shl 41) or
            (((bitDepth - 1).toLong() and 0x1FL) shl 36) or
            (totalSamples and 0xFFFFFFFFFL)
        for (i in 0 until 8) {
            val shift = (7 - i) * 8
            header[18 + i] = ((packed ushr shift) and 0xFFL).toByte()
        }
        return header
    }

    private fun buildOggHeader(): ByteArray =
        ByteArray(42).apply {
            this[0] = 'O'.code.toByte()
            this[1] = 'g'.code.toByte()
            this[2] = 'g'.code.toByte()
            this[3] = 'S'.code.toByte()
        }

    @Test
    fun cleanMetadataStripsCommonVideoAndRemasterSuffixes() {
        assertEquals("Get Lucky", HiFiAudioResolver.cleanTitle("Get Lucky (Official Video) [HD]"))
        assertEquals("Bohemian Rhapsody", HiFiAudioResolver.cleanTitle("Bohemian Rhapsody (Remastered 2011)"))
        assertEquals("De Música Ligera", HiFiAudioResolver.cleanTitle("De Música Ligera - Video Oficial"))
        assertEquals("Blinding Lights", HiFiAudioResolver.cleanTitle("Blinding Lights (Official Lyric Video) (Explicit)"))
        assertEquals("Starboy", HiFiAudioResolver.cleanTitle("Starboy (feat. Daft Punk) [Official Audio]"))

        assertEquals("Daft Punk", HiFiAudioResolver.cleanArtist("Daft Punk - Topic"))
        assertEquals("Soda Stereo", HiFiAudioResolver.cleanArtist("Soda Stereo Official"))
        assertEquals("The Weeknd", HiFiAudioResolver.cleanArtist("The Weeknd & Daft Punk"))
    }

    @Test
    fun durationToleranceEnforcesPlusMinusFiveSecondsAndRejectsRemixes() {
        assertTrue(HiFiAudioResolver.isDurationCompatible(240, 245))
        assertTrue(HiFiAudioResolver.isDurationCompatible(240, 235))
        assertFalse(HiFiAudioResolver.isDurationCompatible(240, 246))
        assertFalse(HiFiAudioResolver.isDurationCompatible(240, 234))

        val meta = HiFiAudioResolver.cleanMetadata(
            HiFiTrackRequest(
                videoId = "abc",
                title = "Get Lucky (Official Video)",
                artist = "Daft Punk - Topic",
                durationSec = 248
            )
        )
        assertTrue(
            HiFiAudioResolver.scoreCandidateMatch(meta, "Get Lucky", "Daft Punk", 249, null) >= 65
        )
        assertEquals(
            -1,
            HiFiAudioResolver.scoreCandidateMatch(meta, "Get Lucky (Remix)", "Daft Punk", 248, null)
        )
        assertEquals(
            -1,
            HiFiAudioResolver.scoreCandidateMatch(meta, "Get Lucky (Karaoke Version)", "Daft Punk", 248, null)
        )
        assertEquals(
            -1,
            HiFiAudioResolver.scoreCandidateMatch(meta, "Get Lucky", "Daft Punk", 260, null)
        )
    }

    @Test
    fun honestAudioQualityClassificationNeverFalsifiesFlac() {
        // FLAC sin verificación nunca puede ser LOSSLESS_FLAC ni HI_RES_FLAC.
        val unverifiedFlac = AudioQualityInfo.classify(
            codec = "FLAC",
            sampleRateHz = 96_000,
            bitDepth = 24,
            bitrateKbps = 2400,
            channels = 2,
            sourceName = "Test",
            isVerifiedLossless = false
        )
        assertFalse(unverifiedFlac.isVerifiedLossless)
        assertEquals(AudioQualityTier.HIGH_OPUS_AAC, unverifiedFlac.tier)
        assertNull(unverifiedFlac.bitDepth)

        // OPUS con isVerifiedLossless=true jamás puede ser FLAC.
        val fakeLosslessOpus = AudioQualityInfo.classify(
            codec = "OPUS",
            sampleRateHz = 48_000,
            bitDepth = 24,
            bitrateKbps = 160,
            channels = 2,
            sourceName = "YouTube Music",
            isVerifiedLossless = true
        )
        assertFalse(fakeLosslessOpus.isVerifiedLossless)
        assertEquals(AudioQualityTier.HIGH_OPUS_AAC, fakeLosslessOpus.tier)
        assertEquals("OPUS · 48.0 kHz · 160 kbps · Stereo", fakeLosslessOpus.formatTechnicalSummary())
        assertEquals("Alta calidad", fakeLosslessOpus.badgeLabel())

        // FLAC real 24-bit 48 kHz -> HI_RES_FLAC
        val hiRes = AudioQualityInfo.classify(
            codec = "FLAC",
            sampleRateHz = 48_000,
            bitDepth = 24,
            bitrateKbps = 1451,
            channels = 2,
            sourceName = "Tidal HiFi",
            isVerifiedLossless = true
        )
        assertTrue(hiRes.isVerifiedLossless)
        assertEquals(AudioQualityTier.HI_RES_FLAC, hiRes.tier)
        assertEquals("FLAC · 24-bit · 48.0 kHz · 1451 kbps · Stereo", hiRes.formatTechnicalSummary())
        assertEquals("Hi-Res Lossless", hiRes.badgeLabel())

        // FLAC real 16-bit 44.1 kHz -> LOSSLESS_FLAC
        val cdLossless = AudioQualityInfo.classify(
            codec = "FLAC",
            sampleRateHz = 44_100,
            bitDepth = 16,
            bitrateKbps = 920,
            channels = 2,
            sourceName = "Archive.org",
            isVerifiedLossless = true
        )
        assertEquals(AudioQualityTier.LOSSLESS_FLAC, cdLossless.tier)
        assertEquals("Lossless", cdLossless.badgeLabel())

        // Si libmpv reporta en vivo OPUS sobre una base FLAC, degrada honestamente a Alta calidad.
        val merged = AudioQualityInfo.mergeWithLiveDecoder(
            base = hiRes,
            liveCodec = "opus",
            liveSampleRateHz = 48_000,
            liveBitDepth = null,
            liveBitrateKbps = 160,
            liveChannels = 2
        )
        assertFalse(merged.isVerifiedLossless)
        assertEquals(AudioQualityTier.HIGH_OPUS_AAC, merged.tier)
        assertEquals("OPUS", merged.codec)
    }

    @Test
    fun parseFlacStreamInfoExtractsRealParametersAndRejectsNonFlac() {
        val flac = buildValidFlacHeader(sampleRateHz = 96_000, channels = 2, bitDepth = 24, durationSec = 200)
        val parsed = AudioQualityInfo.parseFlacStreamInfo(flac)
        assertNotNull(parsed)
        assertEquals(96_000, parsed!!.sampleRateHz)
        assertEquals(2, parsed.channels)
        assertEquals(24, parsed.bitDepth)
        assertEquals(200.0, parsed.durationSec!!, 0.01)

        assertNull(AudioQualityInfo.parseFlacStreamInfo(buildOggHeader()))
    }

    @Test
    fun mirrorFailoverAppliesCooldownAndVerifiesFlacMagicBytes() = runBlocking {
        var now = 1_000_000L
        val calls = mutableListOf<String>()
        val manifestJson = """{"mimeType":"audio/flac","urls":["https://cdn.example.com/track-42.flac"]}"""
        val manifestB64 = Base64.getEncoder().encodeToString(manifestJson.toByteArray(Charsets.UTF_8))

        val transport = object : HiFiHttpTransport {
            override suspend fun getText(url: String, headers: Map<String, String>): Pair<Int, String>? {
                calls += url
                return when {
                    url.startsWith("https://mirror1.test/") -> 200 to "<!doctype html><title>Redirecting</title>"
                    url.startsWith("https://mirror2.test/search/") -> 200 to """
                        {"data":{"items":[{"id":42,"title":"Get Lucky","artist":{"name":"Daft Punk"},"duration":248}]}}
                    """.trimIndent()
                    url.startsWith("https://mirror2.test/track/") -> 200 to """
                        {"data":{"bitDepth":24,"sampleRate":48000,"manifest":"$manifestB64"}}
                    """.trimIndent()
                    else -> null
                }
            }

            override suspend fun probeBytes(
                url: String,
                maxBytes: Int,
                headers: Map<String, String>
            ): HiFiProbeResponse {
                return HiFiProbeResponse(
                    statusCode = 206,
                    contentType = "audio/flac",
                    headerBytes = buildValidFlacHeader(sampleRateHz = 48_000, channels = 2, bitDepth = 24, durationSec = 248)
                )
            }
        }

        val resolver = HiFiAudioResolver(
            transport = transport,
            fallbackResolver = { _, _ -> "https://yt.example/audio?itag=251" },
            tidalMirrors = listOf("https://mirror1.test", "https://mirror2.test"),
            qobuzMirrors = emptyList(),
            enableArchiveOrg = false,
            mirrorCooldownMs = 60_000L,
            clockMs = { now }
        )

        val result = resolver.resolve(
            HiFiTrackRequest("vid1", "Get Lucky (Official Video)", "Daft Punk - Topic", 248)
        )
        assertNotNull(result)
        assertFalse(result!!.isFallback)
        assertTrue(result.quality.isVerifiedLossless)
        assertEquals(AudioQualityTier.HI_RES_FLAC, result.quality.tier)
        assertEquals("Tidal HiFi", result.quality.sourceName)
        assertTrue(resolver.isMirrorOnCooldown("https://mirror1.test"))
        assertFalse(resolver.isMirrorOnCooldown("https://mirror2.test"))

        // Segunda pista mientras mirror1 sigue en cooldown: no debe volver a llamarlo.
        calls.clear()
        val result2 = resolver.resolve(
            HiFiTrackRequest("vid2", "Get Lucky", "Daft Punk", 248)
        )
        assertNotNull(result2)
        assertTrue(calls.none { it.startsWith("https://mirror1.test") })

        // Al expirar el cooldown, mirror1 vuelve a estar habilitado.
        now += 61_000L
        assertFalse(resolver.isMirrorOnCooldown("https://mirror1.test"))
    }

    @Test
    fun rejectsFakeFlacAndFallsBackTransparentlyToYouTubeMusic() = runBlocking {
        val transport = object : HiFiHttpTransport {
            override suspend fun getText(url: String, headers: Map<String, String>): Pair<Int, String>? = when {
                url.startsWith("https://mirror1.test/search/") -> 200 to """
                    {"data":{"items":[{"id":7,"title":"Song X","artist":{"name":"Artist Y"},"duration":210}]}}
                """.trimIndent()
                url.startsWith("https://mirror1.test/track/") -> 200 to """
                    {"data":{"OriginalTrackUrl":"https://cdn.example.com/fake.flac"}}
                """.trimIndent()
                else -> null
            }

            override suspend fun probeBytes(
                url: String,
                maxBytes: Int,
                headers: Map<String, String>
            ): HiFiProbeResponse = HiFiProbeResponse(
                statusCode = 200,
                contentType = "audio/ogg",
                headerBytes = buildOggHeader()
            )
        }

        val resolver = HiFiAudioResolver(
            transport = transport,
            fallbackResolver = { _, _ -> "https://rr1---sn.googlevideo.com/videoplayback?itag=251&mime=audio%2Fwebm" },
            tidalMirrors = listOf("https://mirror1.test"),
            qobuzMirrors = emptyList(),
            enableArchiveOrg = false
        )

        val resolved = resolver.resolve(HiFiTrackRequest("yt123", "Song X", "Artist Y", 210))
        assertNotNull(resolved)
        assertTrue(resolved!!.isFallback)
        assertFalse(resolved.quality.isVerifiedLossless)
        assertEquals(AudioQualityTier.HIGH_OPUS_AAC, resolved.quality.tier)
        assertEquals("OPUS", resolved.quality.codec)
        assertEquals("YouTube Music", resolved.quality.sourceName)
    }

    @Test
    fun resolvesArchiveOrgFlacWhenCommercialMirrorsAreUnavailable() = runBlocking {
        val transport = object : HiFiHttpTransport {
            override suspend fun getText(url: String, headers: Map<String, String>): Pair<Int, String>? = when {
                url.startsWith("https://archive.org/advancedsearch.php") -> 200 to """
                    {"response":{"docs":[{"identifier":"live-set-99","title":"Moonlight Sonata","creator":"Beethoven"}]}}
                """.trimIndent()
                url.startsWith("https://archive.org/metadata/live-set-99") -> 200 to """
                    {"files":[{"name":"01_Moonlight_Sonata.flac","title":"Moonlight Sonata","artist":"Beethoven","length":"310","size":"35000000"}]}
                """.trimIndent()
                else -> null
            }

            override suspend fun probeBytes(
                url: String,
                maxBytes: Int,
                headers: Map<String, String>
            ): HiFiProbeResponse = HiFiProbeResponse(
                statusCode = 206,
                contentType = "audio/flac",
                headerBytes = buildValidFlacHeader(sampleRateHz = 44_100, channels = 2, bitDepth = 16, durationSec = 310)
            )
        }

        val resolver = HiFiAudioResolver(
            transport = transport,
            fallbackResolver = { _, _ -> "https://yt.example/audio?itag=251" },
            tidalMirrors = emptyList(),
            qobuzMirrors = emptyList(),
            enableArchiveOrg = true
        )

        val resolved = resolver.resolve(HiFiTrackRequest("arch1", "Moonlight Sonata", "Beethoven", 310))
        assertNotNull(resolved)
        assertFalse(resolved!!.isFallback)
        assertTrue(resolved.quality.isVerifiedLossless)
        assertEquals(AudioQualityTier.LOSSLESS_FLAC, resolved.quality.tier)
        assertEquals("Archive.org", resolved.quality.sourceName)
        assertEquals(44_100, resolved.quality.sampleRateHz)
        assertEquals(16, resolved.quality.bitDepth)
    }

    @Test
    fun customMirrorHasPriorityOneOverRemoteAndEmbeddedMirrors() = runBlocking {
        val calls = mutableListOf<String>()
        val transport = object : HiFiHttpTransport {
            override suspend fun getText(url: String, headers: Map<String, String>): Pair<Int, String>? {
                calls += url
                return when {
                    url == "https://instances.test/list.json" -> 200 to """{"api":["https://remote1.test"]}"""
                    url.startsWith("https://custom.hifi.test/search/") -> 200 to """
                        {"data":{"items":[{"id":99,"title":"Time","artist":{"name":"Pink Floyd"},"duration":413}]}}
                    """.trimIndent()
                    url.startsWith("https://custom.hifi.test/track/") -> 200 to """
                        {"data":{"bitDepth":24,"sampleRate":96000,"OriginalTrackUrl":"https://cdn.custom.test/time.flac"}}
                    """.trimIndent()
                    else -> null
                }
            }

            override suspend fun probeBytes(
                url: String,
                maxBytes: Int,
                headers: Map<String, String>
            ): HiFiProbeResponse = HiFiProbeResponse(
                statusCode = 206,
                contentType = "audio/flac",
                headerBytes = buildValidFlacHeader(sampleRateHz = 96_000, channels = 2, bitDepth = 24, durationSec = 413)
            )
        }

        var customUrl: String? = "  https://custom.hifi.test/  "
        val resolver = HiFiAudioResolver(
            transport = transport,
            fallbackResolver = { _, _ -> "https://yt.example/audio?itag=251" },
            tidalMirrors = listOf("https://embedded1.test"),
            qobuzMirrors = emptyList(),
            enableArchiveOrg = false,
            customMirrorUrlProvider = { customUrl },
            remoteInstanceListUrls = listOf("https://instances.test/list.json")
        )

        val effective = resolver.resolveEffectiveTidalMirrors()
        assertEquals(
            listOf("https://custom.hifi.test", "https://remote1.test", "https://embedded1.test"),
            effective
        )

        val resolved = resolver.resolve(HiFiTrackRequest("pf1", "Time", "Pink Floyd", 413))
        assertNotNull(resolved)
        assertFalse(resolved!!.isFallback)
        assertEquals("https://cdn.custom.test/time.flac", resolved.url)
        assertTrue(calls.any { it.startsWith("https://custom.hifi.test/search/") })
        assertTrue(calls.none { it.startsWith("https://remote1.test") })
        assertTrue(calls.none { it.startsWith("https://embedded1.test") })

        // URL inválida o vacía se ignora sin romper el orden de mirrors remotos/embebidos.
        customUrl = "ftp://not-http.test"
        assertEquals(
            listOf("https://remote1.test", "https://embedded1.test"),
            resolver.resolveEffectiveTidalMirrors()
        )
    }

    @Test
    fun parseRemoteInstanceListHandlesMonochromeObjectsArraysAndFiltersInvalidOrDown() {
        val monochromeJson = """
            {
              "api": ["https://eu.monochrome.test/", "https://us.monochrome.test", "not-a-url"],
              "streaming": ["https://us.monochrome.test/", "https://stream.monochrome.test"]
            }
        """.trimIndent()
        assertEquals(
            listOf("https://eu.monochrome.test", "https://us.monochrome.test", "https://stream.monochrome.test"),
            HiFiAudioResolver.parseRemoteInstanceList(monochromeJson)
        )

        val objectArrayJson = """
            [
              {"url": "https://healthy.test/", "status": "up"},
              {"url": "https://down.test", "status": "down"},
              {"api": "https://online.test", "online": true},
              {"api": "https://offline.test", "online": false},
              {"baseUrl": "https://unhealthy.test", "healthy": false}
            ]
        """.trimIndent()
        assertEquals(
            listOf("https://healthy.test", "https://online.test"),
            HiFiAudioResolver.parseRemoteInstanceList(objectArrayJson)
        )

        assertTrue(HiFiAudioResolver.parseRemoteInstanceList("<!doctype html><html>blocked</html>").isEmpty())
        assertTrue(HiFiAudioResolver.parseRemoteInstanceList("{malformed").isEmpty())
    }

    @Test
    fun remoteDiscoveryCachesWithTtlFallsBackWhenDownAndRefreshesOnDemand() = runBlocking {
        var now = 5_000_000L
        var listFetches = 0
        var failList = true

        val transport = object : HiFiHttpTransport {
            override suspend fun getText(url: String, headers: Map<String, String>): Pair<Int, String>? {
                if (url == "https://instances.test/list.json") {
                    listFetches++
                    return if (failList) null else 200 to """["https://fresh-remote.test"]"""
                }
                return null
            }

            override suspend fun probeBytes(
                url: String,
                maxBytes: Int,
                headers: Map<String, String>
            ): HiFiProbeResponse? = null
        }

        val resolver = HiFiAudioResolver(
            transport = transport,
            tidalMirrors = listOf("https://embedded.test"),
            qobuzMirrors = emptyList(),
            enableArchiveOrg = false,
            clockMs = { now },
            remoteInstanceListUrls = listOf("https://instances.test/list.json"),
            remoteDiscoveryTtlMs = 300_000L
        )

        // Si falla la descarga remota, devuelve los mirrors embebidos sin bloquear.
        assertEquals(listOf("https://embedded.test"), resolver.resolveEffectiveTidalMirrors())
        assertEquals(1, listFetches)

        // Cooldown activo sobre embedded.test y actualización forzada con refreshMirrors().
        resolver.markMirrorFailed("https://embedded.test")
        assertTrue(resolver.isMirrorOnCooldown("https://embedded.test"))

        failList = false
        val refreshed = resolver.refreshMirrors(forceRemoteFetch = true)
        assertFalse(resolver.isMirrorOnCooldown("https://embedded.test"))
        assertEquals(listOf("https://fresh-remote.test", "https://embedded.test"), refreshed)
        assertEquals(2, listFetches)

        // Dentro del TTL, usa caché y no vuelve a descargar la lista remota.
        now += 60_000L
        assertEquals(listOf("https://fresh-remote.test", "https://embedded.test"), resolver.resolveEffectiveTidalMirrors())
        assertEquals(2, listFetches)

        // Al vencer el TTL, vuelve a consultar.
        now += 300_000L
        resolver.resolveEffectiveTidalMirrors()
        assertEquals(3, listFetches)
    }

    @Test
    fun probeMirrorVerifiesHttp200JsonRejectsHtmlAnd429AndMeasuresLatency() = runBlocking {
        var now = 10_000L
        val transport = object : HiFiHttpTransport {
            override suspend fun getText(url: String, headers: Map<String, String>): Pair<Int, String>? {
                now += 180L
                return when {
                    url.startsWith("https://good.test/") -> 200 to """{"data":{"items":[]}}"""
                    url.startsWith("https://html.test/") -> 200 to "<!doctype html><html><body>Just a moment...</body></html>"
                    url.startsWith("https://rate.test/") -> 429 to """{"error":"Too Many Requests"}"""
                    url.startsWith("https://err503.test/") -> 503 to """{"error":"unavailable"}"""
                    else -> null
                }
            }

            override suspend fun probeBytes(
                url: String,
                maxBytes: Int,
                headers: Map<String, String>
            ): HiFiProbeResponse? = null
        }

        val resolver = HiFiAudioResolver(
            transport = transport,
            clockMs = { now },
            enableRemoteDiscovery = false
        )

        val ok = resolver.probeMirror("https://good.test/")
        assertTrue(ok.available)
        assertEquals("https://good.test", ok.url)
        assertEquals(200, ok.statusCode)
        assertEquals(180L, ok.latencyMs)

        val htmlBlocked = resolver.probeMirror("https://html.test")
        assertFalse(htmlBlocked.available)
        assertEquals(200, htmlBlocked.statusCode)
        assertEquals(180L, htmlBlocked.latencyMs)

        val rateLimited = resolver.probeMirror("https://rate.test")
        assertFalse(rateLimited.available)
        assertEquals(429, rateLimited.statusCode)

        val serverError = resolver.probeMirror("https://err503.test")
        assertFalse(serverError.available)
        assertEquals(503, serverError.statusCode)

        val offline = resolver.probeMirror("https://offline.test")
        assertFalse(offline.available)
        assertNull(offline.statusCode)

        val invalid = resolver.probeMirror("not-a-valid-url")
        assertFalse(invalid.available)
        assertNull(invalid.statusCode)
        assertEquals(0L, invalid.latencyMs)
    }
}
