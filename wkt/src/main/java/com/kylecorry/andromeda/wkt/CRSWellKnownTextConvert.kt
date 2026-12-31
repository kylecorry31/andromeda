package com.kylecorry.andromeda.wkt

import com.kylecorry.andromeda.core.math.DecimalFormatter
import java.io.InputStream

object CRSWellKnownTextConvert {

    private val sectionNameTerminals = charArrayOf('[', ']', ',')
    private val numberRegex = Regex("[+-]?([0-9]+\\.?[0-9]*|\\.[0-9]+)([eE][+-]?[0-9]+)?")

    fun toWKT(data: String): WKTValue? {
        if (data.isEmpty()) {
            return null
        }

        if (data[0] == '"') {
            return readNextString(data).first
        }

        return (readNextNumber(data) ?: readNextSection(data)).first
    }

    fun toWKT(stream: InputStream): WKTValue? {
        // TODO: Make the parser more memory efficient
        return toWKT(stream.reader().readText())
    }

    private fun readNextSection(data: String): Pair<WKTValue, String> {
        val name = data.takeWhile { it !in sectionNameTerminals }

        // Values without brackets (ex. enums) leave the terminal for the parent section
        if (data.getOrNull(name.length) != '[') {
            return WKTSection(name, emptyList()) to data.substring(name.length)
        }

        val wkt = mutableListOf<WKTValue>()

        var text = data.substring(name.length + 1)

        while (text.isNotEmpty()) {
            val number = readNextNumber(text)
            if (text[0] == '"') {
                val value = readNextString(text)
                wkt.add(value.first)
                text = value.second
            } else if (number != null) {
                wkt.add(number.first)
                text = number.second
            } else if (text[0].isLetter()) {
                val value = readNextSection(text)
                wkt.add(value.first)
                text = value.second
            } else if (text[0] == ']') {
                break
            } else {
                text = text.substring(1)
            }
        }

        if (text.isEmpty()) {
            return WKTSection(name, wkt) to text
        }

        return WKTSection(name, wkt) to text.substring(1)
    }

    fun fromWKT(wkt: WKTValue): String {
        return when (wkt) {
            is WKTString -> fromWKTString(wkt)
            is WKTNumber -> fromWKTNumber(wkt)
            is WKTSection -> fromWKTSection(wkt)
            else -> ""
        }
    }

    // Assumes it starts on a "
    private fun readNextString(text: String): Pair<WKTValue, String> {
        val value = StringBuilder()
        var index = 1
        while (index < text.length) {
            if (text[index] == '"') {
                // WHY: WKT writes a quote inside of a string as two quotes
                if (text.getOrNull(index + 1) != '"') {
                    return WKTString(value.toString()) to text.substring(index + 1)
                }
                index++
            }
            value.append(text[index])
            index++
        }
        return WKTString("") to text.substring(1)
    }

    private fun readNextNumber(text: String): Pair<WKTValue, String>? {
        val number = numberRegex.matchAt(text, 0)?.value ?: return null
        return WKTNumber(number.toDouble()) to text.substring(number.length)
    }

    private fun fromWKTString(wkt: WKTString): String {
        return "\"${wkt.value.replace("\"", "\"\"")}\""
    }

    private fun fromWKTNumber(wkt: WKTNumber): String {
        return DecimalFormatter.toPlainString(wkt.value)
    }

    private fun fromWKTSection(wkt: WKTSection): String {
        return "${wkt.name}[${wkt.values.joinToString(",") { fromWKT(it) }}]"
    }


}