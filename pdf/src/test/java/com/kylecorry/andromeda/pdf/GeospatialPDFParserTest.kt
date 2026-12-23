package com.kylecorry.andromeda.pdf

import com.kylecorry.andromeda.core.units.PixelCoordinate
import com.kylecorry.sol.units.Coordinate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTimeoutPreemptively
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource
import java.time.Duration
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
    @MethodSource("provideViewports")
    fun parseViewports(objects: String) {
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

    @Test
    fun parseWithoutGeospatialViewport() {
        val pdf = """1 0 obj
<</Type /Page /MediaBox [0 0 612 800] /VP [<</Type /Viewport /BBox [0 0 10 10]>>]>>
endobj"""
        assertNull(GeospatialPDFParser().parse(pdf.byteInputStream()))
    }

    @Test
    fun parseWithCyclicParents() {
        val pdf = page("[$MAP]", "/Parent 5 0 R") + "\n" + obj(5, "<</Type /Pages /Parent 5 0 R>>")
        assertTimeoutPreemptively(Duration.ofSeconds(5)) {
            assertNull(GeospatialPDFParser().parse(pdf.byteInputStream()))
        }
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
        private const val INSET = "<</Type /Viewport /BBox [0 0 50 50] /Measure $MEASURE>>"
        private const val INDIRECT_INSET = "<</Type /Viewport /BBox 5 0 R /Measure $MEASURE>>"
        private const val EMPTY_MAP =
            "<</Type /Viewport /BBox [0 0 612 800] /Measure <</Type /Measure /Subtype /GEO>>>>"
        private const val LEGEND = "<</Type /Viewport /Name (Legend [1) /BBox [0 0 600 90]>>"
        private const val ESCAPED_LEGEND = "<</Type /Viewport /Name (Legend \\([1) /BBox [0 0 600 90]>>"
        private const val DRAWING =
            "<</Type /Viewport /BBox [0 0 600 800] /Measure <</Type /Measure /Subtype /RL>>>>"
        private const val LARGE_MAP = "<</Type /Viewport /BBox [0 0 612 800] /Measure $MEASURE>>"
        private const val MEDIA_BOX = "/MediaBox [0 0 612 800]"

        private fun obj(id: Int, content: String) = "$id 0 obj\n$content\nendobj"

        private fun page(viewports: String, properties: String = MEDIA_BOX) =
            obj(1, "<</Type /Page /VP $viewports $properties>>")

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
        fun provideViewports(): Stream<String> {
            return Stream.of(
                page("[2 0 R]") + "\n" + obj(2, MAP),
                obj(1, "<</Type /Page $MEDIA_BOX>>") + "\n" + obj(2, MAP),
                // Inline viewports
                page("[$MAP]"),
                page("[$MAP $INSET]"),
                page("[$INSET $MAP]"),
                page("4 0 R") + "\n" + obj(4, "[$INSET $MAP]"),
                // A viewport without a geo measure is first
                page("[$LEGEND $MAP]"),
                page("[2 0 R 3 0 R]") + "\n" + obj(2, LEGEND) + "\n" + obj(3, MAP),
                obj(1, "<</Type /Page $MEDIA_BOX>>") + "\n" + obj(2, LEGEND) + "\n" + obj(3, MAP),
                page("[$ESCAPED_LEGEND $MAP]"),
                // The largest viewport has a measure which isn't geospatial
                page("[$DRAWING $MAP]"),
                // Another page has a larger map
                page("[2 0 R]") + "\n" + obj(2, MAP) + "\n" +
                        obj(7, "<</Type /Page /VP [8 0 R] $MEDIA_BOX>>") + "\n" + obj(8, LARGE_MAP),
                // Inherited media box
                page("[$MAP]", "/Parent 5 0 R") + "\n" +
                        obj(5, "<</Type /Pages /Kids [1 0 R] /Parent 6 0 R>>") + "\n" +
                        obj(6, "<</Type /Pages /Kids [5 0 R] $MEDIA_BOX>>"),
                // Indirect arrays
                page("[$INDIRECT_INSET $MAP]") + "\n" + obj(5, "[0 0 50 50]"),
                page("[$MAP]", "/MediaBox 5 0 R") + "\n" + obj(5, "[0 0 612 6 0 R]") + "\n" + obj(6, "800"),
                // The largest viewport doesn't have any points
                page("[$EMPTY_MAP $MAP]"),
                // Object streams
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
