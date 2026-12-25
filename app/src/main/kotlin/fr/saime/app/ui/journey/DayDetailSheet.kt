package fr.saime.app.ui.journey

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import fr.saime.app.R
import fr.saime.app.ui.components.ChipTone
import fr.saime.app.ui.components.GoalIcon
import fr.saime.app.ui.components.SaimeChip
import fr.saime.app.ui.components.SectionHeader
import fr.saime.app.ui.goal.common.missedLabel
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing
import fr.saime.app.ui.theme.visuals
import fr.saime.domain.engine.journey.CalendarStatus
import fr.saime.domain.model.DaySummary
import fr.saime.domain.model.GoalProgress
import fr.saime.domain.model.GoalStatus

/** Une journée du calendrier : son résultat, puis ce que valait chacun de ses objectifs. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DayDetailSheet(
    summary: DaySummary,
    status: CalendarStatus,
    appLabels: Map<String, String>,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        // Directement en entier : à moitié ouverte, la liste des objectifs serait coupée.
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SaimeTheme.colors.surface,
        contentColor = SaimeTheme.colors.text,
    ) {
        DayDetail(summary, status, appLabels)
    }
}

@Composable
internal fun DayDetail(summary: DaySummary, status: CalendarStatus, appLabels: Map<String, String>) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(start = Spacing.xl, end = Spacing.xl, bottom = Spacing.xl),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        SectionHeader(summary.date.title()) {
            SaimeChip(stringResource(status.label), tone = status.tone)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.lg)) {
            val style = MaterialTheme.typography.titleSmall
            val color = SaimeTheme.colors.textMuted
            Text(
                pluralStringResource(
                    R.plurals.journey_detail_goals,
                    summary.metCount,
                    summary.metCount,
                    summary.activeCount,
                ),
                color = color,
                style = style,
            )
            Text(stringResource(R.string.journey_detail_xp, summary.xp), color = color, style = style)
        }
        summary.goals.forEach { GoalRow(it, appLabels) }
    }
}

@Composable
private fun GoalRow(progress: GoalProgress, appLabels: Map<String, String>) {
    val colors = SaimeTheme.colors
    Row(
        modifier = Modifier.semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GoalIcon(progress.goal)
        Column(Modifier.weight(1f)) {
            Text(
                text = stringResource(progress.goal.visuals.label),
                color = colors.text,
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                text = LocalResources.current.valueText(progress, appLabels),
                color = colors.textMuted,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        when (progress.status) {
            GoalStatus.MET -> SaimeChip(stringResource(R.string.goal_status_met), tone = ChipTone.SPROUT)
            GoalStatus.ON_TRACK -> SaimeChip(stringResource(R.string.goal_status_on_track), tone = ChipTone.SPROUT)
            GoalStatus.MISSED -> SaimeChip(stringResource(progress.missedLabel))
            GoalStatus.PENDING -> SaimeChip(stringResource(R.string.goal_status_pending))
            GoalStatus.UNKNOWN -> SaimeChip(stringResource(R.string.journey_goal_unknown))
        }
    }
}

private val CalendarStatus.tone: ChipTone
    get() = when (this) {
        CalendarStatus.PERFECT -> ChipTone.SUN
        CalendarStatus.VALIDATED, CalendarStatus.REPAIRED -> ChipTone.SPROUT
        CalendarStatus.MISSED -> ChipTone.CORAL
        CalendarStatus.FROZEN, CalendarStatus.PAUSED, CalendarStatus.IN_PROGRESS, CalendarStatus.UPCOMING,
        CalendarStatus.UNTRACKED,
        -> ChipTone.NEUTRAL
    }
