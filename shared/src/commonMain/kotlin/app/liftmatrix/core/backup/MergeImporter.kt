package app.liftmatrix.core.backup

import app.cash.sqldelight.db.SqlDriver
import app.liftmatrix.core.db.Transactions
import app.liftmatrix.core.domain.records.Recompute
import app.liftmatrix.core.domain.units.Units
import app.liftmatrix.core.model.CommentOwnerType
import app.liftmatrix.db.LiftMatrixDb

/** What *Add workouts* added and left out: the counts its summary dialog shows (Detail §13.2 *Add*). */
data class MergeSummary(
    val setsAdded: Int = 0,
    /** Sets equal to one already logged on the same exercise and date. */
    val duplicateSetsSkipped: Int = 0,
    /** Sets whose values were all zero. */
    val emptySetsSkipped: Int = 0,
    val exercisesCreated: Int = 0,
    /** Of [exercisesCreated], those named "Name (2)" because an exercise of another type had the name. */
    val exercisesRenamed: Int = 0,
    val categoriesCreated: Int = 0,
    val measurementRecordsAdded: Int = 0,
    /** Workout comments not added because the date already had one. */
    val workoutCommentsKept: Int = 0,
    /** Workout times not added because the date already had one. */
    val workoutTimesKept: Int = 0,
    /** FitNotes rows the conversion left out, by kind (Detail §13.5); empty for a Lift Matrix backup. */
    val notImported: Map<DroppedKind, Int> = emptyMap(),
) {
    /**
     * True when no set, exercise, category or measurement record was added: the summary is then titled *Nothing to
     * add* (adding the same file twice, Detail §13.2 *Add*).
     */
    val addedNothing: Boolean
        get() = setsAdded == 0 && exercisesCreated == 0 && categoriesCreated == 0 && measurementRecordsAdded == 0
}

/**
 * *Add workouts* (Detail §13.2 *Add*, contracts/backup-file.md "Add Workouts"): adds the staging copy's workouts and
 * body measurements to the live database in **one transaction**, through the live database's own queries, so open
 * screens refresh when it commits. Settings, routines, goals, favourites, plates and bars are not read.
 */
class MergeImporter(
    private val database: LiftMatrixDb,
    private val transactions: Transactions,
) {
    /**
     * Adds [staging] (a current-version Lift Matrix database) to the live data. Personal records of the exercises that
     * got sets are recalculated in the same transaction when [tracksRecords] (the live `track_personal_records`).
     * [onProgress] gets the rows done and the total after each row. Throws, with nothing added, when anything fails.
     */
    fun merge(
        staging: SqlDriver,
        tracksRecords: Boolean,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
    ): MergeSummary {
        val source = MergeSource(staging)
        val progress = Progress(source.steps(tracksRecords), onProgress)
        return transactions.write {
            val tally = Tally()
            val exerciseIds = CatalogMerge(database, tally, progress).exerciseIds(source)
            val touched = SetMerge(database, tally, progress).add(source, exerciseIds)
            addWorkoutDays(source, tally, progress)
            MeasurementMerge(database, tally, progress).add(source)
            if (tracksRecords) {
                val recompute = Recompute(database, transactions)
                touched.forEach { exerciseId ->
                    recompute.exercise(exerciseId)
                    progress.step()
                }
            }
            tally.summary()
        }
    }

    /** Workout comments and times are added for dates that have none; a date that has one keeps it. */
    private fun addWorkoutDays(source: MergeSource, tally: Tally, progress: Progress) {
        val comments = database.workoutCommentQueries
        source.workoutComments.forEach { row ->
            if (comments.selectForDate(row.date).executeAsOneOrNull() == null) {
                comments.upsert(row.date, row.text)
            } else {
                tally.workoutCommentsKept++
            }
            progress.step()
        }
        val times = database.workoutTimeQueries
        source.workoutTimes.forEach { row ->
            if (times.selectForDate(row.date).executeAsOneOrNull() == null) {
                times.upsert(row.date, row.start, row.end)
            } else {
                tally.workoutTimesKept++
            }
            progress.step()
        }
    }
}

/** The counts as the merge goes. */
internal class Tally {
    var setsAdded = 0
    var duplicateSetsSkipped = 0
    var emptySetsSkipped = 0
    var exercisesCreated = 0
    var exercisesRenamed = 0
    var categoriesCreated = 0
    var measurementRecordsAdded = 0
    var workoutCommentsKept = 0
    var workoutTimesKept = 0

    fun summary() = MergeSummary(
        setsAdded = setsAdded,
        duplicateSetsSkipped = duplicateSetsSkipped,
        emptySetsSkipped = emptySetsSkipped,
        exercisesCreated = exercisesCreated,
        exercisesRenamed = exercisesRenamed,
        categoriesCreated = categoriesCreated,
        measurementRecordsAdded = measurementRecordsAdded,
        workoutCommentsKept = workoutCommentsKept,
        workoutTimesKept = workoutTimesKept,
    )
}

/** Counts rows done out of [total] for the progress bar. */
internal class Progress(private val total: Int, private val report: (done: Int, total: Int) -> Unit) {
    private var done = 0

    fun step() {
        done++
        report(minOf(done, total), total)
    }
}

/**
 * "Name (2)", "Name (3)" …: the name an imported row gets when a live row of another type has its name (Detail §13.2
 * *Add*). A later add finds the numbered row again, so adding a file twice creates nothing the second time.
 */
internal object NumberedName {
    private const val FIRST = 2

    /** n when [name] is "[base] (n)" with n ≥ 2, else null. */
    fun numberOf(name: String, base: String): Int? {
        val prefix = "$base ("
        val numbered = name.startsWith(prefix) && name.endsWith(")")
        val number = if (numbered) name.substring(prefix.length, name.length - 1).toIntOrNull() else null
        return number?.takeIf { it >= FIRST }
    }

    fun firstFree(base: String, taken: Collection<String>): String =
        generateSequence(FIRST) { it + 1 }.map { "$base ($it)" }.first { it !in taken }
}

/** Categories by exact name and exercises by exact name and type (Detail §13.2 *Add*). */
private class CatalogMerge(database: LiftMatrixDb, private val tally: Tally, private val progress: Progress) {
    private val categoryQueries = database.categoryQueries
    private val exerciseQueries = database.exerciseQueries
    private val categories = categoryQueries.selectAllManual().executeAsList()
        .map { LiveCategory(it._id, it.name, it.builtin_key) }.sortedBy { it.id }.toMutableList()
    private val exercises = exerciseQueries.selectAll().executeAsList()
        .map { LiveExercise(it._id, it.name, it.builtin_key, it.exercise_type_id) }.sortedBy { it.id }.toMutableList()

    /** The live exercise each staged exercise's sets go to, by staged id. Unmatched ones are created. */
    fun exerciseIds(source: MergeSource): Map<Long, Long> {
        val categoryIds = source.categories.associate { staged ->
            staged.id to category(staged).also { progress.step() }
        }
        return source.exercises.associate { staged ->
            staged.id to exercise(staged, categoryIds.getValue(staged.categoryId)).also { progress.step() }
        }
    }

    private fun category(staged: StagedCategory): Long =
        categories.firstOrNull { it.name == staged.name }?.id ?: createCategory(staged)

    private fun createCategory(staged: StagedCategory): Long {
        val key = staged.builtinKey?.takeIf { key -> categories.none { it.builtinKey == key } }
        categoryQueries.insert(staged.name, key, staged.colour, categoryQueries.nextSortOrder().executeAsOne().toInt())
        val id = categoryQueries.lastInsertedId().executeAsOne()
        categories += LiveCategory(id, staged.name, key)
        tally.categoriesCreated++
        return id
    }

    /** A live exercise of the same name and type; else, when the name is taken, a numbered one of the same type. */
    private fun exercise(staged: StagedExercise, categoryId: Long): Long {
        val taken = exercises.any { it.name == staged.name }
        val match = exercises.firstOrNull { it.name == staged.name && it.type == staged.type }
            ?: if (taken) numbered(staged) else null
        return match?.id ?: createExercise(staged, categoryId, taken)
    }

    private fun numbered(staged: StagedExercise): LiveExercise? = exercises.filter { it.type == staged.type }
        .mapNotNull { row -> NumberedName.numberOf(row.name, staged.name)?.let { number -> number to row } }
        .minByOrNull { it.first }?.second

    private fun createExercise(staged: StagedExercise, categoryId: Long, taken: Boolean): Long {
        val name = if (taken) NumberedName.firstFree(staged.name, exercises.map { it.name }) else staged.name
        val key = staged.builtinKey?.takeIf { key -> exercises.none { it.builtinKey == key } }
        exerciseQueries.insertImported(
            name = name,
            builtin_key = key,
            category_id = categoryId,
            exercise_type_id = staged.type,
            notes = staged.notes,
            weight_increment = staged.weightIncrement,
            default_graph_id = staged.defaultGraph,
            default_rest_time = staged.defaultRestTime,
            weight_unit_id = staged.weightUnit,
            is_favourite = staged.favourite,
        )
        val id = exerciseQueries.lastInsertedId().executeAsOne()
        exercises += LiveExercise(id, name, key, staged.type)
        tally.exercisesCreated++
        if (taken) tally.exercisesRenamed++
        return id
    }

    private data class LiveCategory(val id: Long, val name: String, val builtinKey: String?)

    private data class LiveExercise(val id: Long, val name: String, val builtinKey: String?, val type: Int)
}

/**
 * Sets and their comments (Detail §13.2 *Add*). Per exercise and date, each imported set pairs with at most one live
 * set of equal values; a paired set is a duplicate and is skipped. Added sets follow the day's live sets, in the
 * file's order.
 */
private class SetMerge(database: LiftMatrixDb, private val tally: Tally, private val progress: Progress) {
    private val log = database.trainingLogQueries
    private val comments = database.commentQueries

    /** Per live exercise and date, the live sets (as they were before the merge) not yet paired. */
    private val unpaired = HashMap<Pair<Long, String>, MutableList<LiveSet>>()
    private val touched = linkedSetOf<Long>()

    /** Adds the sets; returns the live exercises that got any. */
    fun add(source: MergeSource, exerciseIds: Map<Long, Long>): Set<Long> {
        source.forEachSet { set ->
            add(set, exerciseIds.getValue(set.exerciseId), source.setComments[set.id])
            progress.step()
        }
        return touched
    }

    private fun add(set: StagedSet, exerciseId: Long, comment: StagedComment?) {
        if (set.isEmpty) {
            tally.emptySetsSkipped++
        } else {
            val day = unpaired.getOrPut(exerciseId to set.date) { liveDay(exerciseId, set.date) }
            val key = SetKey.of(set.weight, set.reps, set.unit, set.distance, set.duration, set.pending)
            val match = day.indexOfFirst { it.key == key }
            if (match >= 0) paired(day.removeAt(match).id, comment) else insert(set, exerciseId, comment)
        }
    }

    private fun liveDay(exerciseId: Long, date: String): MutableList<LiveSet> =
        log.selectExerciseDay(exerciseId, date).executeAsList().map { row ->
            LiveSet(
                row._id,
                SetKey.of(
                    row.metric_weight, row.reps, row.unit, row.distance, row.duration_seconds, row.is_pending_update,
                ),
            )
        }.toMutableList()

    /** A duplicate: its comment goes onto the live set only when that set has none. */
    private fun paired(liveId: Long, comment: StagedComment?) {
        tally.duplicateSetsSkipped++
        if (comment != null && comments.selectForOwner(CommentOwnerType.SET, liveId).executeAsList().isEmpty()) {
            comments.insert(comment.date, CommentOwnerType.SET, liveId, comment.text)
        }
    }

    private fun insert(set: StagedSet, exerciseId: Long, comment: StagedComment?) {
        log.insert(
            exercise_id = exerciseId,
            date = set.date,
            metric_weight = set.weight,
            reps = set.reps,
            unit = set.unit,
            distance = set.distance,
            duration_seconds = set.duration,
            routine_section_exercise_set_id = null,
            timer_auto_start = set.timerAutoStart,
            is_personal_record = false,
            is_complete = set.complete,
            is_pending_update = set.pending,
        )
        val id = log.lastInsertedId().executeAsOne()
        if (comment != null) comments.insert(comment.date, CommentOwnerType.SET, id, comment.text)
        touched += exerciseId
        tally.setsAdded++
    }

    private data class LiveSet(val id: Long, val key: SetKey)

    /** What makes two sets equal: weight and distance to 2 decimals, reps, distance unit, duration, pending flag. */
    private data class SetKey(
        val weight: Long,
        val reps: Int,
        val unit: Int,
        val distance: Long,
        val duration: Long,
        val pending: Boolean,
    ) {
        companion object {
            @Suppress("LongParameterList") // One parameter per compared value.
            fun of(weight: Double, reps: Int, unit: Int, distance: Double, duration: Long, pending: Boolean) =
                SetKey(Units.hundredths(weight), reps, unit, Units.hundredths(distance), duration, pending)
        }
    }
}
