package com.kylecorry.andromeda.wkt

import com.kylecorry.lynx.edgeDouble
import com.kylecorry.lynx.edgeInt
import com.kylecorry.lynx.forRandom
import org.junit.jupiter.api.Test
import kotlin.random.Random

/**
 * Writing and reading the well known text of a coordinate reference system.
 * Generated: trees of sections, strings and numbers, and text which is not valid.
 */
class CRSWellKnownTextPropertyTest {

    private fun Random.letters(length: IntRange): String {
        return List(edgeInt(length)) { "ABCxyz_".random(this) }.joinToString("")
    }

    // Includes the characters which mean something outside of a string
    private fun Random.string(): String {
        return List(edgeInt(0..6)) { listOf("a", " ", "\"", "[", "]", ",", "1", "é").random(this) }
            .joinToString("")
    }

    private fun Random.value(depth: Int): WKTValue {
        return when (nextInt(if (depth < 3) 3 else 2)) {
            0 -> WKTString(string())
            1 -> WKTNumber(edgeDouble(-1.0e12, 1.0e12))
            else -> section(depth + 1)
        }
    }

    private fun Random.section(depth: Int): WKTSection {
        // Names start with a letter
        return WKTSection("A" + letters(0..5), List(edgeInt(0..4)) { value(depth) })
    }

    @Test
    fun `written text reads back unchanged`() {
        forRandom(500) { section(depth = 1) }.holds { section ->
            CRSWellKnownTextConvert.toWKT(CRSWellKnownTextConvert.fromWKT(section)) == section
        }
    }

    @Test
    fun `any text can be parsed without failing`() {
        val tokens = listOf("A", "[", "]", ",", "\"", " ", "\n", "1", ".", "-", "e")
        forRandom(1000) {
            List(edgeInt(0..15)) { tokens.random(this) }.joinToString("")
        }.holds { text ->
            CRSWellKnownTextConvert.toWKT(text)
            true
        }
    }
}
