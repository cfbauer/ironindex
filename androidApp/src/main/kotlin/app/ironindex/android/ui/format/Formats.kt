package app.ironindex.android.ui.format

import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import app.ironindex.android.R
import app.ironindex.android.ui.components.SetValue
import app.ironindex.core.domain.units.Units
import app.ironindex.core.format.DateTitle
import app.ironindex.core.format.RelativeAge
import app.ironindex.core.model.ExerciseType
import app.ironindex.core.model.SetValues
import app.ironindex.core.model.WeightUnit
import app.ironindex.core.model.WeightUnitChoice
import app.ironindex.core.platform.NumberFormatter
import app.ironindex.core.prefs.UnitSystem
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toJavaLocalDate
import java.text.NumberFormat
import java.time.format.DateTimeFormatter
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

/** Durations in set rows: `1:05:09`, or `25:00` under an hour. */
fun clockDuration(totalSeconds: Long): String {
    val hours = totalSeconds / SECONDS_PER_HOUR
    val minutes = totalSeconds % SECONDS_PER_HOUR / SECONDS_PER_MINUTE
    val seconds = totalSeconds % SECONDS_PER_MINUTE
    fun two(value: Long) = value.toString().padStart(2, '0')
    return if (hours > 0) "$hours:${two(minutes)}:${two(seconds)}" else "$minutes:${two(seconds)}"
}

private const val SECONDS_PER_MINUTE = 60L
private const val SECONDS_PER_HOUR = 3_600L

/** A set's shown values in its exercise type's order: weight, reps, distance, time (Detail §4.2). */
@Composable
fun setValues(values: SetValues, type: ExerciseType, unit: WeightUnit, numbers: NumberFormatter): List<SetValue> =
    buildList {
        if (type.hasWeight) add(SetValue(numbers.format(weightIn(values.metricWeight, unit), 2, 1), unit.symbol))
        if (type.hasReps) add(SetValue(values.reps.toString(), pluralStringResource(R.plurals.reps_unit, values.reps)))
        if (type.hasDistance) add(SetValue(numbers.format(values.distance, 2, 1), values.distanceUnit.symbol))
        if (type.hasTime) add(SetValue(clockDuration(values.durationSeconds), null))
    }

/** Home's total weight: grouped whole numbers ("4,560"), as in the Home design. */
@Composable
@ReadOnlyComposable
fun totalWeight(value: Double): String =
    NumberFormat.getIntegerInstance(currentLocale()).format(kotlin.math.round(value))

/** The day's title, its second line, and the full date (Detail §4.1, Home design). */
data class DayTitleText(val title: String, val subtitle: String, val fullDate: String, val isRelative: Boolean) {
    /** What TalkBack reads: "Today, Sunday, November 29", or just the date. */
    val spoken: String get() = if (isRelative) "$title, $fullDate" else fullDate
}

@Composable
fun dayTitle(date: LocalDate, today: LocalDate): DayTitleText {
    val full = longDate(date, includeYear = date.year != today.year)
    return when (DateTitle.of(date, today)) {
        DateTitle.Today -> DayTitleText(stringResource(R.string.today), full, full, isRelative = true)
        DateTitle.Yesterday -> DayTitleText(stringResource(R.string.yesterday), full, full, isRelative = true)
        DateTitle.Tomorrow -> DayTitleText(stringResource(R.string.tomorrow), full, full, isRelative = true)
        is DateTitle.Date -> DayTitleText(full, stringResource(R.string.home_title_hint), full, isRelative = false)
    }
}

/** `EEEE, MMMM d` in the locale's order, with the year when asked (Detail §4.1). */
@Composable
@ReadOnlyComposable
fun longDate(date: LocalDate, includeYear: Boolean): String {
    val locale = currentLocale()
    val skeleton = if (includeYear) "EEEEMMMMdy" else "EEEEMMMMd"
    return DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale)
        .format(date.toJavaLocalDate())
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
