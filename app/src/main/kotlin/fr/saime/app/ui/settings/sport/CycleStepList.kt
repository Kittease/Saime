package fr.saime.app.ui.settings.sport

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import fr.saime.app.R
import fr.saime.app.ui.components.ChipTone
import fr.saime.app.ui.components.SaimeChip
import fr.saime.app.ui.goal.sport.icon
import fr.saime.app.ui.goal.sport.label
import fr.saime.app.ui.theme.Dimens
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing
import fr.saime.app.ui.theme.visuals
import fr.saime.domain.engine.sport.CycleEdit
import fr.saime.domain.engine.sport.DayCycle
import fr.saime.domain.engine.sport.canRemoveStep
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.SportStepType
import kotlin.math.roundToInt

private val RowHeight = 56.dp

/** L'étape tenue par sa poignée. Les autres lui font de la place ; l'ordre ne change qu'une fois lâchée. */
private class StepDrag(private val count: Int, private val rowHeight: Float) {
    var from by mutableStateOf<Int?>(null)
        private set
    private var distance by mutableFloatStateOf(0f)

    /** Place qu'elle prendrait si on la lâchait maintenant. */
    val target: Int? get() = from?.let { it + (offsetOf(it) / rowHeight).roundToInt() }

    fun start(index: Int) {
        from = index
        distance = 0f
    }

    fun moveBy(amount: Float) {
        distance += amount
    }

    fun cancel() {
        from = null
        distance = 0f
    }

    /** Décalage de l'étape [index] par rapport à sa place. */
    fun offsetOf(index: Int): Float {
        val from = from ?: return 0f
        if (index == from) return distance.coerceIn(-from * rowHeight, (count - 1 - from) * rowHeight)
        val target = target ?: return 0f
        return when (index) {
            in (from + 1)..target -> -rowHeight
            in target..<from -> rowHeight
            else -> 0f
        }
    }
}

/** Les étapes du cycle, dans l'ordre : on les déplace par leur poignée, on les retire, ou on en fait l'étape du jour. */
@Composable
internal fun CycleStepList(day: DayCycle, onEdit: (CycleEdit) -> Unit, modifier: Modifier = Modifier) {
    val steps = day.cycle.steps
    val due = day.position.takeIf { it in steps.indices } ?: 0
    val rowHeight = with(LocalDensity.current) { RowHeight.toPx() }
    // Repart de zéro avec le nouveau cycle : l'étape lâchée est alors déjà à sa nouvelle place.
    val drag = remember(day, rowHeight) { StepDrag(steps.size, rowHeight) }
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(drag.target) {
        if (drag.from != null) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
    }
    val drop by rememberUpdatedState {
        val edit = drag.from?.let { from -> drag.target?.let { to -> CycleEdit.Move(from, to) } }
        // Un cycle inchangé ne redessinerait rien : l'étape resterait décalée.
        if (edit == null || edit.applyTo(day) == day) drag.cancel() else onEdit(edit)
    }

    Column(modifier.fillMaxWidth()) {
        steps.forEachIndexed { index, step ->
            val held = drag.from == index
            // Seules les étapes qui s'écartent s'animent ; au lâcher, chacune est déjà à sa place.
            val offset by animateFloatAsState(
                drag.offsetOf(index),
                if (held || drag.from == null) snap() else SaimeTheme.motion.release(),
                label = "étape",
            )
            StepRow(
                step = step,
                index = index,
                day = day,
                isDue = index == due,
                onEdit = onEdit,
                modifier = Modifier
                    .zIndex(if (held) 1f else 0f)
                    .graphicsLayer { translationY = if (held) drag.offsetOf(index) else offset }
                    .background(
                        if (held) SaimeTheme.colors.outline else SaimeTheme.colors.surface,
                        MaterialTheme.shapes.small,
                    ),
                handle = Modifier.pointerInput(drag, index) {
                    detectVerticalDragGestures(
                        onDragStart = { drag.start(index) },
                        onDragEnd = { drop() },
                        onDragCancel = { drag.cancel() },
                        onVerticalDrag = { change, amount ->
                            change.consume()
                            drag.moveBy(amount)
                        },
                    )
                },
            )
        }
    }
}

@Composable
private fun StepRow(
    step: SportStepType,
    index: Int,
    day: DayCycle,
    isDue: Boolean,
    onEdit: (CycleEdit) -> Unit,
    modifier: Modifier,
    handle: Modifier,
) {
    val colors = SaimeTheme.colors
    val count = day.cycle.steps.size
    val number = index + 1
    val name = stringResource(step.label)
    Row(
        modifier
            .fillMaxWidth()
            .height(RowHeight),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Handle(name, index, count, onEdit, handle)
        Icon(
            painterResource(step.icon),
            contentDescription = null,
            Modifier.size(Dimens.icon),
            tint = if (step == SportStepType.REST) colors.textMuted else GoalId.SPORT.visuals.color,
        )
        val position = stringResource(R.string.sport_settings_position, number, count)
        Text(
            name.replaceFirstChar(Char::uppercase),
            Modifier
                .weight(1f)
                .semantics { stateDescription = position },
            color = colors.text,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (isDue) {
            SaimeChip(stringResource(R.string.sport_settings_due), tone = ChipTone.SPROUT)
        } else {
            val resume = stringResource(R.string.sport_settings_resume_description, name, number)
            SaimeChip(
                stringResource(R.string.sport_settings_resume),
                Modifier.semantics { contentDescription = resume },
                onClick = { onEdit(CycleEdit.ResumeAt(index)) },
            )
        }
        IconButton(onClick = { onEdit(CycleEdit.Remove(index)) }, enabled = day.canRemoveStep) {
            Icon(
                Icons.Rounded.Close,
                stringResource(R.string.sport_settings_remove, name, number),
                tint = if (day.canRemoveStep) colors.textMuted else colors.outline,
            )
        }
    }
}

/** La poignée ; un lecteur d'écran propose « Monter » et « Descendre » à la place du glissement. */
@Composable
private fun Handle(name: String, index: Int, count: Int, onEdit: (CycleEdit) -> Unit, modifier: Modifier) {
    val description = stringResource(R.string.sport_settings_move, name, index + 1)
    val up = stringResource(R.string.sport_settings_move_up)
    val down = stringResource(R.string.sport_settings_move_down)
    fun moveTo(label: String, to: Int) = CustomAccessibilityAction(label) {
        onEdit(CycleEdit.Move(index, to))
        true
    }
    Box(
        modifier
            .minimumInteractiveComponentSize()
            .semantics {
                contentDescription = description
                customActions = listOfNotNull(
                    if (index > 0) moveTo(up, index - 1) else null,
                    if (index < count - 1) moveTo(down, index + 1) else null,
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painterResource(R.drawable.ic_drag_handle),
            contentDescription = null,
            Modifier.size(Dimens.icon),
            tint = SaimeTheme.colors.textMuted,
        )
    }
}
