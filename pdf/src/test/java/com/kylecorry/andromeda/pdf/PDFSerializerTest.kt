package com.kylecorry.andromeda.pdf

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource
import org.junit.jupiter.params.provider.ValueSource
import java.io.ByteArrayOutputStream
import java.util.stream.Stream


internal class PDFSerializerTest {

    @Test
    fun generate() {
        val pdf = """%PDF-1.3
1 0 obj
<</Type /Catalog /Pages 2 0 R>>
endobj
2 0 obj
<</Type /Pages /Kids [3 0 R] /Count 1>>
endobj
3 0 obj
<</Type /Page /Parent 2 0 R /MediaBox [0 0 200 200] /Contents [4 0 R]>>
endobj
4 0 obj
<</Length 41>>
stream
BT /F1 12 Tf 0 150 Td (Hello World!)Tj ET
endstream
endobj
xref
0 5
0000000000 65535 f 
0000000009 00000 n 
0000000056 00000 n 
0000000111 00000 n 
0000000198 00000 n 
trailer
<<
/Size 5
/Root 1 0 R
>>
startxref
287
%%EOF"""
        val objects = listOf(
            catalog(1, 2),
            pages(2, listOf(3)),
            page(3, 2, 200, 200, listOf(4)),
            text(4, "Hello World!", 0, 150, 12)
        )

        val serializer = PDFSerializer()
        val stream = ByteArrayOutputStream()
        serializer.serialize(objects, stream)
        assertEquals(pdf, stream.toString())
    }

    @ParameterizedTest
    @MethodSource("providePdf")
    fun deserialize(pdf: String, ignoreStreams: Boolean, expected: List<PDFValue.PDFObject>) {
        val serializer = PDFSerializer(ignoreStreams)
        val actual = serializer.deserialize(pdf.byteInputStream())
        assertEquals(expected.size, actual.size)
        for (i in actual.indices) {
            assertEquals(expected[i], actual[i])
        }
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "[<</Type /Viewport /BBox [0 0 1 1]>> <</Type /Viewport /Measure <</Type /Measure>>>>]",
            "[<</Type /Viewport /Name (Legend [1)>> <</Type /Viewport>>]",
            "[<</Type /Viewport /Name (Legend >> \\([1)>> <</Type /Viewport>>]",
        ]
    )
    fun deserializeArrayOfDictionaries(viewports: String) {
        val pdf = "1 0 obj\n<</Type /Page /VP $viewports /MediaBox [0 0 2 2]>>\nendobj\n"

        val page = PDFSerializer().deserialize(pdf.byteInputStream()).single()

        assertEquals(PDFValue.PDFName("/Page"), page.getProperty<PDFValue>("/Type"))
        assertTrue(page.hasProperty("/MediaBox"))
        val types = page.getProperty<PDFValue.PDFArray>("/VP")?.values?.map {
            (it as PDFValue.PDFDictionary)["/Type"]
        }
        assertEquals(List(2) { PDFValue.PDFName("/Viewport") }, types)
    }

    @ParameterizedTest
    @MethodSource("provideStreams")
    fun deserializeStream(properties: String, start: String, content: String, end: String, expected: String) {
        val pdf = "1 0 obj\n<<$properties>>\n${start}${content}${end}\nendobj\n"
        val actual = PDFSerializer().deserialize(pdf.byteInputStream()).single().content.last()
        assertEquals(PDFValue.PDFStream(expected.toByteArray()), actual)
    }

    private fun assertEquals(expected: PDFValue.PDFObject, actual: PDFValue.PDFObject) {
        assertEquals(expected.id, actual.id)
        assertEquals(expected.content, actual.content)
    }


    companion object {

        @JvmStatic
        fun provideStreams(): Stream<Arguments> {
            val padded = "\n\rab\r\n"
            return Stream.of(
                Arguments.of("/Length 6", "stream\n", padded, "endstream", padded),
                Arguments.of("/Length 6", "stream\n", padded, "\nendstream", padded),
                Arguments.of("/Length 6", "stream\r\n", padded, "\r\nendstream", padded),
                Arguments.of("/Length 6", "stream\n", padded, "\rendstream", padded),
                Arguments.of("/Length 2 0 R", "stream\n", padded, "\nendstream", padded),
                Arguments.of("/Length 2 0 R", "stream\n", "ab", "\r\nendstream", "ab"),
                Arguments.of("/Length 2 0 R", "stream\n", "ab", "\rendstream", "ab"),
                Arguments.of("/Length 2 0 R", "stream\n", "ab", "endstream", "ab"),
                // The length is wrong
                Arguments.of("/Length 1", "stream\n", "abc", "\nendstream", "abc"),
                Arguments.of("/Length 100", "stream\n", "abc", "\nendstream", "abc"),
                Arguments.of("/Length -1", "stream\n", "", "\nendstream", ""),
            )
        }

        @JvmStatic
        fun providePdf(): Stream<Arguments> {

            val withStreams = listOf(
                PDFValue.PDFObject(
                    3, 0,
                    listOf(
                        PDFValue.PDFDictionary(
                            mapOf(
                                PDFValue.PDFName("/Author") to PDFValue.PDFString("Kyle"),
                                PDFValue.PDFName("/Creator") to PDFValue.PDFString("CreatedBy")
                            )
                        )
                    ),
                ),
                PDFValue.PDFObject(
                    4, 0,
                    listOf(
                        PDFValue.PDFDictionary(
                            mapOf(
                                PDFValue.PDFName("/Type") to PDFValue.PDFName("/Measure"),
                                PDFValue.PDFName("/Subtype") to PDFValue.PDFName("/GEO"),
                                PDFValue.PDFName("/Reference") to PDFValue.PDFIndirectObject(3, 0)
                            )
                        ),
                        PDFValue.PDFStream("Test stream\nHere".toByteArray())
                    ),
                ),
            )

            val withoutStreams = listOf(
                PDFValue.PDFObject(
                    3, 0,
                    listOf(
                        PDFValue.PDFDictionary(
                            mapOf(
                                PDFValue.PDFName("/Author") to PDFValue.PDFString("Kyle"),
                                PDFValue.PDFName("/Creator") to PDFValue.PDFString("CreatedBy")
                            )
                        )
                    ),
                ),
                PDFValue.PDFObject(
                    4, 0,
                    listOf(
                        PDFValue.PDFDictionary(
                            mapOf(
                                PDFValue.PDFName("/Type") to PDFValue.PDFName("/Measure"),
                                PDFValue.PDFName("/Subtype") to PDFValue.PDFName("/GEO"),
                                PDFValue.PDFName("/Reference") to PDFValue.PDFIndirectObject(3, 0)
                            )
                        )
                    ),
                ),
            )

            return Stream.of(
                Arguments.of(pdf, false, withStreams),
                Arguments.of(formattedPDF, false, withStreams),
                Arguments.of(pdf, true, withoutStreams),
                Arguments.of(formattedPDF, true, withoutStreams),
            )
        }


        private val pdf = """%PDF-1.6
%����
3 0 obj
<< /Author Kyle /Creator CreatedBy >>
endobj
4 0 obj
<< /Type /Measure /Subtype /GEO /Reference 3 0 R >>
stream
Test stream
Here
endstream

endobj"""

        private val formattedPDF = """%PDF-1.6
%����
3 0 obj
<<
/Author Kyle
/Creator CreatedBy
>>
endobj
4 0 obj
<<
/Type /Measure
/Subtype /GEO
/Reference 3 0 R
>>
stream
Test stream
Here
endstream

endobj"""
    }
}