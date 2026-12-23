package com.kylecorry.andromeda.files

import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ExternalFileSystemTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val files = ExternalFileSystem(context)

    @Test
    fun overwritingTruncatesTheFile() = runBlocking {
        val uri = Uri.parse("content://${context.packageName}.test/file")

        assertTrue(files.write(uri, "A long file"))
        assertTrue(files.write(uri, "Short"))

        assertEquals("Short", files.read(uri))
    }

    @Test
    fun readingAMissingFileReturnsNull() = runBlocking {
        val uri = Uri.fromFile(File(context.cacheDir, "missing.txt"))

        assertNull(files.read(uri))
    }
}
