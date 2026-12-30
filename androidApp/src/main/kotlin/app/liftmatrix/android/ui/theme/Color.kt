package app.liftmatrix.android.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

// Material 3 colour roles, both themes (docs/design/tokens.md, "Colour · Material 3 roles"). Change values there
// first. Light uses Volt (primary) only as a fill: see IronComponentColors for components that would draw it as text.

internal val Volt = Color(0xFFC5F23A)
internal val OnVolt = Color(0xFF172000)

internal val DarkColorScheme: ColorScheme = darkColorScheme(
    primary = Volt,
    onPrimary = OnVolt,
    primaryContainer = Color(0xFF2E3A05),
    onPrimaryContainer = Color(0xFFDDF98A),
    secondary = Color(0xFFA48BFF),
    onSecondary = Color(0xFF1E0B5C),
    secondaryContainer = Color(0xFF3A2A85),
    onSecondaryContainer = Color(0xFFE7E0FF),
    tertiary = Color(0xFFC5CCD8),
    onTertiary = Color(0xFF1B1E23),
    tertiaryContainer = Color(0xFF2D323A),
    onTertiaryContainer = Color(0xFFF1F2F4),
    error = Color(0xFFFF7A5C),
    onError = Color(0xFF3A0A00),
    errorContainer = Color(0xFF5C1A0A),
    onErrorContainer = Color(0xFFFFDBD1),
    background = Color(0xFF0D0E11),
    onBackground = Color(0xFFF1F2F4),
    surface = Color(0xFF0D0E11),
    onSurface = Color(0xFFF1F2F4),
    surfaceVariant = Color(0xFF2D323A),
    onSurfaceVariant = Color(0xFFA8AEB9),
    surfaceDim = Color(0xFF0D0E11),
    surfaceBright = Color(0xFF2D323A),
    surfaceContainerLowest = Color(0xFF08090B),
    surfaceContainerLow = Color(0xFF15171B),
    surfaceContainer = Color(0xFF1B1E23),
    surfaceContainerHigh = Color(0xFF23272E),
    surfaceContainerHighest = Color(0xFF2D323A),
    outline = Color(0xFF6E7581),
    outlineVariant = Color(0xFF2D323A),
    inverseSurface = Color(0xFFF1F2F4),
    inverseOnSurface = Color(0xFF1B1E23),
    inversePrimary = OnVolt,
    scrim = Color(0xFF000000),
    surfaceTint = Color(0xFF0D0E11),
)

internal val LightColorScheme: ColorScheme = lightColorScheme(
    primary = Volt,
    onPrimary = OnVolt,
    primaryContainer = Color(0xFFE3F7A6),
    onPrimaryContainer = Color(0xFF1F2A00),
    secondary = Color(0xFF5B3FD6),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE9E3FF),
    onSecondaryContainer = Color(0xFF23126B),
    tertiary = Color(0xFF3E4654),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFDCE0E6),
    onTertiaryContainer = Color(0xFF121418),
    error = Color(0xFFC23B17),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDBD1),
    onErrorContainer = Color(0xFF3A0A00),
    background = Color(0xFFEFF1F4),
    onBackground = Color(0xFF121418),
    surface = Color(0xFFEFF1F4),
    onSurface = Color(0xFF121418),
    surfaceVariant = Color(0xFFDCE0E6),
    onSurfaceVariant = Color(0xFF4A505B),
    surfaceDim = Color(0xFFDCE0E6),
    surfaceBright = Color(0xFFF7F8FA),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF7F8FA),
    surfaceContainer = Color(0xFFECEEF1),
    surfaceContainerHigh = Color(0xFFE6E9EE),
    surfaceContainerHighest = Color(0xFFDCE0E6),
    outline = Color(0xFF737A86),
    outlineVariant = Color(0xFFDCE0E6),
    inverseSurface = Color(0xFF2D323A),
    inverseOnSurface = Color(0xFFF1F2F4),
    inversePrimary = Volt,
    scrim = Color(0xFF000000),
    surfaceTint = Color(0xFFEFF1F4),
)

/** Scrim alpha over dialogs and sheets: 62 % dark, 45 % light. */
internal const val DARK_SCRIM_ALPHA = 0.62f
internal const val LIGHT_SCRIM_ALPHA = 0.45f
