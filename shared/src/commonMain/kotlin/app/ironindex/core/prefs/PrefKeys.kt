package app.ironindex.core.prefs

/**
 * A typed preference key with its defined default (Detail §14).
 *
 * - Every key here is written to the backup file's `settings` row and restored from it (contracts/backup-file.md),
 *   and lives in the preference file Android backup includes. The workout timer's running state is not a preference:
 *   it lives in [WorkoutTimerStore], outside every backup.
 * - A `null` default means "unset"; reading an unset key gives `null` and writing `null` removes it.
 */
sealed class PrefKey<T>(val name: String, val default: T) {
    class Bool(name: String, default: Boolean) : PrefKey<Boolean>(name, default)
    class IntKey(name: String, default: Int) : PrefKey<Int>(name, default)
    class LongKey(name: String, default: Long) : PrefKey<Long>(name, default)
    class FloatKey(name: String, default: Float) : PrefKey<Float>(name, default)
    /** [choices]: the only values the app understands (an enum's names), or null for free text. */
    class Text(name: String, default: String, val choices: Set<String>? = null) : PrefKey<String>(name, default)
    class OptionalInt(name: String) : PrefKey<Int?>(name, null)
    class OptionalLong(name: String) : PrefKey<Long?>(name, null)
    class OptionalDouble(name: String) : PrefKey<Double?>(name, null)
    class OptionalText(name: String) : PrefKey<String?>(name, null)

    override fun toString(): String = name
}

/** `app_theme`. Light is the default; changing it restarts Home on today (Detail §14.1). */
enum class AppTheme { LIGHT, DARK }

/** `unit_system`, stored as a language-independent value (Detail §2). Switching converts nothing. */
enum class UnitSystem { METRIC, IMPERIAL }

/** `category_sort_order` (Detail §5). */
enum class CategorySortOrder { ALPHABETICAL, MANUAL }

/**
 * Every preference key and its default (Detail §14, §5, §8, §13). This list is the `settings` table's columns in a
 * backup file, so a key added here is backed up and restored automatically.
 */
@Suppress("TooManyFunctions")
object PrefKeys {
    // General
    val APP_THEME = PrefKey.Text("app_theme", AppTheme.LIGHT.name, AppTheme.entries.map { it.name }.toSet())
    val UNIT_SYSTEM = PrefKey.Text("unit_system", UnitSystem.METRIC.name, UnitSystem.entries.map { it.name }.toSet())

    /** ISO day number: 1 Monday, 6 Saturday, 7 Sunday. Unset means [firstDayOfWeekFor] the device locale. */
    val FIRST_DAY_OF_WEEK = PrefKey.OptionalInt("first_day_of_week")

    /** One of [WEIGHT_INCREMENTS]. Unset means [defaultWeightIncrement] for the unit system. */
    val WEIGHT_INCREMENT = PrefKey.OptionalDouble("weight_increment")

    // Logging
    val TRACK_PERSONAL_RECORDS = PrefKey.Bool("track_personal_records", true)
    val MARK_SETS_COMPLETE = PrefKey.Bool("mark_sets_complete", false)
    val AUTO_SELECT_NEXT_SET = PrefKey.Bool("auto_select_next_set", false)
    val KEEP_SCREEN_ON = PrefKey.Bool("keep_screen_on", false)
    val WORKOUT_TIME_AUTO_START_ENABLED = PrefKey.Bool("workout_time_auto_start_enabled", false)
    val WORKOUT_TIME_AUTO_STOP_ENABLED = PrefKey.Bool("workout_time_auto_stop_enabled", false)

    // Rest timer
    val REST_TIMER_AUTO_START = PrefKey.Bool("rest_timer_auto_start", false)
    val REST_TIMER_SECONDS = PrefKey.LongKey("rest_timer_seconds", 180L)
    val REST_TIMER_VIBRATE = PrefKey.Bool("rest_timer_vibrate", false)
    val REST_TIMER_SOUND = PrefKey.Bool("rest_timer_sound", false)
    val REST_TIMER_VOLUME = PrefKey.FloatKey("rest_timer_volume", 0.5f)
    val REST_TIMER_SHOW_HINT = PrefKey.Bool("rest_timer_show_hint", true)

    // Home
    val HOME_SCREEN_SKIP_EMPTY_DATES = PrefKey.Bool("home_screen_skip_empty_dates", false)
    val HOME_SCREEN_CONFIRM_EXIT = PrefKey.Bool("home_screen_confirm_exit", false)

    // Calendar
    val CALENDAR_CATEGORY_DOTS_VISIBLE = PrefKey.Bool("calendar_category_dots_visible", true)
    val CALENDAR_DETAIL_VISIBLE = PrefKey.Bool("calendar_detail_visible", false)
    val CALENDAR_NAVIGATION_BAR_VISIBLE = PrefKey.Bool("calendar_navigation_bar_visible", true)
    val CALENDAR_CATEGORY_FILTER_MATCH_ALL = PrefKey.Bool("calendar_category_filter_match_all", false)
    val CALENDAR_HISTORY_CATEGORY_DOTS_VISIBLE = PrefKey.Bool("calendar_history_category_dots_visible", true)
    val CALENDAR_HISTORY_CATEGORY_NAMES_VISIBLE = PrefKey.Bool("calendar_history_category_names_visible", true)
    val CALENDAR_HISTORY_SETS_VISIBLE = PrefKey.Bool("calendar_history_sets_visible", true)

    // Copy
    val COPY_COMMENTS = PrefKey.Bool("copy_comments", false)
    val COPY_WORKOUT_COMMENTS = PrefKey.Bool("copy_workout_comments", false)
    val COPY_WORKOUT_TIME = PrefKey.Bool("copy_workout_time", false)

    // Exercises and categories
    val EXERCISE_LIST_SHOW_DETAILS_TYPE = PrefKey.IntKey("exercise_list_show_details_type", 0)
    val CATEGORY_SORT_ORDER = PrefKey.Text(
        "category_sort_order",
        CategorySortOrder.ALPHABETICAL.name,
        CategorySortOrder.entries.map { it.name }.toSet(),
    )
    val CATEGORY_SHOW_COLOURS = PrefKey.Bool("category_show_colours", false)

    // Graphs and analysis
    val GRAPH_SHOW_POINTS = PrefKey.Bool("graph_show_points", true)
    val GRAPH_SHOW_TREND_LINE = PrefKey.Bool("graph_show_trend_line", false)
    val GRAPH_START_AT_ZERO = PrefKey.Bool("graph_start_at_zero", false)
    val GRAPH_SHARE_INCLUDE_GRAPH_DETAILS = PrefKey.Bool("graph_share_include_graph_details", true)
    val WORKOUT_GRAPH_SETTINGS_GRAPH_TYPE = PrefKey.OptionalInt("workout_graph_settings_graph_type")
    val WORKOUT_GRAPH_SETTINGS_TIME_PERIOD = PrefKey.OptionalInt("workout_graph_settings_time_period")
    val ANALYSIS_BREAKDOWN_SETTINGS_BREAKDOWN_TYPE = PrefKey.IntKey("analysis_breakdown_settings_breakdown_type", 0)
    val ANALYSIS_BREAKDOWN_SETTINGS_TIME_PERIOD = PrefKey.IntKey("analysis_breakdown_settings_time_period", 1)
    val PERSONAL_RECORD_TYPE_ACTUAL_SELECTED = PrefKey.Bool("personal_record_type_actual_selected", true)

    // Estimated 1RM
    val ESTIMATED_1RM_MAX_REPS_TO_INCLUDE = PrefKey.IntKey("estimated_1rm_max_reps_to_include", 0)
    val ESTIMATED_1RM_MAX_APPLY_TO_GRAPH = PrefKey.Bool("estimated_1rm_max_apply_to_graph", false)

    // Body tracker and plates
    val MEASUREMENT_TRACKER_SHOW_IN_WORKOUT_LOG = PrefKey.Bool("measurement_tracker_show_in_workout_log", false)
    val PLATE_CALCULATOR_SHOW_PLATE_VIEW = PrefKey.Bool("plate_calculator_show_plate_view", true)

    // Export and local backup (Detail §13.1, §13.4)
    val BACKUP_INCLUDE_TIMESTAMP = PrefKey.Bool("backup_include_timestamp", false)
    val EXPORT_INCLUDE_TIMESTAMP = PrefKey.Bool("export_include_timestamp", false)
    val EXPORT_INCLUDE_COMMENTS = PrefKey.Bool("export_include_comments", false)

    // Automatic backup to Drive (Detail §13.3, contracts/drive-backup.md)
    val AUTOMATIC_BACKUP_ENABLED = PrefKey.Bool("automatic_backup_enabled", false)
    val AUTO_BACKUP_NOTIFICATIONS = PrefKey.Bool("auto_backup_notifications", false)

    /** Last failure's type; unset when the last backup succeeded or none has run. */
    val AUTOMATIC_BACKUP_ERROR_TYPE_ID = PrefKey.OptionalInt("automatic_backup_error_type_id")
    val AUTOMATIC_BACKUP_ERROR_MESSAGE = PrefKey.OptionalText("automatic_backup_error_message")
    val AUTOMATIC_BACKUP_LAST_ENQUEUE_TIMESTAMP = PrefKey.LongKey("automatic_backup_last_enqueue_timestamp", 0L)
    val AUTOMATIC_BACKUP_LAST_SUCCESS_TIMESTAMP = PrefKey.LongKey("automatic_backup_last_success_timestamp", 0L)

    // First-run tutorials: default true, switched off once shown. Turned off by a restore.
    val EXERCISE_LIST_INITIAL_LOG = PrefKey.Bool("exercise_list_initial_log", true)
    val CALENDAR_INITIAL_LOAD = PrefKey.Bool("calendar_initial_load", true)
    val CALENDAR_LIST_VIEW_INITIAL_LOAD = PrefKey.Bool("calendar_list_view_initial_load", true)
    val TRAINING_LOG_INITIAL_LOAD = PrefKey.Bool("training_log_initial_load", true)
    val MEASUREMENT_LIST_INITIAL_LOAD = PrefKey.Bool("measurement_list_initial_load", true)

    // One-time info hints: default false, switched on once shown.
    val WEIGHT_AND_REPS_GRAPH_INFO_SHOWN = PrefKey.Bool("weight_and_reps_graph_info_shown", false)
    val REP_MAXES_GRAPH_INFO_SHOWN = PrefKey.Bool("rep_maxes_graph_info_shown", false)
    val REP_MAX_GRID_FAVOURITES_INFO_SHOWN = PrefKey.Bool("rep_max_grid_favourites_info_shown", false)

    val all: List<PrefKey<*>> = listOf(
        APP_THEME, UNIT_SYSTEM, FIRST_DAY_OF_WEEK, WEIGHT_INCREMENT,
        TRACK_PERSONAL_RECORDS, MARK_SETS_COMPLETE, AUTO_SELECT_NEXT_SET, KEEP_SCREEN_ON,
        WORKOUT_TIME_AUTO_START_ENABLED, WORKOUT_TIME_AUTO_STOP_ENABLED,
        REST_TIMER_AUTO_START, REST_TIMER_SECONDS, REST_TIMER_VIBRATE, REST_TIMER_SOUND, REST_TIMER_VOLUME,
        REST_TIMER_SHOW_HINT,
        HOME_SCREEN_SKIP_EMPTY_DATES, HOME_SCREEN_CONFIRM_EXIT,
        CALENDAR_CATEGORY_DOTS_VISIBLE, CALENDAR_DETAIL_VISIBLE, CALENDAR_NAVIGATION_BAR_VISIBLE,
        CALENDAR_CATEGORY_FILTER_MATCH_ALL, CALENDAR_HISTORY_CATEGORY_DOTS_VISIBLE,
        CALENDAR_HISTORY_CATEGORY_NAMES_VISIBLE, CALENDAR_HISTORY_SETS_VISIBLE,
        COPY_COMMENTS, COPY_WORKOUT_COMMENTS, COPY_WORKOUT_TIME,
        EXERCISE_LIST_SHOW_DETAILS_TYPE, CATEGORY_SORT_ORDER, CATEGORY_SHOW_COLOURS,
        GRAPH_SHOW_POINTS, GRAPH_SHOW_TREND_LINE, GRAPH_START_AT_ZERO, GRAPH_SHARE_INCLUDE_GRAPH_DETAILS,
        WORKOUT_GRAPH_SETTINGS_GRAPH_TYPE, WORKOUT_GRAPH_SETTINGS_TIME_PERIOD,
        ANALYSIS_BREAKDOWN_SETTINGS_BREAKDOWN_TYPE, ANALYSIS_BREAKDOWN_SETTINGS_TIME_PERIOD,
        PERSONAL_RECORD_TYPE_ACTUAL_SELECTED,
        ESTIMATED_1RM_MAX_REPS_TO_INCLUDE, ESTIMATED_1RM_MAX_APPLY_TO_GRAPH,
        MEASUREMENT_TRACKER_SHOW_IN_WORKOUT_LOG, PLATE_CALCULATOR_SHOW_PLATE_VIEW,
        BACKUP_INCLUDE_TIMESTAMP, EXPORT_INCLUDE_TIMESTAMP, EXPORT_INCLUDE_COMMENTS,
        AUTOMATIC_BACKUP_ENABLED, AUTO_BACKUP_NOTIFICATIONS, AUTOMATIC_BACKUP_ERROR_TYPE_ID,
        AUTOMATIC_BACKUP_ERROR_MESSAGE, AUTOMATIC_BACKUP_LAST_ENQUEUE_TIMESTAMP,
        AUTOMATIC_BACKUP_LAST_SUCCESS_TIMESTAMP,
        EXERCISE_LIST_INITIAL_LOG, CALENDAR_INITIAL_LOAD, CALENDAR_LIST_VIEW_INITIAL_LOAD, TRAINING_LOG_INITIAL_LOAD,
        MEASUREMENT_LIST_INITIAL_LOAD,
        WEIGHT_AND_REPS_GRAPH_INFO_SHOWN, REP_MAXES_GRAPH_INFO_SHOWN, REP_MAX_GRID_FAVOURITES_INFO_SHOWN,
    )

    /** First-run tutorials and info hints, with the value that marks each as already shown. */
    val shownValues: Map<PrefKey.Bool, Boolean> = mapOf(
        EXERCISE_LIST_INITIAL_LOG to false,
        CALENDAR_INITIAL_LOAD to false,
        CALENDAR_LIST_VIEW_INITIAL_LOAD to false,
        TRAINING_LOG_INITIAL_LOAD to false,
        MEASUREMENT_LIST_INITIAL_LOAD to false,
        WEIGHT_AND_REPS_GRAPH_INFO_SHOWN to true,
        REP_MAXES_GRAPH_INFO_SHOWN to true,
        REP_MAX_GRID_FAVOURITES_INFO_SHOWN to true,
    )

    /** The weight increments offered in Settings (Detail §14). */
    val WEIGHT_INCREMENTS: List<Double> = listOf(0.25, 0.5, 1.0, 1.25, 2.0, 2.5, 5.0, 10.0)

    /** Default `weight_increment`: 2.5 metric, 5.0 imperial (Detail §14). */
    fun defaultWeightIncrement(unitSystem: UnitSystem): Double = when (unitSystem) {
        UnitSystem.METRIC -> DEFAULT_INCREMENT_METRIC
        UnitSystem.IMPERIAL -> DEFAULT_INCREMENT_IMPERIAL
    }

    /** Default `first_day_of_week`: the locale's first day if it is Monday, Saturday or Sunday, else Monday. */
    fun firstDayOfWeekFor(localeFirstDay: Int): Int =
        if (localeFirstDay in setOf(MONDAY, SATURDAY, SUNDAY)) localeFirstDay else MONDAY

    private const val DEFAULT_INCREMENT_METRIC = 2.5
    private const val DEFAULT_INCREMENT_IMPERIAL = 5.0
    private const val MONDAY = 1
    private const val SATURDAY = 6
    private const val SUNDAY = 7
}
