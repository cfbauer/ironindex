package app.liftmatrix.core.export

import app.liftmatrix.core.domain.units.Units
import app.liftmatrix.core.model.DistanceUnit
import app.liftmatrix.core.model.ExerciseType
import app.liftmatrix.core.model.LoggedSet
import app.liftmatrix.core.model.SetValues
import app.liftmatrix.core.model.WeightUnit
import app.liftmatrix.core.platform.FakeNumberFormatter
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Golden Share Workout texts (contracts/share-text.md, Detail §4.7): all options off, each option on its own, and
 * all on, with fixed English labels, a `.` decimal separator and fixed times.
 */
class ShareTextTest {
    private val date = LocalDate(2026, 11, 28)

    /** Fixed English labels standing in for the string resources. */
    private val labels = object : ShareTextLabels {
        override fun title(date: LocalDate) = "Workout: $date"
        override fun time(dateTime: LocalDateTime, includeDate: Boolean): String {
            val clock = "${two(dateTime.hour)}:${two(dateTime.minute)}"
            return if (includeDate) "$clock Nov ${dateTime.day}" else clock
        }
        override fun reps(count: Int) = if (count == 1) "1 rep" else "$count reps"
        override fun bodyWeight(value: String) = "Body weight: $value"
        override fun volume(value: String) = "Volume: $value"
        override fun sets(count: Int) = "Sets: $count"
        override fun totalReps(count: Int) = "Reps: $count"
        override val personalRecord = "PR"

        private fun two(value: Int) = value.toString().padStart(2, '0')
    }

    private val formatter = ShareTextFormatter(labels, FakeNumberFormatter())
    private var nextId = 1L

    private fun set(
        values: SetValues,
        comment: String? = null,
        pr: Boolean = false,
        pending: Boolean = false,
    ) = ShareSet(LoggedSet(nextId++, 0, date, values, isPersonalRecord = pr, isPending = pending), comment)

    private val workout = ShareWorkout(
        date = date,
        workoutUnit = WeightUnit.KG,
        workoutComment = "Push day",
        workoutTime = WorkoutTimeRange(LocalDateTime(2026, 11, 28, 18, 0), LocalDateTime(2026, 11, 28, 19, 5, 9)),
        bodyWeight = BodyWeight(82.5, "kg"),
        exercises = listOf(
            ShareExercise(
                "Barbell Flat Bench Press", ExerciseType.WEIGHT_AND_REPS, WeightUnit.KG,
                listOf(
                    set(SetValues(100.0, 5), comment = "Paused", pr = true),
                    set(SetValues(105.0, 3)),
                    set(SetValues()), // placeholder: never shared
                    set(SetValues(110.0, 1), pending = true), // planned: never shared
                ),
            ),
            ShareExercise(
                "Treadmill Running", ExerciseType.DISTANCE_AND_TIME, WeightUnit.KG,
                listOf(set(SetValues(distance = 5.0, distanceUnit = DistanceUnit.KILOMETRES, durationSeconds = 1_500))),
            ),
            ShareExercise("Plank", ExerciseType.TIME, WeightUnit.KG, listOf(set(SetValues(durationSeconds = 75)))),
            ShareExercise(
                "Hanging Leg Raise", ExerciseType.REPS, WeightUnit.KG,
                listOf(set(SetValues(reps = 12)), set(SetValues(reps = 1))),
            ),
            ShareExercise("Barbell Squat", ExerciseType.WEIGHT_AND_REPS, WeightUnit.KG, listOf(set(SetValues()))),
        ),
    )

    private val exercisesPlain = """
        ** Barbell Flat Bench Press **
        - 100.0 kg x 5 reps
        - 105.0 kg x 3 reps

        ** Treadmill Running **
        - 5.0 km x 25m 00s

        ** Plank **
        - 1m 15s

        ** Hanging Leg Raise **
        - 12 reps
        - 1 rep
    """.trimIndent()

    private fun check(options: ShareOptions, expected: String) =
        assertEquals(expected.trimIndent(), formatter.format(workout, options))

    @Test
    fun allOptionsOff() = check(ShareOptions(), "Workout: 2026-11-28\n\n$exercisesPlain")

    @Test
    fun personalRecords() = check(
        ShareOptions(personalRecords = true),
        "Workout: 2026-11-28\n\n" + exercisesPlain.replace("- 100.0 kg x 5 reps", "- 100.0 kg x 5 reps [PR]"),
    )

    @Test
    fun workoutComments() = check(
        ShareOptions(workoutComments = true),
        "Workout: 2026-11-28\nPush day\n\n" +
            exercisesPlain.replace("- 100.0 kg x 5 reps", "- 100.0 kg x 5 reps [Paused]"),
    )

    @Test
    fun workoutTime() = check(
        ShareOptions(workoutTime = true),
        "Workout: 2026-11-28\n18:00 - 19:05 (1h 05m 09s)\n\n$exercisesPlain",
    )

    @Test
    fun bodyWeight() = check(
        ShareOptions(bodyWeight = true),
        "Workout: 2026-11-28\nBody weight: 82.5 kg\n\n$exercisesPlain",
    )

    @Test
    fun totalWorkoutVolume() = check(
        ShareOptions(totalWorkoutVolume = true),
        "Workout: 2026-11-28\nVolume: 815.0 kg\n\n$exercisesPlain",
    )

    @Test
    fun totalWorkoutSets() = check(
        ShareOptions(totalWorkoutSets = true),
        "Workout: 2026-11-28\nSets: 6\n\n$exercisesPlain",
    )

    @Test
    fun totalWorkoutReps() = check(
        ShareOptions(totalWorkoutReps = true),
        "Workout: 2026-11-28\nReps: 21\n\n$exercisesPlain",
    )

    @Test
    fun totalExerciseVolume() = check(
        ShareOptions(totalExerciseVolume = true),
        "Workout: 2026-11-28\n\n" + exercisesPlain.replace(
            "** Barbell Flat Bench Press **\n",
            "** Barbell Flat Bench Press **\nVolume: 815.0 kg\n",
        ),
    )

    @Test
    fun totalExerciseSets() = check(
        ShareOptions(totalExerciseSets = true),
        """
        Workout: 2026-11-28

        ** Barbell Flat Bench Press **
        Sets: 2
        - 100.0 kg x 5 reps
        - 105.0 kg x 3 reps

        ** Treadmill Running **
        Sets: 1
        - 5.0 km x 25m 00s

        ** Plank **
        Sets: 1
        - 1m 15s

        ** Hanging Leg Raise **
        Sets: 2
        - 12 reps
        - 1 rep
        """,
    )

    @Test
    fun totalExerciseReps() = check(
        ShareOptions(totalExerciseReps = true),
        "Workout: 2026-11-28\n\n" + exercisesPlain
            .replace("** Barbell Flat Bench Press **\n", "** Barbell Flat Bench Press **\nReps: 8\n")
            .replace("** Hanging Leg Raise **\n", "** Hanging Leg Raise **\nReps: 13\n"),
    )

    @Test
    fun allOptionsOn() = check(
        ShareOptions.ALL,
        """
        Workout: 2026-11-28
        18:00 - 19:05 (1h 05m 09s)
        Body weight: 82.5 kg
        Volume: 815.0 kg, Sets: 6, Reps: 21
        Push day

        ** Barbell Flat Bench Press **
        Volume: 815.0 kg, Sets: 2, Reps: 8
        - 100.0 kg x 5 reps [PR] [Paused]
        - 105.0 kg x 3 reps

        ** Treadmill Running **
        Sets: 1
        - 5.0 km x 25m 00s

        ** Plank **
        Sets: 1
        - 1m 15s

        ** Hanging Leg Raise **
        Sets: 2, Reps: 13
        - 12 reps
        - 1 rep
        """,
    )

    @Test
    fun anEndTimeOnAnotherDateShowsItsDate() {
        val late = workout.copy(
            workoutTime = WorkoutTimeRange(LocalDateTime(2026, 11, 28, 23, 0), LocalDateTime(2026, 11, 29, 0, 30)),
            exercises = workout.exercises.take(1),
        )
        val text = formatter.format(late, ShareOptions(workoutTime = true))
        assertEquals("23:00 - 00:30 Nov 29 (1h 30m 00s)", text.lines()[1])
    }

    @Test
    fun aTimerStillRunningShowsOnlyItsStart() {
        val running = workout.copy(workoutTime = WorkoutTimeRange(LocalDateTime(2026, 11, 28, 18, 0), null))
        assertEquals("18:00 -", formatter.format(running, ShareOptions(workoutTime = true)).lines()[1])
    }

    @Test
    fun poundsUseTheExerciseUnitAndTheWorkoutUnit() {
        val lbs = ShareWorkout(
            date = date,
            workoutUnit = WeightUnit.LBS,
            exercises = listOf(
                ShareExercise(
                    "Barbell Squat", ExerciseType.WEIGHT_AND_REPS, WeightUnit.LBS,
                    listOf(set(SetValues(Units.lbsToKg(225.0), 5))),
                ),
            ),
        )
        assertEquals(
            """
            Workout: 2026-11-28
            Volume: 1125.0 lbs

            ** Barbell Squat **
            - 225.0 lbs x 5 reps
            """.trimIndent(),
            formatter.format(lbs, ShareOptions(totalWorkoutVolume = true)),
        )
    }
}
