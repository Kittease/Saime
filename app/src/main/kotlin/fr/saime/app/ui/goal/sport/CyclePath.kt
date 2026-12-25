package fr.saime.app.ui.goal.sport

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import fr.saime.app.R
import fr.saime.app.ui.theme.Dimens
import fr.saime.app.ui.theme.PillShape
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing
import fr.saime.app.ui.theme.visuals
import fr.saime.domain.engine.sport.CycleStep
import fr.saime.domain.engine.sport.CycleStepState
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.SportStepType

private val StepMinWidth = 76.dp
private val DueNode = 56.dp

/** Le cycle comme un chemin, l'étape du jour en plus grand. Un cycle trop long pour l'écran défile jusqu'à elle. */
@Composable
internal fun CyclePath(path: List<CycleStep>, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val stepWidth = maxOf(StepMinWidth, maxWidth / path.size)
        val due = path.indexOfFirst { it.isDue }
        val scroll = rememberScrollState()
        val centered = with(LocalDensity.current) { (stepWidth * due + stepWidth / 2 - maxWidth / 2).roundToPx() }
        LaunchedEffect(centered) { scroll.scrollTo(centered.coerceAtLeast(0)) }
        Row(Modifier.horizontalScroll(scroll)) {
            path.forEachIndexed { index, step ->
                val passed = SaimeTheme.colors.sprout
                val ahead = SaimeTheme.colors.outline
                Step(
                    step,
                    lineBefore = if (index <= due) passed else ahead,
                    lineAfter = if (index < due) passed else ahead,
                    modifier = Modifier.width(stepWidth),
                    first = index == 0,
                    last = index == path.lastIndex,
                )
            }
        }
    }
}

private val CycleStep.isDue: Boolean get() = state == CycleStepState.DUE || state == CycleStepState.DUE_DONE

@Composable
private fun Step(
    step: CycleStep,
    lineBefore: Color,
    lineAfter: Color,
    first: Boolean,
    last: Boolean,
    modifier: Modifier,
) {
    val colors = SaimeTheme.colors
    val description = stringResource(step.state.description)
    Column(
        modifier.semantics(mergeDescendants = true) { stateDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(DueNode)
                .drawBehind {
                    val stroke = Dimens.edge.toPx()
                    if (!first) drawLine(lineBefore, Offset(0f, center.y), center, stroke)
                    if (!last) drawLine(lineAfter, center, Offset(size.width, center.y), stroke)
                },
            contentAlignment = Alignment.Center,
        ) { Node(step) }
        Text(
            stringResource(step.type.label).replaceFirstChar(Char::uppercase),
            color = if (step.isDue) colors.text else colors.textMuted,
            style = if (step.isDue) MaterialTheme.typography.titleSmall else MaterialTheme.typography.labelMedium,
            maxLines = 1,
        )
    }
}

@Composable
private fun Node(step: CycleStep) {
    val colors = SaimeTheme.colors
    val face = when (step.state) {
        CycleStepState.PASSED, CycleStepState.DUE_DONE -> colors.sprout
        CycleStepState.DUE -> GoalId.SPORT.visuals.color
        CycleStepState.UPCOMING -> colors.outline
    }
    // Un repos garde sa lune : il n'y a rien eu à faire.
    val checked = step.state == CycleStepState.PASSED ||
        (step.state == CycleStepState.DUE_DONE && step.type != SportStepType.REST)
    Box(
        Modifier
            .size(if (step.isDue) DueNode else Dimens.iconLarge)
            .background(face, PillShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            if (checked) rememberVectorPainter(Icons.Rounded.Check) else painterResource(step.type.icon),
            contentDescription = null,
            Modifier.size(if (step.isDue) Spacing.xxl else Dimens.icon),
            tint = if (step.state == CycleStepState.UPCOMING) colors.textMuted else colors.onAccent,
        )
    }
}

private val CycleStepState.description: Int
    @StringRes get() = when (this) {
        CycleStepState.PASSED -> R.string.sport_state_passed
        CycleStepState.DUE -> R.string.sport_state_due
        CycleStepState.DUE_DONE -> R.string.sport_state_due_done
        CycleStepState.UPCOMING -> R.string.sport_state_upcoming
    }

/** Nom de l'étape au milieu d'une phrase. */
internal val SportStepType.label: Int
    @StringRes get() = when (this) {
        SportStepType.CARDIO -> R.string.sport_step_cardio
        SportStepType.STRENGTH -> R.string.sport_step_strength
        SportStepType.REST -> R.string.sport_step_rest
    }

internal val SportStepType.icon: Int
    @DrawableRes get() = when (this) {
        SportStepType.CARDIO -> R.drawable.ic_sport_cardio
        SportStepType.STRENGTH -> R.drawable.ic_goal_sport
        SportStepType.REST -> R.drawable.ic_goal_sleep
    }
