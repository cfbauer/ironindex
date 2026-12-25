package app.liftmatrix.core.backup

import app.liftmatrix.core.db.FaultHook
import app.liftmatrix.core.db.exec
import app.liftmatrix.core.db.long
import app.liftmatrix.core.db.strings
import app.liftmatrix.core.prefs.PrefKeys
import app.liftmatrix.core.prefs.RunningWorkoutTimer
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * *Add workouts* from a Lift Matrix or a FitNotes backup (contracts/backup-file.md "Add Workouts", Detail §13.2 *Add*,
 * SC-012, T198). The source is a second install backed up as it is, or the FitNotes fixture.
 */
class MergeImporterTest {
    // --- Categories and exercises --------------------------------------------------------------------------------

    @Test
    fun categoriesAndExercisesMatchByExactName() = withInstalls { source, target ->
        source.sql(
            "INSERT INTO Category (name, builtin_key, colour, sort_order) VALUES ('Grip', NULL, -10724260, 3)",
            exercise("Farmer Carry", category = "Grip", type = 2, notes = "Fat handles", favourite = 1),
            "UPDATE exercise SET weight_increment = 2.5, default_rest_time = 90 WHERE name = 'Farmer Carry'",
            exercise("barbell flat bench press", category = "Chest"),
            "UPDATE exercise SET notes = 'File notes' WHERE name = '$BENCH'",
            set(BENCH, "2026-11-20", 100.0, 5),
            set("Farmer Carry", "2026-11-20", 40.0, distance = 30.0),
            set("barbell flat bench press", "2026-11-21", 60.0, 10),
        )
        target.sql(
            "UPDATE exercise SET notes = 'Live notes', category_id = (SELECT _id FROM Category WHERE name = 'Back') " +
                "WHERE name = '$BENCH'",
        )
        val nextSortOrder = target.files.driver.long("SELECT max(sort_order) + 1 FROM Category")

        val summary = target.add(source)

        assertEquals(listOf("Grip,-10724260,$nextSortOrder,NULL"), target.categoryRow("Grip"))
        assertEquals(
            listOf("$BENCH,'barbell_flat_bench_press',Back,0,'Live notes',NULL,NULL,0"),
            target.exercise(BENCH),
        )
        assertEquals(listOf("Farmer Carry,NULL,Grip,2,'Fat handles',2.5,90,1"), target.exercise("Farmer Carry"))
        assertEquals(
            listOf("barbell flat bench press,NULL,Chest,0,NULL,NULL,NULL,0"),
            target.exercise("barbell flat bench press"),
            "names match exactly: another letter case is another exercise",
        )
        assertEquals(
            listOf(
                "$BENCH 2026-11-20 100.0x5",
                "Farmer Carry 2026-11-20 40.0x0 30.0m",
                "barbell flat bench press 2026-11-21 60.0x10",
            ),
            target.sets(),
        )
        assertEquals(MergeSummary(setsAdded = 3, exercisesCreated = 2, categoriesCreated = 1), summary)
    }

    @Test
    fun aBuiltInKeyIsCopiedOnlyWhenNoLiveRowHasIt() = withInstalls { source, target ->
        source.sql(set(SQUAT, "2026-11-20", 140.0, 3), set(FRONT_SQUAT, "2026-11-20", 100.0, 3))
        target.sql(
            // Renamed in SQL, so the live row keeps its key: the file's "Barbell Squat" is new, its key isn't free.
            "UPDATE exercise SET name = 'Back Squat' WHERE name = '$SQUAT'",
            "DELETE FROM exercise WHERE name = '$FRONT_SQUAT'",
            "UPDATE Category SET name = 'Lower Legs' WHERE name = 'Calves'",
        )
        val colour = source.files.driver.long("SELECT colour FROM Category WHERE name = 'Calves'")
        val nextSortOrder = target.files.driver.long("SELECT max(sort_order) + 1 FROM Category")

        target.add(source)

        assertEquals(listOf("$SQUAT,NULL,Quads,0,NULL,NULL,NULL,0"), target.exercise(SQUAT))
        assertEquals(
            listOf("$FRONT_SQUAT,'barbell_front_squat',Quads,0,NULL,NULL,NULL,0"),
            target.exercise(FRONT_SQUAT),
        )
        assertEquals(listOf("Calves,$colour,$nextSortOrder,NULL"), target.categoryRow("Calves"))
    }

    @Test
    fun aSameNamedExerciseOfAnotherTypeIsCreatedWithTheFirstFreeNumber() = withInstalls { source, target ->
        source.sql(
            exercise("Sled Push", category = "Cardio", type = 2),
            set("Sled Push", "2026-11-20", 80.0, distance = 20.0),
        )
        target.sql(
            exercise("Sled Push", category = "Cardio", type = 0),
            exercise("Sled Push (2)", category = "Cardio", type = 9),
        )
        val backup = source.backup()

        val first = target.add(backup)
        val second = target.add(backup)

        assertEquals(listOf("Sled Push (3),NULL,Cardio,2,NULL,NULL,NULL,0"), target.exercise("Sled Push (3)"))
        assertEquals(listOf("Sled Push (3) 2026-11-20 80.0x0 20.0m"), target.sets())
        assertEquals(MergeSummary(setsAdded = 1, exercisesCreated = 1, exercisesRenamed = 1), first)
        assertEquals(MergeSummary(duplicateSetsSkipped = 1), second, "the second add finds the numbered exercise")
        assertEquals(0, target.files.driver.long("SELECT count(*) FROM exercise WHERE name = 'Sled Push (4)'"))
    }

    // --- Sets and comments ---------------------------------------------------------------------------------------

    @Test
    fun eachImportedSetPairsWithAtMostOneEqualLiveSetOnTheSameExerciseAndDate() = withInstalls { source, target ->
        target.sql(
            set(BENCH, "2026-11-20", 100.004, 5, complete = 1),
            set(TREADMILL, "2026-11-20", distance = 5.004, duration = 1800, unit = 3),
        )
        source.sql(
            set(BENCH, "2026-11-20", 100.0, 5), // equal once rounded to 2 decimals: a duplicate
            set(BENCH, "2026-11-20", 100.0, 5), // the live set is taken: added
            set(BENCH, "2026-11-20", 100.0, 5, pending = 1), // a pending set never equals a logged one
            set(BENCH, "2026-11-21", 100.0, 5), // another date
            set(SQUAT, "2026-11-20", 100.0, 5), // another exercise
            set(TREADMILL, "2026-11-20", distance = 5.0, duration = 1800, unit = 3), // a duplicate
            set(TREADMILL, "2026-11-20", distance = 5.0, duration = 1800, unit = 4), // another distance unit
        )

        val summary = target.add(source)

        assertEquals(
            listOf(
                "$BENCH 2026-11-20 100.004x5",
                "$TREADMILL 2026-11-20 0.0x0 5.004m 1800s",
                "$BENCH 2026-11-20 100.0x5",
                "$BENCH 2026-11-20 100.0x5 pending",
                "$BENCH 2026-11-21 100.0x5",
                "$SQUAT 2026-11-20 100.0x5",
                "$TREADMILL 2026-11-20 0.0x0 5.0m 1800s",
            ),
            target.sets(),
        )
        assertEquals(MergeSummary(setsAdded = 5, duplicateSetsSkipped = 2), summary)
    }

    @Test
    fun addedSetsKeepTheirValuesAndFlagsButNoRoutineLinkOrRecord() = withInstalls { source, target ->
        source.sql(
            "INSERT INTO Routine (name, notes) VALUES ('5x5', NULL)",
            "INSERT INTO RoutineSection (routine_id, name, sort_order) VALUES ((SELECT max(_id) FROM Routine), 'A', 0)",
            "INSERT INTO RoutineSectionExercise (routine_section_id, exercise_id, sort_order, populate_sets_type) " +
                "VALUES ((SELECT max(_id) FROM RoutineSection), " +
                "(SELECT _id FROM exercise WHERE name = '$BENCH'), 0, 1)",
            "INSERT INTO RoutineSectionExerciseSet (routine_section_exercise_id, metric_weight, reps, sort_order, " +
                "distance, duration_seconds, unit) VALUES ((SELECT max(_id) FROM RoutineSectionExercise), 105, 3, 0, " +
                "0, 0, 2)",
            "INSERT INTO training_log (exercise_id, date, metric_weight, reps, unit, distance, duration_seconds, " +
                "routine_section_exercise_set_id, timer_auto_start, is_personal_record, is_complete, " +
                "is_pending_update) VALUES ((SELECT _id FROM exercise WHERE name = '$BENCH'), '2026-11-24', 105, 3, " +
                "2, 0, 0, (SELECT max(_id) FROM RoutineSectionExerciseSet), 1, 1, 1, 1)",
        )
        target.preferences.set(PrefKeys.TRACK_PERSONAL_RECORDS, false)

        target.add(source)

        assertEquals(
            listOf("105.0,3,2,0.0,0,NULL,1,0,1,1"),
            target.files.driver.strings(
                "SELECT quote(metric_weight) || ',' || reps || ',' || unit || ',' || quote(distance) || ',' || " +
                    "duration_seconds || ',' || quote(routine_section_exercise_set_id) || ',' || timer_auto_start || " +
                    "',' || is_personal_record || ',' || is_complete || ',' || is_pending_update FROM training_log",
            ),
        )
    }

    @Test
    fun setsWhoseValuesAreAllZeroAreSkipped() = withInstalls { source, target ->
        source.sql(set(BENCH, "2026-11-22"), set(BENCH, "2026-11-22", pending = 1))

        val summary = target.add(source)

        assertEquals(emptyList(), target.sets())
        assertEquals(MergeSummary(emptySetsSkipped = 2), summary)
    }

    @Test
    fun aDuplicatesCommentMovesOntoItsLiveSetOnlyWhenThatSetHasNone() = withInstalls { source, target ->
        target.sql(
            set(BENCH, "2026-11-20", 100.0, 5),
            set(BENCH, "2026-11-20", 90.0, 5),
            setComment("Live note"),
        )
        source.sql(
            set(BENCH, "2026-11-20", 100.0, 5),
            setComment("From the file, first set"),
            set(BENCH, "2026-11-20", 90.0, 5),
            setComment("From the file, second set"),
            set(BENCH, "2026-11-20", 80.0, 5),
            setComment("A new set, new note"),
        )

        target.add(source)

        assertEquals(
            listOf("100.0 From the file, first set", "90.0 Live note", "80.0 A new set, new note"),
            target.files.driver.strings(
                "SELECT quote(t.metric_weight) || ' ' || c.comment FROM Comment c " +
                    "JOIN training_log t ON t._id = c.owner_id ORDER BY t._id",
            ),
        )
        assertEquals(3, target.files.driver.long("SELECT count(*) FROM Comment"))
    }

    @Test
    fun aDateThatHasAWorkoutCommentOrTimeKeepsIt() = withInstalls { source, target ->
        target.sql(
            "INSERT INTO WorkoutComment (date, comment) VALUES ('2026-11-20', 'Live comment')",
            "INSERT INTO WorkoutTime (workout_date, start_date_time, end_date_time) " +
                "VALUES ('2026-11-20', '2026-11-20 18:00:00', '2026-11-20 19:00:00')",
        )
        source.sql(
            "INSERT INTO WorkoutComment (date, comment) VALUES ('2026-11-20', 'File comment')",
            "INSERT INTO WorkoutComment (date, comment) VALUES ('2026-11-21', 'Second day')",
            "INSERT INTO WorkoutTime (workout_date, start_date_time, end_date_time) " +
                "VALUES ('2026-11-20', '2026-11-20 17:00:00', '2026-11-20 18:00:00')",
            "INSERT INTO WorkoutTime (workout_date, start_date_time, end_date_time) " +
                "VALUES ('2026-11-21', '2026-11-21 07:00:00', NULL)",
        )

        val summary = target.add(source)

        val live = target.files.driver
        assertEquals(
            listOf("2026-11-20 Live comment", "2026-11-21 Second day"),
            live.strings("SELECT date || ' ' || comment FROM WorkoutComment ORDER BY date"),
        )
        assertEquals(
            listOf("2026-11-20 '2026-11-20 18:00:00' '2026-11-20 19:00:00'", "2026-11-21 '2026-11-21 07:00:00' NULL"),
            live.strings(
                "SELECT workout_date || ' ' || quote(start_date_time) || ' ' || quote(end_date_time) " +
                    "FROM WorkoutTime ORDER BY workout_date",
            ),
        )
        assertEquals(MergeSummary(workoutCommentsKept = 1, workoutTimesKept = 1), summary)
    }

    // --- Measurements --------------------------------------------------------------------------------------------

    @Test
    fun measurementsMatchByBuiltInKeyOrNameAndRecordsTakeTheLiveUnit() = withInstalls { source, target ->
        target.sql(
            record("Bodyweight", "2026-11-21", "07:00:00", 80.0),
            "INSERT INTO MeasurementUnit (type, long_name, short_name) VALUES (4, 'Kilonewtons', 'kN')",
            measurement("Grip strength", unit = "Kilonewtons"),
            measurement("Arm span", unit = "Centimetres"),
            "DELETE FROM Measurement WHERE name = 'Neck'",
        )
        source.sql(
            "UPDATE Measurement SET unit_id = (SELECT _id FROM MeasurementUnit WHERE short_name = 'lbs') " +
                "WHERE builtin_key = 'bodyweight'",
            record("Bodyweight", "2026-11-20", "07:00:00", 176.37), // 80.0 kg
            record("Bodyweight", "2026-11-21", "07:00:00", 176.37), // already logged as 80.0 kg
            "INSERT INTO MeasurementUnit (type, long_name, short_name) VALUES (4, 'Kilonewtons', 'kN')",
            measurement("Grip strength", unit = "Kilonewtons"),
            record("Grip strength", "2026-11-20", "07:30:00", 0.45),
            measurement("Arm span", unit = "Percent", goalType = 1, goalValue = 60.0),
            record("Arm span", "2026-11-20", "08:00:00", 50.0),
            "INSERT INTO MeasurementUnit (type, long_name, short_name) VALUES (4, 'Paces', 'pc')",
            measurement("Stride", unit = "Paces", enabled = 0),
            record("Stride", "2026-11-20", "08:00:00", 1.2),
            record("Neck", "2026-11-20", "08:00:00", 38.5),
        )
        val nextSortOrder = target.files.driver.long("SELECT max(sort_order) + 1 FROM Measurement")

        val summary = target.add(source)

        val live = target.files.driver
        assertEquals(listOf("2026-11-20 80.0", "2026-11-21 80.0"), target.records("Bodyweight"))
        assertEquals(listOf("2026-11-20 0.45"), target.records("Grip strength"))
        assertEquals(1, live.long("SELECT count(*) FROM MeasurementUnit WHERE long_name = 'Kilonewtons'"))
        assertEquals(
            // Created in the file's _id order: the seeded Neck comes before the user's own measurements.
            listOf(
                "Neck,'neck',Centimetres,0,0.0,0,0,$nextSortOrder",
                "Arm span (2),NULL,Percent,1,60.0,1,1,${nextSortOrder + 1}",
                "Stride,NULL,Paces,0,0.0,1,0,${nextSortOrder + 2}",
            ),
            live.strings(
                "SELECT m.name || ',' || quote(m.builtin_key) || ',' || u.long_name || ',' || m.goal_type || ',' || " +
                    "quote(m.goal_value) || ',' || m.custom || ',' || m.enabled || ',' || m.sort_order " +
                    "FROM Measurement m JOIN MeasurementUnit u ON u._id = m.unit_id " +
                    "WHERE m.sort_order >= $nextSortOrder ORDER BY m.sort_order",
            ),
        )
        assertEquals(listOf("2026-11-20 50.0"), target.records("Arm span (2)"))
        assertEquals(listOf("2026-11-20 1.2"), target.records("Stride"))
        assertEquals(listOf("2026-11-20 38.5"), target.records("Neck"))
        assertEquals(MergeSummary(measurementRecordsAdded = 5), summary)
    }

    // --- What Add leaves alone -----------------------------------------------------------------------------------

    @Test
    fun settingsRoutinesGoalsFavouritesPlatesBarsAndTheRunningTimerAreLeftAlone() = withInstalls { source, target ->
        BackupData.populate(source.files.driver)
        BackupData.customise(source.preferences)
        target.preferences.set(PrefKeys.MARK_SETS_COMPLETE, true)
        target.timer.start(RunningWorkoutTimer("2026-12-01", 1_764_576_000_000L))
        val untouched = listOf(
            "Routine", "RoutineSection", "RoutineSectionExercise", "RoutineSectionExerciseSet", "Goal",
            "ExerciseGraphFavourite", "RepMaxGridFavourite", "Plate", "Barbell",
        )
        val rowsBefore = target.rows().filterKeys { it in untouched }
        val preferencesBefore = target.preferences.snapshot()

        target.add(source)

        assertEquals(rowsBefore, target.rows().filterKeys { it in untouched })
        assertEquals(preferencesBefore, target.preferences.snapshot())
        assertEquals(RunningWorkoutTimer("2026-12-01", 1_764_576_000_000L), target.timer.current())
        assertEquals(0, target.restarter.restarts, "Add doesn't restart the app")
        assertTrue("close" !in target.files.calls && "swap" !in target.files.calls, "the live database stays open")
        assertEquals(emptyList(), target.strayFiles(), "no staging copy or marker is left behind")
    }

    // --- Personal records ----------------------------------------------------------------------------------------

    @Test
    fun recordsAreRecalculatedForExercisesThatGotSetsWhenTheLiveSettingsTrackThem() = withInstalls { source, target ->
        source.sql(set(BENCH, "2026-11-20", 110.0, 5))
        target.sql(
            set(BENCH, "2026-11-01", 100.0, 5, record = 1),
            // Squat gets no sets: its flags, stale or not, are left as they are.
            set(SQUAT, "2026-11-01", 100.0, 5),
            set(SQUAT, "2026-11-02", 90.0, 5, record = 1),
        )

        target.add(source)

        assertEquals(
            listOf("$BENCH 2026-11-01 0", "$SQUAT 2026-11-01 0", "$SQUAT 2026-11-02 1", "$BENCH 2026-11-20 1"),
            target.recordFlags(),
        )
    }

    @Test
    fun recordsAreLeftAloneWhenTheLiveSettingsDontTrackThem() = withInstalls { source, target ->
        source.sql(set(BENCH, "2026-11-20", 110.0, 5))
        target.sql(set(BENCH, "2026-11-01", 100.0, 5, record = 1))
        target.preferences.set(PrefKeys.TRACK_PERSONAL_RECORDS, false)

        target.add(source)

        assertEquals(listOf("$BENCH 2026-11-01 1", "$BENCH 2026-11-20 0"), target.recordFlags())
    }

    // --- FitNotes sources and the summary ------------------------------------------------------------------------

    @Test
    fun aFitNotesSummaryCountsWhatWasAddedAndTheRowsLiftMatrixCantHold() = withInstalls { _, target ->
        val live = target.files.driver
        val categories = live.long("SELECT count(*) FROM Category")
        val exercises = live.long("SELECT count(*) FROM exercise")

        val summary = target.add(FitNotesFixture.bytes(target.folder), "FitNotes_Backup.fitnotes")

        assertEquals(live.long("SELECT count(*) FROM training_log").toInt(), summary.setsAdded)
        assertEquals((live.long("SELECT count(*) FROM exercise") - exercises).toInt(), summary.exercisesCreated)
        assertEquals((live.long("SELECT count(*) FROM Category") - categories).toInt(), summary.categoriesCreated)
        assertEquals(live.long("SELECT count(*) FROM MeasurementRecord").toInt(), summary.measurementRecordsAdded)
        assertEquals(FitNotesFixture.DROPPED.filterValues { it > 0 }, summary.notImported)
        assertTrue(summary.setsAdded > 0)
    }

    @Test
    fun aLiftMatrixSummaryHasNoUnsupportedRows() = withInstalls { source, target ->
        BackupData.populate(source.files.driver)

        val summary = target.add(source)

        assertEquals(emptyMap(), summary.notImported)
        assertEquals(6, summary.setsAdded)
    }

    // --- Atomicity and idempotence (SC-007, SC-012) --------------------------------------------------------------

    @Test
    fun aFailurePartWayLeavesEveryTableRowIdentical() = withInstalls { source, target ->
        BackupData.populate(source.files.driver)
        target.sql(
            set(BENCH, "2026-11-20", 100.0, 5),
            "INSERT INTO WorkoutComment (date, comment) VALUES ('2026-11-20', 'Live')",
        )
        val backup = source.backup()
        val before = target.rows()

        listOf(0, 1, 5, 10).forEach { failAfter ->
            val service = target.restoreService(faults = FaultHook().apply { failAfterStatements = failAfter })
            assertIs<Identification.Identified>(service.identify(backup, "backup.liftmatrix"))

            val result = service.add()

            assertIs<RestoreResult.MergeFailed>(result, "failing after $failAfter statements")
            assertEquals(before, target.rows(), "failing after $failAfter statements")
            assertEquals(emptyList(), target.strayFiles(), "the staging copy is deleted")
        }
    }

    @Test
    fun addingTheSameLiftMatrixBackupTwiceAddsNothingTheSecondTime() = withInstalls { source, target ->
        BackupData.populate(source.files.driver)
        val backup = source.backup()
        target.add(backup)
        val afterFirst = target.rows()

        val second = target.add(backup)

        assertEquals(afterFirst, target.rows())
        assertEquals(MergeSummary(duplicateSetsSkipped = 6, workoutCommentsKept = 1, workoutTimesKept = 1), second)
        assertTrue(second.addedNothing, "the summary says Nothing to add")
    }

    @Test
    fun addingTheSameFitNotesBackupTwiceAddsNothingTheSecondTime() = withInstalls { _, target ->
        val backup = FitNotesFixture.bytes(target.folder)
        val first = target.add(backup, "FitNotes_Backup.fitnotes")
        val afterFirst = target.rows()

        val second = target.add(backup, "FitNotes_Backup.fitnotes")

        assertEquals(afterFirst, target.rows())
        assertEquals(0, second.setsAdded)
        assertEquals(first.setsAdded, second.duplicateSetsSkipped)
        assertEquals(0, second.exercisesCreated + second.categoriesCreated + second.measurementRecordsAdded)
        assertFalse(first.addedNothing)
        assertTrue(second.addedNothing, "the summary says Nothing to add")
    }

    /** *Nothing to add* only when no set, exercise, category or measurement record was added (Detail §13.2 *Add*). */
    @Test
    fun aSummaryAddedNothingOnlyWhenNoSetExerciseCategoryOrRecordWasAdded() {
        assertTrue(MergeSummary(duplicateSetsSkipped = 3, emptySetsSkipped = 1, workoutCommentsKept = 1).addedNothing)
        assertFalse(MergeSummary(setsAdded = 1).addedNothing)
        assertFalse(MergeSummary(exercisesCreated = 1).addedNothing)
        assertFalse(MergeSummary(categoriesCreated = 1).addedNothing)
        assertFalse(MergeSummary(measurementRecordsAdded = 1).addedNothing)
    }

    @Test
    fun addingALiftMatrixBackupToAFreshInstallMatchesReplacingAllData() = withInstalls { source, added ->
        BackupData.populate(source.files.driver)
        val backup = source.backup()
        val replaced = TestInstall(this)
        try {
            assertEquals(RestoreResult.Restored, replaced.restoreService().restore(backup))
            added.add(backup)

            assertTrue(replaced.workouts().getValue("sets").isNotEmpty())
            assertEquals(replaced.workouts(), added.workouts())
        } finally {
            replaced.folder.delete()
        }
    }

    @Test
    fun addingAFitNotesBackupToAFreshInstallMatchesReplacingAllData() = withInstalls { _, added ->
        val backup = FitNotesFixture.bytes(added.folder)
        val replaced = TestInstall(this)
        try {
            val service = replaced.restoreService()
            assertIs<Identification.Identified>(service.identify(backup, "FitNotes_Backup.fitnotes"))
            assertEquals(RestoreResult.Restored, service.replace())
            added.add(backup, "FitNotes_Backup.fitnotes")

            assertTrue(replaced.workouts().getValue("sets").isNotEmpty())
            assertEquals(replaced.workouts(), added.workouts())
        } finally {
            replaced.folder.delete()
        }
    }

    // --- Helpers -------------------------------------------------------------------------------------------------

    private fun withInstalls(body: suspend TestScope.(source: TestInstall, target: TestInstall) -> Unit) = runTest {
        val source = TestInstall(this)
        val target = TestInstall(this)
        try {
            body(source, target)
        } finally {
            source.folder.delete()
            target.folder.delete()
        }
    }

    private companion object {
        const val BENCH = "Barbell Flat Bench Press"
        const val SQUAT = "Barbell Squat"
        const val FRONT_SQUAT = "Barbell Front Squat"
        const val TREADMILL = "Treadmill Running"
    }
}

// --- Shared with RestoreProgressTest -----------------------------------------------------------------------------

internal fun TestInstall.sql(vararg statements: String) = statements.forEach(files.driver::exec)

internal suspend fun TestInstall.backup(): ByteArray = backupCreator().create(includeTimestamp = false).bytes

internal suspend fun TestInstall.add(source: TestInstall): MergeSummary = add(source.backup())

/** Identifies [bytes] and adds them, expecting success. */
internal suspend fun TestInstall.add(
    bytes: ByteArray,
    fileName: String = "LiftMatrix_Backup.liftmatrix",
    service: RestoreService = restoreService(),
): MergeSummary {
    assertIs<Identification.Identified>(service.identify(bytes, fileName))
    return assertIs<RestoreResult.Added>(service.add()).summary
}

internal fun exercise(name: String, category: String, type: Int = 0, notes: String? = null, favourite: Int = 0) =
    "INSERT INTO exercise (name, category_id, exercise_type_id, notes, weight_unit_id, is_favourite) VALUES " +
        "('$name', (SELECT _id FROM Category WHERE name = '$category'), $type, " +
        "${notes?.let { "'$it'" } ?: "NULL"}, 0, $favourite)"

@Suppress("LongParameterList") // One parameter per training_log value a test sets.
internal fun set(
    exercise: String,
    date: String,
    weight: Double = 0.0,
    reps: Int = 0,
    distance: Double = 0.0,
    duration: Int = 0,
    unit: Int = 2,
    pending: Int = 0,
    complete: Int = 0,
    record: Int = 0,
) = "INSERT INTO training_log (exercise_id, date, metric_weight, reps, unit, distance, duration_seconds, " +
    "routine_section_exercise_set_id, timer_auto_start, is_personal_record, is_complete, is_pending_update) " +
    "VALUES ((SELECT min(_id) FROM exercise WHERE name = '$exercise'), '$date', $weight, $reps, $unit, $distance, " +
    "$duration, NULL, 0, $record, $complete, $pending)"

/** A comment on the set inserted last. */
private fun setComment(text: String) =
    "INSERT INTO Comment (date, owner_type_id, owner_id, comment) " +
        "VALUES ('2026-11-20 18:00:00', 1, (SELECT max(_id) FROM training_log), '$text')"

private fun measurement(name: String, unit: String, goalType: Int = 0, goalValue: Double = 0.0, enabled: Int = 1) =
    "INSERT INTO Measurement (name, builtin_key, unit_id, goal_type, goal_value, custom, enabled, sort_order) " +
        "VALUES ('$name', NULL, (SELECT _id FROM MeasurementUnit WHERE long_name = '$unit'), $goalType, $goalValue, " +
        "1, $enabled, (SELECT max(sort_order) + 1 FROM Measurement))"

private fun record(measurement: String, date: String, time: String, value: Double) =
    "INSERT INTO MeasurementRecord (measurement_id, date, time, value, comment) " +
        "VALUES ((SELECT _id FROM Measurement WHERE name = '$measurement'), '$date', '$time', $value, NULL)"

/** Every set as "exercise date weight x reps [distance m] [duration s] [pending]", in `_id` order. */
internal fun TestInstall.sets(): List<String> = files.driver.strings(
    "SELECT e.name || ' ' || t.date || ' ' || quote(t.metric_weight) || 'x' || t.reps || " +
        "CASE WHEN t.distance > 0 THEN ' ' || quote(t.distance) || 'm' ELSE '' END || " +
        "CASE WHEN t.duration_seconds > 0 THEN ' ' || t.duration_seconds || 's' ELSE '' END || " +
        "CASE WHEN t.is_pending_update THEN ' pending' ELSE '' END " +
        "FROM training_log t JOIN exercise e ON e._id = t.exercise_id ORDER BY t._id",
)

private fun TestInstall.exercise(name: String): List<String> = files.driver.strings(
    "SELECT e.name || ',' || quote(e.builtin_key) || ',' || c.name || ',' || e.exercise_type_id || ',' || " +
        "quote(e.notes) || ',' || quote(e.weight_increment) || ',' || quote(e.default_rest_time) || ',' || " +
        "e.is_favourite FROM exercise e JOIN Category c ON c._id = e.category_id WHERE e.name = '$name'",
)

private fun TestInstall.categoryRow(name: String): List<String> = files.driver.strings(
    "SELECT name || ',' || colour || ',' || sort_order || ',' || quote(builtin_key) FROM Category WHERE name = '$name'",
)

private fun TestInstall.records(measurement: String): List<String> = files.driver.strings(
    "SELECT r.date || ' ' || quote(r.value) FROM MeasurementRecord r JOIN Measurement m ON m._id = r.measurement_id " +
        "WHERE m.name = '$measurement' ORDER BY r.date, r.time",
)

private fun TestInstall.recordFlags(): List<String> = files.driver.strings(
    "SELECT e.name || ' ' || t.date || ' ' || t.is_personal_record " +
        "FROM training_log t JOIN exercise e ON e._id = t.exercise_id ORDER BY t._id",
)

/**
 * The logged workouts by date, exercise name and values, with set comments, workout comments and workout times: what
 * *Add workouts* to a fresh install must share with *Replace all data* (SC-012). Sets whose values are all zero are
 * left out, because *Add workouts* skips them.
 */
private fun TestInstall.workouts(): Map<String, List<String>> {
    val live = files.driver
    return mapOf(
        "sets" to live.strings(
            "SELECT t.date || ' ' || e.name || ' ' || quote(t.metric_weight) || ' ' || t.reps || ' ' || t.unit || " +
                "' ' || quote(t.distance) || ' ' || t.duration_seconds || ' ' || t.is_complete || ' ' || " +
                "t.is_pending_update || ' ' || coalesce((SELECT c.comment FROM Comment c " +
                "WHERE c.owner_type_id = 1 AND c.owner_id = t._id), '') " +
                "FROM training_log t JOIN exercise e ON e._id = t.exercise_id " +
                "WHERE t.metric_weight > 0 OR t.reps > 0 OR t.distance > 0 OR t.duration_seconds > 0 " +
                "ORDER BY t.date, t._id",
        ),
        "workout comments" to live.strings("SELECT date || ' ' || comment FROM WorkoutComment ORDER BY date"),
        "workout times" to live.strings(
            "SELECT workout_date || ' ' || quote(start_date_time) || ' ' || quote(end_date_time) " +
                "FROM WorkoutTime ORDER BY workout_date",
        ),
    )
}
