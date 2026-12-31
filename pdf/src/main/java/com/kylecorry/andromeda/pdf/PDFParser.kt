package com.kylecorry.andromeda.pdf

import com.kylecorry.andromeda.compression.Zlib
import com.kylecorry.luna.text.toIntCompat
import com.kylecorry.luna.streams.forEachByte
import com.kylecorry.luna.streams.readBytesUntil
import java.io.ByteArrayOutputStream
import java.io.InputStream


internal class PDFParser {

    private val streamStarts = listOf(
        "stream\n",
        "stream\r"
    )

    private companion object {
        const val MAX_END_LENGTH = 16
        const val MAX_STREAM_LENGTH = Int.MAX_VALUE - MAX_END_LENGTH
    }

    fun parse(pdf: InputStream, ignoreStreams: Boolean = false): List<PDFValue.PDFObject> {
        val stream = pdf.buffered()
        val objects = mutableListOf<PDFValue.PDFObject>()
        val builder = StringBuilder()
        stream.forEachByte { byte ->
            val char = byte.toChar()
            builder.append(char)

            // Reset the builder if a new line is encountered
            if (char == '\n') {
                builder.clear()
            }

            // Object start
            if (builder.endsWith("obj")) {
                objects.addAll(parseObject(builder.toString(), stream, !ignoreStreams))
                builder.clear()
            }
        }
        return objects
    }

    private fun parseObject(
        startToken: String,
        stream: InputStream,
        shouldParseStreams: Boolean
    ): List<PDFValue.PDFObject> {
        val content = mutableListOf<PDFValue>()
        val subObjects = mutableListOf<PDFValue.PDFObject>()
        val splitId = startToken.replace("obj", "").trim().split(' ')
        val id = splitId.firstOrNull()?.toIntCompat() ?: -1
        val generation = splitId.getOrNull(1)?.toIntCompat() ?: 0
        val builder = StringBuilder()
        val syntax = PDFSyntaxTracker()

        stream.forEachByte { byte ->
            val char = (byte.toInt() and 0xFF).toChar()
            builder.append(char)
            // Keywords inside of strings, comments and names are only text
            val followsCode = syntax.isCode
            syntax.read(char)

            // Stream start
            if (followsCode && streamStarts.any { builder.endsWith(it) }) {
                val before = builder.toString().substringBeforeLast("stream")
                if (before.isNotBlank()) {
                    content.addAll(parseValues(before))
                }
                builder.clear()
                val properties =
                    content.lastOrNull { it is PDFValue.PDFDictionary } as? PDFValue.PDFDictionary

                val isObjectStream = properties?.get("/Type") == PDFValue.PDFName("/ObjStm")
                val isStreamCompressed =
                    properties?.get("/Filter") == PDFValue.PDFName("/FlateDecode")
                val s = parseStream(
                    stream,
                    shouldParseStreams || isObjectStream,
                    char == '\r',
                    (properties?.get("/Length") as? PDFValue.PDFNumber)?.value?.toInt()
                )
                if (isObjectStream) {
                    try {
                        val decoded = if (isStreamCompressed) {
                            Zlib.decompress(s)
                        } else {
                            s
                        }

                        val first =
                            (properties["/First"] as? PDFValue.PDFNumber)?.value?.toInt() ?: 0

                        val objectIndices = decoded
                            .copyOfRange(0, first)
                            .decodeToString()
                            .split(Regex("\\s+"))
                            .mapNotNull { it.toIntCompat() }
                            .chunked(2)
                            .map { it[0] to it[1] } + listOf(-1 to decoded.size - first)

                        val objects = objectIndices.zipWithNext()
                            .map {
                                val start = it.first.second + first
                                val end = it.second.second + first
                                PDFValue.PDFObject(
                                    it.first.first,
                                    0,
                                    content = parseValues(
                                        decoded.copyOfRange(start, end).toString(Charsets.ISO_8859_1)
                                    )
                                )
                            }

                        subObjects.addAll(objects)
                    } catch (e: Exception) {
                        e.printStackTrace()
                    } finally {
                    }
                }
                if (shouldParseStreams) {
                    content.add(PDFValue.PDFStream(s))
                }
            }

            // Object end
            if (syntax.isCode && builder.endsWith("endobj")) {
                val before = builder.toString().substringBeforeLast("endobj")
                if (before.isNotBlank()) {
                    content.addAll(parseValues(before))
                }
                return listOf(
                    PDFValue.PDFObject(
                        id,
                        generation,
                        content
                    )
                ) + subObjects
            }
        }

        // A string which is never closed hides the end of its object, so look for it in the text instead
        var rest = emptyList<PDFValue.PDFObject>()
        if (syntax.isInString && builder.contains("endobj")) {
            content.addAll(parseValues(builder.substring(0, builder.indexOf("endobj"))))
            val remaining = builder.substring(builder.indexOf("endobj") + "endobj".length)
            rest = parse(remaining.toByteArray(Charsets.ISO_8859_1).inputStream(), !shouldParseStreams)
        }

        return listOf(
            PDFValue.PDFObject(
                id,
                generation,
                content
            )
        ) + subObjects + rest
    }

    private fun parseStream(
        reader: InputStream,
        shouldParse: Boolean,
        startsAfterCarriageReturn: Boolean,
        length: Int?
    ): ByteArray {
        if (startsAfterCarriageReturn) {
            // Skip the LF in CRLF
            reader.mark(1)
            if (reader.read() != '\n'.code) {
                reader.reset()
            }
        }

        // The data can contain "endstream", so use the length when it leads to the end of the stream
        if (length != null && length in 0..MAX_STREAM_LENGTH) {
            reader.mark(length + MAX_END_LENGTH)
            val content = reader.readUpTo(length)
            if (content.size == length && reader.readStreamEnd()) {
                return if (shouldParse) content else ByteArray(0)
            }
            reader.reset()
        }

        val content = reader.readBytesUntil(
            "endstream".toByteArray(),
            shouldParse,
            trimLines = false
        )

        // The end of line before endstream is not part of the stream
        val endOfLineLength = when {
            content.endsWith("\r\n") -> 2
            content.endsWith("\n") || content.endsWith("\r") -> 1
            else -> 0
        }
        val minLength = content.size - endOfLineLength
        val actualLength = length?.takeIf { it in minLength..content.size } ?: minLength
        return content.copyOf(actualLength)
    }

    private fun InputStream.readUpTo(length: Int): ByteArray {
        // The length comes from the file, so memory is only used for what is actually there
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (output.size() < length) {
            val count = read(buffer, 0, minOf(buffer.size, length - output.size()))
            if (count == -1) {
                break
            }
            output.write(buffer, 0, count)
        }
        return output.toByteArray()
    }

    /** Reads an optional end of line followed by "endstream", returning false if it isn't there */
    private fun InputStream.readStreamEnd(): Boolean {
        var next = read()
        if (next == '\r'.code) {
            next = read()
        }
        if (next == '\n'.code) {
            next = read()
        }
        for ((index, char) in "endstream".withIndex()) {
            if (index > 0) {
                next = read()
            }
            if (next != char.code) {
                return false
            }
        }
        return true
    }

    private fun ByteArray.endsWith(text: String): Boolean {
        return takeLast(text.length) == text.toByteArray().toList()
    }

    private fun parseValues(value: String): List<PDFValue> {
        return PDFValueParser(value).parse()
    }
}
