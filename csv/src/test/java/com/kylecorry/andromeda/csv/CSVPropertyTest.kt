package com.kylecorry.andromeda.csv

import com.kylecorry.lynx.edgeInt
import com.kylecorry.lynx.forRandom
import org.junit.jupiter.api.Test
import kotlin.random.Random

/**
 * Writing rows of cells as CSV and reading them back.
 * Generated: rows of different lengths, with cells made mostly of the characters which need quoting.
 */
class CSVPropertyTest {

    private fun Random.cell(): String {
        return List(edgeInt(0..5)) { listOf("a", ",", "\"", "\r", "\n", " ", ";", "é").random(this) }
            .joinToString("")
    }

    // CSV can't express a row with no cells, so every row has at least one
    private fun Random.rows(): List<List<String>> {
        return List(edgeInt(0..5)) { List(edgeInt(1..4)) { cell() } }
    }

    @Test
    fun `written rows read back unchanged`() {
        forRandom(500) { rows() }.holds { rows ->
            CSVConvert.parse(CSVConvert.toCSV(rows)) == rows
        }
    }
}
