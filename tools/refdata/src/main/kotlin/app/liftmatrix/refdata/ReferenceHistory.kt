package app.liftmatrix.refdata

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/** One logged set, by exercise name; [unit] is `training_log.unit` (2 to 5, the distance unit). */
internal data class GeneratedSet(
    val exercise: String,
    val weight: Double = 0.0,
    val reps: Int = 0,
    val distance: Double = 0.0,
    val unit: Int = METRES,
    val durationSeconds: Long = 0,
    val comment: String? = null,
)

internal data class Workout(
    val date: LocalDate,
    val day: String,
    val sets: List<GeneratedSet>,
    val comment: String?,
    val start: LocalDateTime?,
    val end: LocalDateTime?,
)

/** A body measurement record: [value] in the seeded measurement's unit (kg, %). */
internal data class BodyRecord(val date: LocalDate, val value: Double, val comment: String? = null)

/** A routine day of the split and its exercises, in order. */
internal data class RoutineDay(val name: String, val exercises: List<String>)

/**
 * A lifter's history in memory, before it is written: a four-day split rotated over five training days a week, with
 * missed days and a yearly break, slow progress with deload weeks, a few comments, workout times, a weekly bodyweight
 * and a monthly body fat. Exactly [Options.sets] sets; the same options give the same history.
 */
internal class ReferenceHistory(
    val workouts: List<Workout>,
    val bodyweight: List<BodyRecord>,
    val bodyFat: List<BodyRecord>,
    val routine: List<RoutineDay>,
) {
    val setCount: Int get() = workouts.sumOf { it.sets.size }

    companion object {
        const val ROUTINE_NAME = "Reference Split"

        fun generate(options: Options): ReferenceHistory {
            val random = Random(options.seed)
            val start = options.end.minusYears(options.years.toLong()).plusDays(1)
            val dates = trainingDates(start, options.end, random)
            require(dates.size * MIN_SETS_PER_WORKOUT <= options.sets) {
                "--sets ${options.sets} is too few for ${dates.size} workouts; use at least " +
                    "${dates.size * MIN_SETS_PER_WORKOUT} or fewer --years."
            }
            var remaining = options.sets
            val workouts = dates.mapIndexed { index, date ->
                val workoutsLeft = dates.size - index
                val budget = if (workoutsLeft == 1) {
                    remaining
                } else {
                    val most = remaining - MIN_SETS_PER_WORKOUT * (workoutsLeft - 1)
                    (remaining / workoutsLeft + random.nextInt(-2, 3)).coerceIn(MIN_SETS_PER_WORKOUT, most)
                }
                remaining -= budget
                val years = ChronoUnit.DAYS.between(start, date) / DAYS_PER_YEAR
                workout(date, SPLIT[index % SPLIT.size], budget, years, random)
            }
            check(workouts.sumOf { it.sets.size } == options.sets)
            return ReferenceHistory(
                workouts = workouts,
                bodyweight = bodyweight(start, options.end, random),
                bodyFat = bodyFat(start, options.end, random),
                routine = SPLIT.map { day -> RoutineDay(day.name, day.lifts.map { it.name }) },
            )
        }

        /**
         * Monday, Tuesday, Thursday, Friday and Saturday, minus about one day in twelve and a two-week break each
         * summer. The end date is always a workout, so a cold start opens on today's log.
         */
        private fun trainingDates(start: LocalDate, end: LocalDate, random: Random): List<LocalDate> =
            generateSequence(start) { it.plusDays(1) }
                .takeWhile { !it.isAfter(end) }
                .filter { date ->
                    date == end || date.dayOfWeek in TRAINING_DAYS &&
                        random.nextInt(MISSED_ONE_IN) != 0 &&
                        !(date.monthValue == BREAK_MONTH && date.dayOfMonth in BREAK_DAYS)
                }
                .toList()

        private fun workout(date: LocalDate, day: Day, budget: Int, years: Double, random: Random): Workout {
            // Cardio and timed holds have a fixed number of sets; the other lifts share the rest of the budget.
            val sharing = day.lifts.filter { it.kind.sets == null }
            val left = budget - day.lifts.sumOf { it.kind.sets ?: 0 }
            val sets = day.lifts.flatMap { lift ->
                val count = lift.kind.sets ?: run {
                    val position = sharing.indexOf(lift)
                    left / sharing.size + if (position < left % sharing.size) 1 else 0
                }
                (0 until count).map { set -> generatedSet(lift, set, date, years, random) }
            }
            val start = if (random.nextInt(100) < WORKOUT_TIME_PERCENT) {
                date.atTime(EARLIEST_START_HOUR + random.nextInt(START_HOURS), random.nextInt(MINUTES_PER_HOUR))
            } else {
                null
            }
            return Workout(
                date = date,
                day = day.name,
                sets = sets,
                comment = if (random.nextInt(100) < WORKOUT_COMMENT_PERCENT) WORKOUT_COMMENTS.random(random) else null,
                start = start,
                end = start?.plusMinutes(SHORTEST_WORKOUT_MINUTES + random.nextLong(WORKOUT_MINUTES_SPREAD)),
            )
        }

        private fun generatedSet(lift: Lift, index: Int, date: LocalDate, years: Double, random: Random): GeneratedSet {
            val comment = if (random.nextInt(SET_COMMENT_ONE_IN) == 0) SET_COMMENTS.random(random) else null
            val form = progress(years) * deload(date)
            return when (lift.kind) {
                Kind.WEIGHT_AND_REPS -> {
                    val reps = lift.reps[index % lift.reps.size]
                    val top = lift.start + lift.gain * form
                    // Fewer reps, more weight: about 3% per rep from the scheme's first rep count.
                    val weight = top * (1 + (lift.reps.first() - reps) * PER_REP) + random.nextInt(-1, 2) * PLATE_STEP
                    GeneratedSet(lift.name, weight = roundToPlates(weight), reps = reps, comment = comment)
                }
                Kind.BODYWEIGHT_REPS -> {
                    val best = lift.start + lift.gain * form
                    val reps = (best - index * 1.5 + random.nextInt(-1, 2)).roundToInt().coerceAtLeast(1)
                    GeneratedSet(lift.name, reps = reps, comment = comment)
                }
                Kind.DISTANCE_AND_TIME -> {
                    val km = (lift.start + random.nextDouble(lift.gain)).roundTo(TENTH)
                    val pace = SLOWEST_PACE - (SLOWEST_PACE - FASTEST_PACE) * form + random.nextInt(-10, 11)
                    GeneratedSet(
                        lift.name,
                        distance = km,
                        unit = KILOMETRES,
                        durationSeconds = (km * pace).toLong(),
                        comment = comment,
                    )
                }
                Kind.TIME -> {
                    val seconds = lift.start + lift.gain * form - index * 5 + random.nextInt(-5, 6)
                    GeneratedSet(lift.name, durationSeconds = seconds.roundToLong(), comment = comment)
                }
            }
        }

        /** 0 at the start, rising quickly at first and then slowly, with a small yearly swing. */
        private fun progress(years: Double): Double =
            (1 - exp(-years / PROGRESS_YEARS)) * (1 + SEASONAL_SWING * sin(years * 2 * Math.PI))

        /** Every eighth week is a deload at 90%. */
        private fun deload(date: LocalDate): Double =
            if (date.toEpochDay() / DAYS_PER_WEEK % DELOAD_EVERY_WEEKS == 0L) DELOAD else 1.0

        private fun bodyweight(start: LocalDate, end: LocalDate, random: Random): List<BodyRecord> =
            mondays(start, end).mapIndexed { week, date ->
                val years = week / WEEKS_PER_YEAR
                val kg = START_BODYWEIGHT + BODYWEIGHT_GAIN * (1 - exp(-years / PROGRESS_YEARS)) +
                    BODYWEIGHT_SWING * sin(years * 2 * Math.PI) + random.nextDouble(-0.6, 0.6)
                BodyRecord(date, kg.roundTo(TENTH), if (week == 0) "Starting weight" else null)
            }

        private fun bodyFat(start: LocalDate, end: LocalDate, random: Random): List<BodyRecord> =
            generateSequence(start.withDayOfMonth(1).plusMonths(1)) { it.plusMonths(1) }
                .takeWhile { !it.isAfter(end) }
                .mapIndexed { month, date ->
                    val years = month / MONTHS_PER_YEAR
                    val percent = START_BODY_FAT - BODY_FAT_LOSS * (1 - exp(-years / PROGRESS_YEARS)) +
                        random.nextDouble(-0.5, 0.5)
                    BodyRecord(date, percent.roundTo(TENTH))
                }
                .toList()

        private fun mondays(start: LocalDate, end: LocalDate): List<LocalDate> =
            generateSequence(start) { it.plusDays(1) }.first { it.dayOfWeek == DayOfWeek.MONDAY }
                .let { first -> generateSequence(first) { it.plusWeeks(1) }.takeWhile { !it.isAfter(end) }.toList() }

        /** [sets]: a fixed number of sets each workout, or null to share the workout's set budget. */
        private enum class Kind(val sets: Int?) {
            WEIGHT_AND_REPS(null),
            BODYWEIGHT_REPS(null),
            DISTANCE_AND_TIME(1),
            TIME(3),
        }

        /**
         * An exercise of the split, by its seeded name. Weights: [start] kg at the first workout, rising by up to
         * [gain] kg; repetitions follow [reps] set by set. Bodyweight exercises count reps, cardio kilometres
         * ([start] plus up to [gain]), timed holds seconds.
         */
        private data class Lift(
            val name: String,
            val start: Double,
            val gain: Double,
            val kind: Kind = Kind.WEIGHT_AND_REPS,
            val reps: List<Int> = ACCESSORY,
        )

        private data class Day(val name: String, val lifts: List<Lift>)

        private val HEAVY = listOf(5, 5, 5, 3, 3, 5, 8, 8)
        private val ACCESSORY = listOf(10, 10, 8, 8, 12, 12, 10, 8)

        private val SPLIT = listOf(
            Day(
                "Push",
                listOf(
                    Lift("Barbell Flat Bench Press", 60.0, 50.0, reps = HEAVY),
                    Lift("Barbell Overhead Press", 35.0, 27.5, reps = HEAVY),
                    Lift("Dumbbell Incline Bench Press", 20.0, 14.0),
                    Lift("Dumbbell Lateral Raise", 8.0, 6.0),
                    Lift("Cable Rope Pushdown", 20.0, 17.5),
                    Lift("Parallel Bar Triceps Dip", 6.0, 8.0, Kind.BODYWEIGHT_REPS),
                    Lift("Treadmill Running", 3.0, 3.0, Kind.DISTANCE_AND_TIME),
                ),
            ),
            Day(
                "Pull",
                listOf(
                    Lift("Barbell Deadlift", 100.0, 85.0, reps = HEAVY),
                    Lift("Pull Up", 5.0, 9.0, Kind.BODYWEIGHT_REPS),
                    Lift("Barbell Row", 50.0, 37.5),
                    Lift("Cable Lat Pulldown", 45.0, 30.0),
                    Lift("Cable Face Pull", 15.0, 12.5),
                    Lift("Barbell Curl", 25.0, 17.5),
                    Lift("Dumbbell Hammer Curl", 12.0, 8.0),
                ),
            ),
            Day(
                "Legs",
                listOf(
                    Lift("Barbell Squat", 80.0, 70.0, reps = HEAVY),
                    Lift("Barbell Romanian Deadlift", 70.0, 50.0),
                    Lift("Machine Leg Press", 120.0, 100.0),
                    Lift("Machine Seated Leg Curl", 35.0, 25.0),
                    Lift("Machine Leg Extension", 40.0, 30.0),
                    Lift("Machine Standing Calf Raise", 60.0, 50.0),
                    Lift("Plank", 45.0, 75.0, Kind.TIME),
                ),
            ),
            Day(
                "Upper",
                listOf(
                    Lift("Barbell Incline Bench Press", 50.0, 37.5, reps = HEAVY),
                    Lift("Dumbbell Row", 24.0, 18.0),
                    Lift("Dumbbell Seated Shoulder Press", 16.0, 12.0),
                    Lift("Cable Seated Row", 45.0, 30.0),
                    Lift("Cable Overhead Triceps Extension", 15.0, 12.5),
                    Lift("EZ Bar Curl", 22.5, 15.0),
                    Lift("Outdoor Running", 4.0, 4.0, Kind.DISTANCE_AND_TIME),
                ),
            ),
        )

        private val TRAINING_DAYS = setOf(
            DayOfWeek.MONDAY,
            DayOfWeek.TUESDAY,
            DayOfWeek.THURSDAY,
            DayOfWeek.FRIDAY,
            DayOfWeek.SATURDAY,
        )

        private val SET_COMMENTS = listOf(
            "Felt strong", "Paused at the bottom", "Grip gave out", "Belt on", "Easy, go up next time",
            "Left shoulder a bit tight", "New shoes", "Spotter helped on the last rep", "Slow eccentric",
        )
        private val WORKOUT_COMMENTS = listOf(
            "Good session", "Gym was busy", "Short on sleep", "Deload week", "Trained with a friend",
            "Early morning session", "Felt tired, kept it light", "Great pump", "New gym, different machines",
        )

        private const val MIN_SETS_PER_WORKOUT = 12
        private const val DAYS_PER_YEAR = 365.25
        private const val DAYS_PER_WEEK = 7
        private const val WEEKS_PER_YEAR = 52.18
        private const val MONTHS_PER_YEAR = 12.0
        private const val MISSED_ONE_IN = 12
        private const val BREAK_MONTH = 8
        private val BREAK_DAYS = 1..14
        private const val SET_COMMENT_ONE_IN = 60
        private const val WORKOUT_COMMENT_PERCENT = 15
        private const val WORKOUT_TIME_PERCENT = 85
        private const val EARLIEST_START_HOUR = 6
        private const val START_HOURS = 13
        private const val MINUTES_PER_HOUR = 60
        private const val SHORTEST_WORKOUT_MINUTES = 50L
        private const val WORKOUT_MINUTES_SPREAD = 50L
        private const val PER_REP = 0.03
        private const val TENTH = 0.1
        private const val PROGRESS_YEARS = 3.0
        private const val SEASONAL_SWING = 0.03
        private const val DELOAD_EVERY_WEEKS = 8
        private const val DELOAD = 0.9
        private const val SLOWEST_PACE = 360.0
        private const val FASTEST_PACE = 290.0
        private const val START_BODYWEIGHT = 78.0
        private const val BODYWEIGHT_GAIN = 6.0
        private const val BODYWEIGHT_SWING = 1.2
        private const val START_BODY_FAT = 21.0
        private const val BODY_FAT_LOSS = 5.0
    }
}

private fun roundToPlates(kg: Double): Double = (kg / PLATE_STEP).roundToInt().coerceAtLeast(0) * PLATE_STEP

private fun Double.roundTo(step: Double): Double = (this / step).roundToInt() * step

/** Whole seconds, at least 1. */
private fun Double.roundToLong(): Long = roundToInt().toLong().coerceAtLeast(1)

private const val PLATE_STEP = 2.5

/** `training_log.unit` ids (DistanceUnit). */
internal const val METRES = 2
internal const val KILOMETRES = 3
