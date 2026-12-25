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
import androidx.glance.layout.ContentScale
import androidx.glance.layout.size
import androidx.glance.unit.ColorProvider
import kotlin.math.PI
import kotlin.math.roundToInt

/*
 * Ce que Glance ne sait pas dessiner : des arcs, et une fraction de la largeur disponible. Les images sont blanches sur fond
 * transparent, puis teintées par le lanceur : elles suivent le thème sans redessin.
 */

/** La forme du cercle à morceaux. [opening] : l'ouverture laissée en bas pour l'étiquette, en degrés. */
internal data class CircleShape(val diameter: Dp, val stroke: Dp, val opening: Float)

/** Les morceaux [from] (compris) à [until] (exclu) d'un cercle qui en compte [pieces]. */
@Composable
internal fun CircleImage(
    shape: CircleShape,
    pieces: Int,
    from: Int,
    until: Int,
    color: ColorProvider,
    description: String? = null,
) {
    val density = LocalContext.current.resources.displayMetrics.density
    val image = remember(shape, pieces, from, until, density) {
        ImageProvider(circleBitmap(shape, pieces, from until until, density))
    }
    Image(image, description, GlanceModifier.size(shape.diameter), colorFilter = ColorFilter.tint(color))
}

internal fun circleBitmap(shape: CircleShape, pieces: Int, drawn: IntRange, density: Float): Bitmap {
    val diameter = shape.diameter.value * density
    val stroke = shape.stroke.value * density
    val sizePx = diameter.roundToInt()
    val bitmap = createBitmap(sizePx, sizePx)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = stroke
        strokeCap = Paint.Cap.ROUND
        color = Color.WHITE
    }
    val arcs = circleArcs(shape, pieces)
    val canvas = Canvas(bitmap)
    for (index in drawn) {
        canvas.drawArc(
            stroke / 2, stroke / 2, sizePx - stroke / 2, sizePx - stroke / 2,
            arcs.start(index), arcs.sweep, false, paint,
        )
    }
    return bitmap
}

/** Angles en degrés, dans le sens des aiguilles d'une montre à partir de 3 h, comme `Canvas.drawArc`. */
internal data class CircleArcs(val first: Float, val sweep: Float, val gap: Float) {
    fun start(index: Int): Float = first + index * (sweep + gap)
}

/** Le premier morceau part du bas à gauche, au bord de l'ouverture ; sans ouverture, du haut. */
internal fun circleArcs(shape: CircleShape, pieces: Int): CircleArcs {
    val turn = PI.toFloat() * (shape.diameter - shape.stroke).value
    // Un bout rond dépasse d'une demi-épaisseur de chaque côté : l'écart visible est PIECE_GAP.
    val gap = (shape.stroke.value + PIECE_GAP) / turn * FULL_TURN
    val opened = shape.opening > 0f
    val gaps = if (opened) pieces - 1 else pieces
    return CircleArcs(
        first = if (opened) BOTTOM_ANGLE + shape.opening / 2 else TOP_ANGLE,
        sweep = (FULL_TURN - shape.opening - gap * gaps) / pieces,
        gap = gap,
    )
}

/** Remplit la part [ratio] de la largeur que lui donne [modifier], quelle qu'elle soit. */
@Composable
internal fun LevelImage(ratio: Float, color: ColorProvider, modifier: GlanceModifier) {
    val image = remember(ratio) { ImageProvider(levelBitmap(ratio)) }
    Image(image, contentDescription = null, modifier, ContentScale.FillBounds, ColorFilter.tint(color))
}

/** Une ligne de pixels, étirée par le lanceur à la taille de la tuile. */
internal fun levelBitmap(ratio: Float): Bitmap {
    val bitmap = createBitmap(LEVEL_STEPS, 1)
    val filled = (ratio.coerceIn(0f, 1f) * LEVEL_STEPS).roundToInt()
    Canvas(bitmap).drawRect(0f, 0f, filled.toFloat(), 1f, Paint().apply { color = Color.WHITE })
    return bitmap
}

/** Taille en pixels d'une image de widget, à la densité de l'écran. */
@Px
internal fun Resources.px(size: Dp): Int = (size.value * displayMetrics.density).roundToInt()

private const val LEVEL_STEPS = 400

/** Écart visible entre deux morceaux, en dp. */
private const val PIECE_GAP = 4f
private const val BOTTOM_ANGLE = 90f
private const val TOP_ANGLE = -90f
private const val FULL_TURN = 360f
