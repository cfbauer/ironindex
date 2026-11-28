import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
    application
}

// Generator for the reference history (10 years, about 100,000 sets) written as a `.ironindex` backup, used by the
// performance gates (plan.md, Performance Goals). Implemented by T180. Run with `./gradlew :tools:refdata:run`.

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

application {
    mainClass.set("app.ironindex.refdata.MainKt")
}

dependencies {
    implementation(project(":shared"))
    implementation(libs.sqldelight.sqlite.driver)
    implementation(libs.sqlite.jdbc)
}
