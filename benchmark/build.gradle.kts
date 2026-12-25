plugins {
    alias(libs.plugins.android.test)
}

// Macrobenchmarks for SC-002 (cold start), SC-003a (day switch, exercise open, set save) and SC-003b (backup,
// restore, FitNotes import and Add workouts), run against androidApp's `benchmark` build type (T181), which has its
// own id, app.liftmatrix.benchmark, so it installs beside the tester build. The baseline profile follows in T182.
// Run with `ANDROID_SERIAL=<device> ./gradlew :benchmark:connectedBenchmarkAndroidTest` on the reference phone.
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

    buildTypes {
        create("benchmark") {
            isDebuggable = true
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    targetProjectPath = ":androidApp"
    experimentalProperties["android.experimental.self-instrumenting"] = true
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(libs.androidx.test.ext.junit)
    implementation(libs.androidx.test.espresso.core)
    implementation(libs.androidx.test.uiautomator)
    implementation(libs.androidx.benchmark.macro.junit4)
}

// Only the benchmark variant is meaningful: a debug app build gives misleading timings.
androidComponents {
    beforeVariants(selector().all()) { variant ->
        variant.enable = variant.buildType == "benchmark"
    }
}
