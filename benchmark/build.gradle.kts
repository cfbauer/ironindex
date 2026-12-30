plugins {
    alias(libs.plugins.android.test)
    // Makes the benchmarkRelease and nonMinifiedRelease variants and the generateBaselineProfile task (T182).
    alias(libs.plugins.baselineprofile)
}

// Runs against androidApp's benchmark and profile builds, which have their own id, app.liftmatrix.benchmark, so they
// install beside the tester build. Use ANDROID_SERIAL to pick the device (docs/guides/running-tests.md › Benchmarks):
// - Macrobenchmarks for SC-002 (cold start), SC-003a (day switch, exercise open, set save) and SC-003b (backup,
//   restore, FitNotes import and Add workouts), T181: `./gradlew :benchmark:connectedBenchmarkReleaseAndroidTest`.
// - The baseline profile for Home and the training screen, T182: `./gradlew :androidApp:generateBaselineProfile`,
//   which runs BaselineProfileGenerator on the nonMinifiedRelease build and saves the profile in androidApp/src.
// The plugin enables only those two variants and hands each its own tests: Macrobenchmarks in benchmarkRelease,
// BaselineProfileRule in nonMinifiedRelease.
android {
    // Also this test APK's id. It can't be app.liftmatrix.benchmark, the app it measures.
    namespace = "app.liftmatrix.benchmark.test"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        minSdk = 29
        targetSdk = 37
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    targetProjectPath = ":androidApp"
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

baselineProfile {
    // The device ANDROID_SERIAL names; profile capture needs Android 13 (API 33) or later.
    useConnectedDevices = true
}

dependencies {
    implementation(libs.androidx.test.ext.junit)
    implementation(libs.androidx.test.espresso.core)
    implementation(libs.androidx.test.uiautomator)
    implementation(libs.androidx.benchmark.macro.junit4)
}
