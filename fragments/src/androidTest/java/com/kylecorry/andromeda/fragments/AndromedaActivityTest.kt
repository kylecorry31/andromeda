package com.kylecorry.andromeda.fragments

import android.content.Intent
import androidx.test.core.app.ActivityScenario
import com.kylecorry.andromeda.permissions.PermissionRationale
import com.kylecorry.andromeda.permissions.SpecialPermission
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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

    @Test
    fun canRequestAResultFromAResult() {
        var results = 0
        ActivityScenario.launch(TestActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val intent = Intent(activity, ResultActivity::class.java)
                activity.getResult(intent) { _, _ ->
                    results++
                    activity.getResult(intent) { _, _ -> results++ }
                }
            }
            assertTrue("$results results", waitFor { results == 2 })
        }
    }

    @Test
    fun canRequestAPermissionFromAPermissionResult() {
        var results = 0
        ActivityScenario.launch(TestActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.requestPermissions(listOf("test.permission.FIRST")) {
                    results++
                    activity.requestPermissions(listOf("test.permission.SECOND")) { results++ }
                }
            }
            assertTrue("$results results", waitFor { results == 2 })
        }
    }
}
