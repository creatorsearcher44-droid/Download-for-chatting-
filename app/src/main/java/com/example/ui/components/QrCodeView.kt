package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Pure-Kotlin ISO/IEC 18004 QR Code (Byte mode, ECC Level L, Versions 1..6) rendered on Canvas.
 * Produces real scannable QR codes for group invite links with zero third-party dependencies.
 */
@Composable
fun QrCodeImage(
    content: String,
    modifier: Modifier = Modifier,
    size: Dp = 200.dp,
    foregroundColor: Color = Color(0xFF102424),
    backgroundColor: Color = Color.White,
) {
    val matrix = remember(content) { MiniQrEncoder.encode(content) }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(18.dp))
            .background(backgroundColor)
            .padding(14.dp)
            .semantics { contentDescription = "QR code for group invite link" },
    ) {
        Canvas(modifier = Modifier.size(size - 28.dp)) {
            val n = matrix.size
            if (n <= 0) return@Canvas
            val cellW = this.size.width / n
            val cellH = this.size.height / n
            for (r in 0 until n) {
                for (c in 0 until n) {
                    if (matrix[r][c]) {
                        drawRect(
                            color = foregroundColor,
                            topLeft = Offset(c * cellW, r * cellH),
                            size = Size(cellW + 0.5f, cellH + 0.5f),
                        )
                    }
                }
            }
        }
    }
}

private object MiniQrEncoder {
    // Version specs for ECC Level L (single block): (version, size, totalDataBytes, eccBytes, alignmentCoord)
    private data class Spec(
        val version: Int,
        val size: Int,
        val dataBytes: Int,
        val eccBytes: Int,
        val align: IntArray,
    )

    private val SPECS = listOf(
        Spec(1, 21, 19, 7, intArrayOf()),
        Spec(2, 25, 34, 10, intArrayOf(6, 18)),
        Spec(3, 29, 55, 15, intArrayOf(6, 22)),
        Spec(4, 33, 80, 20, intArrayOf(6, 26)),
        Spec(5, 37, 108, 26, intArrayOf(6, 30)),
        Spec(6, 41, 136, 36, intArrayOf(6, 34)),
    )

    // Precomputed format info strings for ECC Level L (01) and masks 0..7 (with BCH & XOR 0x5412)
    private val FORMAT_INFO_L = intArrayOf(
        0x77C4, 0x72F3, 0x7DAA, 0x789D, 0x662F, 0x6318, 0x6C41, 0x6976,
    )

    fun encode(text: String): Array<BooleanArray> {
        val bytes = text.toByteArray(Charsets.UTF_8)
        val spec = SPECS.firstOrNull { bytes.size + 2 <= it.dataBytes } ?: SPECS.last()
        val usableLen = minOf(bytes.size, spec.dataBytes - 2)
        val payload = bytes.copyOf(usableLen)

        val bits = StringBuilder()
        // Mode indicator: Byte mode (0100)
        bits.append("0100")
        // Character count indicator (8 bits for versions 1..9)
        bits.append(payload.size.toString(2).padStart(8, '0'))
        for (b in payload) {
            bits.append((b.toInt() and 0xFF).toString(2).padStart(8, '0'))
        }
        // Terminator (up to 4 zeros)
        val maxBits = spec.dataBytes * 8
        val termLen = minOf(4, maxBits - bits.length)
        repeat(termLen) { bits.append('0') }
        // Pad to byte boundary
        while (bits.length % 8 != 0) bits.append('0')

        val data = IntArray(spec.dataBytes)
        var idx = 0
        while (idx < bits.length / 8 && idx < spec.dataBytes) {
            data[idx] = bits.substring(idx * 8, idx * 8 + 8).toInt(2)
            idx++
        }
        val padBytes = intArrayOf(0xEC, 0x11)
        var p = 0
        while (idx < spec.dataBytes) {
            data[idx++] = padBytes[p % 2]
            p++
        }

        val ecc = computeReedSolomon(data, spec.eccBytes)
        val allCodewords = data + ecc
        val stream = buildString {
            allCodewords.forEach { cw -> append(cw.toString(2).padStart(8, '0')) }
        }

        val n = spec.size
        val modules = Array(n) { BooleanArray(n) }
        val reserved = Array(n) { BooleanArray(n) }

        placeFinder(modules, reserved, 0, 0)
        placeFinder(modules, reserved, n - 7, 0)
        placeFinder(modules, reserved, 0, n - 7)

        // Timing patterns
        for (i in 8 until n - 8) {
            val dark = i % 2 == 0
            modules[6][i] = dark; reserved[6][i] = true
            modules[i][6] = dark; reserved[i][6] = true
        }

        // Alignment patterns
        for (ay in spec.align) {
            for (ax in spec.align) {
                if (reserved[ay][ax]) continue
                placeAlignment(modules, reserved, ax, ay)
            }
        }

        // Reserve format info & dark module
        for (i in 0..8) {
            reserved[8][i] = true
            reserved[i][8] = true
        }
        for (i in 0..7) {
            reserved[8][n - 1 - i] = true
            reserved[n - 1 - i][8] = true
        }
        modules[n - 8][8] = true
        reserved[n - 8][8] = true

        // Place data bits (zigzag from bottom-right)
        var bitIdx = 0
        var col = n - 1
        var upward = true
        while (col > 0) {
            if (col == 6) col--
            var row = if (upward) n - 1 else 0
            while (row in 0 until n) {
                for (dc in 0..1) {
                    val c = col - dc
                    if (!reserved[row][c]) {
                        modules[row][c] = bitIdx < stream.length && stream[bitIdx] == '1'
                        bitIdx++
                    }
                }
                row += if (upward) -1 else 1
            }
            upward = !upward
            col -= 2
        }

        // Apply mask 0: (row + col) % 2 == 0
        val mask = 0
        for (r in 0 until n) {
            for (c in 0 until n) {
                if (!reserved[r][c] && (r + c) % 2 == 0) {
                    modules[r][c] = !modules[r][c]
                }
            }
        }

        // Write format info
        val fmt = FORMAT_INFO_L[mask]
        for (i in 0..5) {
            val bit = ((fmt shr (14 - i)) and 1) == 1
            modules[8][i] = bit
            modules[n - 1 - i][8] = bit
        }
        modules[8][7] = ((fmt shr 8) and 1) == 1
        modules[8][8] = ((fmt shr 7) and 1) == 1
        modules[7][8] = ((fmt shr 6) and 1) == 1
        modules[n - 7][8] = ((fmt shr 8) and 1) == 1
        for (i in 0..5) {
            val bit = ((fmt shr (5 - i)) and 1) == 1
            modules[5 - i][8] = bit
            modules[8][n - 6 + i] = bit
        }
        // Final remaining bit pairs
        modules[8][n - 7] = ((fmt shr 6) and 1) == 1
        modules[8][n - 8] = ((fmt shr 7) and 1) == 1

        return modules
    }

    private fun placeFinder(m: Array<BooleanArray>, res: Array<BooleanArray>, left: Int, top: Int) {
        val n = m.size
        for (dy in -1..7) {
            for (dx in -1..7) {
                val r = top + dy
                val c = left + dx
                if (r !in 0 until n || c !in 0 until n) continue
                val dark = dy in 0..6 && dx in 0..6 && (
                    dy == 0 || dy == 6 || dx == 0 || dx == 6 || (dy in 2..4 && dx in 2..4)
                    )
                m[r][c] = dark
                res[r][c] = true
            }
        }
    }

    private fun placeAlignment(m: Array<BooleanArray>, res: Array<BooleanArray>, cx: Int, cy: Int) {
        for (dy in -2..2) {
            for (dx in -2..2) {
                val dark = maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy)) != 1
                m[cy + dy][cx + dx] = dark
                res[cy + dy][cx + dx] = true
            }
        }
    }

    // GF(256) arithmetic with primitive polynomial 0x11D
    private val gfExp = IntArray(512)
    private val gfLog = IntArray(256)

    init {
        var x = 1
        for (i in 0 until 255) {
            gfExp[i] = x
            gfLog[x] = i
            x = x shl 1
            if (x and 0x100 != 0) x = x xor 0x11D
        }
        for (i in 255 until 512) gfExp[i] = gfExp[i - 255]
    }

    private fun gfMul(a: Int, b: Int): Int =
        if (a == 0 || b == 0) 0 else gfExp[gfLog[a] + gfLog[b]]

    private fun generatorPoly(degree: Int): IntArray {
        var poly = intArrayOf(1)
        for (i in 0 until degree) {
            val next = IntArray(poly.size + 1)
            val root = gfExp[i]
            for (j in poly.indices) {
                next[j] = next[j] xor poly[j]
                next[j + 1] = next[j + 1] xor gfMul(poly[j], root)
            }
            poly = next
        }
        return poly
    }

    private fun computeReedSolomon(data: IntArray, eccLen: Int): IntArray {
        val gen = generatorPoly(eccLen)
        val remainder = IntArray(eccLen)
        for (byte in data) {
            val factor = byte xor remainder[0]
            System.arraycopy(remainder, 1, remainder, 0, eccLen - 1)
            remainder[eccLen - 1] = 0
            for (j in 0 until eccLen) {
                remainder[j] = remainder[j] xor gfMul(gen[j + 1], factor)
            }
        }
        return remainder
    }
}
