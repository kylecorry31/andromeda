package com.kylecorry.andromeda.fragments

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity

class TestActivity : AndromedaActivity() {
    val resumeCount: Int
        get() = lifecycleHookTrigger.onResume()
}

class ResultActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(RESULT_OK)
        finish()
    }
}

/**
 * Wait up to 5 seconds for a condition
 */
fun waitFor(condition: () -> Boolean): Boolean {
    repeat(100) {
        if (condition()) {
            return true
        }
        Thread.sleep(50)
    }
    return condition()
}
