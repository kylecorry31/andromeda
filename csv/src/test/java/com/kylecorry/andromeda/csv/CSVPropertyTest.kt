package com.kylecorry.andromeda.csv

import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.edgeCaseInt
import com.kylecorry.lynx.everySample
import org.junit.jupiter.api.Test
import kotlin.random.Random

/**
 * Writing rows of cells as CSV and reading them back.
 * Generated: rows of different lengths, with cells made mostly of the characters which need quoting.
 */
class CSVPropertyTest {

    private fun Random.cell(): String {
        return List(edgeCaseInt(0..5)) { listOf("a", ",", "\"", "\r", "\n", " ", ";", "é").random(this) }
            .joinToString("")
    }

    // CSV can't express a row with no cells, so every row has at least one
    private fun Random.rows(): List<List<String>> {
        return List(edgeCaseInt(0..5)) { List(edgeCaseInt(1..4)) { cell() } }
    }

    @Test
    fun `written rows read back unchanged`() {
        checkThat(everySample(500) { rows() }).satisfies { rows ->
            CSVConvert.parse(CSVConvert.toCSV(rows)) == rows
        }
    }
}
