package fr.saime.app.ui.goal.steps

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.saime.app.R
import fr.saime.app.data.health.HealthModule
import fr.saime.app.data.health.HealthReadPermission
import fr.saime.app.data.health.RequestHealthPermissions
import fr.saime.app.data.health.healthConnectSettings
import fr.saime.app.ui.components.ButtonStyle
import fr.saime.app.ui.components.SaimeButton
import fr.saime.app.ui.components.SaimeCard
import fr.saime.app.ui.goal.common.GoalDetailScaffold
import fr.saime.app.ui.goal.common.duration
import fr.saime.app.ui.nav.AppNavigator
import fr.saime.app.ui.nav.Route
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing
import fr.saime.domain.engine.day.StepsDay
import fr.saime.domain.model.GoalId
import kotlin.math.roundToInt

/** Détail des pas : le reste à marcher, l'âge de la mesure, et quoi faire quand elle n'arrive pas. */
@Composable
fun StepsScreen(navigator: AppNavigator) {
    val viewModel = hiltViewModel<StepsViewModel>()
    GoalDetailScaffold(
        GoalId.STEPS,
        onBack = navigator::back,
        load = { state ->
            val date = state.date
            val target = state.day.progress?.target?.roundToInt() ?: 0
            val days = remember(viewModel, date, target) { viewModel.day(date, target) }
            days.collectAsStateWithLifecycle(initialValue = null).value
        },
        input = { state, day ->
            StepsSection(viewModel, day, state.sourceLost) { navigator.open(Route.SourcesSettings) }
        },
    )
}

/** @param sourceLost l'accès manquait au dernier rafraîchissement. */
@Composable
private fun StepsSection(viewModel: StepsViewModel, day: StepsDay, sourceLost: Boolean, onOpenSources: () -> Unit) {
    val context = LocalContext.current
    val canRead by viewModel.canRead.collectAsStateWithLifecycle()

    // Après deux refus, le système répond sans rien afficher : il faut un autre chemin dès la première réponse négative.
    var refused by rememberSaveable { mutableStateOf(false) }
    val request = rememberLauncherForActivityResult(RequestHealthPermissions()) { granted ->
        refused = HealthReadPermission.STEPS !in granted
        viewModel.onAccessAnswered()
    }
    fun miFitnessIntent() = context.packageManager.getLaunchIntentForPackage(HealthModule.MI_FITNESS)
    var miFitness by remember { mutableStateOf(miFitnessIntent()) }
    LifecycleResumeEffect(viewModel) {
        viewModel.checkAccess()
        miFitness = miFitnessIntent()
        onPauseOrDispose {}
    }

    StepsContent(
        day = day,
        // La page n'est « reprise » qu'une fois arrivée : d'ici là, l'accès du dernier rafraîchissement, sans attendre.
        canRead = canRead ?: !sourceLost,
        refused = refused,
        // Toutes d'un coup : le sommeil et les séances en ont besoin aussi, et une demande refusée deux fois ne revient plus.
        onRequestAccess = { request.launch(HealthReadPermission.entries.toSet()) },
        onOpenHealthConnect = { context.startActivity(healthConnectSettings()) },
        onOpenSources = onOpenSources,
        onOpenMiFitness = miFitness?.let { intent -> { context.startActivity(intent) } },
    )
}

/** @param onOpenMiFitness `null` si Mi Fitness n'est pas installé. */
@Composable
internal fun StepsContent(
    day: StepsDay,
    canRead: Boolean,
    refused: Boolean,
    onRequestAccess: () -> Unit,
    onOpenHealthConnect: () -> Unit,
    onOpenSources: () -> Unit,
    onOpenMiFitness: (() -> Unit)?,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        if (canRead || day.steps != null) StepsCard(day)
        when {
            !canRead -> AccessCard(refused, onRequestAccess, onOpenHealthConnect, onOpenSources)
            day.stale -> SyncCard(onOpenMiFitness)
        }
    }
}

@Composable
private fun StepsCard(day: StepsDay) {
    val resources = LocalResources.current
    val steps = day.steps
    SaimeCard(Modifier.fillMaxWidth()) {
        if (steps == null) {
            Title(stringResource(R.string.steps_none_today))
        } else {
            Title(stringResource(R.string.steps_amount, steps, day.target))
            Body(
                if (day.reached) {
                    stringResource(R.string.steps_reached)
                } else {
                    val walk = resources.duration(day.walkMinutes)
                    pluralStringResource(R.plurals.steps_remaining, day.remaining, day.remaining, walk)
                },
            )
        }
        day.lastDataAt?.let { at ->
            val time = stringResource(R.string.goal_value_time, at.hour, at.minute)
            // Sans mesure aujourd'hui, la dernière connue est celle d'hier.
            val text = if (steps == null) R.string.steps_last_data_yesterday else R.string.steps_last_data
            Text(
                stringResource(text, time),
                color = SaimeTheme.colors.textMuted,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun SyncCard(onOpenMiFitness: (() -> Unit)?) {
    SaimeCard(Modifier.fillMaxWidth()) {
        Title(stringResource(R.string.steps_sync_title))
        if (onOpenMiFitness == null) {
            Body(stringResource(R.string.steps_sync_not_installed))
        } else {
            Body(stringResource(R.string.steps_sync_advice))
            SaimeButton(stringResource(R.string.steps_sync_open), onOpenMiFitness, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun AccessCard(
    refused: Boolean,
    onRequest: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSources: () -> Unit,
) {
    SaimeCard(Modifier.fillMaxWidth()) {
        Title(stringResource(R.string.steps_access_title))
        Body(stringResource(R.string.steps_access_explanation))
        SaimeButton(stringResource(R.string.steps_access_request), onRequest, Modifier.fillMaxWidth())
        if (refused) {
            Body(stringResource(R.string.steps_access_refused))
            SaimeButton(
                stringResource(R.string.steps_access_settings),
                onOpenSettings,
                Modifier.fillMaxWidth(),
                style = ButtonStyle.SECONDARY,
            )
        }
        SaimeButton(
            stringResource(R.string.settings_sources_title),
            onOpenSources,
            Modifier.fillMaxWidth(),
            style = ButtonStyle.QUIET,
        )
    }
}

@Composable
private fun Title(text: String) =
    Text(text, color = SaimeTheme.colors.text, style = MaterialTheme.typography.titleMedium)

@Composable
private fun Body(text: String) =
    Text(text, color = SaimeTheme.colors.text, style = MaterialTheme.typography.bodyLarge)
