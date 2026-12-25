package fr.saime.app.ui.today

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import fr.saime.app.ui.theme.SaimeTheme
import kotlin.math.PI
import kotlin.math.sin

private const val LOOP_MILLIS = 3_200

/** Une étincelle : sa place et sa taille en part du carré de la mascotte, son décalage dans la boucle. */
private class Sparkle(val x: Float, val y: Float, val size: Float, val phase: Float)

private val Sparkles = listOf(
    Sparkle(x = 0.08f, y = 0.30f, size = 0.07f, phase = 0f),
    Sparkle(x = 0.24f, y = 0.09f, size = 0.05f, phase = 0.55f),
    Sparkle(x = 0.80f, y = 0.10f, size = 0.08f, phase = 0.3f),
    Sparkle(x = 0.95f, y = 0.40f, size = 0.05f, phase = 0.8f),
    Sparkle(x = 0.04f, y = 0.66f, size = 0.05f, phase = 0.4f),
    Sparkle(x = 0.93f, y = 0.72f, size = 0.06f, phase = 0.1f),
)

/**
 * Journée parfaite : un halo de soleil et des étincelles autour de la mascotte, en plus de son humeur radieuse
 * (conception §5). Animations réduites : les étincelles sont fixes.
 */
@Composable
internal fun Modifier.perfectHalo(): Modifier {
    val sun = SaimeTheme.colors.sun
    val loop by animatedLoop()
    return drawBehind {
        drawCircle(
            Brush.radialGradient(
                0f to sun.copy(alpha = 0.55f),
                0.6f to sun.copy(alpha = 0.22f),
                1f to sun.copy(alpha = 0f),
                center = center,
                radius = size.minDimension * 0.6f,
            ),
            radius = size.minDimension * 0.6f,
        )
        Sparkles.forEach { drawSparkle(it, loop, sun) }
    }
}

@Composable
private fun animatedLoop(): State<Float> {
    if (SaimeTheme.motion.reduced) return rememberUpdatedState(0f)
    return rememberInfiniteTransition(label = "halo").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(LOOP_MILLIS, easing = LinearEasing)),
        label = "sparkles",
    )
}

/** Étoile à quatre branches, qui grandit et rétrécit sans jamais disparaître. */
private fun DrawScope.drawSparkle(sparkle: Sparkle, loop: Float, color: Color) {
    val pulse = 0.75f + 0.25f * sin((loop + sparkle.phase) * 2 * PI).toFloat()
    val radius = size.minDimension * sparkle.size * pulse
    val center = Offset(size.width * sparkle.x, size.height * sparkle.y)
    val star = Path().apply {
        moveTo(center.x, center.y - radius)
        quadraticTo(center.x, center.y, center.x + radius, center.y)
        quadraticTo(center.x, center.y, center.x, center.y + radius)
        quadraticTo(center.x, center.y, center.x - radius, center.y)
        quadraticTo(center.x, center.y, center.x, center.y - radius)
        close()
    }
    drawPath(star, color)
}
