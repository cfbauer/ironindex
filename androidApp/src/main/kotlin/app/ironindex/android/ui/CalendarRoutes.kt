package app.ironindex.android.ui

import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import app.ironindex.android.ui.calendar.CalendarActions
import app.ironindex.android.ui.calendar.CalendarScreen
import app.ironindex.android.ui.calendar.CalendarViewModel
import app.ironindex.android.ui.calendar.WorkoutDetailActions
import app.ironindex.android.ui.calendar.WorkoutDetailMode
import app.ironindex.android.ui.calendar.WorkoutDetailScreen
import app.ironindex.android.ui.calendar.WorkoutDetailViewModel
import kotlinx.datetime.LocalDate
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** Workout detail's route: the date it opens on and its buttons (Detail §7.1). */
internal object CalendarRoutes {
    const val DATE = "date"
    const val MODE = "mode"
    const val WORKOUT_DETAIL = "workout/{$DATE}?$MODE={$MODE}"

    /** Workout detail's *Select* hands the date back to the screen that opened it (6c: add from workout). */
    const val SELECTED_DATE = "selectedDate"

    fun workoutDetail(date: LocalDate, mode: WorkoutDetailMode) = "workout/$date?$MODE=${mode.name}"
}

/** Switches to a top-level destination the way the navigation bar does, keeping each tab's state. */
internal fun NavHostController.showTopLevel(destination: TopLevelDestination) {
    navigate(destination.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/** The Calendar tab and workout detail (Detail §7). *Go to* opens Home on the date. */
internal fun NavGraphBuilder.calendarDestinations(navController: NavHostController) {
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
        arguments = listOf(navArgument(CalendarRoutes.MODE) { defaultValue = WorkoutDetailMode.OK.name }),
    ) { entry ->
        val date = LocalDate.parse(entry.arguments?.getString(CalendarRoutes.DATE).orEmpty())
        val mode = WorkoutDetailMode.valueOf(
            entry.arguments?.getString(CalendarRoutes.MODE) ?: WorkoutDetailMode.OK.name,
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
