package com.kylecorry.andromeda.signal

import android.telephony.CellInfo
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class RawCellSignalTest {

    @Test
    fun keepLatestUsesTheMostRecentReadingOfACell() {
        val signals = listOf(signal("1", time = 5, dbm = -90), signal("2", time = 5, dbm = -91))
        val previous = listOf(signal("2", time = 4, dbm = -80), signal("1", time = 6, dbm = -81))

        assertDbm(listOf(-81, -91), signals.keepLatest(previous))
    }

    @Test
    fun keepLatestDoesNotMixNetworks() {
        val signals = listOf(signal("1", time = 5, dbm = -90, network = CellNetwork.Lte))
        val previous = listOf(signal("1", time = 6, dbm = -80, network = CellNetwork.Gsm))

        assertDbm(listOf(-90), signals.keepLatest(previous))
    }

    @Test
    fun keepLatestDoesNotMatchUnavailableIds() {
        listOf(CellInfo.UNAVAILABLE.toString(), CellInfo.UNAVAILABLE_LONG.toString()).forEach {
            val signals = listOf(signal(it, time = 5, dbm = -90), signal(it, time = 5, dbm = -91))
            val previous = listOf(signal(it, time = 6, dbm = -80))

            assertDbm(listOf(-90, -91), signals.keepLatest(previous))
        }
    }

    private fun assertDbm(expected: List<Int>, signals: List<RawCellSignal>) {
        assertEquals(expected, signals.map { it.dbm })
    }

    private fun signal(
        id: String,
        time: Long,
        dbm: Int,
        network: CellNetwork = CellNetwork.Nr
    ): RawCellSignal {
        return RawCellSignal(
            id,
            Instant.ofEpochSecond(time),
            dbm,
            2,
            network,
            isRegistered = false,
            isConnected = false
        )
    }
}
