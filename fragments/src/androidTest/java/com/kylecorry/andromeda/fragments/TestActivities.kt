package com.kylecorry.andromeda.fragments

class TestActivity : AndromedaActivity() {
    val resumeCount: Int
        get() = lifecycleHookTrigger.onResume()
}
