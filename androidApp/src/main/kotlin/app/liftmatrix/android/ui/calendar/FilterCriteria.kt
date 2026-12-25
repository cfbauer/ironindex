package app.liftmatrix.android.ui.calendar

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.liftmatrix.android.R
import app.liftmatrix.android.ui.format.clockText
import app.liftmatrix.android.ui.format.currentLocale
import app.liftmatrix.android.ui.format.dotText
import app.liftmatrix.android.ui.format.formatWhole
import app.liftmatrix.android.ui.format.resolve
import app.liftmatrix.android.ui.format.weightIn
import app.liftmatrix.core.domain.history.CalendarFilter
import app.liftmatrix.core.domain.history.Comparison
import app.liftmatrix.core.domain.history.ExerciseCriteria
import app.liftmatrix.core.domain.history.SetCriterion
import app.liftmatrix.core.domain.units.Units
import app.liftmatrix.core.model.DistanceUnit
import app.liftmatrix.core.model.ExerciseType
import app.liftmatrix.core.model.WeightUnit
import app.liftmatrix.core.platform.NumberFormatter
import app.liftmatrix.core.prefs.UnitSystem

/** The four set fields the exercise filter can compare. */
internal enum class Field(val label: Int, val summary: Int) {
    WEIGHT(R.string.filter_weight, R.string.filter_criterion_weight),
    REPS(R.string.filter_reps, R.string.filter_criterion_reps),
    DISTANCE(R.string.filter_distance, R.string.filter_criterion_distance),
    TIME(R.string.filter_time, R.string.filter_criterion_time),
    ;

    fun shownFor(type: ExerciseType): Boolean = when (this) {
        WEIGHT -> type.hasWeight
        REPS -> type.hasReps
        DISTANCE -> type.hasDistance
        TIME -> type.hasTime
    }
}

/** A criterion as the sheet edits it: the comparison and the typed value in the shown unit. */
internal data class Draft(val comparison: Comparison = Comparison.ANY, val text: String = "")

internal val COMPARISONS = listOf(
    Comparison.ANY to R.string.filter_compare_any,
    Comparison.EXACTLY to R.string.filter_compare_exactly,
    Comparison.AT_LEAST to R.string.filter_compare_at_least,
    Comparison.AT_MOST to R.string.filter_compare_at_most,
)

/** Units the sheet shows values in: the exercise's weight unit, and km or mi by the unit system. */
internal class ShownUnits(val weight: WeightUnit, val distance: DistanceUnit)

private const val SECONDS_PER_MINUTE = 60L
private const val MAX_TIME_PARTS = 3

@Composable
internal fun unitLabel(field: Field, units: ShownUnits): String? = when (field) {
    Field.WEIGHT -> units.weight.symbol
    Field.DISTANCE -> units.distance.symbol
    else -> null
}

/** The filter's criteria as typed; null when a compared value can't be read. */
internal fun toCriteria(
    exerciseId: Long,
    fields: List<Field>,
    drafts: Map<Field, Draft>,
    units: ShownUnits,
    numbers: NumberFormatter,
): ExerciseCriteria? {
    val criteria = fields.associateWith { field ->
        val draft = drafts[field] ?: Draft()
        if (draft.comparison == Comparison.ANY) {
            SetCriterion.ANY
        } else {
            val shown = parseValue(field, draft.text, numbers) ?: return null
            SetCriterion(draft.comparison, toStored(field, shown, units))
        }
    }
    return ExerciseCriteria(
        exerciseId = exerciseId,
        weightKg = criteria[Field.WEIGHT] ?: SetCriterion.ANY,
        reps = criteria[Field.REPS] ?: SetCriterion.ANY,
        distanceMetres = criteria[Field.DISTANCE] ?: SetCriterion.ANY,
        durationSeconds = criteria[Field.TIME] ?: SetCriterion.ANY,
    )
}

/** A typed value in the shown unit: a decimal, whole reps, or a time as `m:ss` (`h:mm:ss`) or whole minutes. */
internal fun parseValue(field: Field, text: String, numbers: NumberFormatter): Double? {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return null
    return when (field) {
        Field.REPS -> trimmed.toIntOrNull()?.takeIf { it >= 0 }?.toDouble()
        Field.TIME -> parseDuration(trimmed)?.toDouble()
        else -> numbers.parse(trimmed)
    }
}

/** `m:ss` or `h:mm:ss` to seconds; a single number is whole minutes. */
private fun parseDuration(text: String): Long? {
    val parts = text.split(':').map { part -> part.trim().toLongOrNull()?.takeIf { it >= 0 } }
    val numbers = parts.filterNotNull()
    return when {
        numbers.size != parts.size || numbers.size > MAX_TIME_PARTS -> null
        numbers.size == 1 -> numbers.single() * SECONDS_PER_MINUTE
        else -> numbers.fold(0L) { total, part -> total * SECONDS_PER_MINUTE + part }
    }
}

/** Seconds as `m:ss`, the way the sheet and the Filtered chip show a time. */
internal fun minutesAndSeconds(seconds: Double): String {
    val total = seconds.toLong()
    return "${total / SECONDS_PER_MINUTE}:${(total % SECONDS_PER_MINUTE).toString().padStart(2, '0')}"
}

/** Shown unit to stored: kg, metres, seconds. */
private fun toStored(field: Field, shown: Double, units: ShownUnits): Double = when (field) {
    Field.WEIGHT -> if (units.weight == WeightUnit.LBS) Units.lbsToKg(shown) else shown
    Field.DISTANCE -> Units.toMetres(shown, units.distance)
    else -> shown
}

/** The applied criteria back in the shown units, for reopening the sheet. */
internal fun drafts(criteria: ExerciseCriteria?, units: ShownUnits, numbers: NumberFormatter): Map<Field, Draft> {
    criteria ?: return emptyMap()
    fun draft(criterion: SetCriterion, text: (Double) -> String) =
        if (criterion.comparison == Comparison.ANY) Draft() else Draft(criterion.comparison, text(criterion.value))
    return mapOf(
        Field.WEIGHT to draft(criteria.weightKg) { numbers.format(weightIn(it, units.weight), 2) },
        Field.REPS to draft(criteria.reps) { it.toLong().toString() },
        Field.DISTANCE to draft(criteria.distanceMetres) { numbers.format(it / units.distance.metres, 2) },
        Field.TIME to draft(criteria.durationSeconds, ::minutesAndSeconds),
    )
}

/** The Filtered chip's text: "Quads, Chest · Barbell Squat · weight ≥ 150 kg" (Calendar design). */
@Composable
fun filterSummary(filter: CalendarFilter, ref: DayReference, numbers: NumberFormatter): String {
    val locale = currentLocale()
    val unitFormat = stringResource(R.string.value_with_unit)
    fun withUnit(value: String, unit: String) = String.format(locale, unitFormat, value, unit)
    val parts = mutableListOf<String>()
    val names = ref.categories.filter { it.id in filter.categoryIds }.map { it.displayName }
    if (names.isNotEmpty()) {
        val join = stringResource(
            if (filter.matchAllCategories) R.string.calendar_filter_match_all_join else R.string.separator_list,
        )
        parts += names.joinToString(join)
    }
    val criteria = filter.exercise
    val exercise = criteria?.let { ref.exercises[it.exerciseId] }
    if (criteria != null && exercise != null) {
        parts += exercise.displayName
        val weight = exercise.weightUnit.resolve(ref.unitSystem)
        val distance = if (ref.unitSystem == UnitSystem.IMPERIAL) DistanceUnit.MILES else DistanceUnit.KILOMETRES
        listOf(
            Triple(Field.WEIGHT, criteria.weightKg) { v: Double ->
                withUnit(numbers.format(weightIn(v, weight), 2), weight.symbol)
            },
            Triple(Field.REPS, criteria.reps) { v: Double -> formatWhole(v.toLong(), locale) },
            Triple(Field.DISTANCE, criteria.distanceMetres) { v: Double ->
                withUnit(numbers.format(v / distance.metres, 2), distance.symbol)
            },
            Triple(Field.TIME, criteria.durationSeconds) { v: Double -> clockText(v.toLong(), locale) },
        ).filter { it.second.comparison != Comparison.ANY }.forEach { (field, criterion, value) ->
            val symbol = stringResource(
                when (criterion.comparison) {
                    Comparison.AT_LEAST -> R.string.filter_symbol_at_least
                    Comparison.AT_MOST -> R.string.filter_symbol_at_most
                    else -> R.string.filter_symbol_exactly
                },
            )
            val name = stringResource(field.summary)
            parts += stringResource(R.string.calendar_criterion, name, symbol, value(criterion.value))
        }
    }
    return dotText(parts)
}
