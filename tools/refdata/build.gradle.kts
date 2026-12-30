import java.time.LocalDate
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

// The reference history for the Macrobenchmarks (T181), which androidApp packs into its benchmark build as assets:
// `reference` (seed 1, as a Lift Matrix and a FitNotes backup) for the timings on a full history, restore and import,
// and `second` (seed 2) to add onto it with *Add workouts*. Both end today, so Home opens on a workout; the first
// build on a new day writes them again.
val benchmarkFilesDir = layout.buildDirectory.dir("benchmark-files/refdata")
val benchmarkFileTasks = listOf("reference" to 1, "second" to 2).map { (name, seed) ->
    tasks.register<JavaExec>("benchmarkFiles${name.replaceFirstChar(Char::uppercase)}") {
        group = "build"
        description = "Writes the $name history for the benchmark build (seed $seed, ending today)."
        classpath = sourceSets.main.get().runtimeClasspath
        mainClass.set(application.mainClass)
        val out = benchmarkFilesDir.map { it.dir(name) }
        // Beside the folder, not in it: androidApp copies the whole folder into its assets.
        val stamp = layout.buildDirectory.file("benchmark-files-$name.date")
        args("--out", out.get().asFile.absolutePath, "--seed", seed.toString())
        outputs.dir(out)
        outputs.file(stamp)
        outputs.upToDateWhen { stamp.get().asFile.let { it.exists() && it.readText() == LocalDate.now().toString() } }
        doLast {
            // Add workouts needs only the second history's Lift Matrix backup.
            if (name == "second") out.get().file("FitNotes_Reference.fitnotes").asFile.delete()
            stamp.get().asFile.writeText(LocalDate.now().toString())
        }
    }
}

tasks.register("benchmarkFiles") {
    group = "build"
    description = "Writes the reference histories the benchmark build carries (T181)."
    dependsOn(benchmarkFileTasks)
}

// The backup for checking Spreadsheet Export in spreadsheet apps (T192): tools/refdata/fixtures/csv-edge-cases.liftmatrix,
// which is committed. Run it again only when CsvEdgeCases changes.
tasks.register<JavaExec>("csvEdgeCases") {
    group = "build"
    description = "Writes the CSV edge-case backup to tools/refdata/fixtures (T192)."
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass.set("app.liftmatrix.refdata.CsvEdgeCases")
    args(layout.projectDirectory.file("fixtures/csv-edge-cases.liftmatrix").asFile.absolutePath)
}
