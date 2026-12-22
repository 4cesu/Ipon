package io.github.x4cesu.ipon

import androidx.work.Configuration
import androidx.work.WorkManager

/** Robolectric picks this class by its name. It starts the app before WorkManager is ready, which Android never does. */
class TestIponApplication : IponApplication() {
    override fun onCreate() {
        // WorkManager stays the same for all tests that share a process.
        if (!WorkManager.isInitialized()) WorkManager.initialize(this, Configuration.Builder().build())
        super.onCreate()
    }
}
