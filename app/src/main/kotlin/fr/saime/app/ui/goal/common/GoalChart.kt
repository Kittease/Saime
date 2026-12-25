package fr.saime.app.ui.goal.common

import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import fr.saime.app.R
import fr.saime.app.ui.components.ChipTone
import fr.saime.app.ui.components.SaimeChip
import fr.saime.app.ui.components.animatedProgress
import fr.saime.app.ui.theme.Dimens
import fr.saime.app.ui.theme.PillShape
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing
import fr.saime.domain.engine.history.GoalDay
import fr.saime.domain.engine.history.GoalDayResult
import fr.saime.domain.engine.history.GoalHistory
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalStatus
import fr.saime.domain.time.minutesToBedtime
import java.time.LocalDate
import kotlin.math.roundToInt

private val ChartHeight = 160.dp

/** Une barre reste visible même à zéro : la couleur dit si la journée est réussie. */
private val MinBarHeight = 6.dp

/** Entre une barre et le bord de sa sélection, sur 7 jours. */
private val SelectionMargin = Spacing.xs
private val LegendDot = 10.dp
private val LegendDash = 24.dp

private val HourAxisWidth = 36.dp
private val HourLine = 1.dp

/** Part de la largeur d'un jour prise par sa barre. */
private const val BAR_SHARE = 0.62f
private const val DAYS_PER_WEEK = 7

/** Barres des jours de [chart], ligne de cible et détail du jour choisi. */
@Composable
internal fun GoalChart(
    chart: GoalHistory,
    range: ChartRange,
    selected: GoalDay,
    onSelect: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val resources = LocalResources.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        SelectedDay(chart, selected)
        // Une étendue différente est une autre courbe : ses barres repartent du bas.
        key(range) {
            Row(Modifier.fillMaxWidth()) {
                if (chart.hourMarks.isNotEmpty()) HourAxis(chart)
                Bars(chart, range, selected.date, onSelect, Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth()) {
                if (chart.hourMarks.isNotEmpty()) Spacer(Modifier.width(HourAxisWidth))
                chart.days.forEachIndexed { index, day ->
                    val weeksAgo = chart.days.lastIndex - index
                    val labelled = range == ChartRange.WEEK || weeksAgo % DAYS_PER_WEEK == 0
                    AxisLabel(if (labelled) resources.axisLabel(day.date, range) else "")
                }
            }
        }
        Legend(chart, resources)
    }
}

@Composable
private fun SelectedDay(chart: GoalHistory, day: GoalDay) {
    val resources = LocalResources.current
    Row(
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                resources.dayTitle(chart.goal, day.date),
                color = SaimeTheme.colors.text,
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                resources.dayDetail(chart.goal, day),
                color = SaimeTheme.colors.textMuted,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        // Sous la limite, mais la journée n'est pas finie.
        val onTrack = day.progress?.status == GoalStatus.ON_TRACK
        SaimeChip(
            stringResource(if (onTrack) R.string.goal_status_on_track else day.label),
            tone = day.result.tone,
        )
    }
}

/** Les heures rondes, chacune à sa hauteur. */
@Composable
private fun HourAxis(chart: GoalHistory) {
    val resources = LocalResources.current
    val scale = chart.scale
    val marks = chart.hourMarks
    Layout(
        content = {
            marks.forEach { minutes ->
                Text(
                    resources.getString(R.string.goal_chart_hour, minutesToBedtime(minutes).hour),
                    color = SaimeTheme.colors.textMuted,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                )
            }
        },
        modifier = Modifier.width(HourAxisWidth).height(ChartHeight),
    ) { measurables, constraints ->
        val labels = measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
        layout(constraints.maxWidth, constraints.maxHeight) {
            labels.forEachIndexed { index, label ->
                val y = constraints.maxHeight * (1 - scale.position(marks[index].toDouble()))
                label.place(0, (y - label.height / 2f).roundToInt())
            }
        }
    }
}

@Composable
private fun Bars(
    chart: GoalHistory,
    range: ChartRange,
    selected: LocalDate,
    onSelect: (LocalDate) -> Unit,
    modifier: Modifier,
) {
    val scale = chart.scale
    val hours = chart.hourMarks.map { scale.position(it.toDouble()) }
    val hourColor = SaimeTheme.colors.outline
    val target = chart.target?.let(scale::position)
    val lineColor = SaimeTheme.colors.text
    Row(
        modifier
            .height(ChartHeight)
            .drawWithContent {
                hours.forEach { hour ->
                    val y = size.height * (1 - hour)
                    drawLine(hourColor, Offset(0f, y), Offset(size.width, y), HourLine.toPx())
                }
                drawContent()
                if (target != null) drawTargetLine(lineColor, y = size.height * (1 - target), endX = size.width)
            },
    ) {
        chart.days.forEach { day ->
            key(day.date) {
                Bar(chart, range, day, day.value?.let(scale::position) ?: 0f, day.date == selected) {
                    onSelect(day.date)
                }
            }
        }
    }
}

@Composable
private fun RowScope.Bar(
    chart: GoalHistory,
    range: ChartRange,
    day: GoalDay,
    position: Float,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val resources = LocalResources.current
    val height by animatedProgress(position)
    val color = day.result.color
    val highlight = SaimeTheme.colors.outline
    val description = stringResource(
        R.string.goal_chart_bar_description,
        resources.dayTitle(chart.goal, day.date),
        resources.dayDetail(chart.goal, day),
        stringResource(day.label),
    )
    Box(
        Modifier
            .weight(1f)
            .fillMaxHeight()
            .selectable(selected, interactionSource = null, indication = null, onClick = onClick)
            .semantics { contentDescription = description }
            .drawBehind {
                if (selected) drawSelection(highlight, range)
                if (day.result == GoalDayResult.NO_DATA) drawNoData(color) else drawBar(color, height)
            },
    )
}

private fun DrawScope.drawSelection(color: Color, range: ChartRange) = when (range) {
    // La forme des barres, agrandie de la même marge de chaque côté : elle déborde donc un peu en haut et en bas.
    ChartRange.WEEK -> {
        val margin = SelectionMargin.toPx()
        val barWidth = size.width * BAR_SHARE
        val width = barWidth + 2 * margin
        drawRoundRect(
            color = color,
            topLeft = Offset((size.width - width) / 2, -margin),
            size = Size(width, size.height + 2 * margin),
            cornerRadius = CornerRadius(barCorner(barWidth) + margin),
        )
    }
    // Des barres si fines sont des pilules, leur sélection aussi.
    ChartRange.MONTH -> drawRoundRect(color, cornerRadius = CornerRadius(size.width / 2))
}

private fun DrawScope.barCorner(width: Float): Float = minOf(width / 2, Spacing.sm.toPx())

private fun DrawScope.drawBar(color: Color, position: Float) {
    val width = size.width * BAR_SHARE
    // Le ressort peut dépasser sa cible : la barre reste dans la courbe.
    val height = (size.height * position).coerceIn(MinBarHeight.toPx(), size.height)
    drawRoundRect(
        color = color,
        topLeft = Offset((size.width - width) / 2, size.height - height),
        size = Size(width, height),
        cornerRadius = CornerRadius(barCorner(width)),
    )
}

/** Un point, pour ne pas confondre l'absence de donnée avec une valeur nulle. */
private fun DrawScope.drawNoData(color: Color) {
    val radius = MinBarHeight.toPx() / 2
    drawCircle(color, radius, Offset(size.width / 2, size.height - radius))
}

private fun DrawScope.drawTargetLine(color: Color, y: Float, endX: Float) {
    val dash = Spacing.sm.toPx()
    drawLine(
        color = color,
        start = Offset(0f, y),
        end = Offset(endX, y),
        strokeWidth = Dimens.border.toPx(),
        cap = StrokeCap.Round,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash)),
    )
}

@Composable
private fun RowScope.AxisLabel(text: String) {
    // Sur 30 jours, un repère est plus large que sa barre : il déborde sur les jours voisins, qui n'en ont pas.
    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
        Text(
            text,
            modifier = Modifier.wrapContentWidth(unbounded = true),
            color = SaimeTheme.colors.textMuted,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/** La cible, et le sens de chaque couleur présente. */
@Composable
private fun Legend(chart: GoalHistory, resources: Resources) {
    val lineColor = SaimeTheme.colors.text
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        chart.target?.let { target ->
            LegendItem(stringResource(R.string.goal_chart_target, resources.goalValue(chart.goal, target))) {
                Canvas(Modifier.width(LegendDash).height(Dimens.border)) {
                    drawTargetLine(lineColor, y = size.height / 2, endX = size.width)
                }
            }
        }
        chart.days.map { it.result }.distinct().sorted().forEach { result ->
            // Hier et aujourd'hui partagent cette couleur : ni l'un ni l'autre n'est encore connu.
            val upcoming = result == GoalDayResult.OPEN && chart.goal == GoalId.BEDTIME
            LegendItem(stringResource(if (upcoming) R.string.goal_status_upcoming else result.label)) {
                Box(Modifier.size(LegendDot).background(result.color, PillShape))
            }
        }
    }
}

@Composable
private fun LegendItem(text: String, mark: @Composable () -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        mark()
        Text(text, color = SaimeTheme.colors.textMuted, style = MaterialTheme.typography.labelSmall)
    }
}

private val GoalDayResult.color: Color
    @Composable @ReadOnlyComposable get() {
        val colors = SaimeTheme.colors
        return when (this) {
            GoalDayResult.REACHED -> colors.sprout
            GoalDayResult.MISSED -> colors.coral
            GoalDayResult.OPEN -> colors.sun
            GoalDayResult.PAUSED -> colors.textMuted
            GoalDayResult.NO_DATA -> colors.textMuted.copy(alpha = 0.5f)
        }
    }

private val GoalDayResult.tone: ChipTone
    get() = when (this) {
        GoalDayResult.REACHED -> ChipTone.SPROUT
        GoalDayResult.MISSED -> ChipTone.CORAL
        GoalDayResult.OPEN -> ChipTone.SUN
        GoalDayResult.PAUSED, GoalDayResult.NO_DATA -> ChipTone.NEUTRAL
    }

/** Le résultat du jour ; une nuit trop courte et un coucher pas encore connu sont nommés comme sous l'anneau. */
@get:StringRes
private val GoalDay.label: Int
    get() = progress?.let {
        when {
            result == GoalDayResult.MISSED -> it.missedLabel
            result == GoalDayResult.OPEN && it.goal == GoalId.BEDTIME -> it.openLabel
            else -> null
        }
    } ?: result.label

@get:StringRes
private val GoalDayResult.label: Int
    get() = when (this) {
        GoalDayResult.REACHED -> R.string.goal_result_reached
        GoalDayResult.MISSED -> R.string.goal_result_missed
        GoalDayResult.OPEN -> R.string.goal_result_open
        GoalDayResult.PAUSED -> R.string.goal_result_paused
        GoalDayResult.NO_DATA -> R.string.goal_result_no_data
    }
