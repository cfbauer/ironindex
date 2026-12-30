package app.liftmatrix.android.ui.format

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import app.liftmatrix.android.R
import app.liftmatrix.android.ui.components.SetValue
import app.liftmatrix.core.domain.units.Units
import app.liftmatrix.core.format.DateTitle
import app.liftmatrix.core.format.RelativeAge
import app.liftmatrix.core.model.ExerciseType
import app.liftmatrix.core.model.SetValues
import app.liftmatrix.core.model.WeightUnit
import app.liftmatrix.core.model.WeightUnitChoice
import app.liftmatrix.core.platform.NumberFormatter
import app.liftmatrix.core.prefs.UnitSystem
import kotlinx.datetime.LocalDate
import java.text.NumberFormat
import java.util.Locale

// Locale formatting shared by the screens (FR-005): words from string resources, dates and numbers from the locale.

/** The unit an exercise shows weights in: its own choice, or the app-wide unit system (Detail §3.2). */
fun WeightUnitChoice.resolve(unitSystem: UnitSystem): WeightUnit = when (this) {
    WeightUnitChoice.METRIC -> WeightUnit.KG
    WeightUnitChoice.IMPERIAL -> WeightUnit.LBS
    WeightUnitChoice.DEFAULT -> if (unitSystem == UnitSystem.IMPERIAL) WeightUnit.LBS else WeightUnit.KG
}

fun UnitSystem.weightUnit(): WeightUnit = if (this == UnitSystem.IMPERIAL) WeightUnit.LBS else WeightUnit.KG

/** A stored kilogram value in [unit]. */
fun weightIn(kg: Double, unit: WeightUnit): Double = if (unit == WeightUnit.LBS) Units.kgToLbs(kg) else kg

/**
 * A set's shown values in its exercise type's order: weight, reps, distance, time (Detail §4.2). Without [repsUnit] the
 * reps are a bare number, as the set selection dialog and History's set detail show them ("100.0 kg × 5").
 */
@Composable
fun setValues(
    values: SetValues,
    type: ExerciseType,
    unit: WeightUnit,
    numbers: NumberFormatter,
    repsUnit: Boolean = true,
): List<SetValue> =
    buildList {
        if (type.hasWeight) {
            add(SetValue(numbers.format(weightIn(values.metricWeight, unit), 2, 1), unit.symbol))
        }
        if (type.hasReps) {
            val shownUnit = if (repsUnit) pluralStringResource(R.plurals.reps_unit, values.reps) else null
            add(SetValue(wholeNumber(values.reps), shownUnit))
        }
        // Two decimals, as in the logging design (`1.00 km`).
        if (type.hasDistance) add(SetValue(numbers.format(values.distance, 2, 2), values.distanceUnit.symbol))
        if (type.hasTime) add(SetValue(clockText(values.durationSeconds, currentLocale()), null))
    }

/** "100.0 kg × 5 reps": a set's values on one line. */
@Composable
fun setLabel(values: List<SetValue>): String =
    values.map { valueWithUnit(it.number, it.unit) }.joinToString(stringResource(R.string.separator_set_values))

/** What TalkBack reads for set [number] (from 1): "Set 2, 100.0 kg, 5 reps". Give it the values with their units. */
@Composable
fun spokenSet(number: Int, values: List<SetValue>): String =
    listText(listOf(stringResource(R.string.set_row_number, number)) + values.map { valueWithUnit(it.number, it.unit) })

/** Home's total weight: grouped whole numbers ("4,560"), as in the Home design. */
@Composable
@ReadOnlyComposable
fun totalWeight(value: Double): String =
    NumberFormat.getIntegerInstance(currentLocale()).format(kotlin.math.round(value))

/**
 * The day's title, its second line, and the full date (Detail §4.1, Home design). The title is *Today*, *Yesterday*,
 * *Tomorrow* or the weekday ("Wednesday"); the second line is the full date under a relative word, or the date without
 * its weekday ("September 30") under a weekday, so a date never wraps the title onto two lines.
 *
 * [shortSubtitle] is the second line where [subtitle] won't fit on one line: the short date under a relative word
 * ("Wed, Dec 30"), which Home's date bar shows on a narrow screen (T305). Under a weekday it is [subtitle], which fits.
 */
data class DayTitleText(
    val title: String,
    val subtitle: String,
    val fullDate: String,
    val isRelative: Boolean,
    val shortSubtitle: String = subtitle,
) {
    /** What TalkBack reads: "Today, Sunday, November 29", or just the date. */
    val spoken: String
        @Composable @ReadOnlyComposable
        get() = if (isRelative) listText(listOf(title, fullDate)) else fullDate

    /** The day in a sentence: the relative word, or the full date ("Adds planned sets to Wednesday, September 30"). */
    val inSentence: String get() = if (isRelative) title else fullDate
}

@Composable
fun dayTitle(date: LocalDate, today: LocalDate): DayTitleText {
    val includeYear = date.year != today.year
    val full = longDate(date, includeYear)
    val short = shortDate(date, includeYear)
    fun relative(word: String) = DayTitleText(word, full, full, isRelative = true, shortSubtitle = short)
    return when (DateTitle.of(date, today)) {
        DateTitle.Today -> relative(stringResource(R.string.today))
        DateTitle.Yesterday -> relative(stringResource(R.string.yesterday))
        DateTitle.Tomorrow -> relative(stringResource(R.string.tomorrow))
        is DateTitle.Date -> {
            val locale = currentLocale()
            DayTitleText(
                title = formatWeekday(date, locale),
                subtitle = formatMonthDay(date, includeYear, locale),
                fullDate = full,
                isRelative = false,
            )
        }
    }
}

/** "Last used" in the exercise list (Detail §5). */
@Composable
fun relativeAge(age: RelativeAge): String = when (age) {
    RelativeAge.Never -> stringResource(R.string.last_used_never)
    RelativeAge.Today -> stringResource(R.string.today)
    RelativeAge.Yesterday -> stringResource(R.string.yesterday)
    is RelativeAge.Ago -> pluralStringResource(
        when (age.unit) {
            RelativeAge.Unit.DAYS -> R.plurals.days_ago
            RelativeAge.Unit.WEEKS -> R.plurals.weeks_ago
            RelativeAge.Unit.MONTHS -> R.plurals.months_ago
            RelativeAge.Unit.YEARS -> R.plurals.years_ago
        },
        age.count,
        age.count,
    )
}

@Composable
@ReadOnlyComposable
fun currentLocale(): Locale = LocalConfiguration.current.locales[0]
