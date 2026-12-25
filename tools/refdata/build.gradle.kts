import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
    application
}

// Generator for the reference history (10 years, about 100,000 sets), written as a `.liftmatrix` backup and the same
// rows as a FitNotes `.fitnotes` file, for the performance gates (plan.md, Performance Goals; T180). Run with
// `./gradlew :tools:refdata:run`; the files go to tools/refdata/build/refdata/. Options: see Main.kt.

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
    // The FitNotes version 22 schema the shared tests build their fixture from (FitNotesExport).
    sourceSets.main {
        kotlin.srcDir("../../shared/src/commonFixtures/kotlin")
    }
}

application {
    mainClass.set("app.liftmatrix.refdata.MainKt")
}

dependencies {
    implementation(project(":shared"))
    implementation(libs.sqldelight.sqlite.driver)
    implementation(libs.sqlite.jdbc)
}
