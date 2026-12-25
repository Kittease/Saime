package fr.saime.app.ui.focus

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import fr.saime.app.R
import fr.saime.app.notif.rememberNotificationPermission
import fr.saime.app.ui.components.ButtonStyle
import fr.saime.app.ui.components.SaimeButton
import fr.saime.app.ui.components.SaimeCard
import fr.saime.app.ui.components.SectionHeader
import fr.saime.app.ui.goal.common.NoticeCard
import fr.saime.app.ui.goal.common.duration
import fr.saime.app.ui.nav.PageScaffold
import fr.saime.app.ui.theme.Dimens
import fr.saime.app.ui.theme.PillShape
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing
import fr.saime.domain.engine.focus.plannedCycle
import fr.saime.domain.model.FocusSegmentKind
import fr.saime.domain.model.FocusSettings

private val ReadyRing = 264.dp

/** Avant de démarrer : le focus qui vient, ceux du jour, et les durées du cycle. */
@Composable
internal fun FocusReadyPage(state: FocusUiState, events: FocusEvents) {
    val colors = SaimeTheme.colors
    val permission = rememberNotificationPermission()
    PageScaffold(stringResource(R.string.focus_title), onBack = events.onBack) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.lg),
        ) {
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Spacing.lg, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                FocusRing(progress = 0f, color = colors.sprout, Modifier.size(ReadyRing), leaf = colors.sprout) {
                    RingCountdown(state.status, it)
                }
                Text(
                    if (state.completedToday == 0) {
                        stringResource(R.string.focus_none_today)
                    } else {
                        pluralStringResource(R.plurals.focus_completed_today, state.completedToday, state.completedToday)
                    },
                    color = colors.text,
                    style = MaterialTheme.typography.titleMedium,
                )
                DurationsCard(state.settings, events.onSettings)
                if (!permission.granted) {
                    NoticeCard(
                        stringResource(R.string.focus_no_notification_title),
                        stringResource(R.string.focus_no_notification),
                    ) {
                        SaimeButton(
                            stringResource(R.string.focus_no_notification_allow),
                            permission::request,
                            style = ButtonStyle.SECONDARY,
                        )
                    }
                }
            }
            state.status.controls.first().let {
                SaimeButton(stringResource(it.label), { events.onAction(it.action) }, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun DurationsCard(settings: FocusSettings, onChange: () -> Unit) {
    val description = stringResource(R.string.focus_durations_change_description)
    SaimeCard(Modifier.fillMaxWidth()) {
        SectionHeader(stringResource(R.string.focus_durations_title)) {
            SaimeButton(
                stringResource(R.string.focus_durations_change),
                onChange,
                Modifier.semantics { contentDescription = description },
                style = ButtonStyle.SECONDARY,
            )
        }
        CycleStrip(settings)
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Duration(FocusSegmentKind.FOCUS, settings.focusMinutes)
            Duration(FocusSegmentKind.SHORT_BREAK, settings.shortBreakMinutes)
            Duration(FocusSegmentKind.LONG_BREAK, settings.longBreakMinutes)
        }
    }
}

/** Le cycle entier, chaque segment à sa longueur : on y voit combien de focus précèdent la pause longue. */
@Composable
private fun CycleStrip(settings: FocusSettings) {
    val cycle = settings.plannedCycle()
    val shortest = cycle.sumOf { it.minutes } * SHORTEST_PART
    Row(
        Modifier
            .fillMaxWidth()
            .clearAndSetSemantics {},
        horizontalArrangement = Arrangement.spacedBy(Dimens.gaugeGap),
    ) {
        cycle.forEach { segment ->
            Box(
                Modifier
                    .weight(maxOf(segment.minutes.toFloat(), shortest))
                    .height(Dimens.gaugeHeight)
                    .background(segment.kind.color, PillShape),
            )
        }
    }
}

/** Une pause d'une minute dans un cycle de six heures se voit encore. */
private const val SHORTEST_PART = 0.02f

/** Les mêmes couleurs que l'anneau du segment. */
private val FocusSegmentKind.color: Color
    @Composable get() = if (this == FocusSegmentKind.FOCUS) SaimeTheme.colors.sprout else SaimeTheme.colors.sun

@Composable
private fun Duration(kind: FocusSegmentKind, minutes: Int) {
    val colors = SaimeTheme.colors
    val label = stringResource(kind.label)
    val value = LocalResources.current.duration(minutes)
    val description = stringResource(R.string.focus_duration_description, label, value)
    Column(Modifier.clearAndSetSemantics { contentDescription = description }) {
        Text(value, color = colors.text, style = MaterialTheme.typography.titleMedium)
        Text(label, color = colors.textMuted, style = MaterialTheme.typography.labelMedium)
    }
}
