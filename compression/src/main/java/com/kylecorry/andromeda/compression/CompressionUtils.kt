package com.kylecorry.andromeda.compression

import java.io.InputStream

object CompressionUtils {

    @OptIn(ExperimentalUnsignedTypes::class)
    fun getShort(stream: InputStream, line: Int, closeStream: Boolean = true): Short? {
        val bytes =
            getBytes(stream, line, Short.SIZE_BYTES, closeStream = closeStream) ?: return null
        return bytes.toShort()
    }

    @OptIn(ExperimentalUnsignedTypes::class)
    fun getInt(stream: InputStream, line: Int, closeStream: Boolean = true): Int? {
        val bytes = getBytes(stream, line, Int.SIZE_BYTES, closeStream = closeStream) ?: return null
        return bytes.toInt()
    }

    fun getByte(
        stream: InputStream,
        line: Int,
        numBits: Int = Byte.SIZE_BITS,
        closeStream: Boolean = true
    ): Byte? {
        if (numBits > Byte.SIZE_BITS) throw IllegalArgumentException("Cannot read more than 8 bits")

        if (numBits == Byte.SIZE_BITS) {
            return getBytes(stream, line, 1, closeStream = closeStream)?.get(0)
        }

        val startBit = line * numBits
        val startByte = startBit / 8
        val startingOffset = startBit % 8

        val secondLineNeeded = (startBit + numBits - 1) / 8 > startByte

        val bytes =
            getBytes(
                stream,
                startByte,
                1,
                lineCount = if (secondLineNeeded) 2 else 1,
                closeStream = closeStream
            ) ?: return null

        return bytes.bitsToByte(numBits, startingOffset)
    }

    /**
     * Reads [lineCount] lines of [bytesPerLine] bytes, starting at [line].
     * Returns null if the stream ends first or can't be read.
     */
    fun getBytes(
        stream: InputStream,
        line: Int,
        bytesPerLine: Int,
        lineCount: Int = 1,
        closeStream: Boolean = true
    ): ByteArray? {
        return try {
            if (skipFully(stream, bytesPerLine.toLong() * line)) {
                readFully(stream, bytesPerLine * lineCount.coerceAtLeast(1))
            } else {
                null
            }
        } catch (e: Exception) {
            null
        } finally {
            if (closeStream) {
                stream.close()
            }
        }
    }

    private fun skipFully(stream: InputStream, count: Long): Boolean {
        var remaining = count
        while (remaining > 0) {
            val skipped = stream.skip(remaining)
            if (skipped > 0) {
                remaining -= skipped
            } else if (stream.read() >= 0) {
                // WHY: A stream may skip nothing without being at its end
                remaining--
            } else {
                return false
            }
        }
        return true
    }

    private fun readFully(stream: InputStream, length: Int): ByteArray? {
        val bytes = ByteArray(length)
        var filled = 0
        while (filled < length) {
            val read = stream.read(bytes, filled, length - filled)
            if (read < 0) {
                return null
            }
            filled += read
        }
        return bytes
    }

}
