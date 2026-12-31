package com.kylecorry.andromeda.csv

import com.kylecorry.lynx.anyList
import com.kylecorry.lynx.anyString
import com.kylecorry.lynx.checkThat
import org.junit.jupiter.api.Test

/**
 * Writing rows of cells as CSV and reading them back.
 * Generated: rows of different lengths, with cells made mostly of the characters which need quoting.
 */
class CSVPropertyTest {

    private fun anyCell() = anyString(0..5, listOf("a", ",", "\"", "\r", "\n", " ", ";", "é"))

    // CSV can't express a row with no cells, so every row has at least one
    private fun anyRows() = anyList(anyList(anyCell(), 1..4), 0..5)

    @Test
    fun `written rows read back unchanged`() {
        checkThat(anyRows()).satisfies { rows ->
            CSVConvert.parse(CSVConvert.toCSV(rows)) == rows
        }
    }
}
