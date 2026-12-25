package app.liftmatrix.android.ui.theme

import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CheckboxColors
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DatePickerColors
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButtonColors
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.SliderColors
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.TimeInputColors
import androidx.compose.material3.TimeInputDefaults
import androidx.compose.material3.TimePickerColors
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable

/**
 * The Lift Matrix theme. [darkTheme] follows the `app_theme` preference (Light by default, Detail §14), not the system
 * setting.
 */
@Composable
fun LiftMatrixTheme(darkTheme: Boolean, content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalIronColors provides if (darkTheme) DarkIronColors else LightIronColors,
        LocalIronNumerals provides IronNumeralStyles,
    ) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
            typography = IronTypography,
            shapes = IronMaterialShapes,
            content = content,
        )
    }
}

/** Lift Matrix tokens alongside `MaterialTheme`. */
object IronTheme {
    val colors: IronColors
        @Composable @ReadOnlyComposable
        get() = LocalIronColors.current

    val numerals: IronNumerals
        @Composable @ReadOnlyComposable
        get() = LocalIronNumerals.current

    val spacing: IronSpacing get() = IronSpacing
    val shapes: IronShapes get() = IronShapes
}

/**
 * Component colours that respect the light-theme rule: Volt is a fill only, never text or lines (tokens.md). Material
 * draws `primary` as content in text buttons, switches, radios, sliders, text-field focus and pickers; in light those
 * use `onSurface` instead. Use these instead of the Material defaults for those components.
 */
object IronComponentColors {
    @Composable
    fun textButton(): ButtonColors {
        val scheme = MaterialTheme.colorScheme
        val content = if (IronTheme.colors.isDark) scheme.primary else scheme.onSurface
        return ButtonDefaults.textButtonColors(contentColor = content)
    }

    @Composable
    fun checkbox(): CheckboxColors {
        val iron = IronTheme.colors
        return CheckboxDefaults.colors(
            checkedColor = iron.tickFill,
            uncheckedColor = iron.tickUnticked,
            checkmarkColor = iron.tickCheck,
        )
    }

    @Composable
    fun switch(): SwitchColors {
        val scheme = MaterialTheme.colorScheme
        return if (IronTheme.colors.isDark) {
            SwitchDefaults.colors()
        } else {
            SwitchDefaults.colors(
                checkedTrackColor = scheme.onSurface,
                checkedThumbColor = scheme.primary,
                checkedIconColor = scheme.onPrimary,
                checkedBorderColor = scheme.onSurface,
            )
        }
    }

    @Composable
    /** A chosen radio is onSurface in both themes, as the Routines comp draws Edit sets' options. */
    fun radioButton(): RadioButtonColors {
        val scheme = MaterialTheme.colorScheme
        return RadioButtonDefaults.colors(selectedColor = scheme.onSurface, unselectedColor = scheme.outline)
    }

    @Composable
    fun slider(): SliderColors {
        val scheme = MaterialTheme.colorScheme
        if (IronTheme.colors.isDark) return SliderDefaults.colors()
        return SliderDefaults.colors(
            thumbColor = scheme.onSurface,
            activeTrackColor = scheme.onSurface,
            activeTickColor = scheme.surface,
        )
    }

    @Composable
    fun outlinedTextField(): TextFieldColors {
        val scheme = MaterialTheme.colorScheme
        if (IronTheme.colors.isDark) return OutlinedTextFieldDefaults.colors()
        return OutlinedTextFieldDefaults.colors(
            focusedBorderColor = scheme.onSurface,
            focusedLabelColor = scheme.onSurface,
            cursorColor = scheme.onSurface,
        )
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    fun datePicker(): DatePickerColors {
        val scheme = MaterialTheme.colorScheme
        if (IronTheme.colors.isDark) return DatePickerDefaults.colors()
        return DatePickerDefaults.colors(
            selectedDayContainerColor = scheme.primary,
            selectedDayContentColor = scheme.onPrimary,
            todayContentColor = scheme.onSurface,
            todayDateBorderColor = scheme.onSurface,
            selectedYearContainerColor = scheme.primary,
            selectedYearContentColor = scheme.onPrimary,
        )
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    fun timePicker(): TimePickerColors {
        val scheme = MaterialTheme.colorScheme
        if (IronTheme.colors.isDark) return TimePickerDefaults.colors()
        return TimePickerDefaults.colors(
            selectorColor = scheme.onSurface,
            timeSelectorSelectedContainerColor = scheme.primaryContainer,
            timeSelectorSelectedContentColor = scheme.onPrimaryContainer,
            periodSelectorSelectedContainerColor = scheme.primaryContainer,
            periodSelectorSelectedContentColor = scheme.onPrimaryContainer,
        )
    }

    /** [timePicker]'s colours for typed time entry, used at large font sizes. */
    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    fun timeInput(): TimeInputColors {
        val scheme = MaterialTheme.colorScheme
        val defaults = TimeInputDefaults.colors()
        if (IronTheme.colors.isDark) return defaults
        return defaults.copy(
            periodSelectorSelectedContainerColor = scheme.primaryContainer,
            periodSelectorSelectedContentColor = scheme.onPrimaryContainer,
            timeTextFieldColors = defaults.timeTextFieldColors.copy(
                focusedIndicatorColor = scheme.onSurface,
                cursorColor = scheme.onSurface,
            ),
        )
    }
}
