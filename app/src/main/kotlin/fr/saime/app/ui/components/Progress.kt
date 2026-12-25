package fr.saime.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import fr.saime.app.ui.theme.Dimens
import fr.saime.app.ui.theme.RingSize
import fr.saime.app.ui.theme.SaimeTheme

private const val TOP_ANGLE = -90f
private const val FULL_TURN = 360f

/**
 * Valeur affichée d'une jauge : elle se remplit depuis zéro à la première apparition, puis suit [target].
 * Une jauge qui revient à l'écran (défilement) repart de sa dernière valeur. Animations réduites : toujours
 * [target], sans aucune image intermédiaire.
 */
@Composable
internal fun animatedProgress(target: Float): State<Float> {
    val motion = SaimeTheme.motion
    if (motion.reduced) return rememberUpdatedState(target)
    var shown by rememberSaveable { mutableFloatStateOf(0f) }
    LaunchedEffect(target) { shown = target }
    return animateFloatAsState(
        targetValue = shown,
        animationSpec = motion.progress(),
        label = "progress",
    )
}

/** Anneau de progression à bouts ronds ; [content] se place en son centre (icône, valeur). */
@Composable
fun ProgressRing(
    /** Part atteinte, bornée à 0..1. */
    progress: Float,
    color: Color,
    modifier: Modifier = Modifier,
    size: RingSize = RingSize.MEDIUM,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val target = progress.coerceIn(0f, 1f)
    val shown by animatedProgress(target)
    val track = SaimeTheme.colors.outline
    Box(
        modifier = modifier
            .size(size.diameter)
            .semantics { progressBarRangeInfo = ProgressBarRangeInfo(target, 0f..1f) },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = Stroke(size.stroke.toPx(), cap = StrokeCap.Round)
            val inset = stroke.width / 2
            val topLeft = Offset(inset, inset)
            val arcSize = Size(this.size.width - stroke.width, this.size.height - stroke.width)
            drawArc(track, 0f, FULL_TURN, useCenter = false, topLeft, arcSize, style = stroke)
            // Le ressort dépasse un peu sa cible : on borne pour ne pas faire deux tours ni reculer sous zéro.
            val sweep = shown.coerceIn(0f, 1f) * FULL_TURN
            if (sweep > 0f) drawArc(color, TOP_ANGLE, sweep, useCenter = false, topLeft, arcSize, style = stroke)
        }
        content()
    }
}

/** Barre de progression à bouts ronds. */
@Composable
fun ProgressBar(
    /** Part atteinte, bornée à 0..1. */
    progress: Float,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val target = progress.coerceIn(0f, 1f)
    val shown by animatedProgress(target)
    val track = SaimeTheme.colors.outline
    Canvas(
        modifier
            .fillMaxWidth()
            .height(Dimens.barHeight)
            .semantics { progressBarRangeInfo = ProgressBarRangeInfo(target, 0f..1f) },
    ) {
        val radius = CornerRadius(size.height / 2)
        drawRoundRect(track, cornerRadius = radius)
        val part = shown.coerceIn(0f, 1f)
        if (part > 0f) {
            // Jamais plus court que haut, pour garder deux bouts ronds.
            val width = (size.width * part).coerceAtLeast(size.height)
            drawRoundRect(color, size = Size(width, size.height), cornerRadius = radius)
        }
    }
}
