package com.kylecorry.andromeda.core.system

import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.edgeCaseDouble
import com.kylecorry.lynx.edgeCaseFloat
import com.kylecorry.lynx.edgeCaseInt
import com.kylecorry.lynx.everySample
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
        return List(edgeCaseInt(0..6)) { characters.random(this) }.joinToString("")
    }

    private fun Random.geoUri(): GeoUri {
        return GeoUri(
            Coordinate(edgeCaseDouble(-90.0, 90.0), edgeCaseDouble(-180.0, 180.0)),
            if (nextBoolean()) edgeCaseFloat(-1.0e9f, 1.0e9f) else null,
            List(edgeCaseInt(0..3)) { text() to text() }.toMap()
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
        checkThat(everySample(500) { geoUri() }).satisfies { written ->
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
        checkThat(everySample(1000) {
            "geo:" + List(edgeCaseInt(0..15)) { tokens.random(this) }.joinToString("")
        }).satisfies { text ->
            val parsed = GeoUri.parse(text)
            // Reading these also parses the query
            parsed?.resolvedCoordinate
            parsed?.label
            true
        }
    }
}
