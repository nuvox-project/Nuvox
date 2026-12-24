package com.marco.nuvox.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AudioContainerInspectorTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun detectsIsoMp4M4aContainer() {
        val m4aHeader = byteArrayOf(
            0x00, 0x00, 0x00, 0x18,
            'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte(),
            'M'.code.toByte(), '4'.code.toByte(), 'A'.code.toByte(), ' '.code.toByte(),
            0x00, 0x00, 0x00, 0x00,
            'i'.code.toByte(), 's'.code.toByte(), 'o'.code.toByte(), 'm'.code.toByte()
        )
        val file = folder.newFile("sample.part").apply { writeBytes(m4aHeader) }
        val detected = AudioContainerInspector.detect(file)
        assertEquals(AudioContainerFormat.M4A, detected)
        assertEquals("m4a", detected?.extension)
        assertEquals("audio/mp4", detected?.mimeType)
    }

    @Test
    fun detectsWebmEbmlContainer() {
        val webmHeader = byteArrayOf(
            0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte(),
            0x9F.toByte(), 0x42, 0x86.toByte(), 0x81.toByte(),
            0x01, 0x42, 0xF7.toByte(), 0x81.toByte(),
            0x01, 0x42, 0xF2.toByte(), 0x81.toByte(),
            0x04, 0x42, 0xF3.toByte(), 0x81.toByte()
        )
        val file = folder.newFile("sample-webm.part").apply { writeBytes(webmHeader) }
        val detected = AudioContainerInspector.detect(file)
        assertEquals(AudioContainerFormat.WEBM, detected)
        assertEquals("webm", detected?.extension)
        assertEquals("audio/webm", detected?.mimeType)
    }

    @Test
    fun detectsOggAndMp3Containers() {
        val oggHeader = "OggS\u0000\u0002\u0000\u0000\u0000\u0000\u0000\u0000\u0000\u0000OpusHead".toByteArray(Charsets.ISO_8859_1)
        assertEquals(AudioContainerFormat.OGG, AudioContainerInspector.detect(oggHeader))

        val mp3Header = "ID3\u0004\u0000\u0000\u0000\u0000\u0000\u0010TIT2\u0000\u0000\u0000\u0004Test".toByteArray(Charsets.ISO_8859_1)
        assertEquals(AudioContainerFormat.MP3, AudioContainerInspector.detect(mp3Header))
    }

    @Test
    fun rejectsHtmlManifestsAndTruncatedFiles() {
        val html = "<!DOCTYPE html><html><body>Error 403 Forbidden</body></html>".toByteArray()
        val hls = "#EXTM3U\n#EXT-X-VERSION:3\nhttps://example.test/seg0.ts".toByteArray()
        val truncated = byteArrayOf(0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte())

        val htmlFile = folder.newFile("error.part").apply { writeBytes(html) }
        val hlsFile = folder.newFile("live.part").apply { writeBytes(hls) }
        val shortFile = folder.newFile("short.part").apply { writeBytes(truncated) }

        assertNull(AudioContainerInspector.detect(htmlFile))
        assertNull(AudioContainerInspector.detect(hlsFile))
        assertNull(AudioContainerInspector.detect(shortFile))
    }
}
