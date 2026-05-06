package com.example.realapidemo.allure

import com.example.realapidemo.network.ApiCaptureListener
import org.junit.rules.TestWatcher
import org.junit.runner.Description

/**
 * On every test failure, attaches forensic data to the Allure report:
 *
 *   • Screenshot of whatever was on screen at the moment of failure
 *   • List of ALL captured API calls during this test (full URL, method,
 *     status, request body, response body, duration)
 *   • A "Root Cause" summary that classifies the failure into:
 *       - API Failure        (any 4xx/5xx response captured)
 *       - No API Call        (test failed before any HTTP traffic)
 *       - UI Assertion       (Espresso/Truth assertion error after a 200 OK)
 *       - Setup / Crash      (any other non-assertion exception)
 *
 * Usage (in a test class):
 *
 *   @get:Rule
 *   val failureCapture = FailureCaptureRule { listener }
 *
 * Pass a lambda (not the listener directly) because Hilt injects the
 * listener AFTER rule construction.
 */
class FailureCaptureRule(
    private val listenerProvider: () -> ApiCaptureListener
) : TestWatcher() {

    override fun failed(e: Throwable, description: Description) {
        runCatching { attachScreenshot("Failure Screenshot") }

        val listener = runCatching { listenerProvider() }.getOrNull()
        val calls = listener?.calls.orEmpty()

        if (calls.isNotEmpty()) {
            val summary = buildString {
                appendLine("Total HTTP calls: ${calls.size}")
                appendLine()
                calls.forEachIndexed { i, c ->
                    appendLine("[#${i + 1}] ${c.method} ${c.url}")
                    appendLine("       status:   ${c.statusCode}")
                    appendLine("       duration: ${c.durationMs} ms")
                    if (!c.requestBody.isNullOrBlank()) {
                        appendLine("       request:  ${c.requestBody.take(500)}")
                    }
                    if (!c.responseBody.isNullOrBlank()) {
                        appendLine("       response: ${c.responseBody.take(500)}")
                    }
                    appendLine()
                }
            }
            attach("All API Calls", summary)
        }

        attach("Exception", "${e.javaClass.name}: ${e.message}")
        attach("Stack Trace", e.stackTraceToString())
        attach("Root Cause", inferRootCause(e, calls))
    }

    private fun inferRootCause(
        e: Throwable,
        calls: List<ApiCaptureListener.Record>
    ): String {
        val firstBadApi = calls.firstOrNull { it.statusCode >= 400 }
        return when {
            firstBadApi != null ->
                "API Failure — ${firstBadApi.method} ${firstBadApi.url} returned ${firstBadApi.statusCode}"
            calls.isEmpty() ->
                "No API Call — test failed before any HTTP request was made " +
                    "(likely UI/setup issue, e.g. view not found, click target missing)"
            e is AssertionError ->
                "UI Assertion — all APIs returned 2xx/3xx but a UI/state assertion failed"
            else ->
                "Setup / Crash — unexpected ${e.javaClass.simpleName}: ${e.message}"
        }
    }
}
