package com.kylecorry.andromeda.geojson

import com.google.gson.JsonParser
import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.edgeCaseDouble
import com.kylecorry.lynx.edgeCaseInt
import com.kylecorry.lynx.edgeCaseLong
import com.kylecorry.lynx.everySample
import org.junit.jupiter.api.Test
import kotlin.random.Random

/**
 * Writing GeoJSON and reading it back.
 * Generated: features, feature collections and every kind of geometry, with optional bounding boxes,
 * ids and nested properties, including null ones.
 */
class GeoJsonPropertyTest {

    private fun <T> Random.optional(generate: Random.() -> T): T? = if (nextBoolean()) generate() else null

    private fun <T> Random.list(generate: Random.() -> T): List<T> = List(edgeCaseInt(0..3)) { generate() }

    private fun Random.number() = edgeCaseDouble(-1.0e12, 1.0e12)

    private fun Random.text(): String {
        return List(edgeCaseInt(0..5)) { listOf("a", " ", "\"", "\\", "<", "\n", "é", "\u2028").random(this) }
            .joinToString("")
    }

    private fun Random.position() = GeoJsonPosition(number(), number(), optional { number() })

    // A box has both altitudes or neither
    private fun Random.box(): GeoJsonBoundingBox {
        val hasAltitude = nextBoolean()
        return GeoJsonBoundingBox(
            number(), number(), number(), number(),
            if (hasAltitude) number() else null,
            if (hasAltitude) number() else null
        )
    }

    // Whole numbers are read as longs and others as doubles, so those are the types generated
    private fun Random.property(depth: Int): Any? {
        return when (nextInt(if (depth < 2) 7 else 5)) {
            0 -> null
            1 -> edgeCaseLong()
            2 -> number()
            3 -> text()
            4 -> nextBoolean()
            5 -> list { property(depth + 1) }
            else -> properties(depth + 1)
        }
    }

    private fun Random.properties(depth: Int): Map<String, Any?> = list { text() to property(depth) }.toMap()

    private fun Random.geometry(depth: Int): GeoJsonGeometry {
        val box = optional { box() }
        return when (nextInt(if (depth < 2) 7 else 6)) {
            0 -> GeoJsonPoint(position(), box)
            1 -> GeoJsonMultiPoint(list { position() }, box)
            2 -> GeoJsonLineString(list { position() }, box)
            3 -> GeoJsonMultiLineString(list { list { position() } }, box)
            4 -> GeoJsonPolygon(list { list { position() } }, box)
            5 -> GeoJsonMultiPolygon(list { list { list { position() } } }, box)
            else -> GeoJsonGeometryCollection(list { geometry(depth + 1) }, box)
        }
    }

    private fun Random.feature(): GeoJsonFeature {
        val id = optional<Any> { if (nextBoolean()) edgeCaseLong() else text() }
        return GeoJsonFeature(id, optional { geometry(1) }, optional { properties(0) }, optional { box() })
    }

    private fun Random.geoJson(): GeoJsonObject {
        return when (nextInt(3)) {
            0 -> feature()
            1 -> GeoJsonFeatureCollection(list { feature() }, optional { box() })
            else -> geometry(1)
        }
    }

    @Test
    fun `a written object reads back unchanged`() {
        checkThat(everySample(500) { geoJson() }).satisfies { geoJson ->
            GeoJsonConvert.fromJson(GeoJsonConvert.toJson(geoJson).byteInputStream()) == geoJson
        }
    }

    // RFC 7946 section 3.2 requires both, even when they are null
    @Test
    fun `a written feature always has a geometry and properties`() {
        checkThat(everySample(200) { feature() }).satisfies { feature ->
            val json = JsonParser.parseString(GeoJsonConvert.toJson(feature)).asJsonObject
            json.has("geometry") && json.has("properties")
        }
    }

    // RFC 7946 section 5: a minimum and maximum for each dimension
    @Test
    fun `a written bounding box has four or six numbers`() {
        checkThat(everySample(100) {
            GeoJsonBoundingBox(number(), number(), number(), number(), optional { number() }, optional { number() })
        }).satisfies { box ->
            val json = JsonParser.parseString(GeoJsonConvert.toJson(GeoJsonPoint(null, box))).asJsonObject
            json.getAsJsonArray("bbox").size() in listOf(4, 6)
        }
    }
}
