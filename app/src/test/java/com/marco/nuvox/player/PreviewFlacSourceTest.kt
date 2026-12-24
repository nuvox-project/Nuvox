package com.marco.nuvox.player

import java.nio.ByteBuffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PreviewFlacSourceTest {
    @Test
    fun distinguishesEditionsAndDurations() {
        assertTrue(PreviewFlacSource.matches("Canción", "Artista", 180, " canción ", "ARTISTA", 179))
        assertFalse(PreviewFlacSource.matches("Canción", "Artista", 180, "Canción (live)", "Artista", 180))
        assertFalse(PreviewFlacSource.matches("Canción", "Artista", 180, "Canción", "Otro artista", 180))
        assertFalse(PreviewFlacSource.matches("Canción", "Artista", 180, "Canción", "Artista", 30))
    }

    @Test
    fun readsLosslessDurationFromStreaminfo() {
        val header = ByteArray(42)
        "fLaC".toByteArray().copyInto(header)
        header[7] = 34
        ByteBuffer.wrap(header).putLong(18, (44100L shl 44) or (44100L * 180))
        assertEquals(180.0, PreviewFlacSource.flacDuration(header)!!, 0.0)
        header[0] = 'O'.code.toByte()
        assertNull(PreviewFlacSource.flacDuration(header))
        assertNull(PreviewFlacSource.flacDuration(byteArrayOf()))
    }
}
