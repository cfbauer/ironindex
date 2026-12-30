package app.liftmatrix.android.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.ShortNavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.liftmatrix.android.R
import app.liftmatrix.android.ui.exercises.PickerMode
import app.liftmatrix.android.ui.home.HomeScreen
import app.liftmatrix.android.ui.home.ReplacementRequest
import app.liftmatrix.android.ui.home.WorkoutTimeActions
import app.liftmatrix.android.ui.home.WorkoutTimeDialog
import app.liftmatrix.android.ui.training.TrainingTab
import app.liftmatrix.android.ui.components.ConfirmDialog
import app.liftmatrix.android.ui.settings.AboutScreen
import app.liftmatrix.android.ui.settings.DeleteHistoryScreen
import app.liftmatrix.android.ui.settings.DeleteHistoryViewModel
import app.liftmatrix.android.ui.settings.HomeScreenSettingsScreen
import app.liftmatrix.android.ui.settings.RecalculateRecordsScreen
import app.liftmatrix.android.ui.settings.RecalculateRecordsViewModel
import app.liftmatrix.android.ui.settings.SettingsScreen
import app.liftmatrix.android.ui.settings.SettingsViewModel
import app.liftmatrix.android.ui.welcome.WelcomeDialog
import app.liftmatrix.android.ui.welcome.WelcomeViewModel
import app.liftmatrix.core.prefs.AppTheme
import app.liftmatrix.core.prefs.PrefKeys
import app.liftmatrix.core.prefs.PreferenceStore
import kotlinx.datetime.LocalDate
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import app.liftmatrix.android.ui.theme.IronTheme
import app.liftmatrix.android.ui.theme.NavLabelSelectedStyle
import app.liftmatrix.android.ui.theme.NavLabelStyle

/**
 * The app's navigation. The navigation bar appears only on top-level destinations and is hidden on detail screens
 * such as the training screen, where the workout bar takes the bottom edge (Detail §4.1). The app has no drawer.
 */
@Composable
fun AppNavHost(navController: NavHostController = rememberNavController()) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val topLevel = TopLevelDestination.visible.firstOrNull { destination ->
        currentDestination?.hierarchy?.any { it.route == destination.route } == true
    }
    // Selecting Today while Home is showing returns Home to today's date (Detail §4.1); Home observes this count.
    var todayReselections by remember { mutableIntStateOf(0) }

    Scaffold(
        // Each screen handles its own system-bar insets (its top app bar takes the status bar), so the outer
        // scaffold only reserves room for the navigation bar.
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        // The Macrobenchmarks find BenchmarkTags as resource names with UI Automator (T181).
        modifier = Modifier.semantics { testTagsAsResourceId = true },
        bottomBar = {
            if (topLevel != null) {
                IronNavigationBar(
                    selected = topLevel,
                    onSelect = { destination ->
                        if (destination == topLevel) {
                            if (destination == TopLevelDestination.TODAY) todayReselections++
                        } else {
                            navController.showTopLevel(destination)
                        }
                    },
                )
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = TopLevelDestination.TODAY.route,
            modifier = Modifier.padding(padding),
        ) {
            composable(TopLevelDestination.TODAY.route) { entry ->
                val handle = entry.savedStateHandle
                val replaceFrom by handle.getStateFlow<Long?>(REPLACE_FROM, null).collectAsStateWithLifecycle()
                val replaceWith by handle.getStateFlow<Long?>(REPLACE_WITH, null).collectAsStateWithLifecycle()
                // Composed before Home so Home's own back handlers (selection mode) take precedence.
                ConfirmExitGate()
                HomeScreen(
                    viewModel = koinViewModel(),
                    todayReselections = todayReselections,
                    onOpenExercise = { navController.navigate(Routes.training(it)) },
                    onAddExercise = { navController.navigate(Routes.picker(PickerMode.ADD)) },
                    onPickReplacement = { from ->
                        handle[REPLACE_FROM] = from
                        navController.navigate(Routes.picker(PickerMode.REPLACE))
                    },
                    replacement = replaceFrom?.let { from -> replaceWith?.let { to -> ReplacementRequest(from, to) } },
                    onReplacementHandled = {
                        handle[REPLACE_FROM] = null
                        handle[REPLACE_WITH] = null
                    },
                    onOpenCalendarMode = { mode, date -> navController.navigate(CalendarRoutes.pick(mode, date)) },
                    onOpenRoutines = { navController.navigate(RoutineRoutes.LIST) },
                )
            }
            calendarDestinations(navController)
            composable(TopLevelDestination.SETTINGS.route) {
                SettingsScreen(
                    viewModel = koinViewModel<SettingsViewModel>(),
                    onOpenHomeSettings = { navController.navigate(Routes.HOME_SETTINGS) },
                    onCalculateRecords = { navController.navigate(Routes.calculateRecords(it)) },
                    onDeleteHistory = { navController.navigate(Routes.DELETE_HISTORY) },
                    onOpenAbout = { navController.navigate(Routes.ABOUT) },
                )
            }
            composable(
                Routes.CALCULATE_RECORDS,
                arguments = listOf(navArgument(Routes.START) { type = NavType.BoolType; defaultValue = false }),
            ) { entry ->
                RecalculateRecordsScreen(
                    viewModel = koinViewModel<RecalculateRecordsViewModel>(),
                    startNow = entry.arguments?.getBoolean(Routes.START) == true,
                    onBack = navController::popBackStack,
                )
            }
            composable(Routes.DELETE_HISTORY) {
                DeleteHistoryScreen(
                    viewModel = koinViewModel<DeleteHistoryViewModel>(),
                    onBack = navController::popBackStack,
                    onCalculateRecords = {
                        navController.navigate(Routes.calculateRecords(startNow = true)) {
                            popUpTo(Routes.DELETE_HISTORY) { inclusive = true }
                        }
                    },
                )
            }
            composable(Routes.ABOUT) {
                AboutScreen(onBack = navController::popBackStack)
            }
            composable(Routes.HOME_SETTINGS) {
                HomeScreenSettingsScreen(
                    viewModel = koinViewModel<SettingsViewModel>(),
                    onBack = navController::popBackStack,
                )
            }
            exerciseDestinations(navController)
            routineDestinations(navController)
        }
    }

    WelcomeGate()
    NotificationTaps(navController)
}

/**
 * Acts on a timer notification's tap (Detail §4.5, §4.6): the rest timer's opens the exercise's training screen over
 * whatever is showing; the workout timer's opens the workout time dialog for the running timer's date, or for the
 * current date when the timer has stopped since.
 */
@Composable
private fun NotificationTaps(navController: NavHostController) {
    val launches = koinInject<LaunchRequests>()
    val actions = koinInject<WorkoutTimeActions>()
    val currentDay = koinInject<CurrentDay>()
    val request by launches.request.collectAsStateWithLifecycle()
    var workoutTimeDate by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(request) {
        when (val tap = request ?: return@LaunchedEffect) {
            is LaunchRequest.OpenExercise -> navController.openExercise(tap.exerciseId)
            LaunchRequest.OpenWorkoutTime ->
                workoutTimeDate = (actions.runningDate() ?: currentDay.date.value).toString()
        }
        launches.handled()
    }
    workoutTimeDate?.let { date ->
        WorkoutTimeDialog(date = LocalDate.parse(date), onDismiss = { workoutTimeDate = null })
    }
}

/** The training screen for [exerciseId], replacing another exercise's on top; nothing when it is already showing. */
private fun NavHostController.openExercise(exerciseId: Long) {
    val top = currentBackStackEntry
    val onTraining = top?.destination?.route == Routes.TRAINING
    if (onTraining && top?.arguments?.getLong(Routes.EXERCISE_ID) == exerciseId) return
    navigate(Routes.training(exerciseId, TrainingTab.TRACK)) {
        if (onTraining) popUpTo(Routes.TRAINING) { inclusive = true }
    }
}

/** With Confirm Exit on, Back on Home asks before leaving the app (Detail §14.1). */
@Composable
private fun ConfirmExitGate() {
    val preferences = koinInject<PreferenceStore>()
    val confirmExit by preferences.observe(PrefKeys.HOME_SCREEN_CONFIRM_EXIT)
        .collectAsStateWithLifecycle(initialValue = false)
    var asking by rememberSaveable { mutableStateOf(false) }
    val activity = LocalActivity.current
    BackHandler(enabled = confirmExit) { asking = true }
    if (asking) {
        ConfirmDialog(
            title = stringResource(R.string.exit_title),
            message = null,
            confirmLabel = stringResource(R.string.exit_confirm),
            onConfirm = {
                asking = false
                activity?.finish()
            },
            onDismiss = { asking = false },
        )
    }
}

/** Shows the first-launch welcome dialog until it is confirmed (Detail §14, FR-101). */
@Composable
private fun WelcomeGate() {
    val preferences = koinInject<PreferenceStore>()
    val show by preferences.observe(PrefKeys.TRAINING_LOG_INITIAL_LOAD)
        .collectAsStateWithLifecycle(initialValue = false)
    if (!show) return
    val viewModel = koinViewModel<WelcomeViewModel>()
    val theme by preferences.observe(PrefKeys.APP_THEME).collectAsStateWithLifecycle(initialValue = AppTheme.LIGHT.name)
    WelcomeDialog(
        currentTheme = AppTheme.valueOf(theme),
        onThemeChange = viewModel::chooseTheme,
        onConfirm = viewModel::confirm,
    )
}

@Composable
private fun IronNavigationBar(selected: TopLevelDestination, onSelect: (TopLevelDestination) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val iron = IronTheme.colors
    Column {
        // Level 0 with a 1 dp outlineVariant top edge (tokens.md, Elevation).
        HorizontalDivider(thickness = IronTheme.spacing.grid / 4, color = scheme.outlineVariant)
        // Material 3 Expressive's short bar: 64 dp plus the system navigation-bar inset (Detail §4.1, tokens.md). It
        // fills the width by itself; a fillMaxWidth modifier would become a minimum width that every item is then
        // measured at, leaving only the first one on screen.
        ShortNavigationBar(containerColor = scheme.surfaceContainerLow) {
            TopLevelDestination.visible.forEach { destination ->
                val isSelected = destination == selected
                ShortNavigationBarItem(
                    selected = isSelected,
                    onClick = { onSelect(destination) },
                    icon = {
                        Icon(
                            painter = painterResource(if (isSelected) destination.selectedIcon else destination.icon),
                            contentDescription = null,
                        )
                    },
                    // Every destination has a visible label (Detail §4.1); it also names the item for TalkBack.
                    label = {
                        // 12 sp with no tracking: 700 for the current destination, 500 for the others (Home design).
                        Text(
                            text = stringResource(destination.label),
                            style = if (isSelected) NavLabelSelectedStyle else NavLabelStyle,
                        )
                    },
                    colors = ShortNavigationBarItemDefaults.colors(
                        selectedIndicatorColor = iron.navIndicator,
                        selectedIconColor = iron.onVolt,
                        selectedTextColorTopIconPosition = scheme.onSurface,
                        unselectedIconColor = scheme.onSurfaceVariant,
                        unselectedTextColor = scheme.onSurfaceVariant,
                    ),
                )
            }
        }
    }
}

