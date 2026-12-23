package com.kylecorry.andromeda.exceptions

import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ApplicationInfo
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test

class AppDetailsBugReportGeneratorTest {

    @Test
    fun marksDebugBuilds() {
        assertEquals(true, isMarkedAsDebug(ApplicationInfo.FLAG_DEBUGGABLE))
        assertEquals(false, isMarkedAsDebug(0))
    }

    private fun isMarkedAsDebug(appFlags: Int): Boolean {
        val context: Context = object :
            ContextWrapper(InstrumentationRegistry.getInstrumentation().targetContext) {
            override fun getApplicationInfo() = ApplicationInfo().apply { flags = appFlags }
        }
        return AppDetailsBugReportGenerator("Test").generate(context, Exception()).endsWith("(Debug)")
    }
}
