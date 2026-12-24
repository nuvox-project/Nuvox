package com.marco.nuvox.player

import java.util.Locale

enum class AudioQualityTier {
    HI_RES_FLAC,
    LOSSLESS_FLAC,
    HIGH_OPUS_AAC,
    STANDARD
}

data class FlacStreamHeaderInfo(
    val sampleRateHz: Int,
    val channels: Int,
    val bitDepth: Int,
    val totalSamples: Long,
    val durationSec: Double?
)

/**
 * Modelo honesto de la calidad real de un stream de audio en reproducción.
 * Nunca reporta LOSSLESS_FLAC ni HI_RES_FLAC si [isVerifiedLossless] es false
 * o si el códec real no es FLAC.
 */
data class AudioQualityInfo(
    val tier: AudioQualityTier,
    val codec: String,
    val sampleRateHz: Int? = null,
    val bitDepth: Int? = null,
    val bitrateKbps: Int? = null,
    val channels: Int? = null,
    val sourceName: String,
    val isVerifiedLossless: Boolean = false
) {
    fun badgeLabel(): String = when (tier) {
        AudioQualityTier.HI_RES_FLAC -> "Hi-Res Lossless"
        AudioQualityTier.LOSSLESS_FLAC -> "Lossless"
        AudioQualityTier.HIGH_OPUS_AAC -> "Alta calidad"
        AudioQualityTier.STANDARD -> "Estándar"
    }

    /**
     * Línea técnica compacta y honesta, por ejemplo:
     * `FLAC · 24-bit · 48.0 kHz · 1451 kbps · Stereo`
     * o `OPUS · 48.0 kHz · 160 kbps · Stereo`.
     */
    fun formatTechnicalSummary(): String {
        val parts = buildList {
            val cleanCodec = codec.trim().uppercase(Locale.ROOT)
            if (cleanCodec.isNotEmpty()) add(cleanCodec)
            if (isVerifiedLossless && bitDepth != null && bitDepth > 0) {
                add("${bitDepth}-bit")
            }
            if (sampleRateHz != null && sampleRateHz > 0) {
                val khz = sampleRateHz / 1000.0
                add(String.format(Locale.US, "%.1f kHz", khz))
            }
            if (bitrateKbps != null && bitrateKbps > 0) {
                add("$bitrateKbps kbps")
            }
            channelLabel(channels)?.let { add(it) }
        }
        return parts.joinToString(" · ")
    }

    companion object {
        fun channelLabel(channels: Int?): String? = when (channels) {
            null -> null
            1 -> "Mono"
            2 -> "Stereo"
            6 -> "5.1"
            8 -> "7.1"
            else -> if (channels > 0) "${channels}ch" else null
        }

        fun normalizeCodecName(raw: String?): String {
            val clean = raw?.trim()?.lowercase(Locale.ROOT).orEmpty()
            return when {
                clean.isEmpty() -> "AUDIO"
                clean.contains("flac") -> "FLAC"
                clean.contains("opus") -> "OPUS"
                clean.contains("aac") || clean.contains("mp4a") || clean == "m4a" -> "AAC"
                clean.contains("vorbis") -> "VORBIS"
                clean.contains("mp3") || clean.contains("mpeg") -> "MP3"
                clean.contains("alac") -> "ALAC"
                clean.contains("pcm") || clean.contains("wav") -> "PCM"
                else -> clean.uppercase(Locale.ROOT)
            }
        }

        /**
         * Clasifica de forma estricta y honesta. Jamás devuelve [AudioQualityTier.LOSSLESS_FLAC]
         * ni [AudioQualityTier.HI_RES_FLAC] a menos que [isVerifiedLossless] sea true y el códec sea FLAC.
         */
        fun classify(
            codec: String,
            sampleRateHz: Int? = null,
            bitDepth: Int? = null,
            bitrateKbps: Int? = null,
            channels: Int? = null,
            sourceName: String,
            isVerifiedLossless: Boolean
        ): AudioQualityInfo {
            val normalizedCodec = normalizeCodecName(codec)
            val trueFlac = isVerifiedLossless && normalizedCodec == "FLAC"
            val tier = when {
                trueFlac -> {
                    val isHiRes = (bitDepth != null && bitDepth >= 24) ||
                        (sampleRateHz != null && sampleRateHz > 48_000)
                    if (isHiRes) AudioQualityTier.HI_RES_FLAC else AudioQualityTier.LOSSLESS_FLAC
                }
                normalizedCodec == "OPUS" -> {
                    if (bitrateKbps == null || bitrateKbps >= 96) AudioQualityTier.HIGH_OPUS_AAC
                    else AudioQualityTier.STANDARD
                }
                normalizedCodec == "AAC" || normalizedCodec == "VORBIS" -> {
                    if (bitrateKbps == null || bitrateKbps >= 112) AudioQualityTier.HIGH_OPUS_AAC
                    else AudioQualityTier.STANDARD
                }
                else -> {
                    if (bitrateKbps != null && bitrateKbps >= 256) AudioQualityTier.HIGH_OPUS_AAC
                    else AudioQualityTier.STANDARD
                }
            }
            return AudioQualityInfo(
                tier = tier,
                codec = normalizedCodec,
                sampleRateHz = sampleRateHz?.takeIf { it > 0 },
                bitDepth = if (trueFlac) bitDepth?.takeIf { it > 0 } else null,
                bitrateKbps = bitrateKbps?.takeIf { it > 0 },
                channels = channels?.takeIf { it > 0 },
                sourceName = sourceName.ifBlank { "Desconocido" },
                isVerifiedLossless = trueFlac
            )
        }

        /**
         * Infiere metadatos iniciales honestos para una URL de YouTube / YouTube Music
         * (siempre `isVerifiedLossless = false`).
         */
        fun fromYouTubeStreamUrl(
            url: String?,
            sourceName: String = "YouTube Music"
        ): AudioQualityInfo {
            val raw = url.orEmpty()
            val itag = Regex("[?&]itag=(\\d+)").find(raw)?.groupValues?.getOrNull(1)?.toIntOrNull()
            val mime = Regex("[?&]mime=([^&]+)").find(raw)?.groupValues?.getOrNull(1)
                ?.lowercase(Locale.ROOT)
                .orEmpty()

            val (codec, sampleRate, bitrate) = when (itag) {
                251 -> Triple("OPUS", 48_000, 160)
                250 -> Triple("OPUS", 48_000, 70)
                249 -> Triple("OPUS", 48_000, 50)
                141 -> Triple("AAC", 44_100, 256)
                140 -> Triple("AAC", 44_100, 128)
                139 -> Triple("AAC", 44_100, 48)
                18 -> Triple("AAC", 44_100, 96)
                else -> when {
                    mime.contains("opus") || mime.contains("webm") -> Triple("OPUS", 48_000, 160)
                    mime.contains("mp4") || mime.contains("m4a") || mime.contains("aac") -> Triple("AAC", 44_100, 128)
                    else -> Triple("OPUS", 48_000, null)
                }
            }
            return classify(
                codec = codec,
                sampleRateHz = sampleRate,
                bitDepth = null,
                bitrateKbps = bitrate,
                channels = 2,
                sourceName = sourceName,
                isVerifiedLossless = false
            )
        }

        /**
         * Combina la información inicial del resolver con la telemetría real reportada en vivo por el decoder
         * (por ejemplo `libmpv`). Si el decoder reporta OPUS/AAC, nunca conserva un estado FLAC.
         */
        fun mergeWithLiveDecoder(
            base: AudioQualityInfo?,
            liveCodec: String?,
            liveSampleRateHz: Int?,
            liveBitDepth: Int?,
            liveBitrateKbps: Int?,
            liveChannels: Int?,
            defaultSourceName: String = "YouTube Music"
        ): AudioQualityInfo {
            val resolvedCodec = liveCodec?.takeIf { it.isNotBlank() }?.let(::normalizeCodecName)
                ?: base?.codec
                ?: "AUDIO"
            val isFlacNow = resolvedCodec == "FLAC"
            val source = base?.sourceName ?: defaultSourceName
            val sampleRate = liveSampleRateHz?.takeIf { it > 0 } ?: base?.sampleRateHz
            val bitDepth = if (isFlacNow) {
                liveBitDepth?.takeIf { it > 0 } ?: base?.bitDepth
            } else {
                null
            }
            val bitrate = liveBitrateKbps?.takeIf { it > 0 } ?: base?.bitrateKbps
            val channels = liveChannels?.takeIf { it > 0 } ?: base?.channels
            return classify(
                codec = resolvedCodec,
                sampleRateHz = sampleRate,
                bitDepth = bitDepth,
                bitrateKbps = bitrate,
                channels = channels,
                sourceName = source,
                isVerifiedLossless = isFlacNow
            )
        }

        /**
         * Parsea los primeros 42 bytes de un stream FLAC (`fLaC` + bloque `STREAMINFO` de 34 bytes)
         * para verificar FLAC real y extraer sample rate, canales, profundidad de bits y duración.
         */
        fun parseFlacStreamInfo(header: ByteArray, length: Int = header.size): FlacStreamHeaderInfo? {
            val available = minOf(length, header.size)
            if (available < 4) return null
            if (header[0] != 'f'.code.toByte() ||
                header[1] != 'L'.code.toByte() ||
                header[2] != 'a'.code.toByte() ||
                header[3] != 'C'.code.toByte()
            ) {
                return null
            }
            // Si tenemos el bloque STREAMINFO completo (bytes 4..41), extraemos parámetros reales.
            if (available < 42) {
                return FlacStreamHeaderInfo(
                    sampleRateHz = 44_100,
                    channels = 2,
                    bitDepth = 16,
                    totalSamples = 0L,
                    durationSec = null
                )
            }
            val blockType = header[4].toInt() and 0x7F
            val blockLength = ((header[5].toInt() and 0xFF) shl 16) or
                ((header[6].toInt() and 0xFF) shl 8) or
                (header[7].toInt() and 0xFF)
            if (blockType != 0 || blockLength < 34) {
                return FlacStreamHeaderInfo(
                    sampleRateHz = 44_100,
                    channels = 2,
                    bitDepth = 16,
                    totalSamples = 0L,
                    durationSec = null
                )
            }
            // Bytes 18..25 del archivo (offset 10..17 dentro de STREAMINFO):
            // 20 bits sampleRate | 3 bits (channels - 1) | 5 bits (bitsPerSample - 1) | 36 bits totalSamples
            var packed = 0L
            for (i in 18..25) {
                packed = (packed shl 8) or (header[i].toLong() and 0xFFL)
            }
            val sampleRate = ((packed ushr 44) and 0xFFFFFL).toInt()
            val channels = (((packed ushr 41) and 0x7L).toInt()) + 1
            val bitDepth = (((packed ushr 36) and 0x1FL).toInt()) + 1
            val totalSamples = packed and 0xFFFFFFFFFL
            if (sampleRate <= 0 || channels !in 1..8 || bitDepth !in 4..32) {
                return null
            }
            val durationSec = if (totalSamples > 0L) totalSamples.toDouble() / sampleRate.toDouble() else null
            return FlacStreamHeaderInfo(
                sampleRateHz = sampleRate,
                channels = channels,
                bitDepth = bitDepth,
                totalSamples = totalSamples,
                durationSec = durationSec
            )
        }
    }
}
