package com.kylecorry.andromeda.core.system

import com.kylecorry.lynx.edgeDouble
import com.kylecorry.lynx.edgeFloat
import com.kylecorry.lynx.edgeInt
import com.kylecorry.lynx.forRandom
import com.kylecorry.sol.units.Coordinate
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs
import kotlin.math.max
import kotlin.random.Random

/**
 * Writing a geo URI and reading it back.
 * Generated: coordinates, altitudes and query parameters, made mostly of the characters which have to
 * be encoded, and text which is not a valid geo URI.
 *
 * Robolectric provides the Android URI classes.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class GeoUriPropertyTest {

    private fun Random.text(): String {
        val characters = listOf("a", " ", "+", "&", "=", "?", "#", "%", ";", ",", "(", "é", "\uD83D\uDE00", "\n")
        return List(edgeInt(0..6)) { characters.random(this) }.joinToString("")
    }

    private fun Random.geoUri(): GeoUri {
        return GeoUri(
            Coordinate(edgeDouble(-90.0, 90.0), edgeDouble(-180.0, 180.0)),
            if (nextBoolean()) edgeFloat(-1.0e9f, 1.0e9f) else null,
            List(edgeInt(0..3)) { text() to text() }.toMap()
        )
    }

    // The URI keeps six decimal places, and -180 and 180 are the same longitude
    private fun isSamePlace(a: Coordinate, b: Coordinate): Boolean {
        val longitude = abs(a.longitude - b.longitude)
        return abs(a.latitude - b.latitude) <= 1.0e-6 && minOf(longitude, 360 - longitude) <= 1.0e-6
    }

    // The URI keeps two decimal places, which a float only has room for when it is small
    private fun isSameAltitude(a: Float?, b: Float?): Boolean {
        if (a == null || b == null) return a == b
        return abs(a - b) <= max(0.01f, abs(a) * 1.0e-6f)
    }

    @Test
    fun `a geo URI reads back the place and parameters it was written with`() {
        forRandom(500) { geoUri() }.holds { written ->
            val read = GeoUri.parse(written.toString())
            read != null &&
                    isSamePlace(written.coordinate, read.coordinate) &&
                    isSameAltitude(written.altitude, read.altitude) &&
                    read.queryParameters == written.queryParameters
        }
    }

    @Test
    fun `any text can be parsed without failing`() {
        val tokens = listOf("geo:", "1", "0", ".", "-", ",", ";", "?", "&", "=", "%", "+", "q", "(", ")", " ")
        forRandom(1000) {
            "geo:" + List(edgeInt(0..15)) { tokens.random(this) }.joinToString("")
        }.holds { text ->
            val parsed = GeoUri.parse(text)
            // Reading these also parses the query
            parsed?.resolvedCoordinate
            parsed?.label
            true
        }
    }
}
