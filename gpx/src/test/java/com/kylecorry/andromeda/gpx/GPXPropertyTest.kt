package com.kylecorry.andromeda.gpx

import com.kylecorry.lynx.Sample
import com.kylecorry.lynx.anyDouble
import com.kylecorry.lynx.anyElement
import com.kylecorry.lynx.anyFloat
import com.kylecorry.lynx.anyList
import com.kylecorry.lynx.anyLong
import com.kylecorry.lynx.anyOrNull
import com.kylecorry.lynx.anyPair
import com.kylecorry.lynx.anyString
import com.kylecorry.lynx.anyValue
import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.value
import com.kylecorry.sol.units.Coordinate
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant

/**
 * Exporting GPX and importing it again.
 * Generated: waypoints, tracks and routes with any of their optional values, and text made mostly of
 * the characters which have to be escaped.
 *
 * Empty text is not generated, since an empty element is imported as a missing value. Colors are
 * opaque, since GPX files hold only red, green and blue.
 *
 * Robolectric provides the Android XML parser.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class GPXPropertyTest {

    private fun <T> anyOptional(sample: Sample<T, *>) = anyOrNull(sample, nullProbability = 0.5)

    // There is no "l", so a description can't accidentally contain the "ele=" which is read as an elevation
    private fun anyText() = anyString(
        1..6,
        listOf("a", "é", "\uD83D\uDE00", "<", ">", "&", "\"", "'", "]]>", "&amp;", " ", "\n", "\r", "\t", "=")
    )

    // Control characters, a lone half of a surrogate pair and a non character. Only the first half is
    // used, since the two halves next to each other make a valid character
    private val unsupportedCharacters = listOf("\u0000", "\u0001", "\u000B", "\u001F", "\uD800", "\uFFFE")

    private fun anyColor() = anyValue { (0xFF000000 or anyLong(0L, 0xFFFFFF).value).toInt() }

    private fun anyElevation() = anyFloat(-1.0e8f, 1.0e8f)

    private fun anyTime() = anyValue {
        Instant.ofEpochSecond(anyLong(0L, 4_000_000_000).value, anyLong(0L, 999_999_999).value)
    }

    // Adding zero turns negative zero into zero, which is the same number and is written without the sign
    private fun anyWaypoint() = anyValue {
        GPXWaypoint(
            Coordinate(anyDouble(-90.0, 90.0).value + 0.0, anyDouble(-180.0, 180.0).value + 0.0),
            anyOptional(anyText()).value,
            anyOptional(anyElevation()).value?.plus(0f),
            anyOptional(anyText()).value,
            anyOptional(anyText()).value,
            anyOptional(anyText()).value,
            anyOptional(anyTime()).value,
            anyOptional(anyText()).value,
            anyOptional(anyText()).value,
            anyOptional(anyColor()).value
        )
    }

    private fun anyWaypoints() = anyList(anyWaypoint(), 0..3)

    private fun anyTrack() = anyValue {
        GPXTrack(
            anyOptional(anyText()).value,
            anyOptional(anyText()).value,
            anyOptional(anyLong(min = 0)).value,
            anyOptional(anyText()).value,
            anyOptional(anyText()).value,
            anyOptional(anyColor()).value,
            anyOptional(anyText()).value,
            anyOptional(anyText()).value,
            anyList(anyValue { GPXTrackSegment(anyWaypoints().value) }, 0..3).value
        )
    }

    private fun anyRoute() = anyValue {
        GPXRoute(
            anyOptional(anyText()).value,
            anyOptional(anyText()).value,
            anyOptional(anyText()).value,
            anyOptional(anyText()).value,
            anyOptional(anyLong(min = 0)).value,
            anyOptional(anyText()).value,
            anyWaypoints().value
        )
    }

    private fun anyData() = anyValue {
        GPXData(anyWaypoints().value, anyList(anyTrack(), 0..3).value, anyList(anyRoute(), 0..3).value)
    }

    // Mixes the unsupported characters with ones which must be kept
    private fun anyUnsupportedText() = anyList(anyElement(unsupportedCharacters + listOf("a", "\uD83D\uDE00")), 1..6)

    @Test
    fun `exported data imports unchanged`() {
        checkThat(anyPair(anyData(), anyText())).satisfies { data, creator ->
            GPXParser.parse(GPXParser.toGPX(data, creator)) == data
        }
    }

    @Test
    fun `characters which XML can not hold are left out of the export`() {
        checkThat(anyUnsupportedText()).satisfies { characters ->
            val name = "x" + characters.joinToString("")
            val expected = "x" + characters.filterNot { it in unsupportedCharacters }.joinToString("")
            val waypoint = GPXWaypoint(Coordinate(0.0, 0.0), name)
            val gpx = GPXParser.toGPX(GPXData(listOf(waypoint), emptyList(), emptyList()), name)
            GPXParser.parse(gpx).waypoints.map { it.name } == listOf(expected)
        }
    }

    // GPX elevations are decimals, which don't allow an exponent
    @Test
    fun `elevations are exported as plain numbers`() {
        checkThat(anyElevation()).satisfies { elevation ->
            val waypoint = GPXWaypoint(Coordinate(0.0, 0.0), elevation = elevation)
            val gpx = GPXParser.toGPX(GPXData(listOf(waypoint), emptyList(), emptyList()), "test")
            gpx.substringAfter("<ele>").substringBefore("</ele>").matches(Regex("-?[0-9]+(\\.[0-9]+)?"))
        }
    }
}
