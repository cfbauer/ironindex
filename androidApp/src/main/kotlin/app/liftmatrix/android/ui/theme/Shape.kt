package app.liftmatrix.android.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

// Material 3 Expressive shape steps (docs/design/tokens.md, "Shape").

internal val IronMaterialShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/** Shapes that Material's `Shapes` has no slot for. */
@Immutable
object IronShapes {
    /** Notices on a filled card, such as the copy flow's "Choose a date…" (Calendar design). */
    val notice: Shape = RoundedCornerShape(14.dp)

    /** Small variant frames. */
    val largeIncreased: Shape = RoundedCornerShape(20.dp)

    /** Cards: between largeIncreased and extraLarge. */
    val ironCard: Shape = RoundedCornerShape(24.dp)

    /** Bottom sheets round only their top corners. */
    val sheet: Shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

    /** Buttons, search bar, nav indicator, icon buttons, day circles, rest-timer pill. */
    val full: Shape = CircleShape
}
