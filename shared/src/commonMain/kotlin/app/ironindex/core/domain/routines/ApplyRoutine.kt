package app.ironindex.core.domain.routines

import app.ironindex.core.data.toModel
import app.ironindex.core.db.Transactions
import app.ironindex.core.domain.records.PersonalRecordHook
import app.ironindex.core.domain.timers.WorkoutTimerAutomation
import app.ironindex.core.model.DistanceUnit
import app.ironindex.core.model.ExerciseType
import app.ironindex.core.model.PopulateSetsType
import app.ironindex.core.model.SetValues
import app.ironindex.db.IronIndexDb
import app.ironindex.db.RoutineSectionExercise
import app.ironindex.db.RoutineSectionExerciseSet
import kotlinx.datetime.LocalDate

/** A set an apply would create, tied to the predefined set it came from ([routineSetId]) when there is one. */
data class PlannedSet(val values: SetValues, val routineSetId: Long? = null)

/** One routine exercise's planned sets, in order. [PopulateSetsType.NONE] plans none (Detail §6). */
data class PlannedExercise(
    val entryId: Long,
    val exerciseId: Long,
    val populateSetsType: PopulateSetsType,
    val sets: List<PlannedSet>,
)

/** What applying a day or one exercise would create, or why it can't be applied. */
sealed interface ApplyPlan {
    /** The routine's exercises in order with their planned sets, for the set selection dialog (Detail §7). */
    data class Ready(val exercises: List<PlannedExercise>) : ApplyPlan

    /** *LOG ALL* on a day with no exercises (Detail §6, US6 scenario 3). */
    data object EmptyDay : ApplyPlan

    /** "Use predefined sets" with no sets (Detail §6). */
    data object NoPredefinedSets : ApplyPlan

    /** The day or exercise no longer exists. */
    data object NotFound : ApplyPlan
}

/** The sets an apply created, in order, and the exercise to open next ([openExerciseId], Detail §6). */
data class AppliedRoutine(val setIds: List<Long>, val openExerciseId: Long?)

/**
 * Apply routine (Detail §6, §4.2, FR-030–FR-033). [planDay] and [planExercise] work out the sets, which the set
 * selection dialog shows all ticked; [apply] creates the ones left ticked.
 *
 * - **Predefined sets:** one set per predefined set. Each of weight, reps, distance and time is the routine's value
 *   when above 0, otherwise the value of the latest log (by date, then id) that came from the same predefined set, or 0
 *   if it was never logged. The distance unit goes with the distance: the routine's unit when the routine gives a
 *   distance, otherwise the unit of that latest log, otherwise metres.
 * - **Copy previous workout:** the counted sets of the exercise's latest workout before the date, or one empty set if
 *   there is none.
 * - **None:** no sets; the exercise just opens.
 *
 * Planned values keep only the fields the exercise's type has. Database work is blocking; call off the main thread.
 */
class ApplyRoutine(
    private val database: IronIndexDb,
    private val transactions: Transactions,
    private val records: PersonalRecordHook,
    private val workoutTimer: WorkoutTimerAutomation,
) {
    private val routines get() = database.routineQueries
    private val log get() = database.trainingLogQueries

    /** *LOG ALL* on day [dayId] for [date]. A predefined exercise with no sets plans none here. */
    fun planDay(dayId: Long, date: LocalDate): ApplyPlan {
        val day = routines.selectSectionById(dayId).executeAsOneOrNull()
        val entries = routines.selectSectionExercises(dayId).executeAsList()
        return when {
            day == null -> ApplyPlan.NotFound
            entries.isEmpty() -> ApplyPlan.EmptyDay
            else -> ApplyPlan.Ready(entries.map { plan(it, date) })
        }
    }

    /** Tapping one routine exercise ([entryId]) for [date]. */
    fun planExercise(entryId: Long, date: LocalDate): ApplyPlan {
        val planned = routines.selectSectionExerciseById(entryId).executeAsOneOrNull()?.let { plan(it, date) }
        return when {
            planned == null -> ApplyPlan.NotFound
            planned.populateSetsType == PopulateSetsType.PREDEFINED_SETS && planned.sets.isEmpty() ->
                ApplyPlan.NoPredefinedSets
            else -> ApplyPlan.Ready(listOf(planned))
        }
    }

    /**
     * Creates [exercises]' sets on [date] in one transaction, after the date's existing sets: pending, starting the
     * rest timer when logged, not complete and never records (Detail §4.2, §12), then recomputes those exercises'
     * records. Once committed, the workout timer's automation runs for [date]. The exercise to open is the first one
     * that got sets, or the first given when none did. An exercise deleted since the plan is skipped, and a set whose
     * predefined set was deleted is created untied.
     */
    suspend fun apply(date: LocalDate, exercises: List<PlannedExercise>): AppliedRoutine {
        val applied = transactions.write {
            val live = exercises.filter { exerciseExists(it.exerciseId) }
            val created = live.flatMap { exercise ->
                exercise.sets.map { set -> exercise.exerciseId to insertPending(exercise.exerciseId, date, set) }
            }
            if (created.isNotEmpty()) records.afterExercisesChanged(created.map { it.first }.toSet())
            AppliedRoutine(
                setIds = created.map { it.second },
                openExerciseId = created.firstOrNull()?.first ?: live.firstOrNull()?.exerciseId,
            )
        }
        if (applied.setIds.isNotEmpty()) workoutTimer.afterSetsAdded(date)
        return applied
    }

    private fun exerciseExists(id: Long) = database.exerciseQueries.selectById(id).executeAsOneOrNull() != null

    private fun plan(entry: RoutineSectionExercise, date: LocalDate): PlannedExercise {
        val type = PopulateSetsType.fromId(entry.populate_sets_type)
        val exerciseType = ExerciseType.fromId(
            database.exerciseQueries.selectById(entry.exercise_id).executeAsOne().exercise_type_id,
        )
        val sets = when (type) {
            PopulateSetsType.NONE -> emptyList()
            PopulateSetsType.PREDEFINED_SETS -> routines.selectSets(entry._id).executeAsList().map(::predefined)
            PopulateSetsType.COPY_PREVIOUS_WORKOUT -> previous(entry.exercise_id, date)
        }
        return PlannedExercise(
            entryId = entry._id,
            exerciseId = entry.exercise_id,
            populateSetsType = type,
            sets = sets.map { it.copy(values = it.values.keepingFieldsOf(exerciseType)) },
        )
    }

    private fun predefined(set: RoutineSectionExerciseSet): PlannedSet {
        val last = log.selectLatestLogForRoutineSet(set._id).executeAsOneOrNull()?.toModel()?.values
        val distance = set.distance.takeIf { it > 0 } ?: last?.distance ?: 0.0
        val unit = when {
            set.distance > 0 -> DistanceUnit.fromId(set.unit)
            last != null -> last.distanceUnit
            else -> DistanceUnit.METRES
        }
        val values = SetValues(
            metricWeight = set.metric_weight.takeIf { it > 0 } ?: last?.metricWeight ?: 0.0,
            reps = set.reps.takeIf { it > 0 } ?: last?.reps ?: 0,
            distance = distance,
            distanceUnit = unit,
            durationSeconds = set.duration_seconds.takeIf { it > 0 } ?: last?.durationSeconds ?: 0,
        )
        return PlannedSet(values, routineSetId = set._id)
    }

    private fun previous(exerciseId: Long, date: LocalDate): List<PlannedSet> {
        val sets = log.selectCountedSetsOfLatestDayBefore(exerciseId, date.toString()).executeAsList()
        return if (sets.isEmpty()) listOf(PlannedSet(SetValues())) else sets.map { PlannedSet(it.toModel().values) }
    }

    private fun insertPending(exerciseId: Long, date: LocalDate, set: PlannedSet): Long {
        val values = set.values
        val routineSetId = set.routineSetId?.takeIf { routines.selectSetById(it).executeAsOneOrNull() != null }
        log.insert(
            exercise_id = exerciseId,
            date = date.toString(),
            metric_weight = values.metricWeight,
            reps = values.reps,
            unit = values.distanceUnit.id,
            distance = values.distance,
            duration_seconds = values.durationSeconds,
            routine_section_exercise_set_id = routineSetId,
            timer_auto_start = true,
            is_personal_record = false,
            is_complete = false,
            is_pending_update = true,
        )
        return log.lastInsertedId().executeAsOne()
    }
}
