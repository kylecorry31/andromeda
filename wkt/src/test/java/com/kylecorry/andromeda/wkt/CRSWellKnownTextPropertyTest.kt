package com.kylecorry.andromeda.wkt

import com.kylecorry.lynx.Sample
import com.kylecorry.lynx.anyDouble
import com.kylecorry.lynx.anyInt
import com.kylecorry.lynx.anyList
import com.kylecorry.lynx.anyString
import com.kylecorry.lynx.anyValue
import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.value
import com.kylecorry.lynx.passesChecks
import org.junit.jupiter.api.Test

/**
 * Writing and reading the well known text of a coordinate reference system.
 * Generated: trees of sections, strings and numbers, and text which is not valid.
 */
class CRSWellKnownTextPropertyTest {

    // Names start with a letter
    private fun anyName() = anyValue {
        "A" + anyString(0..5, "ABCxyz_".map { it.toString() }).value
    }

    // Includes the characters which mean something outside of a string
    private fun anyText() = anyString(0..6, listOf("a", " ", "\"", "[", "]", ",", "1", "é"))

    // Adding zero turns negative zero into zero, which is the same number and is written without the sign
    private fun anyNumber() = anyValue { anyDouble(-1.0e12, 1.0e12).value + 0.0 }

    // Sections are only nested three deep
    private fun anyWKTValue(depth: Int): Sample<WKTValue, (WKTValue) -> Boolean> = anyValue {
        when (anyInt(0, if (depth < 3) 2 else 1, favorEdgeCases = false).value) {
            0 -> WKTString(anyText().value)
            1 -> WKTNumber(anyNumber().value)
            else -> anySection(depth + 1).value
        }
    }

    private fun anySection(depth: Int): Sample<WKTSection, (WKTSection) -> Boolean> = anyValue {
        WKTSection(anyName().value, anyList(anyWKTValue(depth), 0..4).value)
    }

    // Made of the parts of well known text, so that it is often nearly valid
    private fun anyInvalidText() = anyString(0..15, listOf("A", "[", "]", ",", "\"", " ", "\n", "1", ".", "-", "e"))

    @Test
    fun `written text reads back unchanged`() {
        checkThat(anySection(depth = 1)).satisfies { section ->
            CRSWellKnownTextConvert.toWKT(CRSWellKnownTextConvert.fromWKT(section)) == section
        }
    }

    @Test
    fun `any text can be parsed without failing`() {
        checkThat(anyInvalidText()).passesChecks { text ->
            CRSWellKnownTextConvert.toWKT(text)
        }
    }
}
