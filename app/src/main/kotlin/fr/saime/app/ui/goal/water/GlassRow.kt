package fr.saime.app.ui.goal.water

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import fr.saime.app.R
import fr.saime.app.ui.components.animatedProgress
import fr.saime.app.ui.theme.Dimens
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing
import fr.saime.app.ui.theme.visuals
import fr.saime.domain.engine.day.WaterDay
import fr.saime.domain.model.GoalId

private const val GLASSES_PER_LINE = 8
private val GlassWidth = 30.dp
private val GlassHeight = 38.dp

/** Part de la largeur que le fond du verre perd de chaque côté. */
private const val TAPER = 0.14f

/** Les verres du jour, sur plusieurs lignes s'il en faut plus de huit. */
@Composable
internal fun GlassRow(day: WaterDay, modifier: Modifier = Modifier) {
    val description = stringResource(R.string.water_glasses_description, day.fullGlasses, day.glasses.size)
    FlowRow(
        modifier.clearAndSetSemantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        maxItemsInEachRow = GLASSES_PER_LINE,
    ) {
        day.glasses.forEachIndexed { index, fill -> key(index) { Glass(fill) } }
    }
}

@Composable
private fun Glass(fill: Float) {
    val shown by animatedProgress(fill)
    val water = GoalId.WATER.visuals.color
    val outline = SaimeTheme.colors.outline
    Canvas(Modifier.size(GlassWidth, GlassHeight)) {
        val line = Dimens.border.toPx()
        val inset = line / 2
        val taper = size.width * TAPER
        val glass = Path().apply {
            moveTo(inset, inset)
            lineTo(inset + taper, size.height - inset)
            lineTo(size.width - inset - taper, size.height - inset)
            lineTo(size.width - inset, inset)
        }
        // Un verre vide reste visible sur la carte, dans les deux thèmes.
        drawPath(glass, outline)
        val level = size.height * shown.coerceIn(0f, 1f)
        if (level > 0f) {
            clipPath(glass) {
                drawRect(water, topLeft = Offset(0f, size.height - level), size = Size(size.width, level))
            }
        }
        drawPath(glass, water, style = Stroke(line, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
