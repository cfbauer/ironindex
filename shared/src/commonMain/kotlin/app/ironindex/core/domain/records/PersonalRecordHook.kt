package app.ironindex.core.domain.records

import app.ironindex.core.model.LoggedSet

/**
 * Keeps personal-record flags current when sets change (Detail §12). Called inside the same transaction as the
 * change, so the flags commit with it. Personal-record detection arrives with User Story 3 (Phase 5); until then the
 * app uses [None].
 */
interface PersonalRecordHook {
    /** [set] was inserted, or its values were updated (including a pending set being logged). */
    fun afterSetSaved(set: LoggedSet)

    /** Sets of these exercises were deleted, replaced, moved or reordered: recompute their flags. */
    fun afterExercisesChanged(exerciseIds: Set<Long>)

    /** No personal-record tracking yet. */
    object None : PersonalRecordHook {
        override fun afterSetSaved(set: LoggedSet) = Unit
        override fun afterExercisesChanged(exerciseIds: Set<Long>) = Unit
    }
}
