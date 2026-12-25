package fr.saime.app.ui.focus

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import fr.saime.app.R
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.domain.engine.focus.FocusStatus

/** Parts du diamètre : l'anneau garde ses proportions quelle que soit la place. */
private const val STROKE_PART = 0.045f
private const val LEAF_PART = 0.1f

/** La feuille part de la pointe de la tige, vers l'avant et vers l'extérieur. */
private const val LEAF_ANGLE = 40f

private const val FULL_TURN = 360f
private const val TOP_ANGLE = -90f

/** « 24:59 » en Nunito fait 2,6 fois sa hauteur : il occupe ainsi presque toute la largeur de l'anneau. */
private const val TIME_PART = 0.29f

/**
 * L'anneau du minuteur, qui prend toute la place offerte. Avec une [leaf], c'est une tige qui pousse et fait le tour
 * pendant le focus. [content] reçoit le diamètre et se place au centre.
 *
 * Il se remplit une fois à l'apparition, puis avance d'un cran par seconde sans animation : rien ne bouge à l'écran
 * pendant qu'on travaille.
 */
@Composable
internal fun FocusRing(
    progress: Float,
    color: Color,
    modifier: Modifier = Modifier,
    leaf: Color? = null,
    content: @Composable BoxScope.(diameter: Dp) -> Unit,
) {
    val motion = SaimeTheme.motion
    val track = SaimeTheme.colors.outline
    val shown = remember { Animatable(if (motion.reduced) progress else 0f) }
    val filled = remember { booleanArrayOf(motion.reduced) }
    LaunchedEffect(progress) {
        if (filled[0]) {
            shown.snapTo(progress)
        } else {
            shown.animateTo(progress, motion.progress())
            filled[0] = true
        }
    }
    val path = remember { leafPath() }
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val diameter = minOf(maxWidth, maxHeight)
        Box(
            Modifier
                .size(diameter)
                .semantics { progressBarRangeInfo = ProgressBarRangeInfo(progress, 0f..1f) },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize()) { drawRing(shown.value.coerceIn(0f, 1f), color, track, leaf, path) }
            content(diameter)
        }
    }
}

private fun DrawScope.drawRing(part: Float, color: Color, track: Color, leaf: Color?, path: Path) {
    val stroke = Stroke(size.width * STROKE_PART, cap = StrokeCap.Round)
    val leafLength = size.width * LEAF_PART
    // La place de la feuille est gardée même sans elle : l'anneau ne change pas de taille d'une vue à l'autre.
    val inset = leafLength * 0.75f + stroke.width / 2
    val arcSize = Size(size.width - 2 * inset, size.height - 2 * inset)
    val topLeft = Offset(inset, inset)
    drawArc(track, 0f, FULL_TURN, useCenter = false, topLeft, arcSize, style = stroke)
    val sweep = part * FULL_TURN
    if (sweep > 0f) drawArc(color, TOP_ANGLE, sweep, useCenter = false, topLeft, arcSize, style = stroke)
    if (leaf == null) return
    withTransform({
        rotate(sweep)
        translate(left = size.width / 2, top = inset)
        rotate(LEAF_ANGLE, pivot = Offset.Zero)
        scale(leafLength, leafLength, pivot = Offset.Zero)
    }) { drawPath(path, leaf) }
}

/** La feuille en cœur du logo (`ic_notification`), haute de 1, la pointe à l'origine. */
private fun leafPath() = Path().apply {
    moveTo(0f, 0f)
    cubicTo(-0.15f, -0.18f, -0.56f, -0.42f, -0.56f, -0.7f)
    cubicTo(-0.56f, -0.9f, -0.42f, -1f, -0.28f, -1f)
    cubicTo(-0.14f, -1f, -0.04f, -0.92f, 0f, -0.8f)
    cubicTo(0.04f, -0.92f, 0.14f, -1f, 0.28f, -1f)
    cubicTo(0.42f, -1f, 0.56f, -0.9f, 0.56f, -0.7f)
    cubicTo(0.56f, -0.42f, 0.15f, -0.18f, 0f, 0f)
    close()
}

/** Le temps restant, à la taille de l'anneau : la taille de police du système ne le fait pas déborder. */
@Composable
internal fun RingCountdown(status: FocusStatus, diameter: Dp, modifier: Modifier = Modifier) =
    Countdown(status, height = diameter * TIME_PART, modifier)

@Composable
internal fun Countdown(status: FocusStatus, height: Dp, modifier: Modifier = Modifier) {
    val description = stringResource(
        R.string.focus_remaining_description,
        (status.shownSeconds / 60).toInt(),
        (status.shownSeconds % 60).toInt(),
    )
    val size = with(LocalDensity.current) { height.toSp() }
    Text(
        text = status.countdown,
        modifier = modifier.clearAndSetSemantics { contentDescription = description },
        color = SaimeTheme.colors.text,
        style = MaterialTheme.typography.displayLarge.copy(fontSize = size, lineHeight = size),
        maxLines = 1,
        softWrap = false,
    )
}
