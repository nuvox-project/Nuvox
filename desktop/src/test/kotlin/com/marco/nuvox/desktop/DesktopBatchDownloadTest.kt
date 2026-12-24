package com.marco.nuvox.desktop

import com.marco.nuvox.data.AudioContainerFormat
import com.marco.nuvox.data.DownloadedSong
import com.marco.nuvox.data.ImportTrack
import com.marco.nuvox.data.MediaPlatform
import com.marco.nuvox.data.SearchResult
import com.marco.nuvox.player.AudioQuality
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicInteger

class DesktopBatchDownloadTest {

    @Test
    fun respectsConcurrencyLimitAndResolvesLazilyAndRetriesFailed() = runBlocking {
        val activeNow = AtomicInteger(0)
        val maxObserved = AtomicInteger(0)
        val resolveCalls = AtomicInteger(0)
        var failSelectedTracks = true
        val failingKeys = setOf("sp-2", "sp-4")
        val saved = mutableListOf<DownloadedSong>()
        val tempDir = Files.createTempDirectory("nuvox-batch-test").toFile()

        try {
            val coordinator = BatchDownloadCoordinator(
                scope = this,
                maxConcurrency = 2,
                resolveExternalTrack = { track ->
                    resolveCalls.incrementAndGet()
                    SearchResult("yt-${track.key}", track.title, track.artist, 200, "", "", "3:20", "")
                },
                resolveAudioUrl = { videoId, _ -> "https://cdn.example.com/$videoId.m4a" },
                reportRejectedUrl = {},
                downloadFile = { _, targetDir, stem ->
                    val current = activeNow.incrementAndGet()
                    maxObserved.accumulateAndGet(current, Math::max)
                    try {
                        delay(40)
                        if (failSelectedTracks && stem in failingKeys) {
                            throw IOException("Simulated 403")
                        }
                        targetDir.mkdirs()
                        val file = File(targetDir, "$stem.m4a")
                        file.writeBytes(ByteArray(32))
                        file to AudioContainerFormat.M4A
                    } finally {
                        activeNow.decrementAndGet()
                    }
                }
            )

            val tracks = (1..6).map { idx ->
                ImportTrack(
                    key = "sp-$idx",
                    title = "sp-$idx",
                    artist = "",
                    platform = MediaPlatform.SPOTIFY,
                    available = true
                )
            }

            // Antes de iniciar el lote, ninguna pista externa fue resuelta (resolución perezosa).
            assertEquals(0, resolveCalls.get())

            coordinator.startBatch(
                title = "Mi: Lista*Prueba?",
                playlistId = "pl-1",
                playlistThumbnail = null,
                tracks = tracks,
                baseFolder = tempDir,
                saveInSubfolder = true,
                quality = AudioQuality.HIGH,
                onTrackDownloaded = { synchronized(saved) { saved.add(it) } }
            )

            // Esperar finalización del primer lote
            while (coordinator.state.value.isRunning) {
                delay(20)
            }

            val afterFirst = coordinator.state.value
            assertFalse(afterFirst.isRunning)
            assertTrue("Concurrencia máxima observada (${maxObserved.get()}) excedió el límite 2", maxObserved.get() <= 2)
            assertEquals(4, afterFirst.completedCount)
            assertEquals(2, afterFirst.failedItems.size)
            assertEquals("Lote finalizado: 4 de 6 · 2 con error", afterFirst.summaryText())
            assertTrue(File(tempDir, "Mi Lista Prueba").isDirectory)

            // Reintentar solo las fallidas
            failSelectedTracks = false
            coordinator.retryFailed()
            while (coordinator.state.value.isRunning) {
                delay(20)
            }

            val afterRetry = coordinator.state.value
            assertEquals(2, afterRetry.totalCount)
            assertEquals(2, afterRetry.completedCount)
            assertTrue(afterRetry.failedItems.isEmpty())
            assertEquals(6, saved.size)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun downloadAudioWithVerificationChecksMagicBytes() = runBlocking {
        val tempDir = Files.createTempDirectory("nuvox-magic-test").toFile()
        try {
            val flacBytes = ByteArray(64).apply {
                "fLaC".toByteArray().copyInto(this, 0)
            }
            val goodClient = OkHttpClient.Builder().addInterceptor { chain ->
                val req = chain.request()
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(flacBytes.toResponseBody())
                    .build()
            }.build()

            val (savedFile, format) = downloadAudioWithVerification(
                client = goodClient,
                url = "https://archive.org/download/test/track.flac",
                targetDir = tempDir,
                fileStem = "01 - Track"
            )
            assertEquals(AudioContainerFormat.FLAC, format)
            assertTrue(savedFile.name.endsWith(".flac"))
            assertTrue(savedFile.isFile)

            val htmlClient = OkHttpClient.Builder().addInterceptor { chain ->
                val req = chain.request()
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body("<html><body>Error 403</body></html>".toResponseBody())
                    .build()
            }.build()

            assertThrows(IOException::class.java) {
                runBlocking {
                    downloadAudioWithVerification(
                        client = htmlClient,
                        url = "https://archive.org/download/test/broken.flac",
                        targetDir = tempDir,
                        fileStem = "02 - Broken"
                    )
                }
            }
            Unit
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun sanitizesWindowsSubfolderNames() {
        assertEquals("Rock Nacional 90s", sanitizeDownloadSubfolderName("  Rock:Nacional/90s?*..  "))
        assertEquals("Playlist", sanitizeDownloadSubfolderName("   ...   "))
    }
}
