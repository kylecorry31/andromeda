package com.kylecorry.andromeda.pdf

import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.edgeCaseInt
import com.kylecorry.lynx.everySample
import org.junit.jupiter.api.Test
import kotlin.random.Random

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

    private fun Random.space(): String = listOf(" ", "\n", "\r\n", "\r", "\t", "  ").random(this)

    private fun Random.optionalSpace(): String = if (nextBoolean()) "" else space()

    private fun Random.letters(length: IntRange): String {
        return List(edgeCaseInt(length)) { "abcXYZ019".random(this) }.joinToString("")
    }

    /** The contents of a literal string: its brackets are balanced or escaped */
    private fun Random.literalContent(depth: Int = 0): String {
        return List(edgeCaseInt(0..5)) {
            when (nextInt(8)) {
                0 -> "\\("
                1 -> "\\)"
                2 -> "\\\\"
                3 -> if (depth < 2) "(${literalContent(depth + 1)})" else "b"
                else -> stringCharacters.random(this)
            }
        }.joinToString("")
    }

    private fun Random.number(): Written {
        val whole = edgeCaseInt(0..100000).toString()
        val fraction = edgeCaseInt(0..999).toString()
        val digits = listOf(whole, "$whole.$fraction", ".$fraction", "$whole.").random(this)
        val text = listOf("", "+", "-").random(this) + digits
        return Written(PDFValue.PDFNumber(text.toDouble()), text)
    }

    private fun Random.simpleValue(): Written {
        return when (nextInt(7)) {
            0 -> letters(1..4).let { Written(PDFValue.PDFName(it), "/$it") }
            1 -> number()
            2 -> nextBoolean().let { Written(PDFValue.PDFBoolean(it), it.toString()) }
            3 -> Written(PDFValue.PDFNull(), "null")
            4 -> literalContent().let { Written(PDFValue.PDFString(it), "($it)") }
            5 -> {
                val hex = List(edgeCaseInt(0..6)) { "0123456789ABCDEF".random(this) }.joinToString("")
                Written(PDFValue.PDFString(hex, isHex = true), "<$hex>")
            }

            else -> {
                val id = edgeCaseInt(0..999)
                val generation = edgeCaseInt(0..9)
                Written(PDFValue.PDFIndirectObject(id, generation), "$id${space()}$generation${space()}R")
            }
        }
    }

    private fun Random.value(depth: Int): Written {
        return when (if (depth < 3) nextInt(6) else 0) {
            4 -> array(depth + 1)
            5 -> dictionary(depth + 1)
            else -> simpleValue()
        }
    }

    // Tokens which start or end with a delimiter don't need a space between them
    private fun Random.join(first: String, second: String): String {
        val isDelimited = first.lastOrNull() in listOf(null, ']', ')', '>', '[') ||
                second.firstOrNull() in listOf(null, '/', '[', '(', '<', ']', '>')
        return first + (if (isDelimited) optionalSpace() else space()) + second
    }

    private fun Random.array(depth: Int): Written {
        val items = List(edgeCaseInt(0..4)) { value(depth) }
        val text = items.fold("[") { text, item -> join(text, item.text) }
        return Written(PDFValue.PDFArray(items.map { it.value }), join(text, "]"))
    }

    private fun Random.dictionary(depth: Int): Written {
        // Names are not case sensitive, so two keys can't differ only in case
        val keys = List(edgeCaseInt(0..4)) { letters(1..4) }.distinctBy { it.lowercase() }
        val entries = keys.map { PDFValue.PDFName(it) to value(depth) }
        val text = entries.fold("<<") { text, (key, value) -> join(join(text, key.name), value.text) }
        return Written(
            PDFValue.PDFDictionary(entries.associate { it.first to it.second.value }),
            join(text, ">>")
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

    @Test
    fun `values are parsed the same however they are spaced`() {
        checkThat(everySample(500) { dictionary(depth = 1) }).satisfies { dictionary ->
            parseBody(dictionary.text).map { plain(it) } == listOf(plain(dictionary.value))
        }
    }

    @Test
    fun `written values read back unchanged`() {
        checkThat(everySample(500) { dictionary(depth = 1).value }).satisfies { dictionary ->
            rewrite(dictionary).map { plain(it) } == listOf(plain(dictionary))
        }
    }

    // Unbalanced brackets must be escaped to be written, so those strings don't read back unchanged
    @Test
    fun `no string can change the values written after it`() {
        val characters = stringCharacters + listOf("(", ")", "\\")
        checkThat(everySample(500) {
            List(edgeCaseInt(0..8)) { characters.random(this) }.joinToString("")
        }).satisfies { text ->
            val dictionary = dictionaryOf("A" to PDFValue.PDFString(text), "B" to PDFValue.PDFNumber(1))
            val read = rewrite(dictionary).single() as PDFValue.PDFDictionary
            read["A"] is PDFValue.PDFString && plain(read["B"]!!) == 1.0 && read.properties.size == 2
        }
    }

    // Brackets and backslashes are left out, since they change where a string ends
    @Test
    fun `no byte of a string is lost, even if it is not UTF-8`() {
        val bytes = (0..255).filter { it.toChar() !in "()\\" }
        // Weighted towards the bytes of multi byte UTF-8 characters
        checkThat(everySample(500) {
            ByteArray(edgeCaseInt(0..8)) { listOf(97, 0xC3, 0xA9, bytes.random(this)).random(this).toByte() }
        }).satisfies { content ->
            val pdf = "1 0 obj\n<</A (".toByteArray() + content + ")>>\nendobj\n".toByteArray()
            val dictionary = parse(pdf).single().content.single() as PDFValue.PDFDictionary
            val read = (dictionary["A"] as PDFValue.PDFString).value
            read.toByteArray().contentEquals(content) || read.toByteArray(Charsets.ISO_8859_1).contentEquals(content)
        }
    }

    @Test
    fun `written streams read back unchanged`() {
        // Weighted towards the line endings and words around which the stream starts and ends
        val pieces = listOf("\n", "\r", " ", "\u0000", "endstream", "endobj", "stream\n", "(")
        checkThat(everySample(300) {
            List(edgeCaseInt(0..8)) {
                if (nextBoolean()) pieces.random(this).toByteArray() else byteArrayOf(nextInt(256).toByte())
            }.fold(ByteArray(0), ByteArray::plus)
        }).satisfies { bytes ->
            val dictionary = dictionaryOf("Length" to PDFValue.PDFNumber(bytes.size))
            val read = rewrite(dictionary, PDFValue.PDFStream(bytes)).last()
            read == PDFValue.PDFStream(bytes)
        }
    }

    @Test
    fun `text in a comment does not change where an object ends`() {
        val pieces = listOf("(", ")", "\\", "endobj", "stream", " ", "a")
        checkThat(everySample(300) {
            List(edgeCaseInt(0..6)) { pieces.random(this) }.joinToString("")
        }).satisfies { comment ->
            val objects = parse("1 0 obj\n<</A 1 %$comment\n>>\nendobj\n2 0 obj\n2\nendobj\n".toByteArray())
            objects.map { it.id } == listOf(1, 2)
        }
    }

    // Broken files must not hide the objects which follow the broken one. "endobj" is removed from the
    // string, since it can't then be told which one ends the object.
    @Test
    fun `an unclosed string does not lose the objects after it`() {
        checkThat(everySample(200) { literalContent().replace("endobj", "") }).satisfies { content ->
            val objects = parse("1 0 obj\n<</A ($content>>\nendobj\n2 0 obj\n2\nendobj\n".toByteArray())
            objects.map { it.id } == listOf(1, 2)
        }
    }

    @Test
    fun `any text can be parsed without failing`() {
        val tokens = listOf("<<", ">>", "<", ">", "[", "]", "(", ")", "\\", "/", " ", "\n", "a", "1", "0", "R", ".", "-", "+", "true", "null", "%")
        checkThat(everySample(1000) {
            List(edgeCaseInt(0..15)) { tokens.random(this) }.joinToString("")
        }).satisfies { text ->
            parseBody(text)
            true
        }
    }
}
