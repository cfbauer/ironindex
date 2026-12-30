package app.liftmatrix.core.domain.records

import app.liftmatrix.core.data.toModel
import app.liftmatrix.core.db.Transactions
import app.liftmatrix.core.model.ExerciseType
import app.liftmatrix.core.model.LoggedSet
import app.liftmatrix.db.LiftMatrixDb

/**
 * Recalculates personal-record flags from scratch (Detail §12): after deletes, moves, restores and exercise type
 * changes, and from Settings › Calculate Personal Records. Only flags that change are written.
 */
class Recompute(
    private val database: LiftMatrixDb,
    private val transactions: Transactions,
) {
    /** One exercise, in one transaction (or the caller's). */
    fun exercise(exerciseId: Long) {
        transactions.write {
            val row = database.exerciseQueries.selectById(exerciseId).executeAsOneOrNull() ?: return@write
            val sets = database.trainingLogQueries.selectExerciseHistory(exerciseId).executeAsList()
                .map { it.toModel() }
            val records = flags(sets, ExerciseType.fromId(row.exercise_type_id))
            sets.filter { (it.id in records) != it.isPersonalRecord }.forEach { set ->
                database.trainingLogQueries.updatePersonalRecord(!set.isPersonalRecord, set.id)
            }
        }
    }

    /**
     * Every exercise, each in its own transaction so a long run never holds the database; [onProgress] gets the number
     * done and the total after each one. Runs whatever `track_personal_records` says: the user asked for it.
     */
    fun all(onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }) {
        val ids = database.exerciseQueries.selectAll().executeAsList().map { it._id }
        ids.forEachIndexed { index, id ->
            exercise(id)
            onProgress(index + 1, ids.size)
        }
    }

    companion object {
        /**
         * The ids of [sets] that are records under [type]. Weight and reps: sort by reps ascending, weight descending,
         * date, id; keep the first row per rep count; then walk reps descending keeping only strictly heavier sets.
         * Single-field types: the highest value, the earliest among ties.
         */
        fun flags(sets: List<LoggedSet>, type: ExerciseType): Set<Long> {
            val eligible = sets.filter { PersonalRecords.isEligible(it, type) }
            if (eligible.isEmpty()) return emptySet()
            return if (type == ExerciseType.WEIGHT_AND_REPS) weightAndReps(eligible) else singleField(eligible, type)
        }

        private fun weightAndReps(sets: List<LoggedSet>): Set<Long> {
            val bestPerReps = sets
                .sortedWith(compareBy<LoggedSet> { it.values.reps }.thenByDescending { PersonalRecords.weightKey(it) }
                    .then(EARLIEST_FIRST))
                .distinctBy { it.values.reps }
            var heaviest = Long.MIN_VALUE
            return bestPerReps.asReversed().filter { set ->
                val weight = PersonalRecords.weightKey(set)
                (weight > heaviest).also { if (it) heaviest = weight }
            }.map { it.id }.toSet()
        }

        private fun singleField(sets: List<LoggedSet>, type: ExerciseType): Set<Long> {
            val best = sets.sortedWith(
                compareByDescending<LoggedSet> { PersonalRecords.singleFieldKey(it, type) }.then(EARLIEST_FIRST),
            ).first()
            return setOf(best.id)
        }

        private val EARLIEST_FIRST: Comparator<LoggedSet> = compareBy<LoggedSet> { it.date }.thenBy { it.id }
    }
}
