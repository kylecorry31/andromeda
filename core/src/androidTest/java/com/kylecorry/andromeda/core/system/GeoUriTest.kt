package com.kylecorry.andromeda.core.system

import android.net.Uri
import com.kylecorry.sol.units.Coordinate
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.stream.Stream

internal class GeoUriTest {

    @Test
    fun parse() {
        for ((geo, expected) in provideGeo()) {
            val actual = GeoUri.from(geo)
            assertEquals(expected, actual)
        }
    }

    @Test
    fun coordinatesNearZeroAreNotInScientificNotation() {
        val uri = GeoUri(Coordinate(-0.0001, 0.00001))

        assertEquals("geo:-0.00010,0.000010", uri.toString())
        assertEquals(uri.coordinate, GeoUri.from(uri.uri)?.coordinate)
    }

    @Test
    fun resolvePlace() {
        for ((geo, coordinate, label) in providePlaces()) {
            val actual = GeoUri.parse(geo)!!
            assertEquals(geo, coordinate, actual.resolvedCoordinate)
            assertEquals(geo, label, actual.label)

            val roundTrip = GeoUri.from(actual.uri)!!
            assertEquals(geo, coordinate, roundTrip.resolvedCoordinate)
            assertEquals(geo, label, roundTrip.label)
        }
    }

    companion object {
        fun provideGeo(): Stream<Pair<Uri, GeoUri?>> {
            return Stream.of(
                Pair(Uri.parse("geo:1.4,2.0"), geo(1.4, 2.0)),
                Pair(Uri.parse("geo:1.4,-2.0"), geo(1.4, -2.0)),
                Pair(Uri.parse("geo:-1.4,-2.0"), geo(-1.4, -2.0)),
                Pair(Uri.parse("geo:-1.4,2.0"), geo(-1.4, 2.0)),
                Pair(Uri.parse("geo:0.0,0.0"), geo(0.0, 0.0)),
                Pair(Uri.parse("geo:0.0,0.0?q=-42.5,12"), geo(0.0, 0.0, mapOf("q" to "-42.5,12"))),
                Pair(Uri.parse("geo:0.0,0.0?q=-42.5,12()"), geo(0.0, 0.0, mapOf("q" to "-42.5,12()"))),
                Pair(Uri.parse("geo:0,0?q=-42.5,12(test)"), geo(0.0, 0.0, mapOf("q" to "-42.5,12(test)"))),
                Pair(Uri.parse("geo:0,0?q=-42.5,12(test+encoded)"), geo(0.0, 0.0, mapOf("q" to "-42.5,12(test encoded)"))),
                Pair(Uri.parse("geo:0,0?q=-42.5,12(test%20encoded)"), geo(0.0, 0.0, mapOf("q" to "-42.5,12(test encoded)"))),
                Pair(Uri.parse("geo:0,0?q=test+encoding&other=123"), geo(0.0, 0.0, mapOf("q" to "test encoding", "other" to "123"))),
                Pair(Uri.parse("geo:0,0?q=test%2Bencoding"), geo(0.0, 0.0, mapOf("q" to "test+encoding"))),
                Pair(Uri.parse("geo:1.4,2.0;u=10?z=5"), geo(1.4, 2.0, mapOf("z" to "5"))),
                Pair(Uri.parse("geo:1.4,2.0,30;crs=wgs84;u=10?z=5"), GeoUri(Coordinate(1.4, 2.0), 30f, mapOf("z" to "5"))),
                Pair(Uri.parse("geo:0,0?q=test=1&other=123"), geo(0.0, 0.0, mapOf("q" to "test=1", "other" to "123"))),
                Pair(Uri.parse("geo:1..4,2"), null),
                Pair(Uri.parse("geo:1-4,-2"), null),
                Pair(Uri.parse("geo:1-4,-2"), null),
                Pair(Uri.parse("geo:14,--21"), null),
                Pair(Uri.parse("geo:14,-..21"), null),

                )
        }

        private fun providePlaces(): List<Triple<String, Coordinate?, String?>> {
            val zero = Coordinate(0.0, 0.0)
            val camp = Coordinate(45.1, -70.2)
            return listOf(
                // No query
                Triple("geo:45.1,-70.2", camp, null),
                Triple("geo:0,0", zero, null),
                Triple("geo:0,0?z=10", zero, null),
                Triple("geo:0,0?q=", zero, null),
                Triple("geo:45.1,-70.2?label=Camp", camp, "Camp"),
                Triple("geo:45.1,-70.2?label=A%2BB", camp, "A+B"),
                Triple("geo:45.1,-70.2?label=Mount+Washington", camp, "Mount Washington"),
                // Coordinates in the query
                Triple("geo:0,0?q=45.1,-70.2", camp, null),
                Triple("geo:0,0?q=45.1,-70.2()", camp, null),
                Triple("geo:0,0?q=45.1,-70.2(Camp)", camp, "Camp"),
                Triple("geo:0,0?z=10&q=45.1,-70.2(Camp)", camp, "Camp"),
                Triple("geo:45.1,-70.2?q=45.1,-70.2(Camp)", camp, "Camp"),
                Triple("geo:45,-70?q=45.1,-70.2(Camp)", camp, "Camp"),
                Triple("geo:0,0?q=0,0(Null%20Island)", zero, "Null Island"),
                Triple("geo:0,0?q=45.1,-70.2(Camp)&label=Home", camp, "Home"),
                Triple("geo:0,0?q=45.1,-70.2(Camp)&label=", camp, "Camp"),
                Triple("geo:0,0?q=45.1,-70.2()&label=", camp, null),
                Triple("geo:0,0;u=10?q=45.1,-70.2(Camp)", camp, "Camp"),
                Triple("geo:0,0,5;crs=wgs84;u=10?q=45.1,-70.2(Camp)", camp, "Camp"),
                Triple("geo:0,0?q=45.1°,-70.2°(Camp)", camp, "Camp"),
                // Encoding
                Triple("geo:0,0?q=45.1%2C-70.2%28Camp%29", camp, "Camp"),
                Triple("geo:0,0?q=45.1,-70.2(North%20Camp)", camp, "North Camp"),
                Triple("geo:0,0?q=45.1,-70.2(North+Camp)", camp, "North Camp"),
                Triple("geo:0,0?q=45.1,-70.2(A%2BB)", camp, "A+B"),
                Triple("geo:0,0?q=45.1,-70.2(A%2BB+C)", camp, "A+B C"),
                Triple("geo:0,0?q=%2B45.1,-70.2(Camp)", camp, "Camp"),
                Triple("geo:0,0?q=45.1,+-70.2+(Camp)", camp, "Camp"),
                Triple("geo:0,0?q=45.1,-70.2(North%0ACamp)", camp, "North\nCamp"),
                Triple("geo:0,0?q=%2045.1%20,%20-70.2%20(Camp)", camp, "Camp"),
                Triple("geo:0,0?q=45.1,-70.2(Camp%20(north))", camp, "Camp (north)"),
                Triple("geo:0,0?q=45.1,-70.2(Camp=1)", camp, "Camp=1"),
                Triple("geo:0,0?q=45.1,-70.2(Rock%20%26%20Tree)", camp, "Rock & Tree"),
                // Search terms
                Triple("geo:0,0?q=Mount%20Washington", null, "Mount Washington"),
                Triple("geo:0,0?q=Mount+Washington", null, "Mount Washington"),
                Triple("geo:0,0?q=Mount+Washington&label=", null, "Mount Washington"),
                Triple("geo:0,0?q=A%2BB", null, "A+B"),
                Triple("geo:0,0?q=1,2,3", null, "1,2,3"),
                Triple("geo:0,0?q=1,2,3,4", null, "1,2,3,4"),
                Triple("geo:0,0?q=12%2034", null, "12 34"),
                Triple("geo:0,0?q=Lodge%20(north)", null, "Lodge (north)"),
                Triple("geo:0,0?q=Mount%20Washington&label=Home", null, "Home"),
                Triple("geo:45.1,-70.2?q=restaurants", camp, null),
                // Out of range
                Triple("geo:0,0?q=145.1,-70.2", null, "145.1,-70.2"),
                Triple("geo:0,0?q=45.1,-190.2(Camp)", null, "45.1,-190.2(Camp)"),
            )
        }

        private fun geo(lat: Double, lng: Double, query: Map<String, String> = mapOf()): GeoUri {
            return GeoUri(Coordinate(lat, lng), queryParameters = query)
        }
    }
}