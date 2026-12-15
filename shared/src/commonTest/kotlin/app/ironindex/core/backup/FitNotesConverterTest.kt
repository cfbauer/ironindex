package app.ironindex.core.backup

import app.cash.sqldelight.db.SqlDriver
import app.ironindex.core.db.DatabaseFactory
import app.ironindex.core.db.createNewTestDriver
import app.ironindex.core.db.createTestDriver
import app.ironindex.core.db.long
import app.ironindex.core.db.openRawTestDriver
import app.ironindex.core.db.strings
import app.ironindex.core.db.tableNames
import app.ironindex.core.db.tableRows
import app.ironindex.core.prefs.PrefKeys
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * The FitNotes conversion (T197, SC-011): every row of the conversion table in contracts/fitnotes-import.md, the
 * dropped counts, the settings mapping, missing columns, the constraint coverage, and *Replace all data* with a
 * FitNotes file. Expected rows are rendered as [tableRows] renders them: SQLite `quote()` of each column, in order.
 */
class FitNotesConverterTest {
    // --- Constraint coverage --------------------------------------------------------------------------------------

    @Test
    fun everyConstraintOfTheSchemaHasAPlantedRowThatIsFixedOrDropped() = withConversion { converted ->
        val constraints = SchemaConstraints.read(createTestDriver())
        val keys = constraints.map { it.key }.toSet()
        assertEquals(emptySet(), keys - FitNotesFixture.planted.keys, "constraints with no planted FitNotes row")
        assertEquals(emptySet(), FitNotesFixture.planted.keys - keys, "planted rows for constraints that don't exist")

        constraints.forEach { constraint ->
            val planted = FitNotesFixture.planted.getValue(constraint.key)
            assertTrue(planted.ids.isNotEmpty(), constraint.key)
            assertTrue(constraint.isBrokenBy(converted.source, planted.ids), "the planted row breaks ${constraint.key}")
            val ids = converted.driver.strings("SELECT _id FROM \"${planted.table}\"").map { it.toLong() }.toSet()
            planted.kept.forEach { assertTrue(it in ids, "${constraint.key}: row $it is fixed and kept") }
            planted.removed.forEach { assertFalse(it in ids, "${constraint.key}: row $it is left out") }
        }
        assertEquals(emptyList(), converted.driver.strings("PRAGMA foreign_key_check"))
        assertEquals(listOf("ok"), converted.driver.strings("PRAGMA integrity_check"))
    }

    // --- The conversion table -------------------------------------------------------------------------------------

    @Test
    fun categoriesAreTrimmedAndNamesMadeUnique() = withConversion { converted ->
        assertEquals(
            listOf(
                "1,'Chest',NULL,-1754827,1",
                "2,'Back',NULL,-14575885,2",
                "3,'Legs',NULL,-11751600,3",
                "4,'Chest (2)',NULL,-1754827,4",
                "5,'Category (2)',NULL,0,5",
                "6,'Cardio',NULL,0,6",
            ),
            converted.rows("Category"),
        )
    }

    @Test
    fun exercisesKeepTheirIdsAndOutOfRangeValuesReset() = withConversion { converted ->
        assertEquals(
            listOf(
                "1,'Bench Press',NULL,1,0,'Pause at the bottom',2.5,0,120,0,1",
                "2,'Deadlift',NULL,2,0,NULL,NULL,NULL,NULL,2,0",
                "3,'Squat',NULL,3,0,NULL,5.0,3,180,1,0",
                "4,'Running',NULL,6,1,NULL,NULL,NULL,NULL,0,0",
                "5,'Plank',NULL,6,9,NULL,NULL,NULL,NULL,0,0",
                "6,'Bench Press (2)',NULL,1,0,NULL,NULL,NULL,NULL,0,0",
                "7,'Exercise (2)',NULL,1,7,NULL,NULL,NULL,NULL,0,0",
                "8,'Pull Up',NULL,2,7,NULL,NULL,NULL,NULL,0,0",
                "10,'Bad Type',NULL,1,0,NULL,NULL,NULL,NULL,0,0",
                "11,'Zero Increment',NULL,1,0,NULL,NULL,NULL,NULL,0,0",
                "12,'Bad Graph',NULL,1,0,NULL,NULL,NULL,NULL,0,0",
                "13,'Bad Rest',NULL,1,0,NULL,NULL,NULL,NULL,0,0",
                "14,'Bad Unit',NULL,1,0,NULL,NULL,NULL,NULL,0,0",
                "15,'Favourite Two',NULL,1,0,NULL,NULL,NULL,NULL,0,1",
            ),
            converted.rows("exercise"),
        )
    }

    @Test
    fun setsKeepTheirValuesWithUnitsRoutineLinksAndFlagsFixed() = withConversion { converted ->
        // _id, exercise_id, date, metric_weight, reps, unit, distance, duration_seconds, routine set, timer_auto_start,
        // is_personal_record (as FitNotes flagged it until the recompute), is_complete, is_pending_update.
        assertEquals(
            listOf(
                "1,1,'2026-01-05',100.0,5,2,0.0,0,1,0,1,1,0",
                "2,1,'2026-01-05',100.0,5,2,0.0,0,NULL,0,0,1,0",
                "3,1,'2026-01-05',102.5,3,2,0.0,0,2,0,0,1,0",
                "4,1,'2026-01-12',105.0,5,2,0.0,0,NULL,0,0,0,0",
                "5,2,'2026-01-05',180.0,3,2,0.0,0,NULL,0,0,0,0",
                "6,3,'2026-01-07',140.0,5,2,0.0,0,NULL,0,0,0,0",
                "7,4,'2026-01-08',0.0,0,3,5.0,1500,NULL,0,0,0,0",
                "8,5,'2026-01-08',0.0,0,2,0.0,90,NULL,0,0,0,0",
                "15,1,'2026-01-12',60.0,10,2,0.0,0,NULL,1,0,0,0",
                "16,1,'2026-01-12',60.0,10,2,0.0,0,NULL,0,1,0,0",
                "17,1,'2026-01-12',60.0,8,2,0.0,0,NULL,0,0,1,0",
                "18,1,'2026-01-12',60.0,8,2,0.0,0,NULL,0,0,0,1",
            ),
            converted.rows("training_log"),
        )
        assertEquals(
            listOf("real"),
            converted.driver.strings("SELECT DISTINCT typeof(metric_weight) FROM training_log"),
            "weights are stored as REAL, even when FitNotes held an integer",
        )
    }

    @Test
    fun setCommentsKeepTheNewestOnAnExistingSet() = withConversion { converted ->
        assertEquals(
            listOf(
                "1,'2026-01-05',1,3,'Felt strong'",
                "3,'2026-01-12',1,4,'Moved up'",
                "7,'2026-01-07',1,6,'Knees fine'",
            ),
            converted.rows("Comment"),
        )
    }

    @Test
    fun workoutCommentsAreJoinedPerDateAndWorkoutTimesKeepTheNewest() = withConversion { converted ->
        assertEquals(
            listOf("1,'2026-01-05','Good session\n\nGym was busy'", "5,'2026-01-12','Deload next week'"),
            converted.rows("WorkoutComment"),
        )
        assertEquals(
            listOf(
                "2,'2026-01-05','2026-01-05 18:05:00','2026-01-05 19:15:00'",
                "4,'2026-01-08','2026-01-08 07:00:00',NULL",
            ),
            converted.rows("WorkoutTime"),
        )
    }

    @Test
    fun routinesKeepOneEntryPerExerciseAndDay() = withConversion { converted ->
        assertEquals(
            listOf("1,'Push Day','Heavy'", "2,'Routine (2)',NULL", "3,'Push Day (2)',NULL"),
            converted.rows("Routine"),
        )
        assertEquals(listOf("1,1,'Day A',0", "2,1,'Day B',1", "4,2,'Day 1',0"), converted.rows("RoutineSection"))
        assertEquals(
            listOf("1,1,1,0,1", "2,1,2,1,0", "6,2,3,0,0"),
            converted.rows("RoutineSectionExercise"),
            "predefined sets with none to use become type 0",
        )
        assertEquals(
            listOf("1,1,100.0,5,0,0.0,0,2", "2,1,100.0,5,1,0.0,0,2"),
            converted.rows("RoutineSectionExerciseSet"),
        )
    }

    @Test
    fun goalsLoseTheirTitleAndKeepOnlyValidRows() = withConversion { converted ->
        // _id, type_id, exercise_id, metric_weight, reps, unit, target_date, sort_order, distance, duration, start_date
        assertEquals(
            listOf(
                "1,0,1,120.0,0,2,'2026-06-01',0,0.0,0,'2026-01-01'",
                "2,1,8,0.0,20,2,NULL,1,0.0,0,'2026-01-01'",
                "10,4,4,0.0,0,3,NULL,9,10.0,0,'2026-01-01'",
            ),
            converted.rows("Goal"),
        )
    }

    @Test
    fun measurementsMatchBuiltInsByNameAndKeepTheirUnits() = withConversion { converted ->
        assertEquals(
            listOf(
                "1,0,'',''", "2,1,'Kilograms','kgs'", "3,1,'Pounds','lbs'", "4,2,'Centimetres','cm'",
                "5,2,'Inches','in'", "6,3,'Percent','%'", "7,4,'Scoops','sc'",
            ),
            converted.rows("MeasurementUnit"),
        )
        // _id, name, builtin_key, unit_id, goal_type, goal_value, custom, enabled, sort_order
        assertEquals(
            listOf(
                "1,'Bodyweight','bodyweight',3,2,170.0,0,1,0",
                "2,'Body Fat','body_fat',6,0,0.0,0,1,1",
                "3,'Waist','waist',5,0,0.0,0,0,2",
                "4,'Biceps Peak',NULL,5,0,0.0,1,1,3",
                "5,'Protein',NULL,7,3,150.0,1,1,4",
                "6,'Neck','neck',5,0,0.0,0,0,5",
                "8,'Mood',NULL,1,0,0.0,1,1,7",
                "9,'Steps',NULL,1,0,0.0,1,1,8",
                "10,'Sleep',NULL,1,0,0.0,1,1,9",
                "11,'Bodyweight (2)',NULL,2,0,0.0,1,1,10",
            ),
            converted.rows("Measurement"),
        )
    }

    @Test
    fun legacyBodyWeightRowsBecomeRecordsOnDatesWithoutOne() = withConversion { converted ->
        assertEquals(
            listOf(
                "1,1,'2026-01-05','07:30:00',180.4,'Morning'",
                "2,1,'2026-01-12','07:30:00',179.0,NULL",
                "3,2,'2026-01-05','07:30:00',18.5,NULL",
                // From BodyWeight: kg converted to the Bodyweight measurement's lbs, after every FitNotes record id.
                "8,1,'2026-01-19','00:00:00',176.37,'Legacy entry'",
                "9,1,'2026-01-26','00:00:00',175.27,NULL",
                "10,2,'2026-01-26','00:00:00',16.5,NULL",
            ),
            converted.rows("MeasurementRecord"),
        )
    }

    @Test
    fun barsPlatesAndFavouritesKeepOnlyRowsIronIndexCanHold() = withConversion { converted ->
        assertEquals(
            listOf("2,20.0,0,4,1,-14575885,1.0,1.0", "6,5.0,0,2,1,0,0.5,0.5", "9,45.0,1,4,1,-1754827,1.5,1.0"),
            converted.rows("Plate"),
        )
        assertEquals(listOf("1,20.0,0,0", "2,45.0,1,0", "4,17.5,0,1"), converted.rows("Barbell"))
        // _id, group_id, exercise_id, graph_type_id, sort_order, is_default, time_period, custom start, custom end
        assertEquals(
            listOf(
                "1,0,1,0,0,1,2,NULL,NULL",
                "4,0,1,1,3,0,0,NULL,NULL",
                "5,0,1,2,4,0,0,NULL,NULL",
                "6,0,1,3,5,1,1,NULL,NULL",
            ),
            converted.rows("ExerciseGraphFavourite"),
        )
        assertEquals(
            listOf("1,'1,3','1,3,5',0,0", "3,'1','',0,2", "4,'1,2','1,2,3',1,3"),
            converted.rows("RepMaxGridFavourite"),
        )
    }

    @Test
    fun workoutGroupsAndFitNotesOnlyTablesAreNotCopied() = withConversion { converted ->
        val tables = converted.driver.tableNames().toSet()
        listOf("WorkoutGroup", "WorkoutGroupExercise", "BodyWeight", "android_metadata").forEach {
            assertFalse(it in tables, "$it is not copied")
        }
        assertEquals(
            listOf("main"),
            converted.driver.strings("SELECT name FROM pragma_database_list WHERE name <> 'temp'"),
            "the FitNotes file is detached",
        )
    }

    @Test
    fun theDroppedRowsAreCountedByKind() = withConversion { converted ->
        assertEquals(FitNotesFixture.DROPPED, converted.conversion.dropped)
    }

    @Test
    fun sqliteSequenceFollowsTheKeptIds() = withConversion { converted ->
        listOf("Category", "exercise", "training_log", "MeasurementRecord", "Plate").forEach { table ->
            assertEquals(
                converted.driver.long("SELECT max(_id) FROM \"$table\""),
                converted.driver.long("SELECT seq FROM sqlite_sequence WHERE name = '$table'"),
                table,
            )
        }
    }

    @Test
    fun theConvertedCopyIsACurrentIronIndexDatabase() = withConversion { converted ->
        assertEquals(DatabaseFactory.Schema.version, converted.driver.long("PRAGMA user_version"))
        val fresh = createTestDriver()
        assertEquals(
            fresh.strings("SELECT sql FROM sqlite_master WHERE name NOT LIKE 'sqlite_%' ORDER BY name"),
            converted.driver.strings(
                "SELECT sql FROM sqlite_master WHERE name NOT LIKE 'sqlite_%' AND name <> 'settings' ORDER BY name",
            ),
            "the same tables and indexes as a new install, plus the settings row",
        )
    }

    @Test
    fun namesCompareWithoutLetterCase() {
        val folder = TempFolder()
        try {
            FitNotesFixture.shouting(folder.file("shouting.fitnotes"))
            val shouting = convertFile(folder, folder.file("shouting.fitnotes"), "shouting.db")
            FitNotesFixture.write(folder.file("plain.fitnotes"))
            val plain = convertFile(folder, folder.file("plain.fitnotes"), "plain.db")
            assertEquals(plain.second.tableRows(), shouting.second.tableRows())
            shouting.second.close()
            plain.second.close()
        } finally {
            folder.delete()
        }
    }

    // --- Missing columns ------------------------------------------------------------------------------------------

    @Test
    fun aMissingOptionalColumnTakesTheIronIndexDefault() =
        withConversion(
            without = setOf(
                "training_log.unit", "training_log.is_complete", "Category.colour", "exercise.weight_unit_id",
                "Measurement.enabled", "Measurement.custom", "Plate.enabled", "Goal.unit", "Comment.owner_type_id",
            ),
        ) { converted ->
            val driver = converted.driver
            assertEquals(listOf("2"), driver.strings("SELECT DISTINCT unit FROM training_log"))
            assertEquals(listOf("0"), driver.strings("SELECT DISTINCT is_complete FROM training_log"))
            assertEquals(listOf("0"), driver.strings("SELECT DISTINCT colour FROM Category"))
            assertEquals(listOf("0"), driver.strings("SELECT DISTINCT weight_unit_id FROM exercise"))
            assertEquals(listOf("1"), driver.strings("SELECT DISTINCT enabled FROM Measurement"))
            assertEquals(listOf("1"), driver.strings("SELECT DISTINCT custom FROM Measurement"), "custom defaults to 1")
            assertEquals(0L, driver.long("SELECT count(*) FROM Measurement WHERE builtin_key IS NOT NULL"))
            assertEquals(listOf("1"), driver.strings("SELECT DISTINCT enabled FROM Plate"))
            assertEquals(listOf("2"), driver.strings("SELECT DISTINCT unit FROM Goal"))
            assertEquals(
                listOf("1", "3", "4", "7"),
                driver.strings("SELECT _id FROM Comment ORDER BY _id"),
                "with no owner type every comment is a set comment",
            )
        }

    @Test
    fun everyOptionalTableAndColumnCanBeMissing() {
        val required = FitNotesFixture.REQUIRED_COLUMNS.toSet() + FitNotesFixture.CORE_TABLES
        val optional = FitNotesFixture.columns.flatMap { (table, columns) ->
            listOf(table) + columns.filter { it != "_id" }.map { "$table.$it" }
        }.filter { it !in required }
        val folder = TempFolder()
        try {
            optional.forEachIndexed { index, missing ->
                val source = folder.file("source-$index.fitnotes")
                FitNotesFixture.write(source, without = setOf(missing))
                val (_, driver) = try {
                    convertFile(folder, source, "converted-$index.db")
                } catch (failure: Exception) {
                    fail("the conversion without $missing failed: ${failure.message}")
                }
                assertEquals(emptyList(), driver.strings("PRAGMA foreign_key_check"), "without $missing")
                driver.close()
            }
        } finally {
            folder.delete()
        }
    }

    // --- Settings -------------------------------------------------------------------------------------------------

    @Test
    fun theSettingsRowIsMappedIntoTheCopy() = withConversion { converted ->
        val expected = mapOf<String, Any?>(
            "unit_system" to "IMPERIAL",
            "first_day_of_week" to 1,
            "app_theme" to "DARK",
            "category_sort_order" to "MANUAL",
            "weight_increment" to 2.5,
            "rest_timer_seconds" to 150L,
            "rest_timer_volume" to 0.7f,
            "estimated_1rm_max_reps_to_include" to 12,
            "exercise_list_show_details_type" to 3,
            "measurement_tracker_show_in_workout_log" to true,
            "workout_time_auto_start_enabled" to true,
            "workout_time_auto_stop_enabled" to false,
            "track_personal_records" to true,
            "mark_sets_complete" to true,
            "auto_select_next_set" to true,
            "keep_screen_on" to true,
            "rest_timer_vibrate" to true,
            "rest_timer_sound" to true,
            "rest_timer_auto_start" to true,
            "graph_show_points" to false,
            "graph_show_trend_line" to true,
            "graph_start_at_zero" to true,
            "estimated_1rm_max_apply_to_graph" to true,
            "calendar_detail_visible" to true,
            "calendar_category_dots_visible" to false,
            "calendar_navigation_bar_visible" to false,
            "calendar_history_category_dots_visible" to false,
            "calendar_history_category_names_visible" to false,
            "calendar_history_sets_visible" to false,
            "category_show_colours" to true,
            "home_screen_skip_empty_dates" to true,
        )
        // A NULL column reads back as a null value, which restores the default, as a missing key does.
        assertEquals(expected, SettingsSnapshot.read(converted.driver).filterValues { it != null })
        assertEquals(expected, converted.conversion.settings)
    }

    private fun mapped(column: String, value: Any?): Map<String, Any?> = FitNotesSettings.map(mapOf(column to value))

    @Test
    fun choiceSettingsMapOnlyChoicesIronIndexHas() {
        assertEquals(mapOf("unit_system" to "METRIC"), mapped("metric", 1L))
        assertEquals(mapOf("unit_system" to "IMPERIAL"), mapped("metric", 0L))
        listOf(2L, -1L, null, "1", 1.5).forEach { assertEquals(emptyMap(), mapped("metric", it), "metric $it") }

        assertEquals(mapOf("first_day_of_week" to 1), mapped("first_day_of_week", 2L))
        assertEquals(mapOf("first_day_of_week" to 7), mapped("first_day_of_week", 1L))
        assertEquals(mapOf("first_day_of_week" to 6), mapped("first_day_of_week", 7L))
        listOf(0L, 3L, 4L, 5L, 6L, 8L, null).forEach {
            assertEquals(emptyMap(), mapped("first_day_of_week", it), "first_day_of_week $it")
        }

        assertEquals(mapOf("app_theme" to "LIGHT"), mapped("app_theme_id", 0L))
        assertEquals(mapOf("app_theme" to "DARK"), mapped("app_theme_id", 1L))
        listOf(2L, -1L, null).forEach { assertEquals(emptyMap(), mapped("app_theme_id", it), "app_theme_id $it") }

        assertEquals(mapOf("category_sort_order" to "MANUAL"), mapped("category_sort_order", 0L))
        assertEquals(mapOf("category_sort_order" to "ALPHABETICAL"), mapped("category_sort_order", 1L))
        assertEquals(emptyMap(), mapped("category_sort_order", 2L))
    }

    @Test
    fun numberSettingsMapOnlyValuesIronIndexAllows() {
        PrefKeys.WEIGHT_INCREMENTS.forEach {
            assertEquals(mapOf("weight_increment" to it), mapped("weight_increment", it), "weight_increment $it")
        }
        assertEquals(mapOf("weight_increment" to 5.0), mapped("weight_increment", 5L), "an integer increment")
        listOf(0L, 3.0, 0.1, -2.5, null).forEach {
            assertEquals(emptyMap(), mapped("weight_increment", it), "weight_increment $it")
        }

        assertEquals(mapOf("rest_timer_seconds" to 1L), mapped("rest_timer_seconds", 1L))
        assertEquals(mapOf("rest_timer_seconds" to 3600L), mapped("rest_timer_seconds", 3600L))
        listOf(0L, 3601L, 90.5, null).forEach {
            assertEquals(emptyMap(), mapped("rest_timer_seconds", it), "rest_timer_seconds $it")
        }

        assertEquals(mapOf("rest_timer_volume" to 0f), mapped("rest_timer_volume", 0L))
        assertEquals(mapOf("rest_timer_volume" to 1f), mapped("rest_timer_volume", 1L))
        assertEquals(mapOf("rest_timer_volume" to 0.5f), mapped("rest_timer_volume", 0.5))
        listOf(1.5, -0.1, null).forEach {
            assertEquals(emptyMap(), mapped("rest_timer_volume", it), "rest_timer_volume $it")
        }

        assertEquals(mapOf("estimated_1rm_max_reps_to_include" to 0), mapped("estimated_1rm_max_reps_to_include", 0L))
        assertEquals(mapOf("estimated_1rm_max_reps_to_include" to 15), mapped("estimated_1rm_max_reps_to_include", 15L))
        assertEquals(emptyMap(), mapped("estimated_1rm_max_reps_to_include", -1L))

        (0L..3L).forEach {
            assertEquals(
                mapOf("exercise_list_show_details_type" to it.toInt()),
                mapped("exercise_list_detail_type_id", it),
            )
        }
        assertEquals(emptyMap(), mapped("exercise_list_detail_type_id", 4L))
        assertEquals(emptyMap(), mapped("exercise_list_detail_type_id", -1L))
    }

    @Test
    fun switchSettingsMapOnlyZeroOrOne() {
        val renamed = mapOf(
            "measurement_show_in_workout_log" to "measurement_tracker_show_in_workout_log",
            "workout_timer_auto_start_enabled" to "workout_time_auto_start_enabled",
            "workout_timer_auto_stop_enabled" to "workout_time_auto_stop_enabled",
        )
        val sameName = listOf(
            "track_personal_records", "mark_sets_complete", "auto_select_next_set", "keep_screen_on",
            "rest_timer_vibrate", "rest_timer_sound", "rest_timer_auto_start", "graph_show_points",
            "graph_show_trend_line", "graph_start_at_zero", "estimated_1rm_max_apply_to_graph",
            "calendar_detail_visible", "calendar_category_dots_visible", "calendar_navigation_bar_visible",
            "calendar_history_category_dots_visible", "calendar_history_category_names_visible",
            "calendar_history_sets_visible", "category_show_colours", "home_screen_skip_empty_dates",
        )
        (renamed + sameName.associateWith { it }).forEach { (column, key) ->
            assertEquals(mapOf(key to true), mapped(column, 1L), column)
            assertEquals(mapOf(key to false), mapped(column, 0L), column)
            assertEquals(emptyMap(), mapped(column, 2L), "$column 2")
            assertEquals(emptyMap(), mapped(column, null), "$column NULL")
        }
    }

    @Test
    fun fitNotesOnlySettingsAreNotMapped() {
        val unmapped = listOf(
            "selected_navigation_item_id", "body_weight_increment", "body_weight_goal", "body_weight_goal_weight",
            "body_weight_show_in_workout_log", "measurement_tracker_initial_load", "workout_graph_default_graph_type",
            "workout_graph_default_time_period", "analysis_breakdown_breakdown_type", "analysis_breakdown_time_period",
            "home_screen_limit_type_id", "home_screen_limit_value", "home_screen_category_visibility_id",
        )
        assertEquals(emptyMap(), FitNotesSettings.map(unmapped.associateWith { 1L }))
        val keys = PrefKeys.all.map { it.name }.toSet()
        assertTrue(FitNotesSettings.map(FitNotesFixture.SETTINGS).keys.all { it in keys }, "only IronIndex keys")
    }

    @Test
    fun aFileWithoutSettingsGivesAnEmptySettingsRow() = withConversion(without = setOf("settings")) { converted ->
        assertEquals(emptyMap(), SettingsSnapshot.read(converted.driver).filterValues { it != null })
        assertTrue(SettingsSnapshot.exists(converted.driver))
    }

    // --- Replace all data -----------------------------------------------------------------------------------------

    @Test
    fun replaceAllDataEndsWithTheMappedPreferences() = runTest {
        val target = TestInstall(this)
        try {
            target.preferences.set(PrefKeys.COPY_COMMENTS, true)
            target.preferences.set(PrefKeys.UNIT_SYSTEM, "METRIC")
            target.preferences.set(PrefKeys.REST_TIMER_SHOW_HINT, false)
            val service = target.restoreService()

            val identified = service.identify(FitNotesFixture.bytes(target.folder), "FitNotes_Backup.fitnotes")
            assertEquals(Identification.Identified(BackupKind.FITNOTES, "FitNotes_Backup.fitnotes"), identified)
            assertEquals(RestoreResult.Restored, service.replace())

            val preferences = target.preferences
            assertEquals("IMPERIAL", preferences.get(PrefKeys.UNIT_SYSTEM))
            assertEquals(1, preferences.get(PrefKeys.FIRST_DAY_OF_WEEK))
            assertEquals("DARK", preferences.get(PrefKeys.APP_THEME))
            assertEquals("MANUAL", preferences.get(PrefKeys.CATEGORY_SORT_ORDER))
            assertEquals(2.5, preferences.get(PrefKeys.WEIGHT_INCREMENT))
            assertEquals(150L, preferences.get(PrefKeys.REST_TIMER_SECONDS))
            assertEquals(0.7f, preferences.get(PrefKeys.REST_TIMER_VOLUME))
            assertTrue(preferences.get(PrefKeys.WORKOUT_TIME_AUTO_START_ENABLED))
            assertFalse(preferences.get(PrefKeys.COPY_COMMENTS), "a key FitNotes doesn't have resets to its default")
            assertTrue(
                preferences.get(PrefKeys.REST_TIMER_SHOW_HINT),
                "a key FitNotes doesn't have resets to its default",
            )
            PrefKeys.shownValues.forEach { (key, shown) -> assertEquals(shown, preferences.get(key), key.name) }

            val live = target.files.driver
            assertEquals(
                listOf("Chest", "Back", "Legs", "Chest (2)", "Category (2)", "Cardio"),
                live.strings("SELECT name FROM Category ORDER BY _id"),
            )
            assertFalse(SettingsSnapshot.TABLE in live.tableNames())
            assertEquals(1, target.restarter.restarts)
            assertEquals(emptyList(), target.strayFiles())
        } finally {
            target.folder.delete()
        }
    }

    @Test
    fun personalRecordsAreRecalculatedOnlyWhenTheFileTracksThem() = runTest {
        suspend fun recordsAfterReplace(tracks: Long): Set<Long> {
            val target = TestInstall(this)
            try {
                val service = target.restoreService()
                val bytes = FitNotesFixture.bytes(target.folder, settings = mapOf("track_personal_records" to tracks))
                service.identify(bytes, "FitNotes_Backup.fitnotes")
                assertEquals(RestoreResult.Restored, service.replace())
                return target.files.driver.strings("SELECT _id FROM training_log WHERE is_personal_record = 1")
                    .map { it.toLong() }.toSet()
            } finally {
                target.folder.delete()
            }
        }

        assertEquals(FitNotesFixture.RECOMPUTED_RECORDS, recordsAfterReplace(tracks = 1L))
        assertEquals(FitNotesFixture.FITNOTES_RECORDS, recordsAfterReplace(tracks = 0L))
    }

    @Test
    fun aFailedConversionIsRefusedWithTheReasonAndChangesNothing() = runTest {
        val target = TestInstall(this)
        try {
            val service = target.restoreService()
            service.identify(FitNotesFixture.bytes(target.folder), "FitNotes_Backup.fitnotes")
            target.files.createFailure = "No space left on device"
            val before = target.liveBytes()

            val result = service.replace()

            assertEquals(RestoreResult.ConversionFailed("No space left on device"), result)
            assertContentEquals(before, target.liveBytes())
            assertTrue(target.files.isOpen)
            assertEquals(0, target.restarter.restarts)
            assertEquals(emptyList(), target.strayFiles(), "the staging copy and the half-made copy are deleted")
        } finally {
            target.folder.delete()
        }
    }

    // --- Helpers --------------------------------------------------------------------------------------------------

    private class Converted(val driver: SqlDriver, val source: SqlDriver, val conversion: FitNotesConversion) {
        fun rows(table: String): List<String> = driver.tableRows().getValue(table)
    }

    /** Writes the fixture, converts it into a new unseeded database and runs [body] on the result. */
    private fun withConversion(
        without: Set<String> = emptySet(),
        settings: Map<String, Any?> = emptyMap(),
        body: (Converted) -> Unit,
    ) {
        val folder = TempFolder()
        try {
            val sourcePath = folder.file("source.fitnotes")
            FitNotesFixture.write(sourcePath, without, settings)
            val (conversion, driver) = convertFile(folder, sourcePath, "converted.db")
            val source = openRawTestDriver(sourcePath)
            try {
                body(Converted(driver, source, conversion))
            } finally {
                source.close()
                driver.close()
            }
        } finally {
            folder.delete()
        }
    }

    private fun convertFile(folder: TempFolder, sourcePath: String, name: String): Pair<FitNotesConversion, SqlDriver> {
        val driver = createNewTestDriver(folder.file(name), DatabaseFactory.UnseededSchema)
        return FitNotesConverter.convert(driver, sourcePath) to driver
    }
}

/**
 * Every `CHECK`, `UNIQUE` and foreign key in the IronIndex schema, read from `sqlite_master`, so a constraint added
 * later is found without changing this test.
 */
private sealed class SchemaConstraint(val key: String, val table: String) {
    /** True when every row of [ids] in the FitNotes file breaks this constraint as it stands. */
    abstract fun isBrokenBy(source: SqlDriver, ids: List<Long>): Boolean

    protected fun idList(ids: List<Long>): String = ids.joinToString()

    class Check(key: String, table: String, private val expression: String) : SchemaConstraint(key, table) {
        override fun isBrokenBy(source: SqlDriver, ids: List<Long>): Boolean =
            source.long("SELECT count(*) FROM \"$table\" WHERE _id IN (${idList(ids)}) AND NOT ($expression)") ==
                ids.size.toLong()
    }

    class Unique(key: String, table: String, private val columns: List<String>) : SchemaConstraint(key, table) {
        override fun isBrokenBy(source: SqlDriver, ids: List<Long>): Boolean {
            val grouped = columns.joinToString()
            val groups = source.long(
                "SELECT count(*) FROM (SELECT 1 FROM \"$table\" WHERE _id IN (${idList(ids)}) GROUP BY $grouped)",
            )
            return ids.size >= 2 && groups == 1L
        }
    }

    class ForeignKey(key: String, table: String, private val column: String, private val parent: String) :
        SchemaConstraint(key, table) {
        override fun isBrokenBy(source: SqlDriver, ids: List<Long>): Boolean =
            source.long(
                "SELECT count(*) FROM \"$table\" WHERE _id IN (${idList(ids)}) " +
                    "AND \"$column\" NOT IN (SELECT _id FROM \"$parent\")",
            ) == ids.size.toLong()
    }
}

private object SchemaConstraints {
    private val REFERENCES = Regex("""\bREFERENCES\s+"?(\w+)"?""", RegexOption.IGNORE_CASE)
    private val CHECK = Regex("""\bCHECK\s*\(""", RegexOption.IGNORE_CASE)
    private val UNIQUE = Regex("""\bUNIQUE\b""", RegexOption.IGNORE_CASE)

    fun read(driver: SqlDriver): List<SchemaConstraint> {
        val tables = driver.strings(
            "SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%' ORDER BY name",
        )
        return tables.flatMap { table ->
            val sql = driver.strings("SELECT sql FROM sqlite_master WHERE type = 'table' AND name = '$table'").single()
            constraintsOf(table, sql)
        }
    }

    private fun constraintsOf(table: String, sql: String): List<SchemaConstraint> {
        val body = sql.substring(sql.indexOf('(') + 1, sql.lastIndexOf(')'))
        val tableChecks = mutableListOf<String>()
        val found = mutableListOf<SchemaConstraint>()
        splitTopLevel(body).forEach { part ->
            val upper = part.uppercase()
            when {
                upper.startsWith("CHECK") -> tableChecks += parenthesised(part, part.indexOf('('))
                upper.startsWith("UNIQUE") -> {
                    val columns = parenthesised(part, part.indexOf('(')).split(',').map { it.trim().trim('"') }
                    found += SchemaConstraint.Unique("UNIQUE $table(${columns.joinToString()})", table, columns)
                }
                upper.startsWith("PRIMARY KEY") || upper.startsWith("CONSTRAINT") || upper.startsWith("FOREIGN KEY") ->
                    error("Table constraint not handled by this test: $part")
                else -> found += columnConstraints(table, part)
            }
        }
        tableChecks.forEachIndexed { index, expression ->
            val key = if (index == 0) "CHECK $table" else "CHECK $table #${index + 1}"
            found += SchemaConstraint.Check(key, table, expression)
        }
        return found
    }

    private fun columnConstraints(table: String, definition: String): List<SchemaConstraint> {
        val column = definition.substringBefore(' ').trim('"')
        val outside = outsideParentheses(definition)
        val found = mutableListOf<SchemaConstraint>()
        CHECK.findAll(definition).filter { outside[it.range.first] }.forEach { match ->
            found += SchemaConstraint.Check(
                "CHECK $table.$column",
                table,
                parenthesised(definition, match.range.last),
            )
        }
        UNIQUE.findAll(definition).filter { outside[it.range.first] }.forEach { _ ->
            found += SchemaConstraint.Unique("UNIQUE $table($column)", table, listOf(column))
        }
        REFERENCES.findAll(definition).filter { outside[it.range.first] }.forEach { match ->
            found += SchemaConstraint.ForeignKey("FK $table.$column", table, column, match.groupValues[1])
        }
        assertTrue(found.count { it.key.startsWith("CHECK") } <= 1, "one CHECK per column in $table.$column")
        return found
    }

    /** The text inside the parentheses that open at [open]. */
    private fun parenthesised(text: String, open: Int): String {
        var depth = 0
        for (index in open until text.length) {
            when (text[index]) {
                '(' -> depth++
                ')' -> if (--depth == 0) return text.substring(open + 1, index).trim()
            }
        }
        error("Unbalanced parentheses in $text")
    }

    /** For each character, whether it is outside every parenthesis and string literal. */
    private fun outsideParentheses(text: String): BooleanArray {
        var depth = 0
        var quoted = false
        return BooleanArray(text.length) { index ->
            val char = text[index]
            val outside = depth == 0 && !quoted
            when {
                char == '\'' -> quoted = !quoted
                quoted -> Unit
                char == '(' -> depth++
                char == ')' -> depth--
            }
            outside
        }
    }

    private fun splitTopLevel(body: String): List<String> {
        val outside = outsideParentheses(body)
        val parts = mutableListOf<String>()
        var start = 0
        body.forEachIndexed { index, char ->
            if (char == ',' && outside[index]) {
                parts += body.substring(start, index).trim()
                start = index + 1
            }
        }
        parts += body.substring(start).trim()
        return parts.filter { it.isNotEmpty() }
    }
}
