package com.kylecorry.andromeda.fragments

import androidx.test.core.app.ActivityScenario
import com.kylecorry.andromeda.permissions.PermissionRationale
import com.kylecorry.andromeda.permissions.SpecialPermission
import org.junit.Assert.assertEquals
import org.junit.Test

class AndromedaActivityTest {

    @Test
    fun activityIsSetup() {
        ActivityScenario.launch(TestActivity::class.java).use { scenario ->
            scenario.onActivity {
                assertEquals(1, it.resumeCount)
                it.requestPermission(
                    SpecialPermission.IGNORE_BATTERY_OPTIMIZATIONS,
                    PermissionRationale("Title", "Message")
                ) {}
            }
        }
    }
}
