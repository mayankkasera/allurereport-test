package com.example.realapidemo.network

import okhttp3.Interceptor
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import javax.inject.Inject

/**
 * Pass-through OkHttp interceptor.
 *
 *  - Forwards every request to the real backend untouched (NO mocking).
 *  - Captures request body, response status code and response body
 *    into [ApiCaptureListener] so tests can assert on them.
 *  - On network failure (UnknownHostException, SSL handshake, timeout, etc.)
 *    we STILL record the attempt with `statusCode = -1` and put the error
 *    text into `responseBody`. This lets tests/Allure tell the difference
 *    between "API never called" and "API call attempted but network failed".
 *  - Rebuilds successful responses (because reading the body consumes it once)
 *    so downstream code keeps working normally.
 */
class RealApiInterceptor @Inject constructor(
    private val listener: ApiCaptureListener
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val started = System.currentTimeMillis()

        val reqBodyString: String? = request.body?.let { body ->
            val buf = Buffer()
            body.writeTo(buf)
            buf.readUtf8()
        }

        val response: Response = try {
            chain.proceed(request)
        } catch (t: Throwable) {
            // Record the attempted call so the test can assert / Allure can
            // show "what we tried to call and why it failed", instead of the
            // listener silently staying null.
            listener.record(
                ApiCaptureListener.Record(
                    method = request.method,
                    url = request.url.toString(),
                    requestBody = reqBodyString,
                    statusCode = -1,
                    responseBody = "${t.javaClass.simpleName}: ${t.message}",
                    durationMs = System.currentTimeMillis() - started
                )
            )
            throw t
        }

        val mediaType = response.body?.contentType()
        val bodyString = response.body?.string()

        listener.record(
            ApiCaptureListener.Record(
                method = request.method,
                url = request.url.toString(),
                requestBody = reqBodyString,
                statusCode = response.code,
                responseBody = bodyString,
                durationMs = System.currentTimeMillis() - started
            )
        )

        val newBody = (bodyString ?: "").toResponseBody(mediaType)
        return response.newBuilder().body(newBody).build()
    }
}
