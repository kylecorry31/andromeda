package com.kylecorry.andromeda.gpx

import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.edgeCaseDouble
import com.kylecorry.lynx.edgeCaseFloat
import com.kylecorry.lynx.edgeCaseInt
import com.kylecorry.lynx.edgeCaseLong
import com.kylecorry.lynx.everySample
import com.kylecorry.sol.units.Coordinate
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import kotlin.random.Random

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

    private fun <T> Random.optional(generate: Random.() -> T): T? = if (nextBoolean()) generate() else null

    private fun <T> Random.list(generate: Random.() -> T): List<T> = List(edgeCaseInt(0..3)) { generate() }

    // There is no "l", so a description can't accidentally contain the "ele=" which is read as an elevation
    private fun Random.text(): String {
        val characters = listOf("a", "é", "\uD83D\uDE00", "<", ">", "&", "\"", "'", "]]>", "&amp;", " ", "\n", "\r", "\t", "=")
        return List(edgeCaseInt(1..6)) { characters.random(this) }.joinToString("")
    }

    // Control characters, a lone half of a surrogate pair and a non character. Only the first half is
    // used, since the two halves next to each other make a valid character
    private val unsupportedCharacters = listOf("\u0000", "\u0001", "\u000B", "\u001F", "\uD800", "\uFFFE")

    private fun Random.color(): Int = (0xFF000000 or edgeCaseLong(0L..0xFFFFFF)).toInt()

    private fun Random.waypoint(): GPXWaypoint {
        return GPXWaypoint(
            Coordinate(edgeCaseDouble(-90.0, 90.0), edgeCaseDouble(-180.0, 180.0)),
            optional { text() },
            optional { edgeCaseFloat(-1.0e8f, 1.0e8f) },
            optional { text() },
            optional { text() },
            optional { text() },
            optional { Instant.ofEpochSecond(edgeCaseLong(0L..4_000_000_000), edgeCaseLong(0L..999_999_999)) },
            optional { text() },
            optional { text() },
            optional { color() }
        )
    }

    private fun Random.track(): GPXTrack {
        return GPXTrack(
            optional { text() },
            optional { text() },
            optional { edgeCaseLong(0L..Long.MAX_VALUE) },
            optional { text() },
            optional { text() },
            optional { color() },
            optional { text() },
            optional { text() },
            list { GPXTrackSegment(list { waypoint() }) }
        )
    }

    private fun Random.route(): GPXRoute {
        return GPXRoute(
            optional { text() },
            optional { text() },
            optional { text() },
            optional { text() },
            optional { edgeCaseLong(0L..Long.MAX_VALUE) },
            optional { text() },
            list { waypoint() }
        )
    }

    private fun Random.data() = GPXData(list { waypoint() }, list { track() }, list { route() })

    @Test
    fun `exported data imports unchanged`() {
        checkThat(everySample(200) { data() to text() }).satisfies { (data, creator) ->
            GPXParser.parse(GPXParser.toGPX(data, creator)) == data
        }
    }

    @Test
    fun `characters which XML can not hold are left out of the export`() {
        val pieces = unsupportedCharacters + listOf("a", "\uD83D\uDE00")
        checkThat(everySample(200) { List(edgeCaseInt(1..6)) { pieces.random(this) } }).satisfies { characters ->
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
        checkThat(everySample(200) { edgeCaseFloat(-1.0e8f, 1.0e8f) }).satisfies { elevation ->
            val waypoint = GPXWaypoint(Coordinate(0.0, 0.0), elevation = elevation)
            val gpx = GPXParser.toGPX(GPXData(listOf(waypoint), emptyList(), emptyList()), "test")
            gpx.substringAfter("<ele>").substringBefore("</ele>").matches(Regex("-?[0-9]+(\\.[0-9]+)?"))
        }
    }
}
