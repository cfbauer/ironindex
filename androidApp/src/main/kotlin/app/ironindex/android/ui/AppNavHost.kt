package app.ironindex.android.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.navArgument
import app.ironindex.android.R
import app.ironindex.android.ui.exercises.ExerciseListScreen
import app.ironindex.android.ui.exercises.PickerMode
import app.ironindex.android.ui.home.HomeScreen
import app.ironindex.android.ui.home.ReplacementRequest
import app.ironindex.android.ui.components.ConfirmDialog
import app.ironindex.android.ui.settings.HomeScreenSettingsScreen
import app.ironindex.android.ui.settings.SettingsScreen
import app.ironindex.android.ui.settings.SettingsViewModel
import app.ironindex.android.ui.training.TrainingScreen
import app.ironindex.android.ui.welcome.WelcomeDialog
import app.ironindex.android.ui.welcome.WelcomeViewModel
import app.ironindex.core.prefs.AppTheme
import app.ironindex.core.prefs.PrefKeys
import app.ironindex.core.prefs.PreferenceStore
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import app.ironindex.android.ui.theme.IronTheme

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
        bottomBar = {
            if (topLevel != null) {
                IronNavigationBar(
                    selected = topLevel,
                    onSelect = { destination ->
                        if (destination == topLevel) {
                            if (destination == TopLevelDestination.TODAY) todayReselections++
                        } else {
                            navController.navigate(destination.route) {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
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
                )
            }
            composable(TopLevelDestination.CALENDAR.route) { PlaceholderScreen(R.string.nav_calendar) }
            composable(TopLevelDestination.SETTINGS.route) {
                SettingsScreen(
                    viewModel = koinViewModel<SettingsViewModel>(),
                    onOpenHomeSettings = { navController.navigate(Routes.HOME_SETTINGS) },
                )
            }
            composable(Routes.HOME_SETTINGS) {
                HomeScreenSettingsScreen(
                    viewModel = koinViewModel<SettingsViewModel>(),
                    onBack = navController::popBackStack,
                )
            }
            composable(
                route = Routes.PICKER,
                arguments = listOf(navArgument(Routes.MODE) { defaultValue = PickerMode.ADD.name }),
            ) { entry ->
                val mode = PickerMode.valueOf(entry.arguments?.getString(Routes.MODE) ?: PickerMode.ADD.name)
                ExerciseListScreen(
                    viewModel = koinViewModel(),
                    mode = mode,
                    onBack = navController::popBackStack,
                    onPick = { exerciseId ->
                        when (mode) {
                            // Added from the workout sheet, the new exercise replaces the training screen beneath.
                            PickerMode.ADD -> {
                                val previous = navController.previousBackStackEntry?.destination?.route
                                val fromTraining = previous == Routes.TRAINING
                                navController.navigate(Routes.training(exerciseId)) {
                                    popUpTo(if (fromTraining) Routes.TRAINING else Routes.PICKER) { inclusive = true }
                                }
                            }
                            PickerMode.REPLACE -> {
                                navController.previousBackStackEntry?.savedStateHandle?.set(REPLACE_WITH, exerciseId)
                                navController.popBackStack()
                            }
                        }
                    },
                )
            }
            composable(
                route = Routes.TRAINING,
                arguments = listOf(navArgument(Routes.EXERCISE_ID) { type = NavType.LongType }),
            ) { entry ->
                val exerciseId = entry.arguments?.getLong(Routes.EXERCISE_ID) ?: 0L
                TrainingScreen(
                    viewModel = koinViewModel { parametersOf(exerciseId) },
                    onBack = navController::popBackStack,
                    onSwitchExercise = { id ->
                        navController.navigate(Routes.training(id)) {
                            popUpTo(Routes.TRAINING) { inclusive = true }
                        }
                    },
                    onAddExercise = { navController.navigate(Routes.picker(PickerMode.ADD)) },
                    onGoToDayView = { navController.popBackStack(TopLevelDestination.TODAY.route, inclusive = false) },
                )
            }
        }
    }

    WelcomeGate()
}

/** Routes below the top-level destinations. */
private object Routes {
    const val MODE = "mode"
    const val EXERCISE_ID = "exerciseId"
    const val PICKER = "exercises?$MODE={$MODE}"
    const val TRAINING = "training/{$EXERCISE_ID}"
    const val HOME_SETTINGS = "settings/home"

    fun picker(mode: PickerMode) = "exercises?$MODE=${mode.name}"

    fun training(exerciseId: Long) = "training/$exerciseId"
}

private const val REPLACE_FROM = "replaceFrom"
private const val REPLACE_WITH = "replaceWith"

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
        NavigationBar(
            containerColor = scheme.surfaceContainerLow,
            // Material's default height is the 80 dp token plus the system navigation-bar inset.
            modifier = Modifier.fillMaxWidth(),
        ) {
            TopLevelDestination.visible.forEach { destination ->
                val isSelected = destination == selected
                NavigationBarItem(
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
                        Text(
                            text = stringResource(destination.label),
                            fontWeight = if (isSelected) FontWeight.Bold else null,
                        )
                    },
                    alwaysShowLabel = true,
                    colors = NavigationBarItemDefaults.colors(
                        indicatorColor = iron.navIndicator,
                        selectedIconColor = iron.onVolt,
                        selectedTextColor = scheme.onSurface,
                        unselectedIconColor = scheme.onSurfaceVariant,
                        unselectedTextColor = scheme.onSurfaceVariant,
                    ),
                )
            }
        }
    }
}

/** Empty top-level screen until its user story builds it (Calendar: US4). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlaceholderScreen(@StringRes title: Int) {
    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text(stringResource(title)) })
        Box(Modifier.fillMaxSize())
    }
}
