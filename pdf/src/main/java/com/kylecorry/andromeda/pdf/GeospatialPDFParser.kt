package com.kylecorry.andromeda.pdf

import com.kylecorry.andromeda.core.units.PixelCoordinate
import com.kylecorry.andromeda.wkt.CRSWellKnownTextConvert
import com.kylecorry.andromeda.wkt.WKTNumber
import com.kylecorry.andromeda.wkt.WKTString
import com.kylecorry.andromeda.wkt.getSection
import com.kylecorry.sol.units.Coordinate
import java.io.InputStream
import kotlin.math.absoluteValue

class GeospatialPDFParser {

    private val pdfParser = PDFParser()

    fun parse(pdf: InputStream): GeospatialPDFMetadata? {
        val objects = pdfParser.parse(pdf, ignoreStreams = true)

        // TODO: Support multiple pages
        val page = getPage(objects)
        val mediabox = page?.let { getMediaBox(it, objects) } ?: return null

        // The largest viewport is the main map, others may be insets
        return getViewports(page, objects)
            .sortedByDescending { getBoundingBoxArea(it, objects) }
            .firstNotNullOfOrNull { viewport ->
                val measure = viewport.getProperties("/Measure", objects)
                    ?.takeIf { isGeoMeasure(it) }
                measure?.let {
                    getMetadata(mediabox, viewport, it, objects)
                }
            }
    }

    private fun getMediaBox(
        page: PDFValue.PDFDictionary,
        objects: List<PDFValue.PDFObject>
    ): List<Double> {
        // The media box can be inherited from a parent
        val visited = mutableSetOf<PDFValue.PDFDictionary>()
        var node: PDFValue.PDFDictionary? = page
        while (node != null && visited.add(node)) {
            if (node.contains("/MediaBox")) {
                return node.getDoubleArray("/MediaBox", objects)
            }
            node = node.getProperties("/Parent", objects)
        }
        return emptyList()
    }

    private fun getMetadata(
        mediabox: List<Double>,
        viewport: PDFValue.PDFDictionary,
        measure: PDFValue.PDFDictionary,
        objects: List<PDFValue.PDFObject>
    ): GeospatialPDFMetadata? {

        val bbox = viewport.getDoubleArray("/bbox", objects)
        var lpts = measure.getDoubleArray("/lpts", objects)
        val gpts = measure.getDoubleArray("/gpts", objects)

        if (mediabox.size < 4 || bbox.size < 4 || gpts.size < 2) {
            return null
        }

        if (lpts.size < gpts.size) {
            lpts = listOf(0.0, 1.0, 0.0, 0.0, 1.0, 0.0, 1.0, 1.0)
        }
        val gcsValue = measure.getProperties("/GCS", objects)?.getAs<PDFValue.PDFString>("/wkt")?.value ?: ""

        val pageHeight = mediabox[3]

        // left, top, right, bottom
        val left = bbox[0]
        val inverted = bbox[1] > bbox[3]
        val top = pageHeight - bbox[if (inverted) 1 else 3]
        val width = (bbox[2] - bbox[0]).absoluteValue
        val height = (bbox[3] - bbox[1]).absoluteValue

        val coordinates = mutableListOf<Pair<PixelCoordinate, Coordinate>>()

        for (i in 1 until gpts.size step 2) {
            val latitude = gpts[i - 1]
            val longitude = gpts[i]

            val pctY = lpts[i]
            val pctX = lpts[i - 1]

            val y = pctY * height + top
            val x = pctX * width + left

            coordinates.add(
                PixelCoordinate(x.toFloat(), y.toFloat()) to Coordinate(
                    latitude,
                    longitude
                )
            )
        }

        return GeospatialPDFMetadata(coordinates, getProjection(gcsValue))
    }

    private fun getProjection(gcs: String): ProjectedCoordinateSystem? {
        if (gcs.isEmpty()) {
            return null
        }
        val wkt = CRSWellKnownTextConvert.toWKT(gcs.substring(1, gcs.length)) ?: return null
        val datum = wkt.getSection("datum")?.get<WKTString>(0)?.value ?: "WGS 84"
        val spheroidSec = wkt.getSection("spheroid")
        val primeMeridian = wkt.getSection("primem")?.get<WKTNumber>(1)?.value ?: 0.0
        val projection = wkt.getSection("projection")?.get<WKTString>(0)?.value ?: return null

        val spheroidName = spheroidSec?.get<WKTString>(0)?.value ?: "WGS 84"
        val semiMajorAxis = spheroidSec?.get<WKTNumber>(1)?.value?.toFloat() ?: 6378137f
        val inverseFlattening = spheroidSec?.get<WKTNumber>(2)?.value?.toFloat() ?: 298.2572229f

        return ProjectedCoordinateSystem(
            GeographicCoordinateSystem(
                Datum(
                    datum,
                    Spheroid(spheroidName, semiMajorAxis, inverseFlattening)
                ),
                primeMeridian
            ),
            projection
        )
    }

    private fun getViewports(
        page: PDFValue.PDFDictionary,
        objects: List<PDFValue.PDFObject>
    ): List<PDFValue.PDFDictionary> {
        val pageViewports = page["/VP"]?.resolve(objects) as? PDFValue.PDFArray
        return pageViewports?.values
            ?.mapNotNull { it.resolve(objects) as? PDFValue.PDFDictionary }
            ?.ifEmpty { null }
            ?: objects.getByProperty("/Type", PDFValue.PDFName("/Viewport"))
                .map { it.getProperties() }
    }

    private fun getPage(objects: List<PDFValue.PDFObject>): PDFValue.PDFDictionary? {
        return objects.getByProperty("/Type", PDFValue.PDFName("/Page")).firstOrNull()
            ?.getProperties()
    }

    private fun PDFValue.resolve(objects: List<PDFValue.PDFObject>): PDFValue? {
        return if (this is PDFValue.PDFIndirectObject) {
            objects.getById(id)?.content?.firstOrNull()
        } else {
            this
        }
    }

    private fun isGeoMeasure(measure: PDFValue.PDFDictionary): Boolean {
        return measure.hasValue("/subtype", PDFValue.PDFName("/GEO"))
    }

    private fun PDFValue.PDFDictionary.getDoubleArray(
        property: String,
        objects: List<PDFValue.PDFObject>
    ): List<Double> {
        val array = get(property)?.resolve(objects) as? PDFValue.PDFArray
        return array?.values?.mapNotNull {
            (it.resolve(objects) as? PDFValue.PDFNumber)?.value?.toDouble()
        } ?: emptyList()
    }

    private fun getBoundingBoxArea(
        viewport: PDFValue.PDFDictionary,
        objects: List<PDFValue.PDFObject>
    ): Float {
        val bbox = viewport.getDoubleArray("/bbox", objects)
        if (bbox.size < 4) {
            return 0f
        }
        val width = (bbox[2] - bbox[0]).absoluteValue
        val height = (bbox[3] - bbox[1]).absoluteValue
        return (width * height).toFloat()
    }
}
