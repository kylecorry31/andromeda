package com.kylecorry.andromeda.pdf

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException

/**
 * Parses the values inside of a PDF object, from [text] which has one character per byte. Invalid or incomplete text does not cause a failure: what
 * can't be understood is skipped or kept as a string.
 */
internal class PDFValueParser(private val text: String) {

    private var position = 0

    fun parse(): List<PDFValue> {
        val values = mutableListOf<PDFValue>()
        while (hasMore()) {
            readValue()?.let { values.add(it) } ?: position++
        }
        return values
    }

    /** Returns null without moving if there is no value here, such as at a stray closing bracket */
    private fun readValue(): PDFValue? {
        return when {
            text.startsWith("<<", position) -> readDictionary()
            text[position] == '<' -> readHexString()
            text[position] == '(' -> readLiteralString()
            text[position] == '[' -> readArray()
            text[position] == '/' -> readName()
            text[position] in DELIMITERS -> null
            else -> readWord()
        }
    }

    private fun readDictionary(): PDFValue.PDFDictionary {
        position += 2
        val properties = mutableMapOf<PDFValue.PDFName, PDFValue>()
        while (hasMore() && !text.startsWith(">>", position)) {
            if (text[position] != '/') {
                readValue() ?: position++
                continue
            }
            val key = readName()
            if (hasMore() && !text.startsWith(">>", position)) {
                readValue()?.let { properties[key] = it }
            }
        }
        position = minOf(position + 2, text.length)
        return PDFValue.PDFDictionary(properties)
    }

    private fun readArray(): PDFValue.PDFArray {
        position++
        val values = mutableListOf<PDFValue>()
        while (hasMore() && text[position] != ']') {
            readValue()?.let { values.add(it) } ?: position++
        }
        position = minOf(position + 1, text.length)
        return PDFValue.PDFArray(values)
    }

    private fun readName(): PDFValue.PDFName {
        val start = position
        position++
        skipRegularCharacters()
        return PDFValue.PDFName(decode(start, position))
    }

    private fun readHexString(): PDFValue.PDFString {
        val start = position + 1
        val end = text.indexOf('>', start).takeIf { it != -1 } ?: text.length
        position = minOf(end + 1, text.length)
        return PDFValue.PDFString(decode(start, end), isHex = true)
    }

    // Escapes are kept as written
    private fun readLiteralString(): PDFValue.PDFString {
        position++
        val start = position
        var depth = 1
        while (position < text.length) {
            when (text[position]) {
                '\\' -> position++
                '(' -> depth++
                ')' -> depth--
            }
            if (depth == 0) {
                break
            }
            position++
        }
        val end = minOf(position, text.length)
        position = minOf(position + 1, text.length)
        return PDFValue.PDFString(decode(start, end))
    }

    private fun readWord(): PDFValue {
        val start = position
        skipRegularCharacters()
        val word = text.substring(start, position)
        return when {
            word == "true" || word == "false" -> PDFValue.PDFBoolean(word.toBoolean())
            word == "null" -> PDFValue.PDFNull()
            NUMBER.matches(word) -> readReference(start) ?: PDFValue.PDFNumber(word.toDouble())
            else -> {
                // Unquoted text can contain spaces
                while (position < text.length && text[position] !in DELIMITERS) {
                    position++
                }
                PDFValue.PDFString(decode(start, position).trim { it in WHITESPACE })
            }
        }
    }

    /** A reference is two whole numbers followed by R */
    private fun readReference(start: Int): PDFValue.PDFIndirectObject? {
        val match = REFERENCE.matchAt(text, start) ?: return null
        val id = match.groupValues[1].toIntOrNull() ?: return null
        val generation = match.groupValues[2].toIntOrNull() ?: return null
        position = match.range.last + 1
        return PDFValue.PDFIndirectObject(id, generation)
    }

    /**
     * Text is written as UTF-8. Other encodings and binary data are kept as one character per byte, so
     * that nothing is lost.
     */
    private fun decode(start: Int, end: Int): String {
        val raw = text.substring(start, end)
        return try {
            Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(raw.toByteArray(Charsets.ISO_8859_1))).toString()
        } catch (_: CharacterCodingException) {
            raw
        }
    }

    /** Skips to the next value, returning false if there isn't one */
    private fun hasMore(): Boolean {
        while (position < text.length) {
            when (text[position]) {
                in WHITESPACE -> position++
                '%' -> while (position < text.length && text[position] != '\n' && text[position] != '\r') {
                    position++
                }

                else -> return true
            }
        }
        return false
    }

    private fun skipRegularCharacters() {
        while (position < text.length && text[position] !in WHITESPACE && text[position] !in DELIMITERS) {
            position++
        }
    }

    companion object {
        private const val WHITESPACE = "\u0000\t\n\u000C\r "
        private const val DELIMITERS = "()<>[]/%"
        private val NUMBER = Regex("[+-]?([0-9]+(\\.[0-9]*)?|\\.[0-9]+)([eE][+-]?[0-9]+)?")
        private val REFERENCE =
            Regex("([0-9]+)[\\x00\\t\\n\\f\\r ]+([0-9]+)[\\x00\\t\\n\\f\\r ]+R(?![^\\x00\\t\\n\\f\\r ()<>\\[\\]/%])")
    }
}
