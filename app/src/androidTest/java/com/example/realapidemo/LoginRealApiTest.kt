package com.example.realapidemo

import androidx.test.espresso.Espresso.closeSoftKeyboard
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.IdlingRegistry
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.typeText
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.realapidemo.allure.FailureCaptureRule
import com.example.realapidemo.allure.attach
import com.example.realapidemo.allure.attachDeviceInfo
import com.example.realapidemo.allure.attachScreenshot
import com.example.realapidemo.allure.step
import com.example.realapidemo.network.ApiCaptureListener
import com.example.realapidemo.network.OkHttpIdlingResource
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import io.qameta.allure.kotlin.Description
import io.qameta.allure.kotlin.Epic
import io.qameta.allure.kotlin.Feature
import io.qameta.allure.kotlin.Story
import okhttp3.Dispatcher
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import javax.inject.Inject

/**
 * The whole point of this class:
 *
 *   1. Tap the Login button on the real Activity
 *   2. App makes a REAL HTTP call to https://sboxmob2.lazypay.in/auth/login
 *      (or whatever Proxyman / your environment routes it to)
 *   3. We assert on the captured response (status code, body, fields)
 *   4. We assert on the resulting UI state (dashboard visible / error visible)
 *
 * Each test flow is wrapped in Allure steps so the report shows:
 *
 *   STEP 1: Click Login Button         ✓
 *   STEP 2: API /auth/login → 200      ✓   [Request Body, Response Body attached]
 *   STEP 3: Dashboard visible          ✓   [Screenshot attached]
 *
 * On failure, FailureCaptureRule attaches a screenshot, the full list of
 * captured API calls, and a "Root Cause" classification (API Failure vs
 * UI Assertion vs No API Call vs Crash).
 *
 * No mocking. No Thread.sleep. No fake server.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
@Epic("Authentication")
@Feature("Login")
class LoginRealApiTest {

    @Inject lateinit var listener: ApiCaptureListener
    @Inject lateinit var dispatcher: Dispatcher

    private val hiltRule = HiltAndroidRule(this)
    private val activityRule = ActivityScenarioRule(MainActivity::class.java)
    private val failureCapture = FailureCaptureRule { listener }

    // Hilt MUST run before Activity creation, hence the chain order.
    // FailureCaptureRule wraps the whole chain so it sees ANY failure.
    @get:Rule
    val chain: RuleChain = RuleChain
        .outerRule(failureCapture)
        .around(hiltRule)
        .around(activityRule)

    private lateinit var idling: OkHttpIdlingResource

    @Before
    fun setUp() {
        hiltRule.inject()
        listener.reset()

        // Register the IdlingResource AFTER Hilt injection so we get
        // the same Dispatcher instance the production OkHttpClient uses.
        idling = OkHttpIdlingResource("OkHttp", dispatcher)
        IdlingRegistry.getInstance().register(idling)

        attachDeviceInfo()
    }

    @After
    fun tearDown() {
        IdlingRegistry.getInstance().unregister(idling)
    }

    // ---------------------------------------------------------------
    // HAPPY PATH
    // ---------------------------------------------------------------
    @Test
    @Story("Login success")
    @Description("Real /auth/login call returns 200, dashboard appears with Welcome <name>.")
    fun login_success_verifies_real_api_response_AND_dashboard_ui() {

        step("STEP 1: Click Login Button") {
            onView(withId(R.id.etUsername)).perform(typeText("emilys"))
            closeSoftKeyboard()
            onView(withId(R.id.etPassword)).perform(typeText("emilyspass"))
            closeSoftKeyboard()
            onView(withId(R.id.btnLogin)).perform(click())
            // No Thread.sleep — Espresso auto-waits via OkHttpIdlingResource.
        }

        step("STEP 2: API /api/login → ${listener.statusCode ?: "no call"}") {
            // Fail fast with a clear message if the network call never even
            // reached the interceptor (UnknownHost / SSL / timeout / button
            // click never triggered the call). Otherwise downstream asserts
            // crash with confusing "expected ... was: null".
            assertWithMessage(
                "No HTTP call was captured. Possible causes:\n" +
                    "  • Device offline / DNS / SSL failure (cert untrusted by Proxyman)\n" +
                    "  • Login button click didn't trigger ViewModel.login()\n" +
                    "  • OkHttp interceptor not wired (Hilt @TestInstallIn issue)"
            ).that(listener.url).isNotNull()

            assertThat(listener.url).contains("/api/login")
            assertThat(listener.method).isEqualTo("POST")
            assertThat(listener.statusCode).isEqualTo(200)
            // Whitespace-insensitive checks — handles both minified and
            // pretty-printed JSON responses (Proxyman / mock servers tend
            // to pretty-print).
            val normalized = listener.responseBody.orEmpty().replace(Regex("\\s+"), "")
            assertThat(normalized).contains("\"username\":\"emilys\"")
            assertThat(normalized).contains("\"accessToken\"")
            assertThat(listener.requestBody).contains("emilyspass")
            assertThat(listener.durationMs).isLessThan(15_000L)
            attach("Request URL", "${listener.method} ${listener.url}")
            attach("Request Body", listener.requestBody)
            attach("Response Body (status ${listener.statusCode}, ${listener.durationMs} ms)", listener.responseBody)
        }

        step("STEP 3: Dashboard visible") {
            onView(withId(R.id.tvDashboard))
                .check(matches(isDisplayed()))
                .check(matches(withText("Welcome Emily")))
            attachScreenshot("Dashboard")
        }
    }

    // ---------------------------------------------------------------
    // FAILURE PATH (still real API, just wrong password)
    // ---------------------------------------------------------------
    @Test
    @Story("Login failure")
    @Description("Real /auth/login call returns 4xx for invalid creds, error label shown.")
    fun login_failure_verifies_error_api_AND_error_ui() {

        step("STEP 1: Click Login Button (with wrong password)") {
            onView(withId(R.id.etUsername)).perform(typeText("emilys"))
            closeSoftKeyboard()
            onView(withId(R.id.etPassword)).perform(typeText("WRONG_PASSWORD"))
            closeSoftKeyboard()
            onView(withId(R.id.btnLogin)).perform(click())
        }

        step("STEP 2: API /auth/login → ${listener.statusCode}") {
            assertThat(listener.url).contains("/api/login")
            assertThat(listener.statusCode).isAnyOf(400, 401)
            assertThat(listener.responseBody).contains("Invalid credentials")
            attach("Request URL", "${listener.method} ${listener.url}")
            attach("Request Body", listener.requestBody)
            attach("Response Body (status ${listener.statusCode}, ${listener.durationMs} ms)", listener.responseBody)
        }

        step("STEP 3: Error label visible") {
            onView(withId(R.id.tvError)).check(matches(isDisplayed()))
            attachScreenshot("Error State")
        }
    }
}
