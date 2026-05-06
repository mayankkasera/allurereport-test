package com.example.realapidemo.allure

import io.qameta.allure.kotlin.Allure
import io.qameta.allure.kotlin.model.Status
import io.qameta.allure.kotlin.model.StepResult
import okhttp3.Interceptor
import okhttp3.Response
import okio.Buffer
import java.util.UUID

/**
 * OkHttp interceptor (test-only) that turns every HTTP call into an Allure step.
 *
 * What you see in the Allure report:
 *   ▸ STEP: API: POST /auth/login → 200 (124 ms)        [green/red badge]
 *       ATTACHMENT: Request Body  (text)
 *       ATTACHMENT: Response Body (json)
 *
 * On any 4xx/5xx the step is marked FAILED in the report (red), so you
 * instantly see "API failure" without parsing logs.
 *
 * Lives in `androidTest` so the production APK stays untouched. Wired in via
 * [AllureNetworkModule] using Hilt's @TestInstallIn.
 */
class AllureOkHttpInterceptor : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val started = System.currentTimeMillis()

        val reqBody = request.body?.let { body ->
            val buf = Buffer()
            body.writeTo(buf)
            buf.readUtf8()
        }

        val (response, error) = try {
            chain.proceed(request) to null
        } catch (t: Throwable) {
            null to t
        }

        val took = System.currentTimeMillis() - started
        val path = request.url.encodedPath
        val code = response?.code

        val stepName = buildString {
            append("API: ")
            append(request.method)
            append(' ').append(path)
            if (code != null) append(" → ").append(code)
            append(" (").append(took).append(" ms)")
        }

        val uuid = UUID.randomUUID().toString()
        Allure.lifecycle.startStep(uuid, StepResult().apply { name = stepName })

        // Attach request body (if any).
        if (!reqBody.isNullOrBlank()) {
            Allure.attachment("Request Body", reqBody)
        }

        // Read & re-wrap the response body so downstream code still works,
        // and attach the body for the report.
        val rebuilt: Response? = response?.let { resp ->
            val mediaType = resp.body?.contentType()
            val bodyString = resp.body?.string()
            if (!bodyString.isNullOrBlank()) {
                Allure.attachment("Response Body", bodyString)
            }
            val newBody = okhttp3.ResponseBody.create(mediaType, bodyString ?: "")
            resp.newBuilder().body(newBody).build()
        }

        when {
            error != null -> {
                Allure.attachment("Error", "${error.javaClass.simpleName}: ${error.message}")
                Allure.lifecycle.updateStep(uuid) { it.status = Status.BROKEN }
                Allure.lifecycle.stopStep(uuid)
                throw error
            }
            code != null && code >= 400 -> {
                Allure.lifecycle.updateStep(uuid) { it.status = Status.FAILED }
                Allure.lifecycle.stopStep(uuid)
            }
            else -> {
                Allure.lifecycle.updateStep(uuid) { it.status = Status.PASSED }
                Allure.lifecycle.stopStep(uuid)
            }
        }

        return rebuilt!!
    }
}
