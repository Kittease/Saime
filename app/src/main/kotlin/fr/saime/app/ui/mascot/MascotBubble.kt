package fr.saime.app.ui.mascot

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import fr.saime.app.ui.theme.Dimens
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing

private val TailWidth = Spacing.md
private val TailHeight = Spacing.xl

/** Bulle de dialogue, à placer à droite de la mascotte : sa pointe est à gauche, à mi-hauteur. */
@Composable
fun MascotBubble(text: String, modifier: Modifier = Modifier) {
    val colors = SaimeTheme.colors
    Text(
        text = text,
        modifier = modifier
            .background(colors.surface, BubbleShape)
            .border(Dimens.border, colors.outline, BubbleShape)
            .padding(start = TailWidth)
            .padding(horizontal = Spacing.lg, vertical = Spacing.md),
        color = colors.text,
        style = MaterialTheme.typography.bodyLarge,
    )
}

/** Rectangle arrondi prolongé d'une pointe à gauche. */
private object BubbleShape : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        with(density) {
            val tailWidth = TailWidth.toPx()
            val halfTail = TailHeight.toPx() / 2
            val corner = Dimens.cardCorner.toPx().coerceAtMost(size.height / 2)
            val middle = size.height / 2
            val body = Path().apply {
                addRoundRect(RoundRect(tailWidth, 0f, size.width, size.height, CornerRadius(corner)))
            }
            val tail = Path().apply {
                // Un peu à l'intérieur du corps, pour que l'union ne laisse pas de trait entre les deux.
                moveTo(tailWidth * 1.5f, middle - halfTail)
                lineTo(tailWidth, middle - halfTail * 0.7f)
                quadraticTo(tailWidth * 0.6f, middle, 0f, middle + halfTail * 0.4f)
                quadraticTo(tailWidth * 0.7f, middle + halfTail * 0.5f, tailWidth, middle + halfTail * 0.7f)
                lineTo(tailWidth * 1.5f, middle + halfTail)
                close()
            }
            Outline.Generic(Path.combine(PathOperation.Union, body, tail))
        }
}
