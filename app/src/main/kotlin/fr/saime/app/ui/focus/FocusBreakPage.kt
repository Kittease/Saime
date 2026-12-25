package fr.saime.app.ui.focus

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import fr.saime.app.R
import fr.saime.app.ui.mascot.Mascot
import fr.saime.app.ui.nav.PageScaffold
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing
import fr.saime.domain.engine.focus.FocusPhase
import fr.saime.domain.engine.focus.FocusStatus
import fr.saime.domain.model.MascotMood

private val BreakRing = 240.dp
private val BreakTime = 72.dp

/** La mascotte dans l'anneau. */
private const val MASCOT_PART = 0.6f

/** Une pause courte ou longue, ou l'attente du segment suivant : une page ordinaire, où la mascotte dort. */
@Composable
internal fun FocusBreakPage(state: FocusUiState, events: FocusEvents) {
    val status = state.status
    val colors = SaimeTheme.colors
    val waiting = status.phase == FocusPhase.WAITING
    PageScaffold(stringResource(R.string.focus_title), onBack = events.onBack) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(Spacing.lg),
        ) {
            Column(
                Modifier
                    .weight(1f)
                    .align(Alignment.CenterHorizontally)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Spacing.md, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    breakTitle(status),
                    Modifier.semantics { heading() },
                    color = colors.text,
                    style = MaterialTheme.typography.headlineMedium,
                    textAlign = TextAlign.Center,
                )
                FocusRing(
                    // L'anneau se vide : une pause s'écoule, un focus avance.
                    progress = if (waiting) 0f else 1f - status.elapsedPart,
                    color = if (status.phase == FocusPhase.PAUSED) colors.textMuted else colors.sun,
                    modifier = Modifier.size(BreakRing),
                ) { diameter ->
                    state.plant?.let {
                        Mascot(it, if (waiting) MascotMood.HAPPY else MascotMood.ASLEEP, Modifier.size(diameter * MASCOT_PART))
                    }
                }
                Countdown(status, BreakTime)
                Text(
                    breakDetail(state),
                    color = colors.textMuted,
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                )
            }
            FocusControls(status, events.onAction, Modifier.padding(top = Spacing.lg))
        }
    }
}

@Composable
private fun breakTitle(status: FocusStatus): String {
    val resources = LocalResources.current
    val step = status.step ?: return ""
    return status.justEnded?.let(resources::endedTitle)
        ?: stringResource(if (status.phase == FocusPhase.PAUSED) step.kind.suspendedLabel else step.kind.label)
}

/** Ce qui attend l'appui, ou l'heure de fin. */
@Composable
private fun breakDetail(state: FocusUiState): String {
    val resources = LocalResources.current
    val status = state.status
    val endsAt = status.endsAt
    return when {
        endsAt != null -> stringResource(R.string.focus_ends_at, resources.endTime(endsAt, state.zone))
        status.phase == FocusPhase.WAITING -> status.step?.let { resources.stepTitle(it, status.cycleLength) }.orEmpty()
        else -> ""
    }
}
