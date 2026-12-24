package com.marco.nuvox.connect

import java.net.URLEncoder

/**
 * Generador local de códigos QR (ISO/IEC 18004, modo Byte, corrección de errores M,
 * versiones 1..10) sin dependencias externas ni llamadas a servicios remotos.
 */
data class ConnectQrMatrix(
    val size: Int,
    val modules: BooleanArray
) {
    operator fun get(x: Int, y: Int): Boolean {
        require(x in 0 until size && y in 0 until size)
        return modules[y * size + x]
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ConnectQrMatrix) return false
        return size == other.size && modules.contentEquals(other.modules)
    }

    override fun hashCode(): Int = 31 * size + modules.contentHashCode()
}

object ConnectQrGenerator {
    // Error correction level M tables for versions 1..10:
    // Triple(totalDataCodewords, ecCodewordsPerBlock, numBlocksGroup1, dataCwGroup1, numBlocksGroup2, dataCwGroup2)
    private data class VersionSpec(
        val version: Int,
        val totalDataCodewords: Int,
        val ecPerBlock: Int,
        val g1Blocks: Int,
        val g1DataCw: Int,
        val g2Blocks: Int = 0,
        val g2DataCw: Int = 0
    )

    private val SPECS_M = listOf(
        VersionSpec(1, 16, 10, 1, 16),
        VersionSpec(2, 28, 16, 1, 28),
        VersionSpec(3, 44, 26, 1, 44),
        VersionSpec(4, 64, 18, 2, 32),
        VersionSpec(5, 86, 24, 2, 43),
        VersionSpec(6, 108, 16, 4, 27),
        VersionSpec(7, 124, 18, 4, 31),
        VersionSpec(8, 154, 22, 2, 38, 2, 39),
        VersionSpec(9, 182, 22, 3, 36, 2, 37),
        VersionSpec(10, 216, 26, 4, 43, 1, 44)
    )

    private val ALIGNMENT_POSITIONS = arrayOf(
        intArrayOf(),
        intArrayOf(),
        intArrayOf(6, 18),
        intArrayOf(6, 22),
        intArrayOf(6, 26),
        intArrayOf(6, 30),
        intArrayOf(6, 34),
        intArrayOf(6, 22, 38),
        intArrayOf(6, 24, 42),
        intArrayOf(6, 26, 46),
        intArrayOf(6, 28, 50)
    )

    // Precomputed GF(256) exp & log tables for polynomial x^8 + x^4 + x^3 + x^2 + 1 (0x11D)
    private val GF_EXP = IntArray(512)
    private val GF_LOG = IntArray(256)

    init {
        var x = 1
        for (i in 0 until 255) {
            GF_EXP[i] = x
            GF_LOG[x] = i
            x = x shl 1
            if ((x and 0x100) != 0) x = x xor 0x11D
        }
        for (i in 255 until 512) {
            GF_EXP[i] = GF_EXP[i - 255]
        }
    }

    fun buildConnectUrl(ip: String, port: Int, token: String): String {
        val cleanIp = ip.trim()
        require(cleanIp.isNotEmpty() && !cleanIp.contains('/') && !cleanIp.contains(' ')) {
            "Dirección IP inválida: $ip"
        }
        require(port in 1..65535) { "Puerto inválido: $port" }
        val cleanToken = token.trim()
        require(cleanToken.isNotEmpty()) { "Token inválido" }
        val encodedToken = URLEncoder.encode(cleanToken, Charsets.UTF_8.name())
        return "http://$cleanIp:$port/?t=$encodedToken"
    }

    fun encode(text: String): ConnectQrMatrix {
        val payload = text.toByteArray(Charsets.UTF_8)
        // Byte mode header: 4-bit mode (0100) + char count (8 bits for V1..V9, 16 bits for V10)
        val spec = SPECS_M.firstOrNull { s ->
            val countBits = if (s.version <= 9) 8 else 16
            val neededBits = 4 + countBits + payload.size * 8
            neededBits <= s.totalDataCodewords * 8
        } ?: throw IllegalArgumentException("El texto excede la capacidad del generador QR (${payload.size} bytes)")

        val dataCodewords = buildDataCodewords(payload, spec)
        val allCodewords = interleaveAndAddEc(dataCodewords, spec)

        val size = 21 + (spec.version - 1) * 4
        val modules = BooleanArray(size * size)
        val isFunction = BooleanArray(size * size)

        placeFunctionPatterns(size, spec.version, modules, isFunction)
        placeDataBits(size, modules, isFunction, allCodewords)

        var bestMask = 0
        var bestPenalty = Int.MAX_VALUE
        var bestModules = modules

        for (mask in 0 until 8) {
            val candidate = modules.copyOf()
            applyMask(size, candidate, isFunction, mask)
            drawFormatBits(size, candidate, mask)
            if (spec.version >= 7) drawVersionBits(size, spec.version, candidate)
            val penalty = computePenalty(size, candidate)
            if (penalty < bestPenalty) {
                bestPenalty = penalty
                bestMask = mask
                bestModules = candidate
            }
        }
        // bestMask already applied in bestModules
        @Suppress("UNUSED_EXPRESSION")
        bestMask
        return ConnectQrMatrix(size, bestModules)
    }

    private fun buildDataCodewords(payload: ByteArray, spec: VersionSpec): IntArray {
        val bits = ArrayList<Int>(spec.totalDataCodewords * 8)
        fun appendBits(value: Int, count: Int) {
            for (i in count - 1 downTo 0) {
                bits.add((value ushr i) and 1)
            }
        }
        // Mode indicator: 0100 (Byte)
        appendBits(0b0100, 4)
        val countBits = if (spec.version <= 9) 8 else 16
        appendBits(payload.size, countBits)
        for (b in payload) {
            appendBits(b.toInt() and 0xFF, 8)
        }
        val capacityBits = spec.totalDataCodewords * 8
        val terminator = minOf(4, capacityBits - bits.size)
        repeat(terminator) { bits.add(0) }
        while (bits.size % 8 != 0) bits.add(0)

        val result = IntArray(spec.totalDataCodewords)
        val byteCount = bits.size / 8
        for (i in 0 until byteCount) {
            var v = 0
            for (b in 0 until 8) {
                v = (v shl 1) or bits[i * 8 + b]
            }
            result[i] = v
        }
        var padIndex = 0
        val padBytes = intArrayOf(0xEC, 0x11)
        for (i in byteCount until spec.totalDataCodewords) {
            result[i] = padBytes[padIndex and 1]
            padIndex++
        }
        return result
    }

    private fun interleaveAndAddEc(data: IntArray, spec: VersionSpec): IntArray {
        val dataBlocks = ArrayList<IntArray>()
        val ecBlocks = ArrayList<IntArray>()
        val generator = rsGeneratorPoly(spec.ecPerBlock)

        var offset = 0
        repeat(spec.g1Blocks) {
            val block = data.copyOfRange(offset, offset + spec.g1DataCw)
            offset += spec.g1DataCw
            dataBlocks.add(block)
            ecBlocks.add(rsComputeRemainder(block, generator))
        }
        repeat(spec.g2Blocks) {
            val block = data.copyOfRange(offset, offset + spec.g2DataCw)
            offset += spec.g2DataCw
            dataBlocks.add(block)
            ecBlocks.add(rsComputeRemainder(block, generator))
        }

        val maxDataLen = maxOf(spec.g1DataCw, spec.g2DataCw)
        val totalLen = data.size + (spec.g1Blocks + spec.g2Blocks) * spec.ecPerBlock
        val out = IntArray(totalLen)
        var pos = 0
        for (i in 0 until maxDataLen) {
            for (block in dataBlocks) {
                if (i < block.size) out[pos++] = block[i]
            }
        }
        for (i in 0 until spec.ecPerBlock) {
            for (ec in ecBlocks) {
                out[pos++] = ec[i]
            }
        }
        return out
    }

    private fun gfMul(a: Int, b: Int): Int {
        if (a == 0 || b == 0) return 0
        return GF_EXP[GF_LOG[a] + GF_LOG[b]]
    }

    private fun rsGeneratorPoly(degree: Int): IntArray {
        var poly = intArrayOf(1)
        for (i in 0 until degree) {
            val next = IntArray(poly.size + 1)
            val factor = GF_EXP[i]
            for (j in poly.indices) {
                next[j] = next[j] xor poly[j]
                next[j + 1] = next[j + 1] xor gfMul(poly[j], factor)
            }
            poly = next
        }
        return poly
    }

    private fun rsComputeRemainder(data: IntArray, generator: IntArray): IntArray {
        val ecLen = generator.size - 1
        val rem = IntArray(ecLen)
        for (b in data) {
            val factor = b xor rem[0]
            System.arraycopy(rem, 1, rem, 0, ecLen - 1)
            rem[ecLen - 1] = 0
            if (factor != 0) {
                for (i in 0 until ecLen) {
                    rem[i] = rem[i] xor gfMul(generator[i + 1], factor)
                }
            }
        }
        return rem
    }

    private fun placeFunctionPatterns(
        size: Int,
        version: Int,
        modules: BooleanArray,
        isFunction: BooleanArray
    ) {
        fun setFunc(x: Int, y: Int, dark: Boolean) {
            if (x in 0 until size && y in 0 until size) {
                modules[y * size + x] = dark
                isFunction[y * size + x] = true
            }
        }

        fun drawFinder(cx: Int, cy: Int) {
            for (dy in -4..4) {
                for (dx in -4..4) {
                    val x = cx + dx
                    val y = cy + dy
                    if (x !in 0 until size || y !in 0 until size) continue
                    val dist = maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy))
                    val dark = dist != 2 && dist != 4
                    setFunc(x, y, dark)
                }
            }
        }

        drawFinder(3, 3)
        drawFinder(size - 4, 3)
        drawFinder(3, size - 4)

        // Timing patterns
        for (i in 8 until size - 8) {
            val dark = (i and 1) == 0
            setFunc(i, 6, dark)
            setFunc(6, i, dark)
        }

        // Alignment patterns
        val align = ALIGNMENT_POSITIONS[version]
        for (cy in align) {
            for (cx in align) {
                // Skip if overlaps any finder
                val overlapsTopLeft = cx <= 8 && cy <= 8
                val overlapsTopRight = cx >= size - 9 && cy <= 8
                val overlapsBottomLeft = cx <= 8 && cy >= size - 9
                if (overlapsTopLeft || overlapsTopRight || overlapsBottomLeft) continue
                for (dy in -2..2) {
                    for (dx in -2..2) {
                        val dist = maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy))
                        setFunc(cx + dx, cy + dy, dist != 1)
                    }
                }
            }
        }

        // Reserve format info areas
        for (i in 0..8) {
            if (i != 6) {
                setFunc(8, i, false)
                setFunc(i, 8, false)
            }
        }
        for (i in size - 8 until size) {
            setFunc(8, i, false)
            setFunc(i, 8, false)
        }
        // Dark module
        setFunc(8, size - 8, true)

        // Reserve version info areas for V7+
        if (version >= 7) {
            for (i in 0 until 6) {
                for (j in 0 until 3) {
                    setFunc(size - 11 + j, i, false)
                    setFunc(i, size - 11 + j, false)
                }
            }
        }
    }

    private fun placeDataBits(
        size: Int,
        modules: BooleanArray,
        isFunction: BooleanArray,
        codewords: IntArray
    ) {
        val totalBits = codewords.size * 8
        var bitIndex = 0
        var upward = true
        var right = size - 1
        while (right >= 1) {
            if (right == 6) right-- // Skip vertical timing column
            for (vert in 0 until size) {
                val y = if (upward) size - 1 - vert else vert
                for (j in 0..1) {
                    val x = right - j
                    val idx = y * size + x
                    if (!isFunction[idx]) {
                        val dark = if (bitIndex < totalBits) {
                            ((codewords[bitIndex ushr 3] ushr (7 - (bitIndex and 7))) and 1) != 0
                        } else {
                            false
                        }
                        modules[idx] = dark
                        bitIndex++
                    }
                }
            }
            upward = !upward
            right -= 2
        }
    }

    private fun applyMask(size: Int, modules: BooleanArray, isFunction: BooleanArray, mask: Int) {
        for (y in 0 until size) {
            for (x in 0 until size) {
                val idx = y * size + x
                if (isFunction[idx]) continue
                val invert = when (mask) {
                    0 -> (x + y) % 2 == 0
                    1 -> y % 2 == 0
                    2 -> x % 3 == 0
                    3 -> (x + y) % 3 == 0
                    4 -> (y / 2 + x / 3) % 2 == 0
                    5 -> (x * y) % 2 + (x * y) % 3 == 0
                    6 -> ((x * y) % 2 + (x * y) % 3) % 2 == 0
                    7 -> ((x + y) % 2 + (x * y) % 3) % 2 == 0
                    else -> false
                }
                if (invert) modules[idx] = !modules[idx]
            }
        }
    }

    private fun drawFormatBits(size: Int, modules: BooleanArray, mask: Int) {
        // Error correction level M = 00
        val data = (0b00 shl 3) or mask
        var rem = data shl 10
        val poly = 0x537
        for (i in 14 downTo 10) {
            if (((rem ushr i) and 1) != 0) {
                rem = rem xor (poly shl (i - 10))
            }
        }
        val bits = ((data shl 10) or rem) xor 0x5412

        fun bit(i: Int): Boolean = ((bits ushr i) and 1) != 0

        for (i in 0..5) modules[i * size + 8] = bit(i)
        modules[7 * size + 8] = bit(6)
        modules[8 * size + 8] = bit(7)
        modules[8 * size + 7] = bit(8)
        for (i in 9..14) modules[8 * size + (14 - i)] = bit(i)

        for (i in 0..7) modules[8 * size + (size - 1 - i)] = bit(i)
        for (i in 8..14) modules[(size - 15 + i) * size + 8] = bit(i)
        modules[(size - 8) * size + 8] = true
    }

    private fun drawVersionBits(size: Int, version: Int, modules: BooleanArray) {
        var rem = version shl 12
        val poly = 0x1F25
        for (i in 17 downTo 12) {
            if (((rem ushr i) and 1) != 0) {
                rem = rem xor (poly shl (i - 12))
            }
        }
        val bits = (version shl 12) or rem
        for (i in 0 until 18) {
            val dark = ((bits ushr i) and 1) != 0
            val a = size - 11 + (i % 3)
            val b = i / 3
            modules[b * size + a] = dark
            modules[a * size + b] = dark
        }
    }

    private fun computePenalty(size: Int, modules: BooleanArray): Int {
        var penalty = 0

        // Rule 1: 5+ consecutive same-color modules in row or column
        for (y in 0 until size) {
            var runColor = modules[y * size]
            var runLen = 1
            for (x in 1 until size) {
                val c = modules[y * size + x]
                if (c == runColor) {
                    runLen++
                } else {
                    if (runLen >= 5) penalty += 3 + (runLen - 5)
                    runColor = c
                    runLen = 1
                }
            }
            if (runLen >= 5) penalty += 3 + (runLen - 5)
        }
        for (x in 0 until size) {
            var runColor = modules[x]
            var runLen = 1
            for (y in 1 until size) {
                val c = modules[y * size + x]
                if (c == runColor) {
                    runLen++
                } else {
                    if (runLen >= 5) penalty += 3 + (runLen - 5)
                    runColor = c
                    runLen = 1
                }
            }
            if (runLen >= 5) penalty += 3 + (runLen - 5)
        }

        // Rule 2: 2x2 blocks of same color
        for (y in 0 until size - 1) {
            for (x in 0 until size - 1) {
                val c = modules[y * size + x]
                if (c == modules[y * size + x + 1] &&
                    c == modules[(y + 1) * size + x] &&
                    c == modules[(y + 1) * size + x + 1]
                ) {
                    penalty += 3
                }
            }
        }

        // Rule 4: balance of dark modules
        var darkCount = 0
        for (m in modules) if (m) darkCount++
        val total = size * size
        val percent = (darkCount * 100) / total
        val diff = kotlin.math.abs(percent - 50) / 5
        penalty += diff * 10

        return penalty
    }
}
