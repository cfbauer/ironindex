package app.liftmatrix.core.domain.logging

import app.liftmatrix.core.model.LoggedSet

/**
 * The Next Exercise prompt (Detail §4.2, FR-015). With `mark_sets_complete` on, an exercise is done once every one of
 * its sets is complete; with only `auto_select_next_set` on, once none is pending. The prompt offers the day's next
 * unfinished exercise after the current one, wrapping to the first.
 */
object NextExercise {
    fun isDone(exerciseSets: List<LoggedSet>, markSetsComplete: Boolean): Boolean {
        val real = exerciseSets.filterNot { it.isPlaceholder && !it.isPending }
        val finished = if (markSetsComplete) {
            real.all { it.isComplete && !it.isPending }
        } else {
            real.none { it.isPending }
        }
        return real.isNotEmpty() && finished
    }

    /** The exercise to offer, in day order after [currentExerciseId] and wrapping, or null if all the rest are done. */
    fun next(daySets: List<LoggedSet>, currentExerciseId: Long, markSetsComplete: Boolean): Long? {
        val order = daySets.sortedBy { it.id }.map { it.exerciseId }.distinct()
        val current = order.indexOf(currentExerciseId)
        val rotated = if (current < 0) order else order.drop(current + 1) + order.take(current)
        val byExercise = daySets.groupBy { it.exerciseId }
        return rotated.firstOrNull { !isDone(byExercise[it].orEmpty(), markSetsComplete) }
    }
}
