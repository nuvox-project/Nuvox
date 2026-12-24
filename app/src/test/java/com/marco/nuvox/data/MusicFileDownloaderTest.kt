package com.marco.nuvox.data

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MusicFileDownloaderTest {
    @get:Rule val folder = TemporaryFolder()
    private val song = byteArrayOf(1, 2, 3, 4, 5)

    private fun response(req: Request, code: Int, bytes: ByteArray, range: String? = null): Response =
        Response.Builder().request(req).protocol(Protocol.HTTP_1_1).code(code).message("test")
            .apply { if (range != null) header("Content-Range", range) }
            .body(bytes.toResponseBody()).build()

    private fun download(answer: (Request) -> Response): Pair<Boolean, ByteArray> {
        val client = OkHttpClient.Builder().addInterceptor { answer(it.request()) }.build()
        val file = folder.newFile()
        val done = runBlocking { MusicFileDownloader(client).descargar("https://example.test/audio", file) }
        return done to file.readBytes()
    }

    @Test fun serverIgnoresInitialRange() {
        val (ok, bytes) = download {
            assertEquals("bytes=0-0", it.header("Range"))
            response(it, 200, song)
        }
        assertTrue(ok)
        assertArrayEquals(song, bytes)
    }

    @Test fun validatesFragmentsAndFallsBackToWholeFile() {
        for (mode in listOf("valid", "wrong range", "short", "long", "whole")) {
            var fallback = false
            val (ok, bytes) = download {
                when (it.header("Range")) {
                    "bytes=0-0" -> response(it, 206, song.copyOf(1), "bytes 0-0/5")
                    null -> {
                        fallback = true
                        response(it, 200, song)
                    }
                    else -> when (mode) {
                        "wrong range" -> response(it, 206, song, "bytes 1-5/6")
                        "short" -> response(it, 206, song.copyOf(3), "bytes 0-4/5")
                        "long" -> response(it, 206, song.copyOf(6), "bytes 0-4/5")
                        "whole" -> response(it, 200, song)
                        else -> response(it, 206, song, "bytes 0-4/5")
                    }
                }
            }
            assertTrue(mode, ok)
            assertEquals(mode, mode != "valid", fallback)
            assertArrayEquals(mode, song, bytes)
        }
    }

    @Test fun rejectsPartialFallback() {
        val (ok, _) = download { response(it, 206, song.copyOf(1), "bytes 2-2/5") }
        assertFalse(ok)
    }

    @Test fun downloadedContainerMatchesRealPayloadAndRejectsInvalidResponse() {
        val m4aPayload = byteArrayOf(
            0x00, 0x00, 0x00, 0x14,
            'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte(),
            'M'.code.toByte(), '4'.code.toByte(), 'A'.code.toByte(), ' '.code.toByte(),
            0x00, 0x00, 0x00, 0x00,
            'm'.code.toByte(), 'p'.code.toByte(), '4'.code.toByte(), '2'.code.toByte()
        )
        val webmPayload = byteArrayOf(
            0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte(),
            0x9F.toByte(), 0x42, 0x86.toByte(), 0x81.toByte(),
            0x01, 0x42, 0xF7.toByte(), 0x81.toByte(),
            0x01, 0x42, 0xF2.toByte(), 0x81.toByte(),
            0x04, 0x42, 0xF3.toByte(), 0x81.toByte()
        )
        val invalidHtmlPayload = "<html><body>403 Forbidden</body></html>".toByteArray()

        val (okM4a, m4aBytes) = download { response(it, 200, m4aPayload) }
        assertTrue(okM4a)
        assertEquals(AudioContainerFormat.M4A, AudioContainerInspector.detect(m4aBytes))

        val (okWebm, webmBytes) = download { response(it, 200, webmPayload) }
        assertTrue(okWebm)
        assertEquals(AudioContainerFormat.WEBM, AudioContainerInspector.detect(webmBytes))

        val (okHtml, htmlBytes) = download { response(it, 200, invalidHtmlPayload) }
        assertTrue(okHtml)
        assertNull(AudioContainerInspector.detect(htmlBytes))
    }
}
