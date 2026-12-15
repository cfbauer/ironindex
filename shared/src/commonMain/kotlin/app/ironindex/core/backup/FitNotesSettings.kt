package app.ironindex.core.backup

import app.ironindex.core.prefs.AppTheme
import app.ironindex.core.prefs.CategorySortOrder
import app.ironindex.core.prefs.PrefKey
import app.ironindex.core.prefs.PrefKeys
import app.ironindex.core.prefs.UnitSystem

/**
 * Maps FitNotes' `settings` row to IronIndex preference keys (contracts/fitnotes-import.md "Settings mapping",
 * encodings confirmed against real exports on 2026-12-09).
 *
 * A value that is missing, NULL or outside the IronIndex key's choices is left out, so that key resets to its default
 * on *Replace all data*, as for an IronIndex backup. FitNotes-only columns are ignored.
 */
internal object FitNotesSettings {
    /**
     * [row]: FitNotes column name (lower case) → the value SQLite stored (Long, Double, String or null). Returns
     * IronIndex key name → value in the key's type, as `PreferenceStore.restore` takes it.
     */
    fun map(row: Map<String, Any?>): Map<String, Any?> {
        val mapped = mutableMapOf<String, Any?>()
        fun put(key: PrefKey<*>, value: Any?) {
            if (value != null) mapped[key.name] = value
        }

        put(PrefKeys.UNIT_SYSTEM, choice(row["metric"], UNIT_SYSTEMS))
        put(PrefKeys.FIRST_DAY_OF_WEEK, choice(row["first_day_of_week"], CALENDAR_TO_ISO_DAY))
        put(PrefKeys.APP_THEME, choice(row["app_theme_id"], THEMES))
        put(PrefKeys.CATEGORY_SORT_ORDER, choice(row["category_sort_order"], CATEGORY_SORT_ORDERS))
        put(PrefKeys.WEIGHT_INCREMENT, number(row["weight_increment"])?.takeIf { it in PrefKeys.WEIGHT_INCREMENTS })
        put(PrefKeys.REST_TIMER_SECONDS, integer(row["rest_timer_seconds"])?.takeIf { it in REST_TIMER_SECONDS })
        put(PrefKeys.REST_TIMER_VOLUME, number(row["rest_timer_volume"])?.takeIf { it in 0.0..1.0 }?.toFloat())
        put(
            PrefKeys.ESTIMATED_1RM_MAX_REPS_TO_INCLUDE,
            integer(row["estimated_1rm_max_reps_to_include"])?.takeIf { it in 0L..Int.MAX_VALUE.toLong() }?.toInt(),
        )
        put(
            PrefKeys.EXERCISE_LIST_SHOW_DETAILS_TYPE,
            integer(row["exercise_list_detail_type_id"])?.takeIf { it in EXERCISE_LIST_DETAILS }?.toInt(),
        )
        RENAMED_FLAGS.forEach { (column, key) -> put(key, flag(row[column])) }
        SAME_NAME_FLAGS.forEach { key -> put(key, flag(row[key.name])) }
        return mapped
    }

    private fun integer(value: Any?): Long? = value as? Long

    private fun number(value: Any?): Double? = (value as? Long)?.toDouble() ?: value as? Double

    private fun flag(value: Any?): Boolean? = when (value) {
        0L -> false
        1L -> true
        else -> null
    }

    private fun <T> choice(value: Any?, choices: Map<Long, T>): T? = integer(value)?.let(choices::get)

    private val UNIT_SYSTEMS = mapOf(1L to UnitSystem.METRIC.name, 0L to UnitSystem.IMPERIAL.name)
    private val THEMES = mapOf(0L to AppTheme.LIGHT.name, 1L to AppTheme.DARK.name)
    private val CATEGORY_SORT_ORDERS =
        mapOf(0L to CategorySortOrder.MANUAL.name, 1L to CategorySortOrder.ALPHABETICAL.name)

    /** `java.util.Calendar` day numbers (Sunday 1) → ISO day numbers (Monday 1), for the days IronIndex offers. */
    private val CALENDAR_TO_ISO_DAY: Map<Long, Int> = mapOf(2L to 1, 7L to 6, 1L to 7)

    private val REST_TIMER_SECONDS = 1L..3600L

    /** 0 none, 1 workout count, 2 last used, 3 both (Detail §5). */
    private val EXERCISE_LIST_DETAILS = 0L..3L

    private val RENAMED_FLAGS: List<Pair<String, PrefKey.Bool>> = listOf(
        "measurement_show_in_workout_log" to PrefKeys.MEASUREMENT_TRACKER_SHOW_IN_WORKOUT_LOG,
        "workout_timer_auto_start_enabled" to PrefKeys.WORKOUT_TIME_AUTO_START_ENABLED,
        "workout_timer_auto_stop_enabled" to PrefKeys.WORKOUT_TIME_AUTO_STOP_ENABLED,
    )

    private val SAME_NAME_FLAGS: List<PrefKey.Bool> = listOf(
        PrefKeys.TRACK_PERSONAL_RECORDS,
        PrefKeys.MARK_SETS_COMPLETE,
        PrefKeys.AUTO_SELECT_NEXT_SET,
        PrefKeys.KEEP_SCREEN_ON,
        PrefKeys.REST_TIMER_VIBRATE,
        PrefKeys.REST_TIMER_SOUND,
        PrefKeys.REST_TIMER_AUTO_START,
        PrefKeys.GRAPH_SHOW_POINTS,
        PrefKeys.GRAPH_SHOW_TREND_LINE,
        PrefKeys.GRAPH_START_AT_ZERO,
        PrefKeys.ESTIMATED_1RM_MAX_APPLY_TO_GRAPH,
        PrefKeys.CALENDAR_DETAIL_VISIBLE,
        PrefKeys.CALENDAR_CATEGORY_DOTS_VISIBLE,
        PrefKeys.CALENDAR_NAVIGATION_BAR_VISIBLE,
        PrefKeys.CALENDAR_HISTORY_CATEGORY_DOTS_VISIBLE,
        PrefKeys.CALENDAR_HISTORY_CATEGORY_NAMES_VISIBLE,
        PrefKeys.CALENDAR_HISTORY_SETS_VISIBLE,
        PrefKeys.CATEGORY_SHOW_COLOURS,
        PrefKeys.HOME_SCREEN_SKIP_EMPTY_DATES,
    )
}
