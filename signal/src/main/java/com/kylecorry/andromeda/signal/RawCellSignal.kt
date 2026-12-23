package com.kylecorry.andromeda.signal

import android.telephony.CellInfo
import androidx.core.math.MathUtils
import com.kylecorry.andromeda.core.sensors.Quality
import java.time.Instant

internal class RawCellSignal(
    val id: String,
    val time: Instant,
    val dbm: Int,
    val level: Int,
    val network: CellNetwork,
    val isRegistered: Boolean,
    val isConnected: Boolean,
    val timingAdvanceDistance: Int? = null,
    val distanceCalculator: CellSignalDistanceCalculator? = null
) {
    val percent: Float
        get() {
            return MathUtils.clamp(
                100f * (dbm - network.minDbm) / (network.maxDbm - network.minDbm).toFloat(),
                0f,
                100f
            )
        }

    val quality: Quality
        get() = when (level) {
            3, 4 -> Quality.Good
            2 -> Quality.Moderate
            0 -> Quality.Unknown
            else -> Quality.Poor
        }

    val timingDistanceMeters: Float?
        get() {
            return if (timingAdvanceDistance == null || timingAdvanceDistance <= 0 || timingAdvanceDistance == CellInfo.UNAVAILABLE || distanceCalculator == null) {
                null
            } else {
                distanceCalculator.getTimingAdvanceDistance(timingAdvanceDistance)
            }
        }

    val timingDistanceErrorMeters: Float?
        get() {
            return if (timingAdvanceDistance == null || timingAdvanceDistance <= 0 || timingAdvanceDistance == CellInfo.UNAVAILABLE || distanceCalculator == null) {
                null
            } else {
                distanceCalculator.getTimingAdvanceDistanceError(timingAdvanceDistance)
            }
        }

    fun isSameCell(other: RawCellSignal): Boolean {
        return network == other.network && id == other.id && id !in UNAVAILABLE_IDS
    }

    companion object {
        private val UNAVAILABLE_IDS =
            setOf(CellInfo.UNAVAILABLE.toString(), CellInfo.UNAVAILABLE_LONG.toString())
    }
}

/**
 * Replaces the signals with the previous signals from the same cell if they are more recent
 */
internal fun List<RawCellSignal>.keepLatest(previous: List<RawCellSignal>): List<RawCellSignal> {
    return map { signal ->
        previous.find { it.isSameCell(signal) && it.time > signal.time } ?: signal
    }
}
