plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

android {
    namespace = "com.example.realapidemo"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.example.realapidemo"
        minSdk = 24
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "com.example.realapidemo.HiltTestRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
        debug {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        viewBinding = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)

    implementation(libs.kotlinx.coroutines.android)

    // network
    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.moshi)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)
    implementation(libs.moshi)
    implementation(libs.moshi.kotlin)

    // production-ship copy of espresso-idling-resource is needed because we expose
    // a CountingIdlingResource pattern from production code (kept tiny / no-op friendly).
    implementation(libs.espresso.idling.resource)

    // DI
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)

    // unit tests
    testImplementation(libs.junit)

    // instrumented tests (run on emulator/device)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.rules)
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(libs.truth)
    androidTestImplementation(libs.hilt.testing)
    kspAndroidTest(libs.hilt.compiler)

    // Allure Report — rich step-by-step HTML test report with attachments.
    androidTestImplementation(libs.allure.kotlin.model)
    androidTestImplementation(libs.allure.kotlin.commons)
    androidTestImplementation(libs.allure.kotlin.junit4)
    androidTestImplementation(libs.allure.kotlin.android)
}

// ----------------------------------------------------------------------------
// Allure: run instrumented tests AND pull results in a single gradle task.
//
// Why a custom task instead of `connectedDebugAndroidTest`?
//
//   AGP's `connectedAndroidTest` UNINSTALLS both the main APK and the test APK
//   after the test run completes. By the time any `finalizedBy` task runs,
//   the app sandbox (where Allure writes its JSON results to internal
//   `filesDir`) is gone — `run-as` returns "unknown package" and there's
//   nothing left to pull.
//
//   Solution: drive the install + `am instrument` + pull cycle ourselves so
//   the app stays installed throughout the pull, then optionally uninstall.
//
// HiltTestRunner writes Allure JSON results into the app's INTERNAL files dir:
//
//   /data/data/com.example.realapidemo/files/allure-results/
//
// We stream a tar from the app's sandbox via `run-as` and extract locally.
// This works on every Android version with scoped storage because we never
// touch /sdcard/.
//
// Run it with:    ./gradlew :app:runAllureTests
// View report:    allure serve app/build/allure-results
// ----------------------------------------------------------------------------
val allureAppId = "com.example.realapidemo"
val allureTestRunner = "$allureAppId.test/$allureAppId.HiltTestRunner"

val runAllureTests by tasks.registering(Exec::class) {
    group = "verification"
    description = "Install + run instrumented tests + pull Allure results " +
        "(without AGP's auto-uninstall in the way)"
    dependsOn("installDebug", "installDebugAndroidTest")
    val outDir = layout.buildDirectory.dir("allure-results").get().asFile
    val outParent = outDir.parentFile.absolutePath
    doFirst {
        outDir.deleteRecursively()
        outDir.mkdirs()
    }
    commandLine(
        "sh", "-c",
        """
        set -e
        echo '[allure] Running instrumented tests via am instrument...'
        adb shell am instrument -w -e debug false $allureTestRunner \
            | tee "${outParent}/instrumentation.log"
        echo
        echo '[allure] Device listing (run-as $allureAppId):'
        adb shell run-as $allureAppId ls -la files/allure-results 2>&1 \
            || echo '  (results dir missing — runner did not write anything)'
        echo '[allure] Streaming tar via run-as...'
        adb exec-out run-as $allureAppId tar c -C files allure-results 2>/dev/null \
            | tar x -C "$outParent" 2>/dev/null \
            || echo '  (tar pipe failed — nothing extracted)'
        echo '[allure] Local listing:'
        ls -la "${outDir.absolutePath}" || true
        """.trimIndent()
    )
    isIgnoreExitValue = true
}
