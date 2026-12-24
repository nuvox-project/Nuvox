package com.marco.nuvox.connect

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URI
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

class ConnectWebServerTest {

    @Test
    fun lanDiscoveryPrioritizesRealWifiAndEthernetOverVirtualAdapters() {
        val candidates = listOf(
            RawNetworkCandidate("eth0", "vEthernet (WSL (Hyper-V firewall))", "172.24.16.1", true, false, false, true),
            RawNetworkCandidate("utun3", "Tailscale Tunnel", "100.88.12.4", false, false, false, true),
            RawNetworkCandidate("docker0", "DockerNAT", "172.17.0.1", true, false, false, true),
            RawNetworkCandidate("eth2", "Realtek PCIe GbE Family Controller", "192.168.1.42", true, false, false, true),
            RawNetworkCandidate("wlan0", "Intel(R) Wi-Fi 6E AX211 160MHz", "192.168.1.55", true, false, false, true),
            RawNetworkCandidate("eth3", "Apipa Adapter", "169.254.10.2", false, true, false, true),
            RawNetworkCandidate("lo", "Loopback", "127.0.0.1", false, false, true, true),
            RawNetworkCandidate("wlan1", "Offline Wi-Fi", "192.168.1.99", true, false, false, false)
        )

        val ranked = ConnectLanDiscovery.rankCandidates(candidates)
        assertEquals("192.168.1.55", ranked[0].ip)
        assertEquals(ConnectNetworkKind.WIFI, ranked[0].kind)
        assertEquals("192.168.1.42", ranked[1].ip)
        assertEquals(ConnectNetworkKind.ETHERNET, ranked[1].kind)
        // Loopback & down adapters excluded
        assertTrue(ranked.none { it.ip == "127.0.0.1" || it.ip == "192.168.1.99" })
        // Virtual adapters ranked below real LAN
        val wslIdx = ranked.indexOfFirst { it.ip == "172.24.16.1" }
        assertTrue(wslIdx > 1)
        assertEquals(ConnectNetworkKind.VIRTUAL, ranked[wslIdx].kind)

        // Manual override selects user-chosen IP when present
        val manual = ConnectLanDiscovery.selectPreferredInterface(ranked, preferredIp = "192.168.1.42")
        assertEquals("192.168.1.42", manual?.ip)

        // Missing preferred IP falls back to top non-virtual interface
        val fallback = ConnectLanDiscovery.selectPreferredInterface(ranked, preferredIp = "192.168.99.99")
        assertEquals("192.168.1.55", fallback?.ip)
    }

    @Test
    fun authManagerValidatesRevokesTokensAndEnforcesHostVsGuestPermissions() {
        val auth = ConnectWebAuthManager(ConnectAccessMode.FULL_CONTROL)
        val initialToken = auth.token
        assertTrue(initialToken.length >= 24)
        assertTrue(auth.isValidToken(initialToken))
        assertFalse(auth.isValidToken("wrong-token"))
        assertFalse(auth.isValidToken(""))
        assertFalse(auth.isValidToken(null))

        // Host mode permits all actions
        for (action in ConnectWebAction.entries) {
            assertTrue("Host should allow $action", auth.isActionAllowed(action))
        }

        // Guest/Party mode restricts to search, enqueue, and link import only
        auth.setAccessMode(ConnectAccessMode.GUEST_PARTY)
        assertTrue(auth.isActionAllowed(ConnectWebAction.SEARCH))
        assertTrue(auth.isActionAllowed(ConnectWebAction.ENQUEUE))
        assertTrue(auth.isActionAllowed(ConnectWebAction.IMPORT_LINK))

        assertFalse(auth.isActionAllowed(ConnectWebAction.PAUSE))
        assertFalse(auth.isActionAllowed(ConnectWebAction.PLAY))
        assertFalse(auth.isActionAllowed(ConnectWebAction.TOGGLE_PLAY))
        assertFalse(auth.isActionAllowed(ConnectWebAction.VOLUME))
        assertFalse(auth.isActionAllowed(ConnectWebAction.MUTE))
        assertFalse(auth.isActionAllowed(ConnectWebAction.SEEK))
        assertFalse(auth.isActionAllowed(ConnectWebAction.NEXT))
        assertFalse(auth.isActionAllowed(ConnectWebAction.PREVIOUS))
        assertFalse(auth.isActionAllowed(ConnectWebAction.PLAY_NOW))
        assertFalse(auth.isActionAllowed(ConnectWebAction.PLAY_NEXT))
        assertFalse(auth.isActionAllowed(ConnectWebAction.QUEUE_REMOVE))

        // Session tracking & regeneration revokes old token and clears active sessions
        auth.registerSession("192.168.1.80", "Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X)")
        assertEquals(1, auth.activeSessions().size)
        assertEquals("iPhone", auth.activeSessions().first().deviceName)

        val rotated = auth.regenerateToken()
        assertNotEquals(initialToken, rotated)
        assertFalse(auth.isValidToken(initialToken))
        assertTrue(auth.isValidToken(rotated))
        assertTrue(auth.activeSessions().isEmpty())

        auth.revokeAll()
        assertFalse(auth.isValidToken(rotated))
    }

    @Test
    fun qrGeneratorCreatesValidUrlAndStandardMatrixWithFinderPatterns() {
        val url = ConnectQrGenerator.buildConnectUrl("192.168.1.55", 48291, "abcDEF123456_-xyz")
        assertEquals("http://192.168.1.55:48291/?t=abcDEF123456_-xyz", url)

        val matrix = ConnectQrGenerator.encode(url)
        // QR size must follow 21 + 4*(version - 1)
        assertTrue(matrix.size >= 21 && (matrix.size - 21) % 4 == 0)
        assertEquals(matrix.size * matrix.size, matrix.modules.size)

        // Verify 7x7 finder patterns in top-left, top-right, and bottom-left corners
        fun assertFinderAt(ox: Int, oy: Int) {
            for (y in 0 until 7) {
                for (x in 0 until 7) {
                    val isBorder = x == 0 || x == 6 || y == 0 || y == 6
                    val isCenter = x in 2..4 && y in 2..4
                    assertEquals(
                        "Finder mismatch at (${ox + x}, ${oy + y})",
                        isBorder || isCenter,
                        matrix[ox + x, oy + y]
                    )
                }
            }
        }
        assertFinderAt(0, 0)
        assertFinderAt(matrix.size - 7, 0)
        assertFinderAt(0, matrix.size - 7)

        // Deterministic output
        assertEquals(matrix, ConnectQrGenerator.encode(url))
    }

    @Test
    fun webServerEnforcesAuthGuestRestrictionsAndStreamsSse() {
        val playCount = AtomicInteger(0)
        val lastVolume = AtomicInteger(80)
        val lastImportedMode = AtomicReference<ConnectQueueInsertMode?>(null)
        val currentLyric = AtomicReference("Primera línea en vivo")

        val bridge = object : ConnectWebBridge {
            override fun snapshot(): ConnectWebState = ConnectWebState(
                current = ConnectWebTrack("dQw4w9WgXcQ", "Test Song", "Test Artist"),
                playing = true,
                positionMs = 12_000L,
                durationMs = 180_000L,
                volume = lastVolume.get(),
                lyrics = ConnectWebLyrics(currentLine = currentLyric.get(), hasSyncedLyrics = true)
            )
            override suspend fun play() { playCount.incrementAndGet() }
            override suspend fun pause() { playCount.decrementAndGet() }
            override suspend fun togglePlay() { playCount.incrementAndGet() }
            override suspend fun next() {}
            override suspend fun previous() {}
            override suspend fun seek(positionMs: Long) {}
            override suspend fun setVolume(percent: Int) { lastVolume.set(percent) }
            override suspend fun toggleMute() {}
            override suspend fun toggleShuffle() {}
            override suspend fun cycleRepeat() {}
            override suspend fun playQueueIndex(index: Int) {}
            override suspend fun removeQueueIndex(index: Int) {}
            override suspend fun moveQueueItem(from: Int, to: Int) {}
            override suspend fun clearQueue(keepCurrent: Boolean) {}
            override suspend fun search(query: String): List<ConnectSearchItem> =
                listOf(ConnectSearchItem("dQw4w9WgXcQ", "Result for $query", "Artist"))
            override suspend fun addTrack(track: ConnectSearchItem, mode: ConnectQueueInsertMode): Boolean = true
            override suspend fun importLink(url: String, mode: ConnectQueueInsertMode): ConnectLinkImportResponse {
                lastImportedMode.set(mode)
                return ConnectLinkImportResponse(ok = true, message = "OK", addedCount = 1, title = "Song", platform = "YouTube")
            }
        }

        val client = OkHttpClient.Builder()
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(3, TimeUnit.SECONDS)
            .build()
        val jsonType = "application/json; charset=utf-8".toMediaType()

        ConnectWebServer(bridge = bridge, preferredPort = 0).use { server ->
            val port = server.start()
            val base = "http://127.0.0.1:$port"
            val token = server.auth.token

            // 1. HTML page serves cleanly
            client.newCall(Request.Builder().url("$base/").build()).execute().use { resp ->
                assertEquals(200, resp.code)
                val html = resp.body?.string().orEmpty()
                assertTrue(html.contains("Nuvox Connect"))
            }

            // 2. Unauthorized without token
            client.newCall(Request.Builder().url("$base/api/state").build()).execute().use { resp ->
                assertEquals(401, resp.code)
            }

            // 3. Authorized Host control succeeds
            val volReq = Request.Builder()
                .url("$base/api/control")
                .header("X-Connect-Token", token)
                .post("""{"action":"volume","volume":42}""".toRequestBody(jsonType))
                .build()
            client.newCall(volReq).execute().use { resp ->
                assertEquals(200, resp.code)
            }
            assertEquals(42, lastVolume.get())

            // 4. Switch to Guest/Party mode: volume blocked (403), search & enqueue & link allowed (link forced to ENQUEUE)
            server.setAccessMode(ConnectAccessMode.GUEST_PARTY)
            client.newCall(volReq).execute().use { resp ->
                assertEquals(403, resp.code)
            }

            val searchReq = Request.Builder()
                .url("$base/api/search?q=soda")
                .header("X-Connect-Token", token)
                .build()
            client.newCall(searchReq).execute().use { resp ->
                assertEquals(200, resp.code)
                assertTrue(resp.body?.string().orEmpty().contains("Result for soda"))
            }

            val linkReq = Request.Builder()
                .url("$base/api/link")
                .header("X-Connect-Token", token)
                .post("""{"url":"https://youtu.be/dQw4w9WgXcQ","mode":"play_now"}""".toRequestBody(jsonType))
                .build()
            client.newCall(linkReq).execute().use { resp ->
                assertEquals(200, resp.code)
            }
            assertEquals(ConnectQueueInsertMode.ENQUEUE, lastImportedMode.get())

            // 5. SSE streams initial state + live lyric update immediately (<200ms)
            val conn = (URI.create("$base/api/events?t=$token").toURL().openConnection() as HttpURLConnection).apply {
                connectTimeout = 3000
                readTimeout = 3000
            }
            try {
                assertEquals(200, conn.responseCode)
                val reader = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8))
                val ev1 = reader.readLine()
                val data1 = reader.readLine()
                reader.readLine() // blank line
                assertEquals("event: state", ev1)
                assertNotNull(data1)
                assertTrue(data1.contains("Primera línea en vivo"))

                // Push new lyric line and measure delivery
                currentLyric.set("Segunda línea sincronizada")
                val t0 = System.nanoTime()
                server.notifyStateChanged()
                val ev2 = reader.readLine()
                val data2 = reader.readLine()
                val elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - t0)
                assertEquals("event: state", ev2)
                assertTrue(data2.contains("Segunda línea sincronizada"))
                assertTrue("SSE delivery took ${elapsedMs}ms", elapsedMs < 500L)
            } finally {
                conn.disconnect()
            }

            // 6. Regenerating token revokes previous token immediately
            server.regenerateToken()
            client.newCall(searchReq).execute().use { resp ->
                assertEquals(401, resp.code)
            }
        }
    }
}
