package com.example.realapidemo.allure

import android.graphics.Bitmap
import android.os.Build
import androidx.test.platform.app.InstrumentationRegistry
import io.qameta.allure.kotlin.Allure
import java.io.ByteArrayOutputStream

/**
 * Tiny DSL on top of Allure-Kotlin so test code reads like the user's example:
 *
 *   step("STEP 1: Click Login Button") {
 *       onView(withId(R.id.btnLogin)).perform(click())
 *   }
 *
 *   step("STEP 2: API /login → 200") {
 *       assertThat(listener.statusCode).isEqualTo(200)
 *       attach("API Response", listener.responseBody)
 *   }
 *
 *   step("STEP 3: Dashboard visible") {
 *       onView(withId(R.id.tvDashboard)).check(matches(isDisplayed()))
 *       attachScreenshot("Dashboard")
 *   }
 *
 * If the block throws, the step is marked FAILED in the Allure report
 * (red X), and the exception is rethrown so JUnit still sees the failure.
 */

/**
 * Wraps a block in an Allure step. Delegates to [Allure.step] which already
 * marks the step PASSED on normal return, FAILED on AssertionError, or
 * BROKEN on any other Throwable, and rethrows.
 */
inline fun <T> step(name: String, crossinline block: () -> T): T =
    Allure.step(name) { block() }

/** Attach plain text to the current step / test. */
fun attach(name: String, body: String?) {
    Allure.attachment(name, body ?: "<null>")
}

/**
 * Take a PNG screenshot of the current UI and attach it.
 *
 * Uses [android.app.UiAutomation.takeScreenshot] which:
 *   - returns a [Bitmap] directly (unlike `UiDevice.takeScreenshot(File)`)
 *   - works regardless of which Activity is on screen, even after a crash
 *   - doesn't need any storage permission
 */
fun attachScreenshot(name: String = "Screenshot"): Boolean {
    return try {
        val uiAutomation = InstrumentationRegistry.getInstrumentation().uiAutomation
        val bitmap: Bitmap = uiAutomation.takeScreenshot()
            ?: run {
                attach("$name (capture failed)", "UiAutomation.takeScreenshot() returned null")
                return false
            }
        val baos = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, baos)
        Allure.attachment(
            name = name,
            content = baos.toByteArray().inputStream(),
            type = "image/png",
            fileExtension = "png"
        )
        true
    } catch (t: Throwable) {
        attach("$name (capture error)", "${t.javaClass.simpleName}: ${t.message}")
        false
    }
}

/** Dump device info — useful header on every test run. */
fun attachDeviceInfo() {
    val info = buildString {
        appendLine("Manufacturer: ${Build.MANUFACTURER}")
        appendLine("Model:        ${Build.MODEL}")
        appendLine("Android:      ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
    }
    attach("Device", info)
}
