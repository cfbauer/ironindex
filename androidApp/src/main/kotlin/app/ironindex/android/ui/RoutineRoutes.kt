package app.ironindex.android.ui

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import app.ironindex.android.ui.calendar.CalendarMode
import app.ironindex.android.ui.exercises.PickerMode
import app.ironindex.android.ui.routines.RoutineActions
import app.ironindex.android.ui.routines.RoutineEditActions
import app.ironindex.android.ui.routines.RoutineEditMode
import app.ironindex.android.ui.routines.RoutineEditViewModel
import app.ironindex.android.ui.routines.RoutineListActions
import app.ironindex.android.ui.routines.RoutineListScreen
import app.ironindex.android.ui.routines.RoutineScreen
import app.ironindex.android.ui.training.TrainingTab
import kotlinx.datetime.LocalDate
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** The routine list, a routine's view mode and its edit mode (Detail §6). */
internal object RoutineRoutes {
    const val ID = "id"
    const val LIST = "routines"
    const val VIEW = "routine/{$ID}"
    const val EDIT = "routine/edit?$ID={$ID}"

    fun view(id: Long) = "routine/$id"

    /** Edit mode for routine [id], or for a new routine when null. */
    fun edit(id: Long?) = "routine/edit?$ID=${id ?: Routes.NONE}"
}

/**
 * The routine screens. Edit mode picks exercises from the exercise list ([PickerMode.ROUTINE]) and workouts from the
 * calendar's select mode; both hand their answer back to edit mode. Home's ⋮ menu › Routines is the only way in
 * (FR-010a).
 */
internal fun NavGraphBuilder.routineDestinations(navController: NavHostController) {
    composable(RoutineRoutes.LIST) {
        RoutineListScreen(
            viewModel = koinViewModel(),
            actions = RoutineListActions(
                onBack = navController::popBackStack,
                onOpen = { navController.navigate(RoutineRoutes.view(it)) },
                onEdit = { navController.navigate(RoutineRoutes.edit(it)) },
                onNew = { navController.navigate(RoutineRoutes.edit(null)) },
            ),
        )
    }
    val idArgument = navArgument(RoutineRoutes.ID) { type = NavType.LongType }
    composable(RoutineRoutes.VIEW, arguments = listOf(idArgument)) { entry ->
        val id = entry.arguments?.getLong(RoutineRoutes.ID) ?: Routes.NONE
        RoutineScreen(
            viewModel = koinViewModel { parametersOf(id) },
            actions = RoutineActions(
                onBack = navController::popBackStack,
                onEdit = { navController.navigate(RoutineRoutes.edit(id)) },
                // Logging starts: the routine screens give way, so Back from the exercise returns to Home.
                onOpenExercise = {
                    navController.navigate(Routes.training(it)) {
                        popUpTo(TopLevelDestination.TODAY.route) { inclusive = false }
                    }
                },
                onHistory = { navController.navigate(Routes.training(it, TrainingTab.HISTORY)) },
            ),
        )
    }
    routineEdit(navController)
}

/** Edit mode, with the exercise picker's and the calendar's answers handed back to it. */
private fun NavGraphBuilder.routineEdit(navController: NavHostController) {
    composable(
        RoutineRoutes.EDIT,
        arguments = listOf(
            navArgument(RoutineRoutes.ID) {
                type = NavType.LongType
                defaultValue = Routes.NONE
            },
        ),
    ) { entry ->
        val id = entry.arguments?.getLong(RoutineRoutes.ID)?.takeIf { it != Routes.NONE }
        val viewModel = koinViewModel<RoutineEditViewModel> { parametersOf(id) }
        val currentDay = koinInject<CurrentDay>()
        val handle = entry.savedStateHandle
        val pickedExercise by handle.getStateFlow<Long?>(ROUTINE_EXERCISE, null).collectAsStateWithLifecycle()
        val pickedDate by handle.getStateFlow<String?>(CalendarRoutes.SELECTED_DATE, null).collectAsStateWithLifecycle()
        LaunchedEffect(pickedExercise) {
            pickedExercise?.let {
                viewModel.exercisePicked(it)
                handle[ROUTINE_EXERCISE] = null
            }
        }
        LaunchedEffect(pickedDate) {
            pickedDate?.let {
                viewModel.workoutPicked(LocalDate.parse(it))
                handle[CalendarRoutes.SELECTED_DATE] = null
            }
        }
        RoutineEditMode(
            viewModel = viewModel,
            actions = RoutineEditActions(
                onClose = navController::popBackStack,
                onSaved = navController::popBackStack,
                onDeleted = { navController.popBackStack(RoutineRoutes.LIST, inclusive = false) },
                onPickExercise = { navController.navigate(Routes.picker(PickerMode.ROUTINE)) },
                onPickWorkout = {
                    navController.navigate(CalendarRoutes.pick(CalendarMode.SELECT, currentDay.date.value))
                },
            ),
        )
    }
}
