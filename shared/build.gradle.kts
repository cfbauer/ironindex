import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.sqldelight)
}

kotlin {
    // Android target (AGP 9 Kotlin Multiplatform library plugin; the source sets are androidMain and androidHostTest).
    android {
        namespace = "app.liftmatrix.core"
        compileSdk {
            version = release(37) { minorApiLevel = 2 }
        }
        minSdk = 29
        withHostTest { }
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    // Desktop JVM target, so domain and database tests run fast on a laptop and in CI (plan.md, Structure Decision).
    jvm {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    sourceSets {
        // commonMain stays platform-neutral: no Android-only dependencies here (contracts/platform-interfaces.md,
        // Rules). DataStore Preferences is a multiplatform library, so it is allowed (research R5).
        // `api`: these types appear in the shared core's public API (database, preferences, DI, dates, flows).
        commonMain.dependencies {
            api(libs.sqldelight.runtime)
            api(libs.sqldelight.coroutines)
            api(libs.kotlinx.coroutines.core)
            api(libs.kotlinx.datetime)
            api(libs.androidx.datastore.preferences.core)
            api(libs.koin.core)
            // Multiplatform file access for backup, restore and export (copy, atomic rename, delete).
            implementation(libs.okio)
        }
        commonTest {
            // Test fixtures with no driver or file access, also compiled into androidApp's device tests (ImportTest).
            kotlin.srcDir("src/commonFixtures/kotlin")
            dependencies {
                implementation(libs.kotlin.test)
                implementation(libs.kotlinx.coroutines.test)
            }
        }
        androidMain.dependencies {
            implementation(libs.sqldelight.android.driver)
            implementation(libs.kotlinx.coroutines.android)
        }
        jvmTest.dependencies {
            implementation(libs.sqldelight.sqlite.driver)
            implementation(libs.sqlite.jdbc)
        }
        getByName("androidHostTest").dependencies {
            implementation(libs.sqldelight.sqlite.driver)
            implementation(libs.sqlite.jdbc)
        }
    }
}

// `./gradlew :shared:jvmTest --tests '*MigrationTest.writeFixture' -Pliftmatrix.fixtureOut=<dir>` writes the fixture
// database for the current schema version (MigrationTest).
tasks.named<Test>("jvmTest") {
    providers.gradleProperty("liftmatrix.fixtureOut").orNull?.let { systemProperty("liftmatrix.fixtureOut", it) }
}

sqldelight {
    databases {
        create("LiftMatrixDb") {
            packageName.set("app.liftmatrix.db")
            // Android 10 (API 29) ships SQLite 3.22, so the 3.18 dialect rejects newer syntax (for example
            // `ON CONFLICT ... DO UPDATE`, 3.24) at compile time, even though the JDBC test driver would accept it.
            dialect(libs.sqldelight.dialect.sqlite318)
            // The .sq files are the current schema; numbered .sqm migrations are verified against it (research R2).
            deriveSchemaFromMigrations.set(false)
            verifyMigrations.set(true)
            schemaOutputDirectory.set(file("src/commonMain/sqldelight/databases"))
        }
    }
}
