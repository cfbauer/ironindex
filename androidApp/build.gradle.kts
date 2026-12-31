import java.util.Properties
import javax.inject.Inject
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Signs release builds with the Google Play upload key when keystore.properties (gitignored) is at the repo root, with
// storeFile, storePassword, keyAlias and keyPassword. Without it, release builds are unsigned and CI is unaffected.
// The key only proves an upload comes from the owner: Google Play signs what users install with its own key (T309), so
// a release build made here can't install over one from Google Play, or the other way round.
val uploadSigning: Properties? = rootProject.file("keystore.properties").takeIf { it.exists() }?.let { file ->
    Properties().apply { file.inputStream().use { load(it) } }
}

plugins {
    // AGP 9 compiles Kotlin itself (built-in Kotlin), so org.jetbrains.kotlin.android is not applied.
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
    // Makes the benchmarkRelease and nonMinifiedRelease builds below, and puts the generated baseline profile in the
    // release and benchmark builds (T182, research R4).
    alias(libs.plugins.baselineprofile)
}

android {
    namespace = "app.liftmatrix.android"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        // The final id (research R13, T189, T298). Changing it makes a new app for Android and Google Play.
        applicationId = "app.liftmatrix"
        minSdk = 29
        targetSdk = 37
        versionCode = 3
        versionName = "1.0.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (uploadSigning != null) {
            create("upload") {
                storeFile = file(uploadSigning.getProperty("storeFile"))
                storePassword = uploadSigning.getProperty("storePassword")
                keyAlias = uploadSigning.getProperty("keyAlias")
                keyPassword = uploadSigning.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            // Installs beside the release build; the launcher label comes from src/debug/res/values/strings.xml.
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfigs.findByName("upload")?.let { signingConfig = it }
        }
        // The benchmark module's builds, which the baseline profile plugin would otherwise make from release with its
        // id and the upload key: they would then clash with the installed app, and the test run would uninstall it, data
        // and all. Declared here, they have their own id and label, so they sit beside the installed app on the
        // reference phone, and the debug key. Both carry the reference history and the activity that loads it
        // (src/benchmarkShared, added below).
        // The Macrobenchmarks (SC-002 to SC-003b, T181): minified like release, and profileable.
        create("benchmarkRelease") {
            initWith(getByName("release"))
            applicationIdSuffix = ".benchmark"
            versionNameSuffix = "-benchmark"
            signingConfig = signingConfigs.getByName("debug")
        }
        // Baseline profile generation (T182): not minified, so the profile names the classes R8 then optimizes.
        create("nonMinifiedRelease") {
            initWith(getByName("release"))
            isMinifyEnabled = false
            isShrinkResources = false
            applicationIdSuffix = ".benchmark"
            versionNameSuffix = "-profile"
            signingConfig = signingConfigs.getByName("debug")
        }
    }


    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    sourceSets {
        // The shared module's driver-free test fixtures (the FitNotes backup builder), so ImportTest builds the same
        // file the shared tests do.
        getByName("androidTest").kotlin.directories.add("../shared/src/commonFixtures/kotlin")
    }

    lint {
        lintConfig = file("lint.xml")
        abortOnError = true
        checkDependencies = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(":shared"))

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.profileinstaller)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.datetime)
    implementation(libs.koin.android)
    implementation(libs.koin.androidx.compose)

    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui)
    testImplementation(libs.junit)

    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)

    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.compose.ui.test.junit4.accessibility)
    androidTestImplementation(libs.accessibility.test.framework)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.espresso.core)
    // Answers the system file picker and share sheet, which are other apps a test can't drive (BackupRestoreTest).
    androidTestImplementation(libs.androidx.test.espresso.intents)

    // The baseline profile comes from the benchmark module's BaselineProfileGenerator (T182).
    baselineProfile(project(":benchmark"))
}

// FR-003, Constitution I: no advertising or billing SDK may ship. Fails the build if one is on the release
// runtime classpath, directly or transitively. Run in CI as `:androidApp:checkForbiddenDependencies`.
val forbiddenDependencies = listOf(
    "com.android.billingclient:",
    "com.google.android.gms:play-services-ads",
    "com.google.firebase:firebase-ads",
    "com.google.ads.",
    "com.facebook.android:audience-network-sdk",
    "com.applovin:",
    "com.unity3d.ads:",
    "com.ironsource.",
    "com.chartboost:",
    "com.vungle:",
    "com.inmobi.",
    "com.mbridge.",
    "com.bytedance.sdk:",
    "com.revenuecat.purchases:",
    "com.adcolony:",
    "com.startapp:",
)

tasks.register("checkForbiddenDependencies") {
    group = "verification"
    description = "Fails if an advertising or billing SDK is on the release runtime classpath (FR-003)."
    val rootComponent = configurations.named("releaseRuntimeClasspath")
        .flatMap { it.incoming.resolutionResult.rootComponent }
    val forbidden = forbiddenDependencies
    doLast {
        val seen = mutableSetOf<String>()
        val pending = ArrayDeque(listOf(rootComponent.get()))
        while (pending.isNotEmpty()) {
            pending.removeFirst().dependencies
                .filterIsInstance<org.gradle.api.artifacts.result.ResolvedDependencyResult>()
                .map { it.selected }
                .forEach { component ->
                    val id = component.moduleVersion?.let { "${it.group}:${it.name}" } ?: return@forEach
                    if (seen.add(id)) pending.addLast(component)
                }
        }
        val offenders = seen.filter { id -> forbidden.any { id.startsWith(it) } }.sorted()
        check(offenders.isEmpty()) {
            "Advertising or billing SDKs are not allowed (FR-003, Constitution I): ${offenders.joinToString()}"
        }
        logger.lifecycle("checkForbiddenDependencies: ${seen.size} modules checked, none forbidden.")
    }
}

// The privacy policy (docs/privacy-policy.md, T188) says the app has no internet access. Fails if the merged release
// manifest asks for it, directly or through a library. Drive backup (Update D) needs it: the change that adds it
// removes this check and updates the policy first (T178). Run in CI as `:androidApp:checkNoInternetPermission`.
androidComponents {
    onVariants(selector().withBuildType("release")) { variant ->
        val manifest = variant.artifacts.get(com.android.build.api.artifact.SingleArtifact.MERGED_MANIFEST)
        tasks.register("checkNoInternetPermission") {
            group = "verification"
            description = "Fails if the release build asks for internet access, which the privacy policy rules out."
            inputs.file(manifest)
            doLast {
                val permissions = Regex("<uses-permission[^>]*android:name=\"([^\"]+)\"")
                    .findAll(manifest.get().asFile.readText())
                    .map { it.groupValues[1] }
                    .toList()
                check("android.permission.INTERNET" !in permissions) {
                    "The release build asks for INTERNET, but the privacy policy says it has no internet access " +
                        "(docs/privacy-policy.md). Update the policy first, then this check."
                }
                logger.lifecycle("checkNoInternetPermission: ${permissions.size} permissions, no INTERNET.")
            }
        }
    }
}

// The benchmark and profile builds, and no other, get src/benchmarkShared (BenchmarkActivity, its manifest entry and
// the app label) and the reference histories (tools/refdata, `benchmarkFiles`) as assets under `refdata/`, which
// BenchmarkActivity reads for the Macrobenchmarks (T181) and the baseline profile generator (T182). They are added
// per variant because the baseline profile plugin gives both build types release's manifest, dropping their own.
abstract class ReferenceFiles : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val histories: DirectoryProperty

    @get:OutputDirectory
    abstract val assets: DirectoryProperty

    @get:Inject
    abstract val fileSystem: FileSystemOperations

    @TaskAction
    fun copy() {
        fileSystem.sync {
            from(histories)
            into(assets)
        }
    }
}

val referenceFiles = tasks.register<ReferenceFiles>("referenceFiles") {
    histories.set(rootProject.layout.projectDirectory.dir("tools/refdata/build/benchmark-files"))
    dependsOn(":tools:refdata:benchmarkFiles")
}

val benchmarkShared: Directory = layout.projectDirectory.dir("src/benchmarkShared")

androidComponents {
    listOf("benchmarkRelease", "nonMinifiedRelease").forEach { buildType ->
        onVariants(selector().withBuildType(buildType)) { variant ->
            variant.sources.kotlin?.addStaticSourceDirectory(benchmarkShared.dir("kotlin").asFile.path)
            variant.sources.res?.addStaticSourceDirectory(benchmarkShared.dir("res").asFile.path)
            variant.sources.manifests.addStaticManifestFile(benchmarkShared.file("AndroidManifest.xml").asFile.path)
            variant.sources.assets?.addGeneratedSourceDirectory(referenceFiles, ReferenceFiles::assets)
        }
    }
}
