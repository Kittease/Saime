package fr.saime.app.ui.goal.sport

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.saime.app.R
import fr.saime.app.ui.components.ButtonStyle
import fr.saime.app.ui.components.ChipTone
import fr.saime.app.ui.components.SaimeButton
import fr.saime.app.ui.components.SaimeCard
import fr.saime.app.ui.components.SaimeChip
import fr.saime.app.ui.components.SectionHeader
import fr.saime.app.ui.goal.common.GoalDetailScaffold
import fr.saime.app.ui.goal.common.GoalDetailState
import fr.saime.app.ui.goal.common.duration
import fr.saime.app.ui.nav.AppNavigator
import fr.saime.app.ui.nav.Route
import fr.saime.app.ui.theme.Dimens
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing
import fr.saime.app.ui.theme.visuals
import fr.saime.domain.engine.sport.SportDay
import fr.saime.domain.engine.sport.SportSession
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.SportStepType
import fr.saime.domain.model.Suggestion

/** Détail du sport : le cycle et son étape du jour, les séances de la montre à valider et celles de la journée. */
@Composable
fun SportScreen(navigator: AppNavigator) {
    val viewModel = hiltViewModel<SportViewModel>()
    GoalDetailScaffold(
        GoalId.SPORT,
        onBack = navigator::back,
        load = { state ->
            val date = state.date
            val today = state.history.today.date
            // Le jour de l'installation, valider une séance de la veille ne compterait dans aucune journée.
            val since = if (state.history.yesterdayEditable) today.minusDays(1) else today
            val sport = remember(viewModel, date, today, since) { viewModel.state(since, date) }
            sport.collectAsStateWithLifecycle(initialValue = null).value
        },
        input = { state, sport ->
            sport.day?.let { day ->
                SportSection(
                    viewModel,
                    state,
                    day,
                    sport.pending,
                    onEditCycle = { navigator.open(Route.SportSettings) },
                )
            }
        },
    )
}

@Composable
private fun SportSection(
    viewModel: SportViewModel,
    state: GoalDetailState,
    day: SportDay,
    suggestions: List<Suggestion>,
    onEditCycle: () -> Unit,
) {
    val date = state.date
    val today = state.history.today.date
    var editing by rememberSaveable(date) { mutableStateOf(false) }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        CycleSection(day, state.isToday, onEditCycle)
        suggestions.forEach { suggestion ->
            key(suggestion.id) {
                WatchSessionCard(
                    suggestion,
                    today,
                    onAccept = { type -> viewModel.acceptSuggestion(suggestion.id, type) },
                    onDismiss = { viewModel.dismissSuggestion(suggestion.id) },
                )
            }
        }
        SessionInputs(
            day,
            onDone = { viewModel.completeDueSession(date) },
            onChoose = { editing = true },
            onRemove = viewModel::removeSession,
        )
    }
    if (editing) {
        SessionEditorSheet(
            day.suggestedType,
            onSave = { input ->
                editing = false
                viewModel.addSession(date, input)
            },
            onDismiss = { editing = false },
        )
    }
}

@Composable
internal fun CycleSection(day: SportDay, isToday: Boolean, onEditCycle: () -> Unit) {
    val colors = SaimeTheme.colors
    val moment = stringResource(if (isToday) R.string.goal_day_today else R.string.goal_day_yesterday)
    // Le cycle d'hier est figé : seul celui d'aujourd'hui se modifie.
    SectionHeader(stringResource(R.string.sport_cycle_title)) {
        if (isToday) SaimeChip(stringResource(R.string.sport_cycle_edit), onClick = onEditCycle)
    }
    SaimeCard(Modifier.fillMaxWidth()) {
        Text(
            if (day.isRest) {
                stringResource(R.string.sport_due_rest, moment)
            } else {
                stringResource(R.string.sport_due, moment, stringResource(day.dueStep.label))
            },
            color = colors.text,
            style = MaterialTheme.typography.titleLarge,
        )
        CyclePath(day.path)
        Text(hint(day, isToday), color = colors.textMuted, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun hint(day: SportDay, isToday: Boolean): String {
    val next = stringResource(day.nextStep.label)
    return when {
        day.isRest && day.sessions.isNotEmpty() -> stringResource(R.string.sport_hint_bonus)
        day.isRest -> stringResource(R.string.sport_hint_rest, next)
        day.dueDone -> stringResource(R.string.sport_hint_done, next)
        day.sessions.isNotEmpty() -> stringResource(R.string.sport_hint_other_done, stringResource(day.dueStep.label))
        isToday -> stringResource(R.string.sport_hint_due)
        else -> stringResource(R.string.sport_hint_forgotten)
    }
}

@Composable
internal fun SessionInputs(day: SportDay, onDone: () -> Unit, onChoose: () -> Unit, onRemove: (Long) -> Unit) {
    // Désactivé et non retiré une fois la séance faite : le bouton suivant ne glisse pas sous le doigt.
    if (!day.isRest) {
        SaimeButton(
            stringResource(R.string.sport_done),
            onClick = onDone,
            modifier = Modifier.fillMaxWidth(),
            enabled = !day.dueDone,
            icon = painterResource(day.dueStep.icon),
        )
    }
    SaimeButton(
        stringResource(
            when {
                day.isRest -> R.string.sport_add_bonus
                day.dueDone -> R.string.sport_add_other
                else -> R.string.sport_choose
            },
        ),
        onClick = onChoose,
        modifier = Modifier.fillMaxWidth(),
        style = ButtonStyle.SECONDARY,
    )
    if (day.sessions.isNotEmpty()) {
        SaimeCard(Modifier.fillMaxWidth()) {
            day.sessions.forEach { session ->
                key(session.id) { SessionLine(session, bonus = day.isRest, onRemove = { onRemove(session.id) }) }
            }
        }
    }
}

@Composable
private fun SessionLine(session: SportSession, bonus: Boolean, onRemove: () -> Unit) {
    val colors = SaimeTheme.colors
    val type = session.type
    val label = stringResource(type?.label ?: R.string.sport_step_unknown).replaceFirstChar(Char::uppercase)
    val duration = session.durationMinutes?.let { LocalResources.current.duration(it) }
    val time = stringResource(R.string.goal_value_time, session.at.hour, session.at.minute)
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            painterResource((type ?: SportStepType.STRENGTH).icon),
            contentDescription = null,
            Modifier.size(Dimens.icon),
            tint = GoalId.SPORT.visuals.color,
        )
        Column(
            Modifier
                .weight(1f)
                .semantics(mergeDescendants = true) {},
        ) {
            Text(
                if (duration == null) label else stringResource(R.string.sport_session, label, duration),
                color = colors.text,
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                when {
                    session.fromWatch -> stringResource(R.string.sport_session_watch, time)
                    session.addedLater -> stringResource(R.string.sport_session_later, time)
                    else -> time
                },
                color = colors.textMuted,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        if (bonus) SaimeChip(stringResource(R.string.sport_session_bonus), tone = ChipTone.SUN)
        IconButton(onRemove) {
            Icon(Icons.Rounded.Close, stringResource(R.string.sport_session_delete), tint = colors.textMuted)
        }
    }
}
