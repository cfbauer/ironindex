package app.liftmatrix.android.ui.calendar

import app.liftmatrix.core.data.TrainingLogRepository
import app.liftmatrix.core.domain.history.CalendarQueries
import app.liftmatrix.core.domain.history.CopyOptions
import app.liftmatrix.core.domain.history.CopyWorkout
import app.liftmatrix.core.domain.history.MoveOffer
import app.liftmatrix.core.domain.history.MoveOptions
import app.liftmatrix.core.domain.history.MoveWorkout
import app.liftmatrix.core.prefs.PrefKeys
import app.liftmatrix.core.prefs.PreferenceStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate

/** Copy or move. */
enum class TransferKind { COPY, MOVE }

/** Copy or move sets [from] one date [to] another: what the set selection dialog and confirmation act on. */
data class TransferRequest(val kind: TransferKind, val from: LocalDate, val to: LocalDate)

/** The empty day's *Copy Previous Workout* subtitle: "Tue, Nov 24 · 3 exercises · 15 sets" (counted sets only). */
data class PreviousWorkout(val date: LocalDate, val exercises: Int, val sets: Int)

/**
 * Copy and move between dates for the screens (Detail §7, FR-051): the remembered copy options, what the move
 * confirmation offers, the writes themselves (off the main thread), and the previous workout an empty day can copy.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Suppress("LongParameterList") // Provided by dependency injection.
class WorkoutTransfer(
    private val copyWorkout: CopyWorkout,
    private val moveWorkout: MoveWorkout,
    private val queries: CalendarQueries,
    private val trainingLog: TrainingLogRepository,
    private val preferences: PreferenceStore,
    val days: WorkoutDays,
) {
    /** The copy confirmation's boxes as last confirmed; all off at first (Detail §14). */
    suspend fun copyOptions(): CopyOptions = CopyOptions(
        setComments = preferences.get(PrefKeys.COPY_COMMENTS),
        workoutComment = preferences.get(PrefKeys.COPY_WORKOUT_COMMENTS),
        workoutTime = preferences.get(PrefKeys.COPY_WORKOUT_TIME),
    )

    suspend fun moveOffer(from: LocalDate, setIds: Set<Long>): MoveOffer =
        withContext(Dispatchers.IO) { moveWorkout.offer(from, setIds) }

    /** Copies, and remembers [options] for next time. */
    suspend fun copy(request: TransferRequest, setIds: Set<Long>, options: CopyOptions) {
        preferences.set(PrefKeys.COPY_COMMENTS, options.setComments)
        preferences.set(PrefKeys.COPY_WORKOUT_COMMENTS, options.workoutComment)
        preferences.set(PrefKeys.COPY_WORKOUT_TIME, options.workoutTime)
        withContext(Dispatchers.IO) { copyWorkout.copy(request.from, request.to, setIds, options) }
    }

    suspend fun move(request: TransferRequest, setIds: Set<Long>, options: MoveOptions) {
        withContext(Dispatchers.IO) { moveWorkout.move(request.from, request.to, setIds, options) }
    }

    /** Whether [date] has any sets at all, planned ones included: something to copy or move. */
    suspend fun hasSets(date: LocalDate): Boolean =
        withContext(Dispatchers.IO) { trainingLog.observeDay(date).first().isNotEmpty() }

    /** The latest workout before [date], kept current; null when there is none. */
    fun previousWorkout(date: LocalDate): Flow<PreviousWorkout?> = queries.changes()
        .mapLatest { withContext(Dispatchers.IO) { queries.previousWorkoutDate(date) } }
        .distinctUntilChanged()
        .flatMapLatest { previous ->
            if (previous == null) {
                flowOf(null)
            } else {
                trainingLog.observeDay(previous).map { sets ->
                    val counted = sets.filter { it.isCounted }
                    PreviousWorkout(previous, counted.map { it.exerciseId }.distinct().size, counted.size)
                }
            }
        }
}
