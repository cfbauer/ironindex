package app.liftmatrix.android.ui.format

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.res.stringResource
import app.liftmatrix.android.R
import app.liftmatrix.core.platform.NumberFormatter
import java.util.Locale

// Numbers and joins for labels and spoken text: the digits and separators come from the locale and the string
// resources, never from the code (FR-005).

/** A whole number in [locale]'s digits, ungrouped like [NumberFormatter.format]: counts, reps, set numbers. */
fun formatWhole(value: Long, locale: Locale): String = String.format(locale, "%d", value)

@Composable
@ReadOnlyComposable
fun wholeNumber(value: Int): String = formatWhole(value.toLong(), currentLocale())

@Composable
@ReadOnlyComposable
fun wholeNumber(value: Long): String = formatWhole(value, currentLocale())

/** Parts of one label or line, joined with the list separator ("Thursday, November 19, Back"). */
@Composable
@ReadOnlyComposable
fun listText(parts: List<String>): String = parts.joinToString(stringResource(R.string.separator_list))

/** Parts of a summary line, joined with the middle dot ("3 sets · 1 planned"). */
@Composable
@ReadOnlyComposable
fun dotText(parts: List<String>): String = parts.joinToString(stringResource(R.string.separator_dot))

/** A number and its unit ("62.5 kg"), or the number alone. */
@Composable
@ReadOnlyComposable
fun valueWithUnit(value: String, unit: String?): String =
    if (unit == null) value else stringResource(R.string.value_with_unit, value, unit)
