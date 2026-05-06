# Real API UI Test Demo

A single-page Android app that demonstrates how to verify **the real API
response and the resulting UI in a single instrumentation test** — without
`Thread.sleep`, without mocking, and with rich Allure reports for both local
and CI runs.

---

## What it demonstrates

```
┌───────────────────────────────────────────────────────────────────┐
│  Test taps "Log in"  →  real HTTPS POST hits the backend          │
│            ↓                          ↓                           │
│   Espresso auto-waits         RealApiInterceptor captures         │
│   (OkHttpIdlingResource)      request + response into             │
│            ↓                  ApiCaptureListener (singleton)      │
│            ↓                          ↓                           │
│   Assert UI:                  Assert API:                         │
│   tvDashboard visible         statusCode == 200                   │
│   text == "Welcome Emily"     body contains accessToken           │
└───────────────────────────────────────────────────────────────────┘
```

A single `@Test` method asserts on both the captured network call and the
resulting UI state. Each test is wrapped in Allure steps so failures point
to the exact step, the screenshot at the moment of failure, the full HTTP
exchange, and a classified root cause.

---

## Quick start

### Prerequisites

- JDK 17
- Android SDK with platform 34 and build-tools 34
- A connected device or running emulator (USB debugging enabled, online)
- [Allure CLI](https://allurereport.org/docs/install/) (`brew install allure`)

### Run tests + view report

```bash
./gradlew :app:runAllureTests
allure serve app/build/allure-results
```

The `runAllureTests` task installs both APKs, runs `am instrument`, pulls
Allure JSON results from the app sandbox via `run-as`, and produces files
in `app/build/allure-results/`. The Allure CLI then opens an interactive
HTML report in your browser.

> **Why a custom task instead of `connectedDebugAndroidTest`?** AGP's
> default test task uninstalls the app immediately after the run, which
> wipes the app sandbox where Allure writes its JSON files. The custom task
> drives `install → run → pull → uninstall` in a single shell pipeline so
> the results are pulled before the sandbox disappears.

---

## Allure report — what you see

Each test renders as a tree of steps with attachments:

```
LoginRealApiTest > login_success_verifies_real_api_response_AND_dashboard_ui

    STEP 1: Click Login Button                                      ✓
    STEP 2: API /auth/login → 200                                   ✓
        ▸ Request URL    POST https://example.com/auth/login
        ▸ Request Body   {"username":"emilys","password":"emilyspass"}
        ▸ Response Body  {"id":1,"username":"emilys", ... }
    STEP 3: Dashboard visible                                       ✓
        ▸ Dashboard      <PNG screenshot, 44 KB>
```

On failure, `FailureCaptureRule` automatically attaches:

| Attachment | Content |
|---|---|
| `Failure Screenshot` | The exact UI at the moment the assertion threw |
| `All API Calls` | Full list of every HTTP call made during the test |
| `Exception` / `Stack Trace` | The thrown error, fully expanded |
| `Root Cause` | One of: `API Failure`, `UI Assertion`, `No API Call`, `Crash` |

The `AllureOkHttpInterceptor` also records every HTTP call as its own step
(method, path, status, duration, request body, response body) without the
test having to do anything explicit.

### Writing tests with Allure steps

```kotlin
step("STEP 1: Click Login Button") {
    onView(withId(R.id.btnLogin)).perform(click())
}

step("STEP 2: API /auth/login → ${listener.statusCode}") {
    assertThat(listener.statusCode).isEqualTo(200)
    attach("Response Body", listener.responseBody)
}

step("STEP 3: Dashboard visible") {
    onView(withId(R.id.tvDashboard)).check(matches(isDisplayed()))
    attachScreenshot("Dashboard")
}
```

Any throwable inside a `step { }` block marks the step red in the report
with the full stack trace. Successful blocks are green.

---

## Architecture

```
                 ┌──────────────────────────────────────────────┐
                 │                LoginRealApiTest              │
                 │   step(...) { onView(...).perform(click()) } │
                 │   step(...) { assertThat(...).isEqualTo(.) } │
                 │   step(...) { attachScreenshot("...") }      │
                 └──────────────────────────────────────────────┘
                                       │
                                       ▼
   ┌─────────────────────┐     ┌─────────────────────┐     ┌───────────────────┐
   │ Allure RunListener  │◀────│   HiltTestRunner    │◀───▶│ Hilt @TestInstall │
   │ (writes JSON to     │     │ : AllureAndroidJUR  │     │   AllureNetwork   │
   │  internal filesDir) │     └─────────────────────┘     │      Module       │
   └─────────────────────┘                                 └───────────────────┘
              ▲                                                      │
              │                                                      ▼
              │                                  ┌────────────────────────────────┐
              │                                  │  OkHttpClient interceptors:    │
              │                                  │   • RealApiInterceptor         │
              │                                  │   • AllureOkHttpInterceptor    │
              │                                  │   • HttpLoggingInterceptor     │
              │                                  └────────────────────────────────┘
              │                                                      │
              └─── HTTP call → Allure step + attachments ─────────────┘

   On failure: FailureCaptureRule (TestWatcher) →
       screenshot + full API call list + classified root cause
```

### Key components

| File | Responsibility |
|---|---|
| `RealApiInterceptor` | Records every HTTP call (success or failure) into `ApiCaptureListener` |
| `ApiCaptureListener` | `@Singleton` shared between production code and test — exposes `last call` fields and a full `calls: List<Record>` |
| `OkHttpIdlingResource` | Espresso `IdlingResource` backed by OkHttp's `Dispatcher`, eliminating `Thread.sleep` |
| `HiltTestRunner` | Boots `HiltTestApplication`, extends `AllureAndroidJUnitRunner`, points Allure to `filesDir/allure-results` |
| `AllureNetworkModule` | `@TestInstallIn` module that swaps the production `OkHttpClient` for one with `AllureOkHttpInterceptor` added |
| `AllureOkHttpInterceptor` | Turns every HTTP call into an Allure step with request/response attachments and red badge on 4xx/5xx |
| `FailureCaptureRule` | JUnit `TestWatcher` — on test failure, attaches screenshot, full call list, and a `Root Cause` summary |
| `TestSteps.kt` | Kotlin DSL: `step(...)`, `attach(...)`, `attachScreenshot(...)` |

---

## Project structure

```
app/src/main/java/com/example/realapidemo/
├── DemoApp.kt                       # @HiltAndroidApp
├── MainActivity.kt                  # @AndroidEntryPoint, login screen + dashboard
├── LoginViewModel.kt                # @HiltViewModel
├── data/
│   ├── Models.kt                    # LoginRequest, LoginResponse
│   ├── AuthApi.kt                   # Retrofit interface
│   └── AuthRepository.kt
├── di/
│   └── NetworkModule.kt             # Production Hilt module
└── network/
    ├── ApiCaptureListener.kt
    ├── RealApiInterceptor.kt
    └── OkHttpIdlingResource.kt

app/src/androidTest/java/com/example/realapidemo/
├── HiltTestRunner.kt
├── LoginRealApiTest.kt
└── allure/
    ├── AllureNetworkModule.kt       # @TestInstallIn(replaces = [NetworkModule::class])
    ├── AllureOkHttpInterceptor.kt
    ├── FailureCaptureRule.kt
    └── TestSteps.kt
```

---

## CI / CD — GitHub Actions

The workflow at [`.github/workflows/android-test.yml`](.github/workflows/android-test.yml)
runs on every push and pull request:

1. Boot an Android emulator (API 33, KVM-accelerated, AVD cached across runs).
2. Run `./gradlew :app:runAllureTests`.
3. Generate the Allure HTML report (with merged history for trends).
4. Upload `allure-report` and `allure-results` as workflow artifacts.
5. On `main`/`master` push: deploy the report to GitHub Pages.
6. On pull requests: comment a link back to the run.

### One-time repository setup

In **Settings → Pages**, set **Source** to **GitHub Actions**.

No secrets are required — the workflow uses the built-in `GITHUB_TOKEN`.

### Cost

| Item | Cost |
|---|---|
| GitHub Actions runners (Linux) | Free up to 2,000 min/month on private repos; unlimited on public repos |
| GitHub Pages hosting | Free, unlimited bandwidth |
| Allure / all test dependencies | Free (Apache 2.0) |

A typical run takes ~3-4 minutes once the AVD cache is warm.

### Outputs per run

| Where | What |
|---|---|
| Workflow artifacts (`allure-report`) | Downloadable zip of the static HTML site |
| GitHub Pages | `https://<owner>.github.io/<repo>/` — latest report from `main` |
| PR comment | Link back to the run with instructions to download the artifact |

---

## HTTPS traffic inspection with Proxyman (optional)

The debug build trusts user-installed CAs so a Proxyman-issued certificate
on the device can decrypt HTTPS traffic. Release builds are unaffected.

```
app/src/debug/AndroidManifest.xml                       ← attaches networkSecurityConfig
app/src/debug/res/xml/network_security_config.xml       ← trusts user + system CAs
```

### Setup

1. Start Proxyman on your Mac (default port `9090`) and note your local IP.
2. Boot the emulator with the proxy:
   ```bash
   emulator -avd <YOUR_AVD> -http-proxy http://<MAC_IP>:9090
   ```
   Or set it on a running device:
   ```bash
   adb shell settings put global http_proxy <MAC_IP>:9090
   # to remove: adb shell settings put global http_proxy :0
   ```
3. On the device, open `http://proxy.man/ssl` in a browser, download the
   `.cer`, then **Settings → Security → Install a certificate → CA
   certificate**.
4. Reinstall the app: `./gradlew :app:installDebug`.

### Common issues

| Symptom | Fix |
|---|---|
| `SSLHandshakeException: Trust anchor for certification path not found` | The Proxyman CA isn't installed on the device, or the release variant is in use. Reinstall the debug APK and verify the CA in **Settings → Security → Trusted credentials → User**. |
| Proxyman shows no traffic | `adb shell settings get global http_proxy` — confirm the proxy is set. Check macOS firewall is allowing Proxyman. |
| `Cleartext HTTP traffic not permitted` | You're running the release variant. The network config is debug-only by design. |

---

## Troubleshooting

| Symptom | Fix |
|---|---|
| Allure report is empty after a test run | Check `app/build/allure-results/` for `*-result.json` files. If missing, ensure you ran `:app:runAllureTests` (not `:app:connectedDebugAndroidTest`). |
| `responseBody == null` in assertions | The HTTP call never reached the interceptor — likely a network/SSL failure. With the current `RealApiInterceptor`, failed attempts are recorded with `statusCode = -1` and the exception text in `responseBody`. |
| Multiple devices connected | `./gradlew :app:runAllureTests -Pandroid.injected.testOnly=false -Pandroid.testInstrumentationRunnerArguments.deviceSerial=<SERIAL>` |
| Hilt component generation fails after upgrade | `./gradlew --stop && ./gradlew clean :app:runAllureTests` |

---

## License

This is a self-contained demo project. Use any code from it freely.
