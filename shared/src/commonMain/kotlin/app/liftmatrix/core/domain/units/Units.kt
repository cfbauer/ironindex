package app.liftmatrix.core.domain.units

import app.liftmatrix.core.model.DistanceUnit
import kotlin.math.floor
import kotlin.math.round

/**
 * Weight and distance conversion, storage rounding, and locale-aware number entry (Detail §3.2, FR-092).
 *
 * Weights are stored in kilograms; pounds are for display only. Distances are stored in their own unit and compared
 * in metres. Stored and exported numbers always use `.` and two decimals; entry accepts the locale's separator.
 */
object Units {
    const val LBS_PER_KG: Double = 2.20462

    /** "Just change unit" to Kg keeps the displayed number: stored kg × 2.20462 (Detail §5). */
    const val KEEP_NUMBER_TO_KG_FACTOR: Double = LBS_PER_KG

    /** "Just change unit" to Lbs keeps the displayed number: stored kg × 0.45359… (= 1 ÷ 2.20462, Detail §5). */
    const val KEEP_NUMBER_TO_LBS_FACTOR: Double = 1.0 / LBS_PER_KG

    /** Body measurements convert centimetres to inches with this factor (Detail §10). */
    const val INCHES_PER_CM: Double = 0.393701

    private const val DECIMALS_SCALE = 100.0
    private const val NOISE_SCALE = 1e6
    private const val HALF = 0.5

    fun kgToLbs(kg: Double): Double = kg * LBS_PER_KG

    fun lbsToKg(lbs: Double): Double = lbs / LBS_PER_KG

    /**
     * Rounds to two decimals, half away from zero. Binary floating-point noise is removed first, so 1.005 rounds to
     * 1.01 as written, not to 1.00 as its nearest double (1.00499…) would.
     */
    fun roundForStorage(value: Double): Double {
        val scaled = round(value * DECIMALS_SCALE * NOISE_SCALE) / NOISE_SCALE
        val rounded = if (scaled >= 0) floor(scaled + HALF) else -floor(-scaled + HALF)
        return rounded / DECIMALS_SCALE
    }

    /** [value] to 2 decimals as a whole number of hundredths, for exact comparisons (Detail §7, §12). */
    fun hundredths(value: Double): Long = round(roundForStorage(value) * DECIMALS_SCALE).toLong()

    fun toMetres(distance: Double, unit: DistanceUnit): Double = distance * unit.metres

    fun convertDistance(distance: Double, from: DistanceUnit, to: DistanceUnit): Double =
        if (from == to) distance else toMetres(distance, from) / to.metres

    /**
     * Reads one non-negative decimal number typed by the user. Accepts the locale's [decimalSeparator] and always
     * `.` too (some number keyboards only offer `.`). Grouping separators, signs and more than one separator are
     * refused, so `1,000.5` is not silently read as something else. Digits may be any script's decimal digits, as
     * locales such as `ar-EG` show and type them (`٦٢٫٥`, FR-005). Returns null for anything else.
     */
    fun parseDecimal(text: String, decimalSeparator: Char): Double? {
        val trimmed = text.trim()
        val separators = trimmed.count { it == '.' || it == decimalSeparator }
        val valid = trimmed.isNotEmpty() &&
            trimmed.any { it.isDecimalDigit() } &&
            separators <= 1 &&
            trimmed.all { it.isDecimalDigit() || it == '.' || it == decimalSeparator }
        if (!valid) return null
        val normalised = trimmed
            .map { if (it.isDecimalDigit()) '0' + it.digitToInt() else it }
            .joinToString("")
            .replace(decimalSeparator, '.')
        return (if (normalised.startsWith('.')) "0$normalised" else normalised.removeSuffix(".")).toDoubleOrNull()
    }

    /** Text for storage and exports: two decimals at most, `.` as the separator, no trailing zeros (`100`, `62.5`). */
    fun formatForStorage(value: Double): String {
        val cents = round(roundForStorage(value) * DECIMALS_SCALE).toLong()
        val sign = if (cents < 0) "-" else ""
        val absolute = if (cents < 0) -cents else cents
        val whole = absolute / DECIMALS_SCALE.toLong()
        val fraction = (absolute % DECIMALS_SCALE.toLong()).toString().padStart(2, '0').trimEnd('0')
        return if (fraction.isEmpty()) "$sign$whole" else "$sign$whole.$fraction"
    }

    /** A decimal digit in any script (Unicode `Nd`); `digitToInt` gives its value. */
    private fun Char.isDecimalDigit(): Boolean = digitToIntOrNull() != null
}
