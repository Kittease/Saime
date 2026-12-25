package fr.saime.app.ui.goal.sleep

import android.content.res.Resources
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.saime.app.R
import fr.saime.app.ui.components.ButtonStyle
import fr.saime.app.ui.components.ChipTone
import fr.saime.app.ui.components.SaimeButton
import fr.saime.app.ui.components.SaimeCard
import fr.saime.app.ui.components.SaimeChip
import fr.saime.app.ui.goal.common.GoalDetailScaffold
import fr.saime.app.ui.goal.common.NoticeCard
import fr.saime.app.ui.goal.common.duration
import fr.saime.app.ui.nav.AppNavigator
import fr.saime.app.ui.nav.Route
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing
import fr.saime.domain.engine.sleep.NightDay
import fr.saime.domain.engine.sleep.NightOrigin
import fr.saime.domain.engine.sleep.minutesFromTarget
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalProgress
import fr.saime.domain.model.GoalStatus
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.math.abs

/** Détail du sommeil et du coucher : la même nuit, dont [goal] choisit la mesure mise en avant. */
@Composable
fun SleepScreen(goal: GoalId, navigator: AppNavigator) {
    val viewModel = hiltViewModel<SleepViewModel>()
    GoalDetailScaffold(
        goal,
        onBack = navigator::back,
        load = { state ->
            val nights = remember(viewModel, goal, state.date) { viewModel.night(goal, state.date) }
            nights.collectAsStateWithLifecycle(initialValue = null).value
        },
        input = { state, night ->
            state.day.progress?.let {
                NightSection(
                    viewModel,
                    night,
                    it,
                    onRestoreAccess = { navigator.open(Route.SourcesSettings) }.takeIf { state.sourceLost },
                )
            }
        },
    )
}

@Composable
private fun NightSection(
    viewModel: SleepViewModel,
    state: NightState,
    progress: GoalProgress,
    onRestoreAccess: (() -> Unit)?,
) {
    val date = state.wakeDate
    var editing by rememberSaveable(date) { mutableStateOf(false) }
    NightContent(
        state,
        progress,
        onEdit = { editing = true },
        onClear = { viewModel.clearCorrection(date) },
        onRestoreAccess = onRestoreAccess,
    )
    if (editing) {
        NightEditorSheet(
            known = state.night.origin != null,
            counts = LocalResources.current.nightCounts(date, state.today),
            initial = state.suggested,
            check = { viewModel.check(date, it) },
            onSave = { input ->
                editing = false
                // Heures inchangées : la mesure de la montre, qui connaît les éveils, reste meilleure.
                if (state.night.origin == null || input != state.suggested) viewModel.save(date, input)
            },
            onDismiss = { editing = false },
        )
    }
}

/** @param onRestoreAccess fourni si Saime ne peut plus lire les nuits de la montre. */
@Composable
internal fun NightContent(
    state: NightState,
    progress: GoalProgress,
    onEdit: () -> Unit,
    onClear: () -> Unit,
    onRestoreAccess: (() -> Unit)? = null,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        // Sans accès, attendre la montre ne servirait à rien.
        if (onRestoreAccess != null) AccessCard(onRestoreAccess)
        if (state.upcoming) Upcoming(state.wakeDate) else KnownOrMissing(state, progress, onEdit, onClear, onRestoreAccess != null)
        val bedtime = progress.goal == GoalId.BEDTIME
        Text(
            stringResource(if (bedtime) R.string.sleep_bedtime_counts else R.string.sleep_duration_counts),
            Modifier.fillMaxWidth(),
            color = SaimeTheme.colors.textMuted,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
        )
    }
}

/** La nuit reçue ou saisie, sinon ce qui la fait attendre ; dans les deux cas, de quoi la saisir. */
@Composable
private fun KnownOrMissing(
    state: NightState,
    progress: GoalProgress,
    onEdit: () -> Unit,
    onClear: () -> Unit,
    accessLost: Boolean,
) {
    val night = state.night
    if (night.origin != null) NightCard(night, progress, state.wakeDate) else if (!accessLost) Waiting()
    SaimeButton(
        stringResource(if (night.origin == null) R.string.sleep_enter else R.string.sleep_correct),
        onClick = onEdit,
        modifier = Modifier.fillMaxWidth(),
        style = if (night.origin == null && !accessLost) ButtonStyle.PRIMARY else ButtonStyle.SECONDARY,
    )
    if (night.origin == NightOrigin.MANUAL) {
        SaimeButton(
            stringResource(if (night.fromWatch) R.string.sleep_back_to_watch else R.string.sleep_clear),
            onClick = onClear,
            modifier = Modifier.fillMaxWidth(),
            style = ButtonStyle.QUIET,
        )
    }
}

/** Le coucher de ce soir : rien à saisir avant demain. */
@Composable
private fun Upcoming(wakeDate: LocalDate) = SaimeCard(Modifier.fillMaxWidth()) {
    Text(
        stringResource(R.string.sleep_upcoming),
        color = SaimeTheme.colors.text,
        style = MaterialTheme.typography.titleMedium,
    )
    Text(
        LocalResources.current.run {
            getString(R.string.sleep_upcoming_hint, weekday(wakeDate.minusDays(1)), weekday(wakeDate))
        },
        color = SaimeTheme.colors.textMuted,
        style = MaterialTheme.typography.bodyMedium,
    )
}

@Composable
private fun Waiting() = SaimeCard(Modifier.fillMaxWidth()) {
    Text(
        stringResource(R.string.sleep_waiting),
        color = SaimeTheme.colors.text,
        style = MaterialTheme.typography.titleMedium,
    )
    Text(
        stringResource(R.string.sleep_waiting_hint),
        color = SaimeTheme.colors.textMuted,
        style = MaterialTheme.typography.bodyMedium,
    )
}

@Composable
private fun AccessCard(onRestore: () -> Unit) =
    NoticeCard(stringResource(R.string.sleep_access_title), stringResource(R.string.sleep_access_explanation)) {
        SaimeButton(stringResource(R.string.settings_sources_title), onRestore, Modifier.fillMaxWidth())
    }

@Composable
private fun NightCard(night: NightDay, progress: GoalProgress, wakeDate: LocalDate) {
    val resources = LocalResources.current
    val bedtime = stringResource(R.string.sleep_bedtime) to resources.time(night.bedtime)
    val wake = stringResource(R.string.sleep_wake) to resources.time(night.wake)
    val duration = stringResource(R.string.sleep_duration) to
        (night.sleepMinutes?.let(resources::duration) ?: stringResource(R.string.goal_no_value))
    val lines = if (progress.goal == GoalId.BEDTIME) listOf(bedtime, wake, duration) else listOf(duration, bedtime, wake)
    SaimeCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                resources.getString(R.string.sleep_night, resources.weekday(wakeDate.minusDays(1)), resources.weekday(wakeDate)),
                Modifier.weight(1f),
                color = SaimeTheme.colors.text,
                style = MaterialTheme.typography.titleMedium,
            )
            val manual = night.origin == NightOrigin.MANUAL
            SaimeChip(
                stringResource(if (manual) R.string.sleep_origin_manual else R.string.sleep_origin_watch),
                tone = if (manual) ChipTone.SUN else ChipTone.NEUTRAL,
            )
        }
        NightLine(lines.first(), highlighted = true)
        resources.gapText(progress)?.let {
            Text(it, color = SaimeTheme.colors.textMuted, style = MaterialTheme.typography.bodyMedium)
        }
        lines.drop(1).forEach { NightLine(it, highlighted = false) }
    }
}

/** @param line nom de la mesure et sa valeur. */
@Composable
private fun NightLine(line: Pair<String, String>, highlighted: Boolean) {
    val (label, value) = line
    val type = MaterialTheme.typography
    val style = if (highlighted) type.titleLarge else type.bodyLarge
    Row(
        Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), color = SaimeTheme.colors.text, style = style)
        Text(value, color = SaimeTheme.colors.text, style = style)
    }
}

/** « vendredi ». */
private fun Resources.weekday(date: LocalDate): String =
    date.format(DateTimeFormatter.ofPattern("EEEE", configuration.locales[0]))

/** À quels jours compte la nuit finie le matin de [wakeDate]. */
internal fun Resources.nightCounts(wakeDate: LocalDate, today: LocalDate): String = getString(
    if (wakeDate < today) R.string.sleep_editor_counts_locked else R.string.sleep_editor_counts,
    weekday(wakeDate),
    weekday(wakeDate.minusDays(1)),
)

internal fun Resources.time(time: LocalTime?): String =
    if (time == null) getString(R.string.goal_no_value) else getString(R.string.goal_value_time, time.hour, time.minute)

/** « 10 min avant l'heure visée », « 20 min de plus que ta cible » ; `null` sans mesure. */
private fun Resources.gapText(progress: GoalProgress): String? {
    val gap = progress.minutesFromTarget ?: return null
    val bedtime = progress.goal == GoalId.BEDTIME
    val text = when {
        gap == 0 -> if (bedtime) R.string.sleep_bedtime_exact else R.string.sleep_duration_exact
        gap < 0 -> if (bedtime) R.string.sleep_bedtime_early else R.string.sleep_duration_below
        !bedtime -> R.string.sleep_duration_above
        progress.status == GoalStatus.MET -> R.string.sleep_bedtime_margin
        else -> R.string.sleep_bedtime_late
    }
    return getString(text, duration(abs(gap)))
}
