import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.sqldelight)
}

kotlin {
    // Android target (AGP 9 Kotlin Multiplatform library plugin; the source sets are androidMain and androidHostTest).
    android {
        namespace = "app.ironindex.core"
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
        // commonMain stays platform-neutral: no Android dependencies here (contracts/platform-interfaces.md, Rules).
        commonMain.dependencies {
            implementation(libs.sqldelight.runtime)
            implementation(libs.sqldelight.coroutines)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.datetime)
            implementation(libs.androidx.datastore.preferences.core)
            implementation(libs.koin.core)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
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

sqldelight {
    databases {
        create("IronIndexDb") {
            packageName.set("app.ironindex.db")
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
