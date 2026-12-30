package app.liftmatrix.android.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import app.liftmatrix.android.R
import app.liftmatrix.android.ReleaseFeatures

/**
 * A top-level destination in the navigation bar (Detail §4.1, FR-010a). Release 1 has Today, Calendar and Settings;
 * Progress and Body are inserted before Settings when their updates ship, and are hidden until then.
 */
enum class TopLevelDestination(
    val route: String,
    @StringRes val label: Int,
    @DrawableRes val icon: Int,
    @DrawableRes val selectedIcon: Int,
    val released: Boolean,
) {
    TODAY("today", R.string.nav_today, R.drawable.ic_fitness_center, R.drawable.ic_fitness_center_filled, true),
    CALENDAR(
        "calendar", R.string.nav_calendar, R.drawable.ic_calendar_month, R.drawable.ic_calendar_month_filled, true,
    ),
    PROGRESS(
        "progress", R.string.nav_progress, R.drawable.ic_fitness_center, R.drawable.ic_fitness_center_filled,
        ReleaseFeatures.PROGRESS,
    ),
    BODY(
        "body", R.string.nav_body, R.drawable.ic_fitness_center, R.drawable.ic_fitness_center_filled,
        ReleaseFeatures.BODY,
    ),
    SETTINGS("settings", R.string.nav_settings, R.drawable.ic_settings, R.drawable.ic_settings_filled, true),
    ;

    companion object {
        /** In bar order; unreleased destinations are left out entirely. */
        val visible: List<TopLevelDestination> = entries.filter { it.released }
    }
}
