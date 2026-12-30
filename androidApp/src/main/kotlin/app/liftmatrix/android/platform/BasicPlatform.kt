package app.liftmatrix.android.platform

import app.liftmatrix.core.domain.units.Units
import app.liftmatrix.core.platform.Clock
import app.liftmatrix.core.platform.NameResolver
import app.liftmatrix.core.platform.NumberFormatter
import kotlinx.datetime.TimeZone
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.time.Instant

/** System clock in the device's current time zone. */
class SystemClock : Clock {
    override fun now(): Instant = kotlin.time.Clock.System.now()
    override fun timeZone(): TimeZone = TimeZone.currentSystemDefault()
}

/**
 * v1 names: the stored English name, with no string resources (FR-020b, research R11). A translation release can
 * look up `builtin_<kind>_<key>` here first and fall back to the stored name, without changing any caller.
 */
class StoredNameResolver : NameResolver {
    override fun categoryName(name: String, builtinKey: String?): String = name
    override fun exerciseName(name: String, builtinKey: String?): String = name
    override fun measurementName(name: String, builtinKey: String?): String = name
}

/**
 * Locale number entry and display (FR-092): `62,5` reads as 62.5 in a comma-decimal locale. [localeProvider] is
 * read on every call, so a locale change while the app runs is picked up.
 */
class LocaleNumberFormatter(
    private val localeProvider: () -> Locale = { Locale.getDefault(Locale.Category.FORMAT) },
) : NumberFormatter {
    override val decimalSeparator: Char
        get() = DecimalFormatSymbols.getInstance(localeProvider()).decimalSeparator

    override fun parse(text: String): Double? = Units.parseDecimal(text, decimalSeparator)

    override fun format(value: Double, maxDecimals: Int, minDecimals: Int): String =
        DecimalFormat.getInstance(localeProvider()).apply {
            minimumFractionDigits = minDecimals
            maximumFractionDigits = maxDecimals
            isGroupingUsed = false
        }.format(value)
}
