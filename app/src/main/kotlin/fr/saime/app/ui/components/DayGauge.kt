package fr.saime.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import fr.saime.app.R
import fr.saime.app.ui.theme.Dimens
import fr.saime.app.ui.theme.SaimeTheme

/**
 * Jauge de la journée : un segment par objectif actif et un repère après le seuil de validation. Les
 * segments au-delà du seuil se remplissent en jaune soleil : ils mènent à la journée parfaite.
 */
@Composable
fun DayGauge(
    metCount: Int,
    threshold: Int,
    activeCount: Int,
    modifier: Modifier = Modifier,
) {
    val colors = SaimeTheme.colors
    val shown by animatedProgress(metCount.toFloat())
    val description = 
        pluralStringResource(R.plurals.day_gauge_description, metCount, metCount, activeCount, threshold)
    Canvas(
        modifier
            .fillMaxWidth()
            .height(Dimens.gaugeHeight + Dimens.gaugeMarkerOverhang * 2)
            .semantics { contentDescription = description },
    ) {
        if (activeCount <= 0) return@Canvas
        val gap = Dimens.gaugeGap.toPx()
        val markerWidth = Dimens.gaugeMarkerWidth.toPx()
        val overhang = Dimens.gaugeMarkerOverhang.toPx()
        val barHeight = Dimens.gaugeHeight.toPx()
        val markerAfter = threshold.coerceIn(1, activeCount)
        // Le repère occupe sa largeur et un espace de plus, qu'il soit entre deux segments ou au bout.
        val segmentWidth = (size.width - gap * activeCount - markerWidth) / activeCount

        var x = 0f
        for (index in 0 until activeCount) {
            val filled = (shown - index).coerceIn(0f, 1f)
            val fill = if (index < markerAfter) colors.sprout else colors.sun
            drawRoundRect(
                color = lerp(colors.outline, fill, filled),
                topLeft = Offset(x, overhang),
                size = Size(segmentWidth, barHeight),
                cornerRadius = CornerRadius(barHeight / 2),
            )
            x += segmentWidth + gap
            if (index + 1 == markerAfter) {
                drawRoundRect(
                    color = if (metCount >= markerAfter) colors.sproutDeep else colors.textMuted,
                    topLeft = Offset(x, 0f),
                    size = Size(markerWidth, size.height),
                    cornerRadius = CornerRadius(markerWidth / 2),
                )
                x += markerWidth + gap
            }
        }
    }
}
