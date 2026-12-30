package app.liftmatrix.core.backup

import app.cash.sqldelight.TransacterImpl
import app.cash.sqldelight.db.SqlDriver
import app.liftmatrix.core.db.exec
import app.liftmatrix.core.db.openRawTestDriver
import okio.FileSystem
import okio.Path.Companion.toPath
import kotlin.random.Random

/**
 * Writes the fixture to [path], replacing any file there. [without] and [settings] are as in
 * [FitNotesFixture.statements].
 */
fun FitNotesFixture.write(path: String, without: Set<String> = emptySet(), settings: Map<String, Any?> = emptyMap()) {
    FileSystem.SYSTEM.delete(path.toPath())
    val driver = openRawTestDriver(path)
    try {
        // One transaction: one connection and one write, instead of one per row.
        object : TransacterImpl(driver) {}.transaction {
            statements(without, settings).forEach { driver.run(it) }
        }
    } finally {
        driver.close()
    }
}

/** The fixture's bytes, written in [folder]. */
fun FitNotesFixture.bytes(
    folder: TempFolder,
    without: Set<String> = emptySet(),
    settings: Map<String, Any?> = emptyMap(),
): ByteArray {
    val path = folder.file("fixture-${Random.nextLong().toULong()}.fitnotes")
    write(path, without, settings)
    val file = path.toPath()
    return FileSystem.SYSTEM.read(file) { readByteArray() }.also { FileSystem.SYSTEM.delete(file) }
}

/** The fixture with some table and column names in other letter cases, which SQLite treats as the same names. */
fun FitNotesFixture.shouting(path: String) {
    write(path)
    val driver = openRawTestDriver(path)
    try {
        driver.exec("ALTER TABLE Category RENAME TO category_renamed")
        driver.exec("ALTER TABLE category_renamed RENAME TO CATEGORY")
        driver.exec("ALTER TABLE exercise RENAME COLUMN category_id TO CATEGORY_ID")
        driver.exec("ALTER TABLE training_log RENAME COLUMN metric_weight TO Metric_Weight")
        driver.exec("ALTER TABLE Measurement RENAME TO measurement_renamed")
        driver.exec("ALTER TABLE measurement_renamed RENAME TO MEASUREMENT")
    } finally {
        driver.close()
    }
}

private fun SqlDriver.run(statement: FitNotesFixture.Statement) {
    execute(null, statement.sql, statement.args.size) {
        statement.args.forEachIndexed { index, value ->
            when (value) {
                null -> bindLong(index, null)
                is Long -> bindLong(index, value)
                is Double -> bindDouble(index, value)
                is String -> bindString(index, value)
                else -> error("Unsupported value $value")
            }
        }
    }
}
