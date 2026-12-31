package com.kylecorry.andromeda.geojson

import com.google.gson.JsonParser
import com.kylecorry.lynx.Sample
import com.kylecorry.lynx.anyBoolean
import com.kylecorry.lynx.anyDouble
import com.kylecorry.lynx.anyInt
import com.kylecorry.lynx.anyList
import com.kylecorry.lynx.anyLong
import com.kylecorry.lynx.anyMap
import com.kylecorry.lynx.anyOrNull
import com.kylecorry.lynx.anyString
import com.kylecorry.lynx.anyValue
import com.kylecorry.lynx.anyWeighted
import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.value
import org.junit.jupiter.api.Test

/**
 * Writing GeoJSON and reading it back.
 * Generated: features, feature collections and every kind of geometry, with optional bounding boxes,
 * ids and nested properties, including null ones.
 */
class GeoJsonPropertyTest {

    private fun <T> anyOptional(sample: Sample<T, *>) = anyOrNull(sample, nullProbability = 0.5)

    private fun anyNumber() = anyDouble(-1.0e12, 1.0e12)

    private fun anyText() = anyString(0..5, listOf("a", " ", "\"", "\\", "<", "\n", "é", "\u2028"))

    private fun anyPosition() = anyValue {
        GeoJsonPosition(anyNumber().value, anyNumber().value, anyOptional(anyNumber()).value)
    }

    private fun anyPositions() = anyList(anyPosition(), 0..3)

    private fun anyRings() = anyList(anyPositions(), 0..3)

    // A box has both altitudes or neither
    private fun anyBox() = anyValue {
        val hasAltitude = anyBoolean().value
        GeoJsonBoundingBox(
            anyNumber().value, anyNumber().value, anyNumber().value, anyNumber().value,
            if (hasAltitude) anyNumber().value else null,
            if (hasAltitude) anyNumber().value else null
        )
    }

    // Whole numbers are read as longs and others as doubles, so those are the types generated. Lists and
    // objects are only nested two deep
    private fun anyProperty(depth: Int): Sample<Any?, (Any?) -> Boolean> = anyValue {
        when (anyInt(0, if (depth < 2) 6 else 4, favorEdgeCases = false).value) {
            0 -> null
            1 -> anyLong().value
            2 -> anyNumber().value
            3 -> anyText().value
            4 -> anyBoolean().value
            5 -> anyList(anyProperty(depth + 1), 0..3).value
            else -> anyProperties(depth + 1).value
        }
    }

    private fun anyProperties(depth: Int) = anyValue {
        anyMap(anyText(), anyProperty(depth), 0..3).value
    }

    // Collections are only nested in one other collection
    private fun anyGeometry(depth: Int): Sample<GeoJsonGeometry, (GeoJsonGeometry) -> Boolean> = anyValue {
        val box = anyOptional(anyBox()).value
        when (anyInt(0, if (depth < 2) 6 else 5, favorEdgeCases = false).value) {
            0 -> GeoJsonPoint(anyPosition().value, box)
            1 -> GeoJsonMultiPoint(anyPositions().value, box)
            2 -> GeoJsonLineString(anyPositions().value, box)
            3 -> GeoJsonMultiLineString(anyRings().value, box)
            4 -> GeoJsonPolygon(anyRings().value, box)
            5 -> GeoJsonMultiPolygon(anyList(anyRings(), 0..3).value, box)
            else -> GeoJsonGeometryCollection(anyList(anyGeometry(depth + 1), 0..3).value, box)
        }
    }

    // Unlike anyBox, this can have only one of the altitudes
    private fun anyBoxWithAnyAltitudes() = anyValue {
        GeoJsonBoundingBox(
            anyNumber().value, anyNumber().value, anyNumber().value, anyNumber().value,
            anyOptional(anyNumber()).value, anyOptional(anyNumber()).value
        )
    }

    private fun anyId() = anyWeighted<Any>(1 to anyText(), 1 to anyLong())

    private fun anyFeature() = anyValue {
        GeoJsonFeature(
            anyOptional(anyId()).value,
            anyOptional(anyGeometry(1)).value,
            anyOptional(anyProperties(0)).value,
            anyOptional(anyBox()).value
        )
    }

    private fun anyGeoJson() = anyWeighted<GeoJsonObject>(
        1 to anyFeature(),
        1 to anyValue {
            GeoJsonFeatureCollection(anyList(anyFeature(), 0..3).value, anyOptional(anyBox()).value)
        },
        1 to anyGeometry(1)
    )

    @Test
    fun `a written object reads back unchanged`() {
        checkThat(anyGeoJson()).satisfies { geoJson ->
            GeoJsonConvert.fromJson(GeoJsonConvert.toJson(geoJson).byteInputStream()) == geoJson
        }
    }

    // RFC 7946 section 3.2 requires both, even when they are null
    @Test
    fun `a written feature always has a geometry and properties`() {
        checkThat(anyFeature()).satisfies { feature ->
            val json = JsonParser.parseString(GeoJsonConvert.toJson(feature)).asJsonObject
            json.has("geometry") && json.has("properties")
        }
    }

    // RFC 7946 section 5: a minimum and maximum for each dimension
    @Test
    fun `a written bounding box has four or six numbers`() {
        checkThat(anyBoxWithAnyAltitudes()).satisfies { box ->
            val json = JsonParser.parseString(GeoJsonConvert.toJson(GeoJsonPoint(null, box))).asJsonObject
            json.getAsJsonArray("bbox").size() in listOf(4, 6)
        }
    }
}
