package com.kylecorry.andromeda.compression

import com.kylecorry.lynx.anyByte
import com.kylecorry.lynx.anyInt
import com.kylecorry.lynx.anyList
import com.kylecorry.lynx.anyTriple
import com.kylecorry.lynx.anyValue
import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.value
import org.junit.jupiter.api.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.FilterInputStream
import java.io.InputStream

/**
 * Reading numbers and bits from bytes and streams.
 * Generated: bytes, positions both inside and past the end of them, and streams which return only a
 * few bytes at a time, as compressed and network streams do.
 */
class CompressionPropertyTest {

    private fun anyBytes(size: IntRange = 0..20) = anyValue {
        anyList(anyByte(), size).value.toByteArray()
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

    // Lines can start and end past the end of the bytes
    private fun anyLines() = anyValue {
        Lines(
            bytes = anyBytes().value,
            line = anyInt(0, 10).value,
            bytesPerLine = anyInt(1, 4).value,
            lineCount = anyInt(1, 3).value,
            limit = anyInt(1, 8).value
        )
    }

    /** A width in bits and values which fit in it */
    private fun anyPackedValues() = anyValue {
        val width = anyInt(1, 8).value
        width to anyList(anyInt(0, (1 shl width) - 1), 1..12).value
    }

    @Test
    fun `a stream gives the requested bytes, or nothing if it ends first`() {
        checkThat(anyLines()).satisfies { (bytes, line, bytesPerLine, lineCount, limit) ->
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
        checkThat(anyInt()).satisfies { number ->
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
        checkThat(anyTriple(anyBytes(0..8), anyInt(1, 32), anyInt(0, 70))).satisfies { bytes, count, offset ->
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
        checkThat(anyPackedValues()).satisfies { (width, values) ->
            val packed = values.joinToString("") { it.toString(2).padStart(width, '0') }
            val bytes = packed.chunked(8).map { it.padEnd(8, '0').toInt(2).toByte() }.toByteArray()
            values.indices.all { CompressionUtils.getByte(bytes.inputStream(), it, width) == values[it].toByte() }
        }
    }
}
