package app.ironindex.android.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** IronIndex colour tokens beyond the Material roles (docs/design/tokens.md, "Colour · IronIndex tokens"). */
@Immutable
data class IronColors(
    val isDark: Boolean,
    val ironCard: Color,
    val onVolt: Color,
    val navIndicator: Color,
    val tabIndicator: Color,
    val rowSelectedOutline: Color,
    val uvText: Color,
    val prContainer: Color,
    val prText: Color,
    val plannedOutline: Color,
    val plannedLabel: Color,
    val tickFill: Color,
    val tickCheck: Color,
    val tickOutline: Color,
    val tickUnticked: Color,
    val commentEmpty: Color,
    val commentFilled: Color,
    val changeGood: Color,
    val changeBad: Color,
    val changeNeutral: Color,
    val chartGoal: Color,
    val chartTrend: Color,
    val chartGrid: Color,
    val chartAxisText: Color,
    val calToday: Color,
    val calSelectedFill: Color,
    val calSelectedEdge: Color,
    val calWorkoutRing: Color,
    val calFilterActive: Color,
    /** Main option card fill; its title, text and icon circle are [onVolt] (tokens.md "Option cards"). */
    val dialogOptionMain: Color,
    /** Destructive option card outline, 1.5 dp, with an errorContainer icon circle. */
    val dialogOptionDestructive: Color,
    /** Progress bar track (decorative). */
    val progressTrack: Color,
    /** Progress bar fill, 6 dp. Light uses onSurface: Volt on a light track is under 3 : 1. */
    val progressIndicator: Color,
    /** The rest-timer pill's time gone: a bar from its start edge over primaryContainer (decorative). */
    val timerElapsed: Color,
    val chartSeries: List<Color>,
    /** 3 dp focus outline, 2 dp offset (tokens.md, Motion and states). */
    val focusRing: Color,
    /** Pressed / focused state layer colour on a Volt fill. */
    val voltStateLayer: Color,
)

internal val DarkIronColors = IronColors(
    isDark = true,
    ironCard = Color(0xFF1B1E23),
    onVolt = OnVolt,
    navIndicator = Volt,
    tabIndicator = Volt,
    rowSelectedOutline = Volt,
    uvText = Color(0xFFA48BFF),
    prContainer = Color(0xFF3A2A85),
    prText = Color(0xFFE7E0FF),
    plannedOutline = Color(0xFF6E7581),
    plannedLabel = Color(0xFFA8AEB9),
    tickFill = Volt,
    tickCheck = OnVolt,
    tickOutline = Volt,
    tickUnticked = Color(0xFF6E7581),
    commentEmpty = Color(0xFFA8AEB9),
    commentFilled = Color(0xFFA48BFF),
    changeGood = Color(0xFF5EDC9A),
    changeBad = Color(0xFFFF8AB8),
    changeNeutral = Color(0xFFA8AEB9),
    chartGoal = Color(0xFFA48BFF),
    chartTrend = Color(0xFFA8AEB9),
    chartGrid = Color(0xFF2D323A),
    chartAxisText = Color(0xFFA8AEB9),
    calToday = Color(0xFFF1F2F4),
    calSelectedFill = Volt,
    calSelectedEdge = Volt,
    calWorkoutRing = Color(0xFFA8AEB9),
    calFilterActive = Volt,
    dialogOptionMain = Volt,
    dialogOptionDestructive = Color(0xFFFF7A5C),
    progressTrack = Color(0xFF2D323A),
    progressIndicator = Volt,
    timerElapsed = Color(0xFF4F6117),
    chartSeries = listOf(
        Color(0xFFC5F23A), Color(0xFFA48BFF), Color(0xFF5FD4E8), Color(0xFFFF9E6B), Color(0xFFFFD54F),
        Color(0xFF4DD0A1), Color(0xFFFF8AB8), Color(0xFF8FB3FF), Color(0xFFE0E0E0), Color(0xFFD7A86E),
    ),
    focusRing = Volt,
    voltStateLayer = OnVolt,
)

internal val LightIronColors = IronColors(
    isDark = false,
    ironCard = Color(0xFFFFFFFF),
    onVolt = OnVolt,
    navIndicator = Volt,
    tabIndicator = Color(0xFF121418),
    rowSelectedOutline = Color(0xFF121418),
    uvText = Color(0xFF5B3FD6),
    prContainer = Color(0xFFE9E3FF),
    prText = Color(0xFF23126B),
    plannedOutline = Color(0xFF737A86),
    plannedLabel = Color(0xFF4A505B),
    tickFill = Volt,
    tickCheck = OnVolt,
    tickOutline = OnVolt,
    tickUnticked = Color(0xFF737A86),
    commentEmpty = Color(0xFF4A505B),
    commentFilled = Color(0xFF5B3FD6),
    changeGood = Color(0xFF187A45),
    changeBad = Color(0xFFB0245F),
    changeNeutral = Color(0xFF4A505B),
    chartGoal = Color(0xFF5B3FD6),
    chartTrend = Color(0xFF4A505B),
    chartGrid = Color(0xFFDCE0E6),
    chartAxisText = Color(0xFF4A505B),
    calToday = Color(0xFF121418),
    calSelectedFill = Volt,
    calSelectedEdge = OnVolt,
    calWorkoutRing = Color(0xFF4A505B),
    calFilterActive = Volt,
    dialogOptionMain = Volt,
    dialogOptionDestructive = Color(0xFFC23B17),
    progressTrack = Color(0xFFDCE0E6),
    progressIndicator = Color(0xFF121418),
    timerElapsed = Color(0xFFA6CC1F),
    chartSeries = listOf(
        Color(0xFF121418), Color(0xFF5B3FD6), Color(0xFF00788C), Color(0xFFB3501A), Color(0xFF3E6B8A),
        Color(0xFF187A45), Color(0xFFB0245F), Color(0xFF2F5BD3), Color(0xFF6B4E9B), Color(0xFF7A5230),
    ),
    focusRing = Color(0xFF121418),
    voltStateLayer = OnVolt,
)

/** Spacing and sizes (tokens.md, "Spacing and size"). */
@Immutable
object IronSpacing {
    val grid: Dp = 4.dp
    val screenMargin: Dp = 16.dp
    val cardPadding: Dp = 12.dp
    val setRowInset: Dp = 8.dp
    val cardGap: Dp = 12.dp
    val inCardRowGap: Dp = 4.dp
    val inCardBlockGap: Dp = 8.dp
    val setRowLogging: Dp = 52.dp
    val setRowHome: Dp = 34.dp
    val listRowOneLine: Dp = 56.dp
    val listRowTwoLines: Dp = 68.dp
    val appBar: Dp = 64.dp
    /**
     * Added before a top-level title with no navigation icon (Calendar, Settings), so it starts 20 dp from the edge
     * as designed. Material's TopAppBar starts it at 16.
     */
    val topLevelTitleInset: Dp = 4.dp
    val tabRow: Dp = 48.dp
    val navigationBar: Dp = 64.dp
    val workoutBar: Dp = 56.dp
    val primaryButton: Dp = 56.dp
    val secondaryButton: Dp = 48.dp
    val stepperButtonWidth: Dp = 64.dp
    val stepperButtonHeight: Dp = 56.dp
    /** Between a stepper's buttons and its number, and between restacked buttons. */
    val stepperGap: Dp = 10.dp
    val chipVisual: Dp = 36.dp
    val touchTarget: Dp = 48.dp
    val focusRingWidth: Dp = 3.dp
    val focusRingOffset: Dp = 2.dp
    val homeListBottomSpace: Dp = 96.dp
}

/** Font scale at which steppers restack below the number (tokens.md). */
const val STEPPER_RESTACK_FONT_SCALE: Float = 1.5f

internal val LocalIronColors = staticCompositionLocalOf { LightIronColors }
