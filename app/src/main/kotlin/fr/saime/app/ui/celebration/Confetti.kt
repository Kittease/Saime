package fr.saime.app.ui.celebration

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import fr.saime.app.ui.theme.SaimeTheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private const val DURATION_MILLIS = 1_900
private const val FADE_FROM = 0.7f
private val ParticleLength = 11.dp

/** Vitesses et chute en fraction de la hauteur, pour le même effet sur toute taille d'écran. */
private class Particle(random: Random) {
    private val angle = random.nextDouble(PI, 2 * PI)
    private val speed = 0.35f + random.nextFloat() * 0.75f
    val velocityX = cos(angle).toFloat() * speed * 0.55f
    val velocityY = sin(angle).toFloat() * speed
    val spin = (random.nextFloat() - 0.5f) * 1_400f
    val scale = 0.6f + random.nextFloat() * 0.6f
    val round = random.nextInt(3) == 0
    val color = random.nextInt(Int.MAX_VALUE)
}

/**
 * Une gerbe de confettis, une seule fois, depuis [originY] (fraction de la hauteur). Décorative : elle laisse passer
 * les appuis, et disparaît si les animations sont réduites.
 */
@Composable
internal fun Confetti(count: Int, originY: Float, modifier: Modifier = Modifier) {
    if (SaimeTheme.motion.reduced) return
    val colors = with(SaimeTheme.colors) { listOf(sprout, coral, sun, CelebrationPalette.Ice) }
    val particles = remember(count) { Random(count).let { random -> List(count) { Particle(random) } } }
    val time = remember { Animatable(0f) }
    LaunchedEffect(Unit) { time.animateTo(1f, tween(DURATION_MILLIS, easing = LinearEasing)) }
    Canvas(modifier) {
        val t = time.value
        if (t < 1f) particles.forEach { drawParticle(it, t, originY, colors) }
    }
}

private fun DrawScope.drawParticle(particle: Particle, t: Float, originY: Float, colors: List<Color>) {
    val center = Offset(
        x = size.width / 2 + particle.velocityX * t * size.height,
        y = size.height * (originY + particle.velocityY * t + GRAVITY * t * t),
    )
    val length = ParticleLength.toPx() * particle.scale
    val piece = if (particle.round) Size(length * 0.7f, length * 0.7f) else Size(length, length * 0.5f)
    rotate(particle.spin * t, center) {
        drawRoundRect(
            color = colors[particle.color % colors.size],
            topLeft = center - Offset(piece.width / 2, piece.height / 2),
            size = piece,
            cornerRadius = CornerRadius(if (particle.round) piece.width else length * 0.12f),
            alpha = if (t < FADE_FROM) 1f else 1f - (t - FADE_FROM) / (1f - FADE_FROM),
        )
    }
}

private const val GRAVITY = 1.15f
