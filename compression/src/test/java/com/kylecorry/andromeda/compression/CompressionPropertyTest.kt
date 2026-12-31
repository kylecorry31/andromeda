package com.kylecorry.andromeda.compression

import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.edgeCaseInt
import com.kylecorry.lynx.everySample
import org.junit.jupiter.api.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.FilterInputStream
import java.io.InputStream
import kotlin.random.Random

/**
 * Reading numbers and bits from bytes and streams.
 * Generated: bytes, positions both inside and past the end of them, and streams which return only a
 * few bytes at a time, as compressed and network streams do.
 */
class CompressionPropertyTest {

    private fun Random.bytes(size: IntRange = 0..20): ByteArray {
        return ByteArray(edgeCaseInt(size)) { edgeCaseInt(-128..127).toByte() }
    }

    /** A stream which skips and reads at most [limit] bytes per call */
    private fun slowStream(bytes: ByteArray, limit: Int): InputStream {
        return object : FilterInputStream(ByteArrayInputStream(bytes)) {
            override fun skip(n: Long) = super.skip(minOf(n, limit.toLong()))
            override fun read(b: ByteArray, off: Int, len: Int) = super.read(b, off, minOf(len, limit))
        }
    }

    /** The bits of the bytes as text, most significant first */
    private fun bits(bytes: ByteArray): String {
        return bytes.joinToString("") { (it.toInt() and 0xFF).toString(2).padStart(8, '0') }
    }

    private data class Lines(val bytes: ByteArray, val line: Int, val bytesPerLine: Int, val lineCount: Int, val limit: Int)

    @Test
    fun `a stream gives the requested bytes, or nothing if it ends first`() {
        checkThat(everySample(500) {
            Lines(bytes(), edgeCaseInt(0..10), edgeCaseInt(1..4), edgeCaseInt(1..3), edgeCaseInt(1..8))
        }).satisfies { (bytes, line, bytesPerLine, lineCount, limit) ->
            val start = line * bytesPerLine
            val end = start + bytesPerLine * lineCount
            val expected = if (end <= bytes.size) bytes.copyOfRange(start, end).toList() else null
            val actual = CompressionUtils.getBytes(slowStream(bytes, limit), line, bytesPerLine, lineCount)
            actual?.toList() == expected
        }
    }

    @OptIn(ExperimentalUnsignedTypes::class)
    @Test
    fun `ints and shorts are read in the order they are written`() {
        checkThat(everySample(300) { edgeCaseInt() }).satisfies { number ->
            val output = ByteArrayOutputStream()
            DataOutputStream(output).apply {
                writeInt(number)
                writeShort(number)
            }
            val bytes = output.toByteArray()
            CompressionUtils.getInt(bytes.inputStream(), 0) == number &&
                    CompressionUtils.getShort(bytes.inputStream(), 2) == number.toShort()
        }
    }

    @Test
    fun `bits are read from where they are asked for`() {
        checkThat(everySample(500) { Triple(bytes(0..8), edgeCaseInt(1..32), edgeCaseInt(0..70)) }).satisfies {
                (bytes, count, offset) ->
            val expected = if (offset + count <= bytes.size * 8) {
                bits(bytes).substring(offset, offset + count).toLong(2).toInt()
            } else {
                null
            }
            // Offsets past the last byte have nothing to read
            bytes.bitsToInt(count, offset) == expected
        }
    }

    @Test
    fun `values packed into fewer than eight bits read back`() {
        checkThat(everySample(500) {
            val width = edgeCaseInt(1..8)
            width to List(edgeCaseInt(1..12)) { edgeCaseInt(0 until (1 shl width)) }
        }).satisfies { (width, values) ->
            val packed = values.joinToString("") { it.toString(2).padStart(width, '0') }
            val bytes = packed.chunked(8).map { it.padEnd(8, '0').toInt(2).toByte() }.toByteArray()
            values.indices.all { CompressionUtils.getByte(bytes.inputStream(), it, width) == values[it].toByte() }
        }
    }
}
