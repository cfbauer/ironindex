package app.ironindex.android.ui.home

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import app.ironindex.android.R

/**
 * Home's ⋮ actions for the day (Detail §4.1), in menu order. [available] turns each on as its user story ships;
 * an unavailable action is hidden, never shown disabled (spec Assumptions).
 */
enum class DayMenuAction(@StringRes val label: Int, @DrawableRes val icon: Int, val available: Boolean) {
    ADD(R.string.day_menu_add, R.drawable.ic_add, true),

    /** The routine list, to apply a routine to the day (User Story 6, FR-010a). */
    ROUTINES(R.string.day_menu_routines, R.drawable.ic_checklist, true),

    WORKOUT_COMMENT(R.string.day_menu_workout_comment, R.drawable.ic_chat_bubble, true),

    /** The workout time dialog (Detail §4.6, User Story 7). */
    WORKOUT_TIME(R.string.day_menu_workout_time, R.drawable.ic_schedule, true),

    SHARE(R.string.day_menu_share, R.drawable.ic_share, true),

    /** Copy this workout, Move this workout or Copy previous workout (Detail §7). */
    COPY(R.string.day_menu_copy, R.drawable.ic_content_copy, true),
}
