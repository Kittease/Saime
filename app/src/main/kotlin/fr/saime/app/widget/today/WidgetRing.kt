package fr.saime.app.widget.today

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.annotation.Px
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Dp
import androidx.core.graphics.createBitmap
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.size
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.unit.ColorProvider
import fr.saime.app.R
import fr.saime.app.ui.goal.common.missedLabel
import fr.saime.app.ui.theme.visuals
import fr.saime.app.widget.WidgetColors
import fr.saime.domain.engine.day.ringFill
import fr.saime.domain.model.GoalProgress
import fr.saime.domain.model.GoalStatus
import kotlin.math.roundToInt

/**
 * L'anneau d'un objectif, à sa couleur ; raté, il est plein et gris, comme sur l'écran Aujourd'hui. [accessLost] : la
 * mesure n'arrivera pas, faute d'autorisation, et un point d'exclamation remplace l'icône.
 */
@Composable
internal fun WidgetRing(progress: GoalProgress, diameter: Dp, accessLost: Boolean) {
    val resources = LocalContext.current.resources
    val sizePx = resources.px(diameter)
    val visuals = progress.goal.visuals
    val color = if (progress.status == GoalStatus.MISSED) WidgetColors.textMuted else ColorProvider(visuals.color)
    val description = resources.ringDescription(progress, accessLost)
    Box(
        modifier = GlanceModifier.size(diameter).semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        RingImage(fill = 1f, sizePx, diameter, WidgetColors.outline)
        if (progress.ringFill > 0f) RingImage(progress.ringFill, sizePx, diameter, color)
        Image(
            provider = ImageProvider(if (accessLost) R.drawable.ic_widget_alert else visuals.icon),
            contentDescription = null,
            modifier = GlanceModifier.size(diameter * ICON_SHARE),
            colorFilter = ColorFilter.tint(if (accessLost) WidgetColors.coral else color),
        )
    }
}

/** Teintée par le lanceur : l'image ne contient qu'une forme, et suit le thème sans redessin. */
@Composable
private fun RingImage(fill: Float, @Px sizePx: Int, diameter: Dp, color: ColorProvider) {
    val image = remember(fill, sizePx) { ImageProvider(ringBitmap(fill, sizePx)) }
    Image(image, contentDescription = null, GlanceModifier.size(diameter), colorFilter = ColorFilter.tint(color))
}

/** Arc à bouts ronds, blanc sur fond transparent, qui part du haut. */
internal fun ringBitmap(fill: Float, @Px sizePx: Int): Bitmap {
    val bitmap = createBitmap(sizePx, sizePx)
    val stroke = sizePx * STROKE_SHARE
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = stroke
        strokeCap = Paint.Cap.ROUND
        color = Color.WHITE
    }
    val end = sizePx - stroke / 2
    val sweep = fill.coerceIn(0f, 1f) * FULL_TURN
    Canvas(bitmap).drawArc(stroke / 2, stroke / 2, end, end, TOP_ANGLE, sweep, false, paint)
    return bitmap
}

/** Taille en pixels d'une image de widget, à la densité de l'écran. */
@Px
internal fun Resources.px(size: Dp): Int = (size.value * displayMetrics.density).roundToInt()

private fun Resources.ringDescription(progress: GoalProgress, accessLost: Boolean): String {
    val state = when {
        accessLost -> getString(R.string.today_status_no_access)
        progress.status == GoalStatus.MET -> getString(R.string.today_status_met)
        progress.status == GoalStatus.ON_TRACK -> getString(R.string.today_status_on_track)
        progress.status == GoalStatus.MISSED -> getString(progress.missedLabel)
        progress.status == GoalStatus.UNKNOWN -> getString(R.string.today_status_not_measured)
        else ->
            getString(R.string.widget_today_ring_percent, (progress.ringFill * PERCENT).toInt())
    }
    return getString(R.string.widget_today_ring, getString(progress.goal.visuals.label), state)
}

private const val STROKE_SHARE = 0.13f
private const val ICON_SHARE = 0.5f
private const val TOP_ANGLE = -90f
private const val FULL_TURN = 360f
private const val PERCENT = 100
