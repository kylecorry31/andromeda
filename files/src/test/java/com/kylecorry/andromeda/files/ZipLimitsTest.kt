package com.kylecorry.andromeda.files

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ZipLimitsTest {

    @TempDir
    lateinit var directory: File

    @Test
    fun acceptsExactLimitsAndReportsCompletedFiles() {
        val archive = archive("a" to 3, "b" to 5)
        val limits = ZipLimits(8, 2, 2)
        val completed = mutableListOf<String>()

        assertEquals(2, ZipUtils.list(archive.inputStream(), limits).size)
        ZipUtils.unzip(archive.inputStream(), directory, limits) { completed.add(it.name) }

        assertEquals(listOf("a", "b"), completed)
        assertEquals(5L, directory.resolve("b").length())
    }

    @Test
    fun rejectsHighlyCompressedDataWithUnknownEntrySize() {
        val archive = archive("large" to 1_000_000)
        assertTrue(archive.size < 1024 * 8)
        rejects(archive, ZipLimits(10_000))
        assertTrue(directory.resolve("large").length() <= 10_000)
    }

    @Test
    fun countsBytesAcrossEntriesIncludingDirectories() {
        rejects(archive("a" to 4, "b" to 5), ZipLimits(8))
        rejects(archive("dir/" to 9), ZipLimits(8))
    }

    @Test
    fun rejectsExtraEntriesBeforeCreatingThem() {
        val archive = archive("a" to 0, "b" to 0)
        rejects(archive, ZipLimits(0, maxCount = 1))
        assertFalse(directory.resolve("b").exists())
        assertEquals(1, ZipUtils.list(archive.inputStream(), 1).size)
    }

    @Test
    fun limitsTotalNameLengthEvenForEmptyFiles() {
        rejects(archive("abc" to 0, "def" to 0), ZipLimits(0, maxNameLengthTotal = 5))
    }

    @Test
    fun allowsMoreThanOneThousandFiles() {
        val archive = archive(*Array(1001) { it.toString() to 1 })
        assertEquals(1001, ZipUtils.list(archive.inputStream(), ZipLimits(1001)).size)
    }

    private fun rejects(archive: ByteArray, limits: ZipLimits) {
        assertThrows(ZipLimitExceededException::class.java) {
            ZipUtils.list(archive.inputStream(), limits)
        }
        assertThrows(ZipLimitExceededException::class.java) {
            ZipUtils.unzip(archive.inputStream(), directory, limits)
        }
    }

    private fun archive(vararg entries: Pair<String, Int>): ByteArray {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            for ((name, size) in entries) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(ByteArray(size))
            }
        }
        return output.toByteArray()
    }
}
