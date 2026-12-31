package com.kylecorry.andromeda.compression

import com.kylecorry.lynx.edgeInt
import com.kylecorry.lynx.forRandom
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
        return ByteArray(edgeInt(size)) { edgeInt(-128..127).toByte() }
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
        forRandom(500) {
            Lines(bytes(), edgeInt(0..10), edgeInt(1..4), edgeInt(1..3), edgeInt(1..8))
        }.holds { (bytes, line, bytesPerLine, lineCount, limit) ->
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
        forRandom(300) { edgeInt() }.holds { number ->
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
        forRandom(500) { Triple(bytes(0..8), edgeInt(1..32), edgeInt(0..70)) }.holds {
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
        forRandom(500) {
            val width = edgeInt(1..8)
            width to List(edgeInt(1..12)) { edgeInt(0 until (1 shl width)) }
        }.holds { (width, values) ->
            val packed = values.joinToString("") { it.toString(2).padStart(width, '0') }
            val bytes = packed.chunked(8).map { it.padEnd(8, '0').toInt(2).toByte() }.toByteArray()
            values.indices.all { CompressionUtils.getByte(bytes.inputStream(), it, width) == values[it].toByte() }
        }
    }
}
