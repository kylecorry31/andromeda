package com.kylecorry.andromeda.pdf

import com.kylecorry.andromeda.core.units.PixelCoordinate
import com.kylecorry.sol.units.Coordinate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource
import java.util.stream.Stream

internal class GeospatialPDFParserTest {

    @ParameterizedTest
    @MethodSource("provideMissingWkt")
    fun parseWithoutWkt(measureGcs: String, gcsObject: String) {
        val metadata = GeospatialPDFParser().parse(pdf(measureGcs, gcsObject).byteInputStream())

        assertEquals(4, metadata?.points?.size)
        assertNull(metadata?.projection)
    }

    @Test
    fun parseWithWkt() {
        val wkt = "PROJCS[\"WGS 84 / UTM zone 33N\",GEOGCS[\"WGS 84\",DATUM[\"WGS_1984\"," +
                "SPHEROID[\"WGS 84\",6378137,298.257223563]],PRIMEM[\"Greenwich\",0]]," +
                "PROJECTION[\"Transverse_Mercator\"]]"
        val metadata = GeospatialPDFParser().parse(
            pdf("/GCS 4 0 R", "4 0 obj\n<< /Type /PROJCS /WKT ($wkt) >>\nendobj").byteInputStream()
        )

        assertEquals(4, metadata?.points?.size)
        assertEquals("Transverse_Mercator", metadata?.projection?.projection)
    }

    @ParameterizedTest
    @MethodSource("provideObjectStreams")
    fun parseObjectStreams(objects: String) {
        val metadata = GeospatialPDFParser().parse("%PDF-1.7\n$objects\n%%EOF".byteInputStream())

        assertEquals(
            listOf(
                PixelCoordinate(100f, 100f) to Coordinate(10.0, 20.0),
                PixelCoordinate(500f, 100f) to Coordinate(10.0, 21.0),
                PixelCoordinate(500f, 700f) to Coordinate(11.0, 21.0),
                PixelCoordinate(100f, 700f) to Coordinate(11.0, 20.0)
            ),
            metadata?.points
        )
    }

    private fun pdf(measureGcs: String, gcsObject: String) = """%PDF-1.7
1 0 obj
<< /Type /Page /MediaBox [0 0 612 792] /VP [2 0 R] >>
endobj
2 0 obj
<< /Type /Viewport /BBox [0 0 612 792] /Measure 3 0 R >>
endobj
3 0 obj
<< /Type /Measure /Subtype /GEO /Bounds [0 1 0 0 1 0 1 1] /GPTS [10 20 11 20 11 21 10 21] /LPTS [0 1 0 0 1 0 1 1] $measureGcs >>
endobj
$gcsObject
%%EOF
"""

    companion object {
        private const val MEASURE =
            "<</Type /Measure /Subtype /GEO /GPTS [10 20 10 21 11 21 11 20] /LPTS [0 0 1 0 1 1 0 1]>>"
        private const val MAP = "<</Type /Viewport /BBox [100 100 500 700] /Measure $MEASURE>>"
        private const val MEDIA_BOX = "/MediaBox [0 0 612 800]"

        private fun obj(id: Int, content: String) = "$id 0 obj\n$content\nendobj"

        private fun objectStream(separator: String): String {
            val page = "<</Type /Page /VP [3 0 R] $MEDIA_BOX>>"
            val header = "2 0${separator}3 ${page.length + 1}$separator"
            val length = header.length + page.length + 1 + MAP.length
            return obj(
                9,
                "<</Type /ObjStm /N 2 /First ${header.length} /Length $length>>\nstream\n$header$page\n$MAP\nendstream"
            )
        }

        @JvmStatic
        fun provideObjectStreams(): Stream<String> {
            return Stream.of(
                objectStream(" "),
                objectStream("\n"),
                objectStream("\r\n"),
            )
        }

        @JvmStatic
        fun provideMissingWkt(): Stream<Arguments> {
            return Stream.of(
                Arguments.of("", ""),
                Arguments.of("/GCS 4 0 R", "4 0 obj\n<< /Type /PROJCS /EPSG 32633 >>\nendobj"),
                Arguments.of("/GCS 4 0 R", "4 0 obj\n<< /Type /PROJCS /WKT () >>\nendobj"),
            )
        }
    }
}
