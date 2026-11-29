package app.ironindex.android.ui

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
import app.ironindex.android.R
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
            composable(TopLevelDestination.TODAY.route) {
                PlaceholderScreen(R.string.nav_today, reselections = todayReselections)
            }
            composable(TopLevelDestination.CALENDAR.route) { PlaceholderScreen(R.string.nav_calendar) }
            composable(TopLevelDestination.SETTINGS.route) { PlaceholderScreen(R.string.nav_settings) }
        }
    }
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

/** Empty top-level screen until its user story builds it (Home: US1, Calendar: US4, Settings: US5). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlaceholderScreen(@StringRes title: Int, @Suppress("UNUSED_PARAMETER") reselections: Int = 0) {
    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text(stringResource(title)) })
        Box(Modifier.fillMaxSize())
    }
}
