package fr.saime.app.ui.journey

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import fr.saime.app.R
import fr.saime.app.ui.components.SaimeCard
import fr.saime.app.ui.components.clickableWithHaptic
import fr.saime.app.ui.theme.Dimens
import fr.saime.app.ui.theme.PillShape
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing
import fr.saime.app.ui.theme.soft
import fr.saime.app.ui.theme.visuals
import fr.saime.domain.engine.journey.CalendarDay
import fr.saime.domain.engine.journey.CalendarMonth
import fr.saime.domain.engine.journey.CalendarStatus
import fr.saime.domain.model.GoalId
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

/** Bleu glace des gels : la conception n'en prévoit pas, on reprend celui de l'hydratation. */
internal val FreezeColor: Color = GoalId.WATER.visuals.color

/** Pâle, mais assez rose pour ne pas se confondre avec une pause en thème sombre. */
private const val MISSED_ALPHA = 0.35f

/** Un mois, un rond par jour à la couleur de son résultat ; toucher un jour suivi ouvre son détail. */
@Composable
internal fun CalendarCard(
    calendar: CalendarMonth,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onDayClick: (CalendarDay) -> Unit,
    modifier: Modifier = Modifier,
) {
    SaimeCard(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MonthButton(
                icon = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                description = stringResource(R.string.journey_previous_month),
                enabled = calendar.hasPrevious,
                onClick = onPreviousMonth,
            )
            Text(
                text = calendar.month.title(),
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() },
                color = SaimeTheme.colors.text,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
            )
            MonthButton(
                icon = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                description = stringResource(R.string.journey_next_month),
                enabled = calendar.hasNext,
                onClick = onNextMonth,
            )
        }
        Column {
            WeekdayRow()
            calendar.weeks.forEach { week ->
                Row {
                    week.forEach { day ->
                        if (day == null) Spacer(Modifier.weight(1f)) else DayCell(day, onDayClick, Modifier.weight(1f))
                    }
                }
            }
        }
        Legend(awaitingNight = calendar.weeks.flatten().any { it?.status == CalendarStatus.AWAITING_NIGHT })
    }
}

@Composable
private fun MonthButton(icon: ImageVector, description: String, enabled: Boolean, onClick: () -> Unit) {
    IconButton(onClick, enabled = enabled) {
        Icon(icon, description, tint = if (enabled) SaimeTheme.colors.text else SaimeTheme.colors.outline)
    }
}

/** Lettres des jours. Muettes : chaque jour dit déjà sa date en entier. */
@Composable
private fun WeekdayRow() {
    Row(Modifier.clearAndSetSemantics {}) {
        DayOfWeek.entries.forEach { day ->
            Text(
                text = day.getDisplayName(TextStyle.NARROW, Locale.FRENCH),
                modifier = Modifier.weight(1f),
                color = SaimeTheme.colors.textMuted,
                style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun DayCell(day: CalendarDay, onClick: (CalendarDay) -> Unit, modifier: Modifier = Modifier) {
    val look = day.status.look()
    val description =
        stringResource(R.string.journey_day_description, day.date.title(), stringResource(day.status.label))
    val interactions = remember { MutableInteractionSource() }
    val clickable = if (day.summary == null) {
        Modifier
    } else {
        Modifier.clickableWithHaptic(interactions, enabled = true, HapticFeedbackType.ContextClick) { onClick(day) }
    }
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .then(clickable)
            .semantics { contentDescription = description }
            .padding(Spacing.xs)
            .dayLook(look),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = day.date.dayOfMonth.toString(),
            modifier = Modifier.clearAndSetSemantics {},
            color = look.content,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
        )
    }
}

/** @param awaitingNight hier attend sa nuit : rare et passager, cet état ne s'explique que lorsqu'il se voit. */
@Composable
private fun Legend(awaitingNight: Boolean) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        // Un jour jamais suivi n'a pas de couleur : rien à expliquer.
        val hidden = setOfNotNull(CalendarStatus.UNTRACKED, CalendarStatus.AWAITING_NIGHT.takeUnless { awaitingNight })
        (CalendarStatus.entries - hidden).forEach { status ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(Dimens.iconSmall)
                        .dayLook(status.look()),
                )
                Text(
                    text = stringResource(status.label),
                    color = SaimeTheme.colors.textMuted,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
    }
}

@Immutable
private class DayLook(val fill: Color, val border: Color, val content: Color)

private fun Modifier.dayLook(look: DayLook): Modifier =
    background(look.fill, PillShape).border(Dimens.border, look.border, PillShape)

/** Une journée ratée reste pâle : le calendrier met en avant ce qui a réussi. */
@Composable
private fun CalendarStatus.look(): DayLook {
    val colors = SaimeTheme.colors
    fun full(color: Color) = DayLook(color, color, colors.onAccent)
    return when (this) {
        CalendarStatus.PERFECT -> full(colors.sun)
        CalendarStatus.VALIDATED -> full(colors.sprout)
        CalendarStatus.FROZEN -> full(FreezeColor)
        CalendarStatus.REPAIRED -> DayLook(colors.sprout.soft(), colors.sprout, colors.text)
        CalendarStatus.PAUSED -> DayLook(colors.outline, colors.outline, colors.textMuted)
        CalendarStatus.MISSED -> DayLook(colors.coral.copy(alpha = MISSED_ALPHA), Color.Transparent, colors.text)
        CalendarStatus.IN_PROGRESS -> DayLook(Color.Transparent, colors.text, colors.text)
        CalendarStatus.AWAITING_NIGHT -> DayLook(Color.Transparent, colors.sun, colors.text)
        CalendarStatus.UPCOMING -> DayLook(Color.Transparent, colors.outline, colors.textMuted)
        CalendarStatus.UNTRACKED -> DayLook(Color.Transparent, Color.Transparent, colors.textMuted)
    }
}
