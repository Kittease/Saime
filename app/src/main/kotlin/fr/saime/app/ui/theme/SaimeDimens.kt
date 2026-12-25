package fr.saime.app.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Espacements entre éléments, multiples de 4 dp. */
object Spacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
}

/** Tailles propres aux composants. */
object Dimens {
    val cardCorner = 20.dp
    val buttonCorner = 16.dp

    /** Tranche des éléments qui s'écrasent à l'appui. */
    val edge = 4.dp
    val border = 2.dp

    /** Hauteur de la face d'un bouton, sans sa tranche. */
    val buttonHeight = 48.dp
    val chipHeight = 32.dp

    val iconSmall = 16.dp
    val icon = 24.dp
    val iconLarge = 40.dp

    val barHeight = 14.dp
    val gaugeHeight = 16.dp
    val gaugeGap = 4.dp
    val gaugeMarkerWidth = 4.dp

    /** Dépassement du repère du seuil, au-dessus et au-dessous de la jauge. */
    val gaugeMarkerOverhang = 5.dp

    /** Mascotte accompagnée de sa bulle. */
    val mascot = 128.dp
}

/** Tailles de l'anneau de progression, avec une épaisseur proportionnée. */
enum class RingSize(val diameter: Dp, val stroke: Dp) {
    SMALL(diameter = 40.dp, stroke = 6.dp),
    MEDIUM(diameter = 64.dp, stroke = 9.dp),
    LARGE(diameter = 176.dp, stroke = 20.dp),
}

internal val SaimeShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(Dimens.buttonCorner),
    large = RoundedCornerShape(Dimens.cardCorner),
    extraLarge = RoundedCornerShape(28.dp),
)

/** Puces, pastilles et médailles. */
val PillShape = CircleShape
