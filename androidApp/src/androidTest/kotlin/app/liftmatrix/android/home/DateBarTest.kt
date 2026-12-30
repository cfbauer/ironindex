package app.liftmatrix.android.home

import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.liftmatrix.android.a11y.assertAccessible
import app.liftmatrix.android.a11y.setAccessibleContent
import app.liftmatrix.android.ui.format.formatLongDate
import app.liftmatrix.android.ui.format.formatShortDate
import app.liftmatrix.android.ui.home.DateBar
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Locale

/**
 * The date under *Today*, *Yesterday* or *Tomorrow* on Home's date bar, at 100 % text (T305). It is the long date
 * where that fits on one line, and the short date where it doesn't: on a 360 dp screen the long date gets 136 dp.
 * The choice is made per day, and TalkBack always reads the long date.
 *
 * The bar is drawn on its own at a fixed width, with a fixed today, so the result doesn't depend on the emulator's
 * screen, the date the test runs or the system's text size. A bar wider than the screen runs off its edges, so the
 * accessibility checks run only at 360 dp, the emulators' width.
 */
@RunWith(AndroidJUnit4::class)
class DateBarTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun tomorrowShowsTheShortDateWhenTheLongOneWontFit() {
        show(date = DEC_30, today = DEC_29, width = NARROW)
        assertDateShown(short(DEC_30), instead = long(DEC_30))
        assertEquals("Wed, Dec 30", short(DEC_30))
    }

    @Test
    fun todayKeepsTheLongDateWhereItFits() {
        show(date = DEC_29, today = DEC_29, width = NARROW)
        assertDateShown(long(DEC_29), instead = short(DEC_29))
        assertEquals("Tuesday, December 29", long(DEC_29))
    }

    @Test
    fun aWiderScreenKeepsTheLongDate() {
        show(date = DEC_30, today = DEC_29, width = WIDE)
        assertDateShown(long(DEC_30), instead = short(DEC_30))
    }

    /**
     * A day in another year has the year in both dates. "Friday, January 1, 2027" under *Tomorrow* on New Year's Eve
     * just fits in 136 dp, so this is *Yesterday* on New Year's Day, whose long date doesn't.
     */
    @Test
    fun aDayInAnotherYearShowsTheShortDateWithTheYear() {
        show(date = DEC_31, today = JAN_1, width = NARROW)
        assertDateShown(short(DEC_31, includeYear = true), instead = long(DEC_31, includeYear = true))
        assertEquals("Thu, Dec 31, 2026", short(DEC_31, includeYear = true))
    }

    @Test
    fun yesterdayShowsTheShortDateWhenTheLongOneWontFit() {
        show(date = DEC_30, today = DEC_31, width = NARROW)
        assertDateShown(short(DEC_30), instead = long(DEC_30))
    }

    /** German's long date, "Donnerstag, 24. Dezember", won't fit either; its short date keeps German's order. */
    @Test
    fun germanShowsItsOwnShortDate() {
        show(date = DEC_24, today = DEC_23, width = NARROW, locale = Locale.GERMANY)
        assertDateShown(short(DEC_24, locale = Locale.GERMANY), instead = long(DEC_24, locale = Locale.GERMANY))
    }

    @Test
    fun talkBackStillReadsTheLongDate() {
        show(date = DEC_30, today = DEC_29, width = NARROW)
        rule.onNode(hasContentDescription(long(DEC_30), substring = true)).assertExists()
        rule.assertAccessible()
    }

    private fun show(date: LocalDate, today: LocalDate, width: Int, locale: Locale = Locale.US) {
        rule.setAccessibleContent {
            val configuration = Configuration(LocalConfiguration.current).apply { setLocale(locale) }
            val density = Density(LocalDensity.current.density, fontScale = 1f)
            CompositionLocalProvider(LocalConfiguration provides configuration, LocalDensity provides density) {
                Box(Modifier.requiredWidth(width.dp)) {
                    DateBar(
                        date = date,
                        today = today,
                        onPrevious = {},
                        onNext = {},
                        onJumpBack = {},
                        onJumpForward = {},
                        onToday = {},
                    ) { Spacer(Modifier.size(MENU_BUTTON.dp)) }
                }
            }
        }
        rule.waitForIdle()
    }

    /** [shown] is under the title on one line, and [instead] is nowhere. */
    private fun assertDateShown(shown: String, instead: String) {
        rule.onAllNodesWithText(instead, useUnmergedTree = true).assertCountEquals(0)
        val node = rule.onNodeWithText(shown, useUnmergedTree = true).fetchSemanticsNode()
        val layouts = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
        assertEquals("lines of \"$shown\"", 1, layouts.single().lineCount)
    }

    private fun long(date: LocalDate, includeYear: Boolean = false, locale: Locale = Locale.US) =
        formatLongDate(date, includeYear, locale)

    private fun short(date: LocalDate, includeYear: Boolean = false, locale: Locale = Locale.US) =
        formatShortDate(date, includeYear, locale)

    private companion object {
        const val NARROW = 360
        const val WIDE = 412
        const val MENU_BUTTON = 48
        val DEC_23 = LocalDate(2026, 12, 23)
        val DEC_24 = LocalDate(2026, 12, 24)
        val DEC_29 = LocalDate(2026, 12, 29)
        val DEC_30 = LocalDate(2026, 12, 30)
        val DEC_31 = LocalDate(2026, 12, 31)
        val JAN_1 = LocalDate(2027, 1, 1)
    }
}
