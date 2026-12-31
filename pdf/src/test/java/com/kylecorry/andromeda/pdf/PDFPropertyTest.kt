package com.kylecorry.andromeda.pdf

import com.kylecorry.lynx.Sample
import com.kylecorry.lynx.anyBoolean
import com.kylecorry.lynx.anyByte
import com.kylecorry.lynx.anyElement
import com.kylecorry.lynx.anyInt
import com.kylecorry.lynx.anyList
import com.kylecorry.lynx.anyOf
import com.kylecorry.lynx.anyString
import com.kylecorry.lynx.anyValue
import com.kylecorry.lynx.anyWeighted
import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.value
import com.kylecorry.lynx.passesChecks
import org.junit.jupiter.api.Test

/**
 * Parsing PDF objects and writing them back.
 * Generated: dictionaries of nested values, written by hand with any spacing the PDF format allows or
 * written by the serializer, plus streams and text which is not valid PDF.
 */
class PDFPropertyTest {

    /** A value and one way of writing it */
    private data class Written(val value: PDFValue, val text: String)

    // Includes the delimiters, escapes, a non-ASCII letter and the words which end objects and start streams
    private val stringCharacters =
        listOf("a", "1", " ", "/", "<", ">", "<<", ">>", "[", "]", "é", "R", "\n", "%", "endobj", "stream\n")

    private fun anySpace() = anyOf(" ", "\n", "\r\n", "\r", "\t", "  ")

    private fun anyOptionalSpace() = anyValue { if (anyBoolean().value) "" else anySpace().value }

    private fun anyLetters(length: IntRange) = anyString(length, "abcXYZ019".map { it.toString() })

    /** The contents of a literal string: its brackets are balanced or escaped */
    private fun anyLiteralContent(depth: Int = 0): Sample<String, (String) -> Boolean> = anyValue {
        val anyPiece = anyValue {
            when (anyInt(0, 7, favorEdgeCases = false).value) {
                0 -> "\\("
                1 -> "\\)"
                2 -> "\\\\"
                3 -> if (depth < 2) "(${anyLiteralContent(depth + 1).value})" else "b"
                else -> anyElement(stringCharacters).value
            }
        }
        anyList(anyPiece, 0..5).value.joinToString("")
    }

    private fun anyNumber() = anyValue {
        val whole = anyInt(0, 100000).value.toString()
        val fraction = anyInt(0, 999).value.toString()
        val digits = anyOf(whole, "$whole.$fraction", ".$fraction", "$whole.").value
        val text = anyOf("", "+", "-").value + digits
        Written(PDFValue.PDFNumber(text.toDouble()), text)
    }

    private fun anySimpleValue() = anyValue {
        when (anyInt(0, 6, favorEdgeCases = false).value) {
            0 -> anyLetters(1..4).value.let { Written(PDFValue.PDFName(it), "/$it") }
            1 -> anyNumber().value
            2 -> anyBoolean().value.let { Written(PDFValue.PDFBoolean(it), it.toString()) }
            3 -> Written(PDFValue.PDFNull(), "null")
            4 -> anyLiteralContent().value.let { Written(PDFValue.PDFString(it), "($it)") }
            5 -> {
                val hex = anyString(0..6, "0123456789ABCDEF".map { it.toString() }).value
                Written(PDFValue.PDFString(hex, isHex = true), "<$hex>")
            }

            else -> {
                val id = anyInt(0, 999).value
                val generation = anyInt(0, 9).value
                val text = "$id${anySpace().value}$generation${anySpace().value}R"
                Written(PDFValue.PDFIndirectObject(id, generation), text)
            }
        }
    }

    // Arrays and dictionaries are only nested three deep
    private fun anyWritten(depth: Int): Sample<Written, (Written) -> Boolean> = anyValue {
        when (if (depth < 3) anyInt(0, 5, favorEdgeCases = false).value else 0) {
            4 -> anyArray(depth + 1).value
            5 -> anyDictionary(depth + 1).value
            else -> anySimpleValue().value
        }
    }

    // Tokens which start or end with a delimiter don't need a space between them
    private fun anyJoined(first: String, second: String) = anyValue {
        val isDelimited = first.lastOrNull() in listOf(null, ']', ')', '>', '[') ||
                second.firstOrNull() in listOf(null, '/', '[', '(', '<', ']', '>')
        first + (if (isDelimited) anyOptionalSpace() else anySpace()).value + second
    }

    private fun anyArray(depth: Int): Sample<Written, (Written) -> Boolean> = anyValue {
        val items = anyList(anyWritten(depth), 0..4).value
        val text = items.fold("[") { text, item -> anyJoined(text, item.text).value }
        Written(PDFValue.PDFArray(items.map { it.value }), anyJoined(text, "]").value)
    }

    private fun anyDictionary(depth: Int): Sample<Written, (Written) -> Boolean> = anyValue {
        // Names are not case sensitive, so two keys can't differ only in case
        val keys = anyList(anyLetters(1..4), 0..4).value.distinctBy { it.lowercase() }
        val entries = keys.map { PDFValue.PDFName(it) to anyWritten(depth).value }
        val text = entries.fold("<<") { text, (key, value) ->
            anyJoined(anyJoined(text, key.name).value, value.text).value
        }
        Written(
            PDFValue.PDFDictionary(entries.associate { it.first to it.second.value }),
            anyJoined(text, ">>").value
        )
    }

    /** Values as plain data, so numbers of different types can be compared and failures can be read */
    private fun plain(value: PDFValue): Any? {
        return when (value) {
            is PDFValue.PDFName -> value.name
            // Negative zero is the same number as zero
            is PDFValue.PDFNumber -> value.value.toDouble() + 0.0
            is PDFValue.PDFBoolean -> value.value
            is PDFValue.PDFNull -> null
            is PDFValue.PDFString -> (if (value.isHex) "hex" else "string") to value.value
            is PDFValue.PDFIndirectObject -> "reference" to (value.id to value.generation)
            is PDFValue.PDFArray -> value.values.map { plain(it) }
            is PDFValue.PDFDictionary -> value.properties.entries.associate { it.key.name to plain(it.value) }
            is PDFValue.PDFStream -> "stream" to value.content.toList()
            else -> value
        }
    }

    private fun parse(pdf: ByteArray): List<PDFValue.PDFObject> {
        return PdfConvert.fromPDF(pdf.inputStream())
    }

    private fun parseBody(body: String): List<PDFValue> {
        return parse("1 0 obj\n$body\nendobj\n".toByteArray()).single().content
    }

    /** Writes the values as object 1 of a document and reads them back */
    private fun rewrite(vararg values: PDFValue): List<PDFValue> {
        val catalog = PDFValue.PDFObject(
            2, 0, listOf(PDFValue.PDFDictionary(mapOf(PDFValue.PDFName("Type") to PDFValue.PDFName("Catalog"))))
        )
        val document = PDFValue.PDFObject(1, 0, values.toList())
        val output = java.io.ByteArrayOutputStream()
        PdfConvert.toPDF(listOf(document, catalog), output)
        return parse(output.toByteArray()).first { it.id == 1 }.content
    }

    private fun dictionaryOf(vararg entries: Pair<String, PDFValue>): PDFValue.PDFDictionary {
        return PDFValue.PDFDictionary(entries.associate { PDFValue.PDFName(it.first) to it.second })
    }

    private fun anyPDFDictionary() = anyValue { anyDictionary(depth = 1).value.value }

    // Also has brackets and backslashes which are not balanced or escaped
    private fun anyUnbalancedText() = anyString(0..8, stringCharacters + listOf("(", ")", "\\"))

    // Brackets and backslashes are left out, since they change where a string ends. Weighted towards the
    // bytes of multi byte UTF-8 characters
    private fun anyStringBytes() = anyValue {
        val bytes = (0..255).filter { it.toChar() !in "()\\" }
        val anyContentByte = anyWeighted(3 to anyOf(97, 0xC3, 0xA9), 1 to anyElement(bytes))
        anyList(anyContentByte, 0..8).value.map { it.toByte() }.toByteArray()
    }

    // Weighted towards the line endings and words around which the stream starts and ends
    private fun anyStreamContent() = anyValue {
        val pieces = listOf("\n", "\r", " ", "\u0000", "endstream", "endobj", "stream\n", "(")
        val anyPiece = anyWeighted(
            1 to anyValue { anyElement(pieces).value.toByteArray() },
            1 to anyValue { byteArrayOf(anyByte(favorEdgeCases = false).value) }
        )
        anyList(anyPiece, 0..8).value.fold(ByteArray(0), ByteArray::plus)
    }

    private fun anyComment() = anyString(0..6, listOf("(", ")", "\\", "endobj", "stream", " ", "a"))

    // "endobj" is removed, since it can't then be told which one ends the object
    private fun anyUnclosedContent() = anyValue { anyLiteralContent().value.replace("endobj", "") }

    // Made of the parts of PDF objects, so that it is often nearly valid
    private fun anyInvalidBody() = anyString(
        0..15,
        listOf("<<", ">>", "<", ">", "[", "]", "(", ")", "\\", "/", " ", "\n", "a", "1", "0", "R", ".", "-", "+", "true", "null", "%")
    )

    @Test
    fun `values are parsed the same however they are spaced`() {
        checkThat(anyDictionary(depth = 1)).satisfies { dictionary ->
            parseBody(dictionary.text).map { plain(it) } == listOf(plain(dictionary.value))
        }
    }

    @Test
    fun `written values read back unchanged`() {
        checkThat(anyPDFDictionary()).satisfies { dictionary ->
            rewrite(dictionary).map { plain(it) } == listOf(plain(dictionary))
        }
    }

    // Unbalanced brackets must be escaped to be written, so those strings don't read back unchanged
    @Test
    fun `no string can change the values written after it`() {
        checkThat(anyUnbalancedText()).satisfies { text ->
            val dictionary = dictionaryOf("A" to PDFValue.PDFString(text), "B" to PDFValue.PDFNumber(1))
            val read = rewrite(dictionary).single() as PDFValue.PDFDictionary
            read["A"] is PDFValue.PDFString && plain(read["B"]!!) == 1.0 && read.properties.size == 2
        }
    }

    // Brackets and backslashes are left out, since they change where a string ends
    @Test
    fun `no byte of a string is lost, even if it is not UTF-8`() {
        checkThat(anyStringBytes()).satisfies { content ->
            val pdf = "1 0 obj\n<</A (".toByteArray() + content + ")>>\nendobj\n".toByteArray()
            val dictionary = parse(pdf).single().content.single() as PDFValue.PDFDictionary
            val read = (dictionary["A"] as PDFValue.PDFString).value
            read.toByteArray().contentEquals(content) || read.toByteArray(Charsets.ISO_8859_1).contentEquals(content)
        }
    }

    @Test
    fun `written streams read back unchanged`() {
        checkThat(anyStreamContent()).satisfies { bytes ->
            val dictionary = dictionaryOf("Length" to PDFValue.PDFNumber(bytes.size))
            val read = rewrite(dictionary, PDFValue.PDFStream(bytes)).last()
            read == PDFValue.PDFStream(bytes)
        }
    }

    @Test
    fun `text in a comment does not change where an object ends`() {
        checkThat(anyComment()).satisfies { comment ->
            val objects = parse("1 0 obj\n<</A 1 %$comment\n>>\nendobj\n2 0 obj\n2\nendobj\n".toByteArray())
            objects.map { it.id } == listOf(1, 2)
        }
    }

    // Broken files must not hide the objects which follow the broken one
    @Test
    fun `an unclosed string does not lose the objects after it`() {
        checkThat(anyUnclosedContent()).satisfies { content ->
            val objects = parse("1 0 obj\n<</A ($content>>\nendobj\n2 0 obj\n2\nendobj\n".toByteArray())
            objects.map { it.id } == listOf(1, 2)
        }
    }

    @Test
    fun `any text can be parsed without failing`() {
        checkThat(anyInvalidBody()).passesChecks { text ->
            parseBody(text)
        }
    }
}
