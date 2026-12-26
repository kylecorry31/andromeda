package com.kylecorry.andromeda.files

import java.io.IOException

/**
 * [maxBytes] counts decompressed data across all entries, including directories.
 * [maxNameLengthTotal] bounds the total number of characters retained for entry names.
 */
data class ZipLimits(
    val maxBytes: Long,
    val maxCount: Int = 100_000,
    val maxNameLengthTotal: Int = 8_000_000
) {
    init {
        require(maxBytes >= 0 && maxCount >= 0 && maxNameLengthTotal >= 0)
    }
}

class ZipLimitExceededException(message: String) : IOException(message)
