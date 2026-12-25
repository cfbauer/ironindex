package app.liftmatrix.core.domain.records

import app.liftmatrix.core.model.LoggedSet

/**
 * Keeps personal-record flags current when sets change (Detail §12). Called inside the same transaction as the
 * change, so the flags commit with it. The app's implementation is [PersonalRecordTracker].
 */
interface PersonalRecordHook {
    /** [set] was inserted, or its values were updated (including a pending set being logged). */
    fun afterSetSaved(set: LoggedSet)

    /** Sets of these exercises were deleted, replaced, moved or reordered: recompute their flags. */
    fun afterExercisesChanged(exerciseIds: Set<Long>)
}
