package app.ironindex.android.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import app.ironindex.android.R
import java.util.concurrent.ConcurrentHashMap

// Type scale (docs/design/tokens.md, "Type"). Everything is Roboto Flex, a variable font bundled in res/font so the
// app works offline. Each style sets its own weight and width axes. Sizes are sp, so they follow the system font
// scale; nothing shrinks below its size.
//
// A style's family holds one font, fixed at the style's weight. So a bare weight copy does nothing:
// `.copy(fontWeight = …)`, `fontWeight =` on a Text and `SpanStyle(fontWeight = …)` leave the weight axis where the
// style set it. On a style of 600 or more they change nothing; below 600, Compose fakes bold by thickening the glyphs.
// Use `withWeight` or `weightSpan`, which bring the family for the new weight, or a named style.

private const val NORMAL_WIDTH = 100f
private const val TABULAR_FIGURES = "tnum"

private data class Axes(val weight: Int, val width: Float)

// One family per weight and width, shared by every style that asks for it, and the axes each family was made with.
private val families = ConcurrentHashMap<Axes, FontFamily>()
private val axesOf = ConcurrentHashMap<FontFamily, Axes>()

private fun robotoFlex(weight: Int, width: Float = NORMAL_WIDTH): FontFamily =
    families.getOrPut(Axes(weight, width)) {
        FontFamily(
            Font(
                resId = R.font.roboto_flex,
                weight = FontWeight(weight),
                variationSettings = FontVariation.Settings(
                    FontVariation.weight(weight),
                    FontVariation.width(width),
                ),
            ),
        ).also { axesOf[it] = Axes(weight, width) }
    }

/** This style at [weight], on the family for that weight; its width axis stays as it was. */
fun TextStyle.withWeight(weight: FontWeight): TextStyle {
    val width = fontFamily?.let(axesOf::get)?.width ?: NORMAL_WIDTH
    return copy(fontFamily = robotoFlex(weight.weight, width), fontWeight = weight)
}

/** A span at [weight], at the normal width, such as a bold word in running text. */
fun weightSpan(weight: FontWeight): SpanStyle = SpanStyle(fontFamily = robotoFlex(weight.weight), fontWeight = weight)

private fun style(
    weight: Int,
    size: Int,
    line: Number,
    tracking: Float,
    width: Float = NORMAL_WIDTH,
    tabular: Boolean = false,
): TextStyle = TextStyle(
    fontFamily = robotoFlex(weight, width),
    fontWeight = FontWeight(weight),
    fontSize = size.sp,
    lineHeight = line.toFloat().sp,
    letterSpacing = if (tracking == 0f) TextUnit.Unspecified else tracking.sp,
    fontFeatureSettings = if (tabular) TABULAR_FIGURES else null,
)

internal val IronTypography = Typography(
    displayLarge = style(weight = 400, size = 57, line = 64, tracking = -0.25f),
    displayMedium = style(weight = 400, size = 45, line = 52, tracking = 0f),
    displaySmall = style(weight = 400, size = 36, line = 44, tracking = 0f),
    headlineLarge = style(weight = 400, size = 32, line = 40, tracking = 0f),
    headlineMedium = style(weight = 400, size = 28, line = 36, tracking = 0f),
    headlineSmall = style(weight = 600, size = 24, line = 32, tracking = 0f),
    titleLarge = style(weight = 600, size = 22, line = 28, tracking = 0f),
    titleMedium = style(weight = 650, size = 17, line = 24, tracking = 0.15f),
    titleSmall = style(weight = 600, size = 14, line = 20, tracking = 0.1f),
    bodyLarge = style(weight = 400, size = 16, line = 24, tracking = 0.5f),
    bodyMedium = style(weight = 400, size = 14, line = 20, tracking = 0.25f),
    bodySmall = style(weight = 400, size = 13, line = 18, tracking = 0.25f),
    labelLarge = style(weight = 700, size = 16, line = 20, tracking = 0.6f),
    labelMedium = style(weight = 700, size = 12, line = 16, tracking = 0.6f),
    labelSmall = style(weight = 800, size = 11, line = 16, tracking = 0.5f),
)

/** IronIndex numeral styles: condensed, heavy, tabular figures (tokens.md, num.*). */
@Immutable
data class IronNumerals(
    /** Weight / reps / distance field in the stepper. */
    val stepper: TextStyle,
    /** Hours, minutes and seconds in the time card (40 sp, width 62). */
    val timePart: TextStyle,
    /** A compact stepper's number and time parts, as in Edit sets (30 sp, width 62; Routines design). */
    val stepperCompact: TextStyle,
    /** The set's number at the start of a logging set row (13 sp, 800). */
    val setNumber: TextStyle,
    /** "4 sets" in the workout sheet's rows, and the progress dialog's percentage (13 sp, 700). */
    val sheetCount: TextStyle,
    /** Weight and reps in logging set rows. */
    val setRow: TextStyle,
    /** Weight and reps in Home set rows (18 sp). */
    val setRowHome: TextStyle,
    /** "kg", "reps" suffix. */
    val unit: TextStyle,
    /** Home summary row. */
    val summary: TextStyle,
    /** App-bar rest countdown. */
    val timer: TextStyle,
    /** Rest-timer dialog countdown (48 sp, width 62). */
    val timerDialog: TextStyle,
    /** Graph detail panel value (later release). */
    val graphReadout: TextStyle,
    /** SAVE button label (labelLarge at weight 800). */
    val saveLabel: TextStyle,
)

internal val IronNumeralStyles = IronNumerals(
    stepper = style(weight = 800, size = 44, line = 52, tracking = 0f, width = 62f, tabular = true),
    timePart = style(weight = 800, size = 40, line = 48, tracking = 0f, width = 62f, tabular = true),
    stepperCompact = style(weight = 800, size = 30, line = 36, tracking = 0f, width = 62f, tabular = true),
    setNumber = style(weight = 800, size = 13, line = 18, tracking = 0f, tabular = true),
    sheetCount = style(weight = 700, size = 13, line = 18, tracking = 0f, tabular = true),
    setRow = style(weight = 750, size = 19, line = 24, tracking = 0f, width = 80f, tabular = true),
    setRowHome = style(weight = 750, size = 18, line = 24, tracking = 0f, width = 80f, tabular = true),
    unit = style(weight = 400, size = 12, line = 16, tracking = 0f),
    summary = style(weight = 800, size = 26, line = 30, tracking = 0f, width = 62f, tabular = true),
    timer = style(weight = 800, size = 15, line = 20, tracking = 0f, tabular = true),
    timerDialog = style(weight = 800, size = 48, line = 56, tracking = 0f, width = 62f, tabular = true),
    graphReadout = style(weight = 800, size = 32, line = 36, tracking = 0f, width = 62f, tabular = true),
    saveLabel = style(weight = 800, size = 16, line = 20, tracking = 0.6f),
)

/** The training screen's exercise name in the app bar (19 sp, 650, line 1.2; logging design). */
internal val TrainingTitleStyle: TextStyle = style(weight = 650, size = 19, line = 23, tracking = 0f)

/**
 * Button labels (15 sp, no tracking): text and outlined buttons at 700, the filled main action at 800. Every dialog's
 * buttons, the workout sheet's and the empty states' 48 dp buttons (logging, History, Calendar and Routines designs).
 */
internal val ActionStyle: TextStyle = style(weight = 700, size = 15, line = 20, tracking = 0f)
internal val MainActionStyle: TextStyle = style(weight = 800, size = 15, line = 20, tracking = 0f)

/**
 * The labels of 56 dp buttons (16 sp, no tracking): outlined ones at 700, such as workout detail's *OK*; the main
 * action at 800, such as an empty state's *New routine*, *Show N workouts* and workout detail's *Go to*.
 */
internal val LargeActionStyle: TextStyle = style(weight = 700, size = 16, line = 20, tracking = 0f)
internal val LargeMainActionStyle: TextStyle = style(weight = 800, size = 16, line = 20, tracking = 0f)

/** The rest timer's −10 and +10 (14 sp, 800; logging design). */
internal val TimerStepStyle: TextStyle = style(weight = 800, size = 14, line = 20, tracking = 0f)

/**
 * A dialog's body text (15 sp, line height 1.5, no tracking; Routines and Restore designs), and a routine with no
 * days ("No days yet. Tap the pencil to add one.").
 */
internal val DialogBodyStyle: TextStyle = style(weight = 400, size = 15, line = 22.5f, tracking = 0f)

/** An empty state's message (14 sp, line height 1.5, no tracking; Selection, History, Routines, Calendar designs). */
internal val EmptyMessageStyle: TextStyle = style(weight = 400, size = 14, line = 21, tracking = 0f)

/** The title of Calendar's empty-state card, "No workouts yet" (18 sp, 700; Calendar design). */
internal val EmptyCardTitleStyle: TextStyle = style(weight = 700, size = 18, line = 24, tracking = 0f)

/** A menu item's label (15 sp, 400; "day options" design). Material's default is labelLarge, a bold button label. */
internal val MenuItemStyle: TextStyle = style(weight = 400, size = 15, line = 20, tracking = 0f)

/** Navigation bar labels (12 sp, no tracking; Home design): 700 for the current destination, 500 for the others. */
internal val NavLabelSelectedStyle: TextStyle = style(weight = 700, size = 12, line = 16, tracking = 0f)
internal val NavLabelStyle: TextStyle = style(weight = 500, size = 12, line = 16, tracking = 0f)

/** Home's date title, the empty day's "Nothing logged" and the empty states' titles (20 sp, 700; Home design). */
internal val DayTitleStyle: TextStyle = style(weight = 700, size = 20, line = 24, tracking = 0f)

/**
 * The selection bar's count, "1 selected" (20 sp, 600; Home design), and the routine screens' titles: the list, a
 * routine, *Edit routine* and *… · Edit sets* (Routines design).
 */
internal val SelectionTitleStyle: TextStyle = style(weight = 600, size = 20, line = 24, tracking = 0f)

/**
 * Home's summary tile labels, "Exercises", "Sets", "Total weight" (12 sp, 400; Home design); History's statistic
 * labels; the time range on the calendar list view's cards; what each of Edit sets' options does.
 */
internal val SummaryLabelStyle: TextStyle = style(weight = 400, size = 12, line = 16, tracking = 0f)

/**
 * A heading in a list (15 sp, no tracking): History's day headers and the set selection dialog's *Select all* at 700;
 * the set selection dialog's exercise names and set values at 650 (History and Calendar designs). Routines' exercise
 * names and Edit sets' options use [ListItemStyle] at 600 (Routines design).
 */
internal val ListHeadingStyle: TextStyle = style(weight = 700, size = 15, line = 20, tracking = 0f)
internal val ListItemStyle: TextStyle = style(weight = 650, size = 15, line = 20, tracking = 0f)

/** The unit after a History statistic's value, "kg" (13 sp, 500; History design). */
internal val StatUnitStyle: TextStyle = style(weight = 500, size = 13, line = 18, tracking = 0f)

/** A dialog's small print, such as History's note on what Copy does (12 sp, line height 1.45; History design). */
internal val NoteStyle: TextStyle = style(weight = 400, size = 12, line = 17.4f, tracking = 0f)

/**
 * A dialog's small print at 13 sp, line height 1.45: the restore choice's file name and "Neither choice can be
 * undone.", and the import summary's notes (Restore design). Material's bodySmall has 0.25 sp tracking.
 */
internal val DialogDetailStyle: TextStyle = style(weight = 400, size = 13, line = 19, tracking = 0f)

/** An option card's sentence and the import summary's *Not imported* counts (14 sp, 400; Restore design). */
internal val SmallBodyStyle: TextStyle = style(weight = 400, size = 14, line = 20, tracking = 0f)

/** A count's label in the import summary, "Sets added" (15 sp, 400; Restore design). */
internal val CountLabelStyle: TextStyle = style(weight = 400, size = 15, line = 20, tracking = 0f)

/**
 * The month grid (Calendar design): weekday letters (12 sp, 700), month titles ("DECEMBER 2026": 13 sp, 800, 1 sp
 * tracking) and day numbers (14 sp, tabular; today's at 800).
 */
internal val WeekdayStyle: TextStyle = style(weight = 700, size = 12, line = 16, tracking = 0f)
internal val MonthTitleStyle: TextStyle = style(weight = 800, size = 13, line = 18, tracking = 1f)
internal val CalendarDayStyle: TextStyle = style(weight = 400, size = 14, line = 20, tracking = 0f, tabular = true)

/**
 * A card's title (16 sp, 700, no tracking): the empty day's *Copy Previous Workout* (Home design), and the workout
 * panel's and list view's dates (Calendar design). At 650: workout detail's exercise names, the routine list's names
 * and the days in *Move to another day* (Routines design).
 */
internal val CardTitleStyle: TextStyle = style(weight = 700, size = 16, line = 20, tracking = 0f)

/**
 * Compact 14 sp labels at 600: the filter sheet's condition names and *Match* options, the list view's exercise names
 * (Calendar design), Selection's category chips (Selection design). At 700: the selected *Match* option, the workout
 * strip's count, a routine day's *Add exercise* and the import summary's *Not imported*; at 800, *Log all* (Routines
 * design).
 */
internal val CompactLabelStyle: TextStyle = style(weight = 600, size = 14, line = 20, tracking = 0f)

/** A filter chip's label (13 sp, 600; Calendar design). The "Filtered · …" chip uses it at 650. */
internal val ChipLabelStyle: TextStyle = style(weight = 600, size = 13, line = 18, tracking = 0f)

/** The value in a filter field, such as the chosen exercise (15 sp, 600; Calendar design). Typed values use 700. */
internal val FieldValueStyle: TextStyle = style(weight = 600, size = 15, line = 20, tracking = 0f)

/**
 * An exercise's name in Selection's list (16 sp, 500, no tracking; Selection design). While searching the name is at
 * 400 with the matched letters at 800.
 */
internal val ExerciseNameStyle: TextStyle = style(weight = 500, size = 16, line = 22, tracking = 0f)

/** A list's section label, "ALL EXERCISES · A–Z" or "3 MATCHES" (12 sp, 700, 0.8 sp tracking; Selection design). */
internal val SectionLabelStyle: TextStyle = style(weight = 700, size = 12, line = 16, tracking = 0.8f)

/** A routine day's heading, "DAY 1 · SQUAT" (13 sp, 800, 0.8 sp tracking, ultraviolet; Routines design). */
internal val RoutineDayStyle: TextStyle = style(weight = 800, size = 13, line = 18, tracking = 0.8f)

/** A compact field card's label, "WEIGHT (KG)" in Edit sets (11 sp, 700, 0.6 sp tracking; Routines design). */
internal val CompactFieldLabelStyle: TextStyle = style(weight = 700, size = 11, line = 16, tracking = 0.6f)

internal val LocalIronNumerals = staticCompositionLocalOf { IronNumeralStyles }
