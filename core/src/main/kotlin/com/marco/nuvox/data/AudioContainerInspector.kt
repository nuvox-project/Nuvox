package com.marco.nuvox.data

import java.io.File
import java.io.FileInputStream

enum class AudioContainerFormat(val extension: String, val mimeType: String) {
    M4A(extension = "m4a", mimeType = "audio/mp4"),
    WEBM(extension = "webm", mimeType = "audio/webm"),
    OGG(extension = "ogg", mimeType = "audio/ogg"),
    MP3(extension = "mp3", mimeType = "audio/mpeg"),
    AAC(extension = "aac", mimeType = "audio/aac"),
    FLAC(extension = "flac", mimeType = "audio/flac"),
    WAV(extension = "wav", mimeType = "audio/wav")
}

/**
 * Inspecciona los primeros bytes reales (magic bytes) de un archivo de audio descargado
 * para garantizar que la extensión en disco y el MIME publicado en MediaStore coincidan
 * con el contenedor real, y rechazar respuestas HTML, manifiestos HLS/DASH o archivos truncados.
 */
object AudioContainerInspector {
    private const val MIN_VALID_BYTES = 16
    private const val HEADER_PROBE_BYTES = 32

    fun detect(file: File): AudioContainerFormat? {
        if (!file.isFile || file.length() < MIN_VALID_BYTES) return null
        val header = ByteArray(HEADER_PROBE_BYTES)
        val read = try {
            FileInputStream(file).use { input ->
                var total = 0
                while (total < header.size) {
                    val count = input.read(header, total, header.size - total)
                    if (count <= 0) break
                    total += count
                }
                total
            }
        } catch (_: Exception) {
            return null
        }
        if (read < MIN_VALID_BYTES) return null
        return detect(header, read)
    }

    fun detect(bytes: ByteArray, length: Int = bytes.size): AudioContainerFormat? {
        val available = minOf(length, bytes.size)
        if (available < MIN_VALID_BYTES) return null

        // ISO Base Media File Format (MP4 / M4A / 3GP): caja inicial con "ftyp" en bytes 4..7
        if (bytes[4] == 'f'.code.toByte() &&
            bytes[5] == 't'.code.toByte() &&
            bytes[6] == 'y'.code.toByte() &&
            bytes[7] == 'p'.code.toByte()
        ) {
            val boxSize = ((bytes[0].toInt() and 0xFF) shl 24) or
                ((bytes[1].toInt() and 0xFF) shl 16) or
                ((bytes[2].toInt() and 0xFF) shl 8) or
                (bytes[3].toInt() and 0xFF)
            if (boxSize == 1 || boxSize >= 8) {
                return AudioContainerFormat.M4A
            }
        }

        // EBML (WebM / Matroska): 1A 45 DF A3
        if ((bytes[0].toInt() and 0xFF) == 0x1A &&
            (bytes[1].toInt() and 0xFF) == 0x45 &&
            (bytes[2].toInt() and 0xFF) == 0xDF &&
            (bytes[3].toInt() and 0xFF) == 0xA3
        ) {
            return AudioContainerFormat.WEBM
        }

        // Ogg (Opus / Vorbis): "OggS"
        if (bytes[0] == 'O'.code.toByte() &&
            bytes[1] == 'g'.code.toByte() &&
            bytes[2] == 'g'.code.toByte() &&
            bytes[3] == 'S'.code.toByte()
        ) {
            return AudioContainerFormat.OGG
        }

        // FLAC: "fLaC"
        if (bytes[0] == 'f'.code.toByte() &&
            bytes[1] == 'L'.code.toByte() &&
            bytes[2] == 'a'.code.toByte() &&
            bytes[3] == 'C'.code.toByte()
        ) {
            return AudioContainerFormat.FLAC
        }

        // WAV (RIFF....WAVE)
        if (bytes[0] == 'R'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() &&
            bytes[9] == 'A'.code.toByte() &&
            bytes[10] == 'V'.code.toByte() &&
            bytes[11] == 'E'.code.toByte()
        ) {
            return AudioContainerFormat.WAV
        }

        // MP3 con cabecera ID3v2: "ID3" + versión mayor/menor < 0xFF
        if (bytes[0] == 'I'.code.toByte() &&
            bytes[1] == 'D'.code.toByte() &&
            bytes[2] == '3'.code.toByte() &&
            (bytes[3].toInt() and 0xFF) < 0xFF &&
            (bytes[4].toInt() and 0xFF) < 0xFF
        ) {
            return AudioContainerFormat.MP3
        }

        val b0 = bytes[0].toInt() and 0xFF
        val b1 = bytes[1].toInt() and 0xFF
        val b2 = bytes[2].toInt() and 0xFF

        // AAC ADTS: syncword 0xFFF (12 bits) y layer == 00
        if (b0 == 0xFF && (b1 and 0xF6) == 0xF0) {
            val sampleRateIndex = (b2 shr 2) and 0x0F
            if (sampleRateIndex < 13) {
                return AudioContainerFormat.AAC
            }
        }

        // MP3 sin ID3 (frame sync MPEG Audio válido)
        if (b0 == 0xFF && (b1 and 0xE0) == 0xE0) {
            val versionBits = (b1 shr 3) and 0x03
            val layerBits = (b1 shr 1) and 0x03
            val bitrateIndex = (b2 shr 4) and 0x0F
            val sampleRateIndex = (b2 shr 2) and 0x03
            if (versionBits != 1 && layerBits != 0 && bitrateIndex in 1..14 && sampleRateIndex != 3) {
                return AudioContainerFormat.MP3
            }
        }

        return null
    }
}
