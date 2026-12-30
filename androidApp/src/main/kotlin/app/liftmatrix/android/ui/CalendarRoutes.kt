package app.liftmatrix.android.ui

import android.widget.Toast
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import app.liftmatrix.android.ui.calendar.CalendarActions
import app.liftmatrix.android.ui.calendar.CalendarMode
import app.liftmatrix.android.ui.calendar.CalendarPickActions
import app.liftmatrix.android.ui.calendar.CalendarPickScreen
import app.liftmatrix.android.ui.calendar.CalendarPickViewModel
import app.liftmatrix.android.ui.calendar.CalendarScreen
import app.liftmatrix.android.ui.calendar.CalendarViewModel
import app.liftmatrix.android.ui.calendar.WorkoutDetailActions
import app.liftmatrix.android.ui.calendar.WorkoutDetailMode
import app.liftmatrix.android.ui.calendar.WorkoutDetailScreen
import app.liftmatrix.android.ui.calendar.WorkoutDetailViewModel
import app.liftmatrix.android.ui.calendar.transferredMessage
import kotlinx.datetime.LocalDate
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** Workout detail's route: the date it opens on and its buttons (Detail §7.1). */
internal object CalendarRoutes {
    const val DATE = "date"
    const val MODE = "mode"
    const val WORKOUT_DETAIL = "workout/{$DATE}?$MODE={$MODE}"

    /** A calendar in a picking mode for the date Home is showing (Detail §7). */
    const val PICK = "calendar/pick/{$MODE}/{$DATE}"

    /**
     * The date a selection picked, as `yyyy-MM-dd`: workout detail's *Select* hands it to the picking calendar, which
     * hands it on to the screen that opened it (Add From Workout, User Story 6).
     */
    const val SELECTED_DATE = "selectedDate"

    fun workoutDetail(date: LocalDate, mode: WorkoutDetailMode) = "workout/$date?$MODE=${mode.name}"

    fun pick(mode: CalendarMode, date: LocalDate) = "calendar/pick/${mode.name}/$date"
}

/** Switches to a top-level destination the way the navigation bar does, keeping each tab's state. */
internal fun NavHostController.showTopLevel(destination: TopLevelDestination) {
    navigate(destination.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/** The Calendar tab, the picking calendar and workout detail (Detail §7). *Go to* opens Home on the date. */
internal fun NavGraphBuilder.calendarDestinations(navController: NavHostController) {
    pickingCalendar(navController)
    composable(TopLevelDestination.CALENDAR.route) {
        val viewModel = koinViewModel<CalendarViewModel>()
        CalendarScreen(
            viewModel = viewModel,
            actions = CalendarActions(
                onOpenDay = { navController.navigate(CalendarRoutes.workoutDetail(it, WorkoutDetailMode.GO_TO)) },
                onGoTo = { date ->
                    viewModel.showOnHome(date)
                    navController.showTopLevel(TopLevelDestination.TODAY)
                },
            ),
        )
    }
    composable(
        route = CalendarRoutes.WORKOUT_DETAIL,
        arguments = listOf(navArgument(CalendarRoutes.MODE) { defaultValue = WorkoutDetailMode.VIEW.name }),
    ) { entry ->
        val date = LocalDate.parse(entry.arguments?.getString(CalendarRoutes.DATE).orEmpty())
        val mode = WorkoutDetailMode.valueOf(
            entry.arguments?.getString(CalendarRoutes.MODE) ?: WorkoutDetailMode.VIEW.name,
        )
        val viewModel = koinViewModel<WorkoutDetailViewModel> { parametersOf(date, mode) }
        WorkoutDetailScreen(
            viewModel = viewModel,
            actions = WorkoutDetailActions(
                onClose = { navController.popBackStack() },
                onGoTo = { shown ->
                    viewModel.showOnHome(shown)
                    // Leave the Calendar tab on the calendar, not on this page, for when the user comes back.
                    navController.popBackStack()
                    navController.showTopLevel(TopLevelDestination.TODAY)
                },
                onSelect = { shown ->
                    val opener = navController.previousBackStackEntry?.savedStateHandle
                    opener?.set(CalendarRoutes.SELECTED_DATE, shown.toString())
                    navController.popBackStack()
                },
            ),
        )
    }
}

/** Copy to, copy from, move to and select (Detail §7). A copy or move returns to Home on the date the sets went to. */
private fun NavGraphBuilder.pickingCalendar(navController: NavHostController) {
    composable(CalendarRoutes.PICK) { entry ->
        val mode = CalendarMode.valueOf(entry.arguments?.getString(CalendarRoutes.MODE).orEmpty())
        val date = LocalDate.parse(entry.arguments?.getString(CalendarRoutes.DATE).orEmpty())
        val viewModel = koinViewModel<CalendarPickViewModel> { parametersOf(mode, date) }
        val context = LocalContext.current
        val selected by entry.savedStateHandle.getStateFlow<String?>(CalendarRoutes.SELECTED_DATE, null)
            .collectAsStateWithLifecycle()
        LaunchedEffect(selected) {
            selected?.let { picked ->
                navController.previousBackStackEntry?.savedStateHandle?.set(CalendarRoutes.SELECTED_DATE, picked)
                navController.popBackStack()
            }
        }
        CalendarPickScreen(
            viewModel = viewModel,
            actions = CalendarPickActions(
                onClose = { navController.popBackStack() },
                onTransferred = { request ->
                    val message = transferredMessage(context, request, viewModel.today)
                    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                    viewModel.showOnHome(request.to)
                    navController.popBackStack()
                },
                onOpenDay = { navController.navigate(CalendarRoutes.workoutDetail(it, WorkoutDetailMode.SELECT)) },
            ),
        )
    }
}
