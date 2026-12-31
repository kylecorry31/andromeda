package com.kylecorry.andromeda.core.system

import android.net.Uri
import android.os.Parcelable
import com.kylecorry.andromeda.core.math.DecimalFormatter
import com.kylecorry.andromeda.core.units.CoordinateParceler
import com.kylecorry.sol.units.Coordinate
import kotlinx.parcelize.IgnoredOnParcel
import kotlinx.parcelize.Parcelize
import kotlinx.parcelize.TypeParceler
import androidx.core.net.toUri
import com.kylecorry.sol.math.MathExtensions.roundPlaces

@Parcelize
@TypeParceler<Coordinate, CoordinateParceler>()
data class GeoUri(
    val coordinate: Coordinate,
    val altitude: Float? = null,
    val queryParameters: Map<String, String> = mapOf()
) : Parcelable {

    @IgnoredOnParcel
    val uri: Uri = toString().toUri()

    /**
     * The coordinate the URI points to. A coordinate in the q parameter takes priority over [coordinate].
     * This is null if the URI is only a search term (ex. geo:0,0?q=Mount+Washington).
     */
    val resolvedCoordinate: Coordinate?
        get() = queryPlace?.first ?: coordinate.takeUnless { it == Coordinate.zero && query.isNotEmpty() }

    /**
     * The name of the place the URI points to. This is the label parameter, the text in parentheses after a
     * coordinate in the q parameter, or the search term if there is no coordinate.
     */
    val label: String?
        get() = listOf(
            queryParameters["label"],
            queryPlace?.second,
            query.takeIf { resolvedCoordinate == null }
        ).firstOrNull { !it.isNullOrBlank() }

    private val query: String
        get() = queryParameters["q"].orEmpty().trim()

    private val queryPlace: Pair<Coordinate, String>?
        get() {
            val matches = coordinateWithLabelRegex.find(query) ?: return null
            val latitude = matches.groupValues[1].toDouble()
            val longitude = matches.groupValues[2].toDouble()
            if (latitude !in -90.0..90.0 || longitude !in -180.0..180.0) {
                return null
            }
            return Coordinate(latitude, longitude) to matches.groupValues[3]
        }

    override fun toString(): String {
        val base = listOf(coordinate.latitude, coordinate.longitude)
            .joinToString(",", "geo:") { DecimalFormatter.toPlainString(it.roundPlaces(6)) }
        val elevation = altitude
            ?.takeIf { it.isFinite() }
            ?.let { "," + DecimalFormatter.toPlainString(it.roundPlaces(2)) }
            .orEmpty()
        val query = if (queryParameters.isEmpty()) {
            ""
        } else {
            "?" + queryParameters.entries.joinToString("&") {
                Uri.encode(it.key) + "=" + Uri.encode(
                    it.value
                )
            }
        }

        return base + elevation + query
    }

    companion object {
        private const val DEGREES = "([+-]?[0-9]*\\.?[0-9]+)°?"
        private val coordinateWithLabelRegex =
            Regex("^$DEGREES\\s*,\\s*$DEGREES\\s*(?:\\((.*)\\))?$", RegexOption.DOT_MATCHES_ALL)

        fun from(uri: Uri): GeoUri? {
            return parse(uri.toString())
        }

        fun parse(uriString: String): GeoUri? {
            val pattern =
                "geo:(-?[0-9]*\\.?[0-9]+),(-?[0-9]*\\.?[0-9]+)(?:,(-?[0-9]*\\.?[0-9]+))?(?:;[^?]*)?(?:\\?(.*))?"
            val regex = Regex(pattern)

            val matches = regex.find(uriString)

            if (matches != null) {
                val lat = matches.groupValues[1].toDouble()
                val lng = matches.groupValues[2].toDouble()
                val altitude = matches.groupValues[3].toFloatOrNull()
                val query =
                    matches.groupValues[4].split("&").map { it.split("=", limit = 2).map { decode(it) } }

                val pairs = query.mapNotNull {
                    if (it.size == 2) {
                        it[0] to it[1]
                    } else {
                        null
                    }
                }

                return GeoUri(Coordinate(lat, lng), altitude, pairs.toMap())
            }

            return null
        }

        // Spaces can be encoded as a plus sign, which Uri.decode does not handle
        private fun decode(value: String): String {
            return Uri.decode(value.replace('+', ' '))
        }
    }

}