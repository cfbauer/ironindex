package app.liftmatrix.core.export

import app.liftmatrix.core.db.DatabaseFactory
import app.liftmatrix.core.db.createTestDriver
import app.liftmatrix.core.db.exec
import app.liftmatrix.core.platform.FakeClock
import app.liftmatrix.core.platform.FakeNameResolver
import app.liftmatrix.core.platform.FakeNumberFormatter
import app.liftmatrix.core.platform.NameResolver
import app.liftmatrix.core.prefs.UnitSystem
import app.liftmatrix.core.testing.withDefaultLocale
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** Spreadsheet Export, workout data (contracts/csv-export.md, Detail §13.4, FR-084, T115). */
class CsvExportTest {
    private val driver = createTestDriver().also { driver -> STATEMENTS.forEach(driver::exec) }
    private val database = DatabaseFactory.open(driver)

    private fun export(
        options: CsvOptions = CsvOptions(),
        unitSystem: UnitSystem = UnitSystem.METRIC,
        names: NameResolver = FakeNameResolver(),
        decimalSeparator: Char = '.',
    ): CsvFile = CsvExporter(database, names, FakeClock(), FakeNumberFormatter(decimalSeparator))
        .workoutData(options, unitSystem)

    private fun text(file: CsvFile): String = file.bytes.copyOfRange(BOM.size, file.bytes.size).decodeToString()

    @Test
    fun theFileStartsWithExactlyOneByteOrderMarkAndTheFirstHeaderIsDate() {
        val bytes = export().bytes
        assertContentEquals(BOM, bytes.copyOfRange(0, BOM.size))
        assertNotEquals(BOM[0], bytes[BOM.size], "only one BOM")
        assertEquals("Date", parse(text(export())).first().first())
    }

    @Test
    fun workoutRowsFollowTheContract() {
        assertEquals(
            listOf(
                "Date,Exercise,Category,Weight,Weight Unit,Reps,Distance,Distance Unit,Time",
                "2026-11-19,\"Treadmill Running\",\"Cardio\",,\"\",,5.25,\"km\",1:02:05",
                "2026-11-20,\"Barbell Flat Bench Press\",\"Chest\",62.5,\"kg\",8,,\"\",",
                "2026-11-20,\"Rows, \"\"Pendlay\"\" style\",\"Back, \"\"upper\"\"\",100,\"kg\",5,,\"\",",
                "2026-11-20,\"Plate Pinch\",\"Back, \"\"upper\"\"\",35.27,\"lbs\",,,\"\",",
                "2026-11-22,\"Treadmill Running\",\"Cardio\",,\"\",,800,\"m\",0:04:00",
            ).joinToString("\n"),
            text(export()),
        )
    }

    @Test
    fun pendingSetsAndEmptyPlaceholdersAreLeftOut() {
        val dates = parse(text(export())).drop(1).map { it.first() }
        assertFalse("2026-11-21" in dates, "the pending set and the all-zero row are both on 2026-11-21")
    }

    @Test
    fun textWithCommasQuotesAndLineBreaksLandsInTheRightColumn() {
        val rows = parse(text(export(CsvOptions(includeComments = true))))
        val row = rows[3]
        assertEquals("Rows, \"Pendlay\" style", row[1], "the line break became a space")
        assertEquals("Back, \"upper\"", row[2])
        assertEquals("Grip gave out, next time \"straps\"", row.last())
    }

    @Test
    fun aCommaDecimalPhoneWritesCommaDecimalsBetweenSemicolons() {
        assertEquals(
            listOf(
                "Date;Exercise;Category;Weight;Weight Unit;Reps;Distance;Distance Unit;Time",
                "2026-11-19;\"Treadmill Running\";\"Cardio\";;\"\";;5,25;\"km\";1:02:05",
                "2026-11-20;\"Barbell Flat Bench Press\";\"Chest\";62,5;\"kg\";8;;\"\";",
                "2026-11-20;\"Rows, \"\"Pendlay\"\" style\";\"Back, \"\"upper\"\"\";100;\"kg\";5;;\"\";",
                "2026-11-20;\"Plate Pinch\";\"Back, \"\"upper\"\"\";35,27;\"lbs\";;;\"\";",
                "2026-11-22;\"Treadmill Running\";\"Cardio\";;\"\";;800;\"m\";0:04:00",
            ).joinToString("\n"),
            text(export(decimalSeparator = ',')),
        )
    }

    @Test
    fun theFormatFollowsThePhonesNumberFormatNotTheDefaultLocale() {
        val csv = withDefaultLocale("de-DE") { text(export(decimalSeparator = '.')) }
        assertTrue("62.5" in csv)
        assertFalse("62,5" in csv)
        assertFalse(';' in csv)
    }

    @Test
    fun textWithCommasStaysInOneCellBetweenSemicolons() {
        val rows = parse(text(export(CsvOptions(includeComments = true), decimalSeparator = ',')), separator = ';')
        val row = rows[3]
        assertEquals("Rows, \"Pendlay\" style", row[1])
        assertEquals("Back, \"upper\"", row[2])
        assertEquals("100", row[WEIGHT])
        assertEquals("Grip gave out, next time \"straps\"", row.last())
        assertEquals("62,5", rows[2][WEIGHT])
    }

    @Test
    fun everyRowHasTheHeadersColumnCount() {
        listOf('.' to ',', ',' to ';').forEach { (decimalSeparator, separator) ->
            listOf(false, true).forEach { comments ->
                val csv = text(export(CsvOptions(includeComments = comments), decimalSeparator = decimalSeparator))
                val rows = parse(csv, separator)
                val width = rows.first().size
                rows.forEach { assertEquals(width, it.size, "row $it") }
            }
        }
    }

    @Test
    fun theCommentColumnAppearsOnlyWhenEnabled() {
        val without = parse(text(export()))
        assertEquals("Time", without.first().last())

        val with = text(export(CsvOptions(includeComments = true))).lines()
        assertTrue(with.first().endsWith(",Time,Comment"))
        assertTrue(with[1].endsWith(",1:02:05,\"\""), "a set with no comment has an empty quoted cell")
        assertTrue(with[3].endsWith(",\"Grip gave out, next time \"\"straps\"\"\""))
    }

    @Test
    fun weightIsInEachExercisesDisplayUnit() {
        val rows = parse(text(export(unitSystem = UnitSystem.IMPERIAL)))
        assertEquals(listOf("137.79", "lbs"), rows[2].subList(WEIGHT, WEIGHT + 2), "default unit follows the app")
        assertEquals(listOf("220.46", "lbs"), rows[3].subList(WEIGHT, WEIGHT + 2))
        assertEquals(listOf("35.27", "lbs"), rows[4].subList(WEIGHT, WEIGHT + 2), "an exercise set to lbs")
    }

    @Test
    fun namesAreTheDisplayedNames() {
        val german = object : NameResolver by FakeNameResolver() {
            override fun exerciseName(name: String, builtinKey: String?): String =
                if (builtinKey != null && name == "Barbell Flat Bench Press") "Bankdrücken (Langhantel)" else name
        }
        val rows = parse(text(export(names = german)))
        assertEquals("Bankdrücken (Langhantel)", rows[2][1])
    }

    @Test
    fun theFileHasNoTrailingNewline() {
        assertFalse(text(export()).endsWith("\n"))
    }

    @Test
    fun filesAreNamedByTheContract() {
        assertEquals("LiftMatrix_Export.csv", export().name)
        assertEquals("LiftMatrix_Export_2026_11_28_09_00_00.csv", export(CsvOptions(includeTimestamp = true)).name)
        assertEquals("LiftMatrix_BodyTracker_Export.csv", FileNames.bodyTrackerExport(null))
        assertEquals(
            "LiftMatrix_BodyTracker_Export_2026_11_28_09_00_00.csv",
            FileNames.bodyTrackerExport("2026_11_28_09_00_00"),
        )
        assertEquals("text/csv", CsvFile.MIME_TYPE)
    }

    /**
     * A standard (RFC 4180) CSV reader with [separator] between cells: quoted cells, doubled quotes, separators and
     * line breaks inside quotes.
     */
    private fun parse(csv: String, separator: Char = ','): List<List<String>> {
        val rows = mutableListOf(mutableListOf<String>())
        val cell = StringBuilder()
        fun endCell() {
            rows.last() += cell.toString()
            cell.clear()
        }
        var quoted = false
        var i = 0
        while (i < csv.length) {
            val c = csv[i]
            when {
                quoted && c == '"' && csv.getOrNull(i + 1) == '"' -> cell.append('"').also { i++ }
                c == '"' -> quoted = !quoted
                quoted -> cell.append(c)
                c == separator -> endCell()
                c == '\n' -> endCell().also { rows += mutableListOf<String>() }
                else -> cell.append(c)
            }
            i++
        }
        endCell()
        return rows
    }

    private companion object {
        val BOM = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
        const val WEIGHT = 3

        val STATEMENTS = listOf(
            "INSERT INTO Category (name, builtin_key, colour, sort_order) VALUES ('Back, \"upper\"', NULL, 0, 9)",
            """INSERT INTO exercise (name, category_id, exercise_type_id, notes, weight_unit_id)
               VALUES ('Rows, "Pendlay"' || char(10) || 'style', (SELECT max(_id) FROM Category), 0, NULL, 0)""",
            """INSERT INTO exercise (name, category_id, exercise_type_id, notes, weight_unit_id)
               VALUES ('Plate Pinch', (SELECT max(_id) FROM Category), 6, NULL, 2)""",
            """INSERT INTO training_log (exercise_id, date, metric_weight, reps, unit, distance, duration_seconds,
               routine_section_exercise_set_id, timer_auto_start, is_personal_record, is_complete, is_pending_update)
               VALUES (37, '2026-11-20', 62.5, 8, 2, 0, 0, NULL, 0, 0, 0, 0),
                      (99, '2026-11-19', 0, 0, 3, 5.25, 3725, NULL, 0, 0, 0, 0),
                      ((SELECT _id FROM exercise WHERE name LIKE 'Rows%'), '2026-11-20', 100, 5, 2, 0, 0, NULL, 0, 1,
                       1, 0),
                      ((SELECT max(_id) FROM exercise WHERE name = 'Plate Pinch'), '2026-11-20', 16, 0, 2, 0, 0, NULL,
                       0, 0, 0, 0),
                      (37, '2026-11-21', 70, 5, 2, 0, 0, NULL, 0, 0, 0, 1),
                      (37, '2026-11-21', 0, 0, 2, 0, 0, NULL, 0, 0, 0, 0),
                      (99, '2026-11-22', 0, 0, 2, 800, 240, NULL, 0, 0, 0, 0)""",
            """INSERT INTO Comment (date, owner_type_id, owner_id, comment)
               VALUES ('2026-11-20 18:30:00', 1, (SELECT max(_id) FROM training_log WHERE metric_weight = 100),
                       'Grip gave out,' || char(13) || char(10) || 'next time "straps"')""",
        )
    }
}
