package com.example.realapidemo

import android.app.Application
import android.content.Context
import android.os.Bundle
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import dagger.hilt.android.testing.HiltTestApplication
import io.qameta.allure.android.AllureAndroidLifecycle
import io.qameta.allure.android.runners.AllureAndroidJUnitRunner
import io.qameta.allure.kotlin.FileSystemResultsWriter
import java.io.File

/**
 * Custom JUnit runner that:
 *  1) Boots [HiltTestApplication] (instead of [DemoApp]) for instrumented tests.
 *  2) Extends [AllureAndroidJUnitRunner] so the AllureJunit4 RunListener is
 *     auto-registered for every test — no `@RunWith(AllureAndroidJUnit4::class)`
 *     boilerplate needed on test classes.
 *  3) Configures Allure-Kotlin to write results into the app's external files
 *     dir, which doesn't require runtime storage permission on any API level:
 *
 *       /sdcard/Android/data/com.example.realapidemo/files/allure-results/
 *
 *     This path is later pulled to the host by the Gradle task
 *     `fetchAllureResults` (see app/build.gradle.kts).
 *
 * Wired in `app/build.gradle.kts` via `testInstrumentationRunner`.
 */
class HiltTestRunner : AllureAndroidJUnitRunner() {

    companion object {
        private const val TAG = "HiltTestRunner"
        private const val ALLURE_DIR = "allure-results"
    }

    override fun newApplication(
        cl: ClassLoader?,
        name: String?,
        ctx: Context?
    ): Application = super.newApplication(cl, HiltTestApplication::class.java.name, ctx)

    /**
     * Called by [AllureAndroidJUnitRunner.onCreate] BEFORE
     * `super.onCreate(...)`, i.e. BEFORE the instrumentation registers itself.
     *
     * IMPORTANT:
     *   - We must NOT touch [InstrumentationRegistry] here.
     *   - [FileSystemResultsWriter] takes a `() -> File` provider that's
     *     evaluated lazily on the first write, so the registry lookup is
     *     deferred safely.
     */
    override fun createAllureAndroidLifecycle(): AllureAndroidLifecycle =
        AllureAndroidLifecycle(FileSystemResultsWriter { resultsDirectory() })

    /**
     * [onStart] runs AFTER `onCreate` so the instrumentation is fully
     * registered. Eagerly create the results dir + drop a sentinel file so
     * we can confirm the runner actually executed even if the AllureJunit4
     * listener somehow never fires.
     */
    override fun onStart() {
        try {
            val dir = resultsDirectory()
            File(dir, ".runner-started.txt").writeText(
                "HiltTestRunner.onStart at ${System.currentTimeMillis()}\n" +
                    "results dir: ${dir.absolutePath}\n"
            )
            Log.i(TAG, "Allure results dir ready at ${dir.absolutePath}")
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to prepare Allure results dir", t)
        }
        super.onStart()
    }

    private fun resultsDirectory(): File {
        // Use INTERNAL filesDir (`/data/data/<pkg>/files/`) — not external —
        // because Android 11+ scoped storage hides
        // `/sdcard/Android/data/<pkg>/` from `adb shell ls`, breaking the
        // gradle pull task. Internal storage is always accessible via
        // `adb shell run-as <pkg>` for debuggable APKs.
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        return File(ctx.filesDir, ALLURE_DIR).apply { mkdirs() }
    }

    override fun onCreate(arguments: Bundle) {
        super.onCreate(arguments)
        Log.i(TAG, "Listener arg: ${arguments.getCharSequence("listener")}")
    }
}
