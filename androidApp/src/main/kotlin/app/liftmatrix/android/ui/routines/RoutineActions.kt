package app.liftmatrix.android.ui.routines

/** What the routine list leads to. */
data class RoutineListActions(
    val onBack: () -> Unit,
    val onOpen: (id: Long) -> Unit,
    val onEdit: (id: Long) -> Unit,
    val onNew: () -> Unit,
)


/** What view mode leads to. */
data class RoutineActions(
    val onBack: () -> Unit,
    val onEdit: () -> Unit,
    /** A routine with no days' *Add day*: edit mode, asking for the first day's name. */
    val onAddDay: () -> Unit,
    /** Logging starts: the training screen on [exerciseId] for the date being logged, after applying or a tap. */
    val onOpenExercise: (exerciseId: Long) -> Unit,
    val onHistory: (exerciseId: Long) -> Unit,
)


/** What edit mode leads to. [onClose] leaves without saving; [onDeleted] leaves a routine that no longer exists. */
data class RoutineEditActions(
    val onClose: () -> Unit,
    val onSaved: () -> Unit,
    val onDeleted: () -> Unit,
    val onPickExercise: () -> Unit,
    val onPickWorkout: () -> Unit,
)

