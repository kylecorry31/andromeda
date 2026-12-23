package com.kylecorry.andromeda.wkt

import org.junit.jupiter.api.Assertions.*

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.function.ThrowingSupplier
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource
import java.time.Duration
import java.util.stream.Stream

internal class CRSWellKnownTextConvertTest {

    @Test
    fun toWKTString() {
        val str = "\"Test\""
        val expected = WKTString("Test")
        val actual = CRSWellKnownTextConvert.toWKT(str)
        assertEquals(expected, actual)
    }

    @Test
    fun toWKTNumberNegative() {
        val str = "-1.22"
        val expected = WKTNumber(-1.22)
        val actual = CRSWellKnownTextConvert.toWKT(str)
        assertEquals(expected, actual)
    }

    @Test
    fun toWKTNumber() {
        val str = "1.22"
        val expected = WKTNumber(1.22)
        val actual = CRSWellKnownTextConvert.toWKT(str)
        assertEquals(expected, actual)
    }

    @Test
    fun toWKT() {
        val str = "S1[\"St1\",1.2,100.0,S2[\"St2\",S3[]]]"
        val expected = WKTSection(
            "S1", listOf(
                WKTString("St1"),
                WKTNumber(1.2),
                WKTNumber(100.0),
                WKTSection(
                    "S2", listOf(
                        WKTString("St2"),
                        WKTSection("S3", emptyList())
                    )
                )
            )
        )

        val actual = CRSWellKnownTextConvert.toWKT(str)
        assertEquals(expected, actual)
    }

    @Test
    fun fromWKT() {
        val expected = "S1[\"St1\",1.2,100.0,S2[\"St2\",S3[]]]"

        val wkt = WKTSection(
            "S1", listOf(
                WKTString("St1"),
                WKTNumber(1.2),
                WKTNumber(100.0),
                WKTSection(
                    "S2", listOf(
                        WKTString("St2"),
                        WKTSection("S3", emptyList())
                    )
                )
            )
        )

        val formatted = CRSWellKnownTextConvert.fromWKT(wkt)

        assertEquals(expected, formatted)
    }

    @ParameterizedTest
    @MethodSource("provideMalformed")
    fun toWKTMalformed(text: String, expected: WKTValue) {
        val actual = assertTimeoutPreemptively(Duration.ofSeconds(5), ThrowingSupplier {
            CRSWellKnownTextConvert.toWKT(text)
        })
        assertEquals(expected, actual)
    }

    @Test
    fun toWKTEnumValues() {
        val actual = CRSWellKnownTextConvert.toWKT(
            """PROJCS[AXIS["E",EAST],AXIS["N",NORTH,1],AUTHORITY["EPSG","32633"]]"""
        )
        val expected = section(
            "PROJCS",
            section("AXIS", WKTString("E"), section("EAST")),
            section("AXIS", WKTString("N"), section("NORTH"), WKTNumber(1.0)),
            section("AUTHORITY", WKTString("EPSG"), WKTString("32633"))
        )
        assertEquals(expected, actual)
    }

    companion object {
        private fun section(name: String, vararg values: WKTValue) =
            WKTSection(name, values.toList())

        @JvmStatic
        fun provideMalformed(): Stream<Arguments> {
            return Stream.of(
                Arguments.of("A[B[],C", section("A", section("B"), section("C"))),
                Arguments.of("PROJCS[\"x\"", section("PROJCS", WKTString("x"))),
                Arguments.of("A[B", section("A", section("B"))),
                Arguments.of("A", section("A")),
                Arguments.of("A]", section("A")),
            )
        }
    }
}
