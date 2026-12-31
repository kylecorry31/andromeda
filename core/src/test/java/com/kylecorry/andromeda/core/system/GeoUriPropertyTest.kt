package com.kylecorry.andromeda.core.system

import com.kylecorry.lynx.anyDouble
import com.kylecorry.lynx.anyFloat
import com.kylecorry.lynx.anyMap
import com.kylecorry.lynx.anyOrNull
import com.kylecorry.lynx.anyString
import com.kylecorry.lynx.anyValue
import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.value
import com.kylecorry.lynx.passesChecks
import com.kylecorry.sol.units.Coordinate
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs
import kotlin.math.max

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

    private fun anyText() = anyString(
        0..6,
        listOf("a", " ", "+", "&", "=", "?", "#", "%", ";", ",", "(", "é", "\uD83D\uDE00", "\n")
    )

    private fun anyGeoUri() = anyValue {
        GeoUri(
            Coordinate(anyDouble(-90.0, 90.0).value, anyDouble(-180.0, 180.0).value),
            anyOrNull(anyFloat(-1.0e9f, 1.0e9f), nullProbability = 0.5).value,
            anyMap(anyText(), anyText(), 0..3).value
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

    // Always starts with "geo:", since other text is rejected right away
    private fun anyGeoUriText() = anyValue {
        val tokens = listOf("geo:", "1", "0", ".", "-", ",", ";", "?", "&", "=", "%", "+", "q", "(", ")", " ")
        "geo:" + anyString(0..15, tokens).value
    }

    @Test
    fun `a geo URI reads back the place and parameters it was written with`() {
        checkThat(anyGeoUri()).satisfies { written ->
            val read = GeoUri.parse(written.toString())
            read != null &&
                    isSamePlace(written.coordinate, read.coordinate) &&
                    isSameAltitude(written.altitude, read.altitude) &&
                    read.queryParameters == written.queryParameters
        }
    }

    @Test
    fun `any text can be parsed without failing`() {
        checkThat(anyGeoUriText()).passesChecks { text ->
            val parsed = GeoUri.parse(text)
            // Reading these also parses the query
            parsed?.resolvedCoordinate
            parsed?.label
        }
    }
}
