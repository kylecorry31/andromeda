package com.kylecorry.andromeda.pdf

import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.util.Size
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.File

class PDFRenderer2Test {

    @Test
    fun recoversFromAnInvalidPage() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File(context.cacheDir, "test.pdf")
        val document = PdfDocument()
        document.finishPage(document.startPage(PdfDocument.PageInfo.Builder(100, 200, 1).create()))
        file.outputStream().use { document.writeTo(it) }
        document.close()

        PDFRenderer2(context, Uri.fromFile(file)).use { renderer ->
            assertEquals(Size(100, 200), renderer.getSize())
            assertThrows(IllegalArgumentException::class.java) {
                renderer.toBitmap(Size(10, 20), page = 5)
            }
            assertEquals(Size(100, 200), renderer.getSize())
            assertEquals(20, renderer.toBitmap(Size(10, 20))?.height)
            assertThrows(IllegalArgumentException::class.java) {
                renderer.toBitmap(Size(10, 20), page = 5)
            }
        }
    }
}
