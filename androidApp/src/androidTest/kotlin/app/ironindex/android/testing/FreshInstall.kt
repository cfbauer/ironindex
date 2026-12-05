package app.ironindex.android.testing

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import androidx.test.platform.app.InstrumentationRegistry
import app.ironindex.android.ui.CurrentDay
import app.ironindex.core.db.DatabaseFactory
import app.ironindex.core.db.createAndroidDriver
import app.ironindex.core.prefs.PrefKeys
import app.ironindex.core.prefs.PreferenceStore
import app.ironindex.core.prefs.UnitSystem
import app.ironindex.db.IronIndexDb
import kotlinx.coroutines.runBlocking
import org.koin.core.context.GlobalContext

/**
 * Puts the debug app's database back to a fresh install before a test: every table is copied, row by row as SQL
 * literals, from a newly created and seeded database, including the id counters, so seeded ids (Bench 37, Biceps 3…)
 * hold even after a test deleted or renamed built-in rows. Also resets every preference to its default, then sets the
 * ones the tests depend on. Run it before the UI is launched.
 */
object FreshInstall {
    private const val PRISTINE = "pristine-for-tests.db"

    fun reset() {
        val koin = GlobalContext.get()
        koin.get<IronIndexDb>() // Creates and seeds the app database on a fresh install.
        val driver = koin.get<SqlDriver>()
        val tables = strings(
            pristine,
            "SELECT name FROM sqlite_master WHERE type = 'table' " +
                "AND name NOT LIKE 'sqlite_%' AND name <> 'android_metadata'",
        ) + "sqlite_sequence"

        driver.execute(null, "PRAGMA foreign_keys = OFF", 0)
        try {
            tables.forEach { table ->
                driver.execute(null, "DELETE FROM \"$table\"", 0)
                rowsAsSql(table).forEach { row -> driver.execute(null, "INSERT INTO \"$table\" VALUES ($row)", 0) }
            }
        } finally {
            driver.execute(null, "PRAGMA foreign_keys = ON", 0)
        }

        runBlocking {
            val preferences = koin.get<PreferenceStore>()
            // Every preference back to its default in one edit (a restore, for one, changes many), with tutorials off
            // as after a restore of a file with no settings; then the tests' baseline.
            preferences.restore(emptyMap())
            preferences.set(PrefKeys.TRAINING_LOG_INITIAL_LOAD, false)
            preferences.set(PrefKeys.UNIT_SYSTEM, UnitSystem.METRIC.name)
            preferences.set(PrefKeys.WEIGHT_INCREMENT, null)
            preferences.set(PrefKeys.MARK_SETS_COMPLETE, false)
            preferences.set(PrefKeys.AUTO_SELECT_NEXT_SET, false)
            preferences.set(PrefKeys.HOME_SCREEN_SKIP_EMPTY_DATES, false)
            preferences.set(PrefKeys.HOME_SCREEN_CONFIRM_EXIT, false)
            preferences.set(PrefKeys.CATEGORY_SORT_ORDER, PrefKeys.CATEGORY_SORT_ORDER.default)
            preferences.set(PrefKeys.CATEGORY_SHOW_COLOURS, false)
            preferences.set(PrefKeys.TRACK_PERSONAL_RECORDS, true)
            preferences.set(PrefKeys.COPY_COMMENTS, false)
            preferences.set(PrefKeys.COPY_WORKOUT_COMMENTS, false)
            preferences.set(PrefKeys.COPY_WORKOUT_TIME, false)
            preferences.set(PrefKeys.CALENDAR_DETAIL_VISIBLE, false)
            preferences.set(PrefKeys.CALENDAR_CATEGORY_DOTS_VISIBLE, true)
            preferences.set(PrefKeys.CALENDAR_NAVIGATION_BAR_VISIBLE, true)
            preferences.set(PrefKeys.CALENDAR_CATEGORY_FILTER_MATCH_ALL, false)
        }
        koin.get<CurrentDay>().goToToday()
    }

    /** A newly created and seeded database, made once per test process. */
    private val pristine: SqlDriver by lazy {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.deleteDatabase(PRISTINE)
        createAndroidDriver(context, PRISTINE).also { driver ->
            DatabaseFactory.open(driver).categoryQueries.countAll().executeAsOne() // Creates and seeds it.
        }
    }

    /** Each pristine row of [table] as SQL literals, ready for `VALUES (…)`. */
    private fun rowsAsSql(table: String): List<String> {
        val columns = strings(pristine, "SELECT name FROM pragma_table_info('$table') ORDER BY cid")
        val row = columns.joinToString(" || ',' || ") { "quote(\"$it\")" }
        return strings(pristine, "SELECT $row FROM \"$table\"")
    }

    fun strings(driver: SqlDriver, sql: String): List<String> = driver.executeQuery(
        identifier = null,
        sql = sql,
        mapper = { cursor ->
            val rows = mutableListOf<String>()
            while (cursor.next().value) rows += cursor.getString(0).orEmpty()
            QueryResult.Value(rows)
        },
        parameters = 0,
    ).value
}
