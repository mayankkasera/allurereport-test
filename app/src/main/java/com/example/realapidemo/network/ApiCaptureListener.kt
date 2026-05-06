package com.example.realapidemo.network

import java.util.concurrent.CopyOnWriteArrayList
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Holds captured network calls.
 *
 * Two views into the data:
 *  - "Last call" properties (url, method, statusCode, ...) — backwards-compat
 *    with existing tests that read the most recent call directly.
 *  - [calls] — full ordered list of all calls captured since the last [reset].
 *    Useful for tests that hit multiple endpoints, and for the Allure
 *    failure capture rule which dumps the whole list when a test fails.
 *
 * This is a Hilt @Singleton — production code, the test class, and the
 * interceptor all see the SAME instance.
 */
@Singleton
class ApiCaptureListener @Inject constructor() {

    /** Immutable snapshot of one captured HTTP call. */
    data class Record(
        val method: String,
        val url: String,
        val requestBody: String?,
        val statusCode: Int,
        val responseBody: String?,
        val durationMs: Long
    )

    private val _calls = CopyOnWriteArrayList<Record>()

    /** Ordered list of every call captured since [reset]. */
    val calls: List<Record> get() = _calls.toList()

    @Volatile var url: String? = null
    @Volatile var method: String? = null
    @Volatile var requestBody: String? = null
    @Volatile var statusCode: Int? = null
    @Volatile var responseBody: String? = null
    @Volatile var durationMs: Long = 0

    /** Called by [RealApiInterceptor] after every HTTP call completes. */
    fun record(record: Record) {
        _calls += record
        method = record.method
        url = record.url
        requestBody = record.requestBody
        statusCode = record.statusCode
        responseBody = record.responseBody
        durationMs = record.durationMs
    }

    fun reset() {
        _calls.clear()
        url = null
        method = null
        requestBody = null
        statusCode = null
        responseBody = null
        durationMs = 0
    }
}
