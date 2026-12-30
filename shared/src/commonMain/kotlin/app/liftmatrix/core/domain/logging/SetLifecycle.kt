package app.liftmatrix.core.domain.logging

import app.liftmatrix.core.data.TrainingLogRepository
import app.liftmatrix.core.db.Transactions
import app.liftmatrix.core.domain.records.PersonalRecordHook
import app.liftmatrix.core.model.ExerciseType
import app.liftmatrix.core.model.SetValues
import kotlinx.datetime.LocalDate

/** How a save landed (Detail §4.2). */
enum class SaveKind { INSERTED, FILLED_PLACEHOLDER, FILLED_PENDING, UPDATED_SELECTED }

sealed interface SaveResult {
    /** Every field the exercise type shows was 0: nothing was written. */
    data object Refused : SaveResult

    /**
     * [timerAutoStart] is the row's `timer_auto_start` before the save. The rest timer starts after a save when the
     * `rest_timer_auto_start` preference is on or this flag is set (a set planned by a routine or a copy).
     */
    data class Saved(val setId: Long, val kind: SaveKind, val timerAutoStart: Boolean) : SaveResult
}

/**
 * The Track tab's set lifecycle (Detail §4.2, FR-011, FR-012, FR-042): prefill, save, update and delete.
 * Every write runs in one transaction with its personal-record update.
 */
class SetLifecycle(
    private val repository: TrainingLogRepository,
    private val transactions: Transactions,
    private val records: PersonalRecordHook,
) {
    /**
     * The values the fields open with, or null for empty fields:
     * 1. the exercise's first pending set on [date] (lowest id), if any;
     * 2. otherwise the newest set on [date], unless it is an all-zero placeholder;
     * 3. otherwise the first real set (not zero, not pending) of the exercise's most recent day that has one.
     * A day with real sets is never prefilled from older history.
     */
    fun prefill(exerciseId: Long, date: LocalDate): SetValues? {
        val day = repository.exerciseDaySets(exerciseId, date)
        val firstPending = day.firstOrNull { it.isPending }
        val newest = day.lastOrNull()
        return when {
            firstPending != null -> firstPending.values
            newest != null && !newest.isPlaceholder -> newest.values
            else -> repository.firstRealSetOfLatestDay(exerciseId)?.values
        }
    }

    /**
     * Saves [values] for [exerciseId] on [date]. With [selectedSetId], updates that set. Otherwise, in order: fills
     * the day's sole all-zero placeholder; fills the first pending set; inserts a new row. Refused, writing nothing,
     * when no field the [type] shows is above 0. An update clears `is_pending_update`, and `timer_auto_start` too
     * unless [markSetsComplete] is on.
     */
    @Suppress("LongParameterList")
    fun save(
        exerciseId: Long,
        type: ExerciseType,
        date: LocalDate,
        values: SetValues,
        selectedSetId: Long? = null,
        markSetsComplete: Boolean = false,
    ): SaveResult {
        if (!values.isValidFor(type)) return SaveResult.Refused
        val stored = values.keepingFieldsOf(type)
        return transactions.write {
            val day = repository.exerciseDaySets(exerciseId, date)
            val sole = day.singleOrNull()
            val target = when {
                selectedSetId != null -> repository.setById(selectedSetId)?.let { it to SaveKind.UPDATED_SELECTED }
                sole != null && sole.isPlaceholder -> sole to SaveKind.FILLED_PLACEHOLDER
                else -> day.firstOrNull { it.isPending }?.let { it to SaveKind.FILLED_PENDING }
            }
            val result = if (target == null) {
                val id = repository.insert(exerciseId, date, stored)
                SaveResult.Saved(id, SaveKind.INSERTED, timerAutoStart = false)
            } else {
                val (set, kind) = target
                repository.updateValues(set.id, stored, clearTimerAutoStart = !markSetsComplete)
                SaveResult.Saved(set.id, kind, timerAutoStart = set.timerAutoStart)
            }
            repository.setById(result.setId)?.let(records::afterSetSaved)
            result
        }
    }

    /**
     * Copy set / Copy sets on the History tab (Detail §5): each set's values become a planned (pending) set of the
     * same exercise on [targetDate], the date being logged, in the given order. Pending sets start the rest timer
     * when logged (`timer_auto_start`), are never PRs and aren't counted until logged (Detail §4.2).
     */
    fun copyAsPending(setIds: List<Long>, targetDate: LocalDate) {
        transactions.write {
            setIds.mapNotNull(repository::setById).forEach { set ->
                repository.insert(
                    exerciseId = set.exerciseId,
                    date = targetDate,
                    values = set.values,
                    isPending = true,
                    timerAutoStart = true,
                )
            }
        }
    }

    /**
     * Deletes a set and its comment. If it was a personal record, the exercise's records are recomputed in the same
     * transaction; any other set's removal leaves every flag as it was (Detail §12). False if it was already gone.
     */
    fun delete(setId: Long): Boolean = transactions.write {
        val deleted = repository.delete(setId)
        if (deleted?.isPersonalRecord == true) records.afterExercisesChanged(setOf(deleted.exerciseId))
        deleted != null
    }
}
