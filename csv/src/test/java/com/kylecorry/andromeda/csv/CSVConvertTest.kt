package com.kylecorry.andromeda.csv

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource
import java.util.stream.Stream

internal class CSVConvertTest {

    @Test
    fun toCSV() {
        val data = listOf(
            listOf("Number", "Decimal", "String", "Escape"),
            listOf(1, 3.14, "Test", "Testing, \"123\""),
            listOf(2, 4.14, "Test1", "Testing1, \"123\""),
            listOf(3, 5.14, "Tes\nt2", "Testing2, \"123\"")
        )

        val actual = CSVConvert.toCSV(data)
        val expected = "Number,Decimal,String,Escape\r\n1,3.14,Test,\"Testing, \"\"123\"\"\"\r\n2,4.14,Test1,\"Testing1, \"\"123\"\"\"\r\n3,5.14,\"Tes\nt2\",\"Testing2, \"\"123\"\"\"\r\n"

        assertEquals(expected, actual)

    }

    @Test
    fun parse() {
        val csv = "Number,Decimal,String,Escape,Notes\r\n" +
            "1,3.14,Test,\"Testing, \"\"123\"\"\",\"Simple note\"\r\n" +
            "\"2\",\"4.14\",\"Test1\",\"Testing1, \"\"123\"\"\",\"\"\"Quoted note\"\"\"\r\n" +
            "3,5.14,\"Tes\nt2\",\"Testing2, \"\"123\"\"\",\"Line one\r\nline two\""

        val expected = listOf(
            listOf("Number", "Decimal", "String", "Escape", "Notes"),
            listOf("1", "3.14", "Test", "Testing, \"123\"", "Simple note"),
            listOf("2", "4.14", "Test1", "Testing1, \"123\"", "\"Quoted note\""),
            listOf("3", "5.14", "Tes\nt2", "Testing2, \"123\"", "Line one\r\nline two")
        )

        val actual = CSVConvert.parse(csv)

        assertEquals(expected, actual)
    }

    @ParameterizedTest
    @MethodSource("provideEmptyValues")
    fun parseEmptyValues(csv: String, expected: List<List<String>>) {
        assertEquals(expected, CSVConvert.parse(csv))
    }

    companion object {
        @JvmStatic
        fun provideEmptyValues(): Stream<Arguments> {
            return Stream.of(
                Arguments.of("", emptyList<List<String>>()),
                Arguments.of("a,b,", listOf(listOf("a", "b", ""))),
                Arguments.of("a,b,\n", listOf(listOf("a", "b", ""))),
                Arguments.of("a,\"\"", listOf(listOf("a", ""))),
                Arguments.of("a\n\"\"", listOf(listOf("a"), listOf(""))),
                Arguments.of("a\n\nb", listOf(listOf("a"), listOf(""), listOf("b"))),
                Arguments.of("a\r\n\r\nb\r\n", listOf(listOf("a"), listOf(""), listOf("b"))),
                Arguments.of("a\rb\r", listOf(listOf("a"), listOf("b"))),
            )
        }
    }
}
