package fr.saime.app.ui.settings.sources

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.saime.app.R
import fr.saime.app.data.health.HealthModule
import fr.saime.app.data.health.HealthReadPermission
import fr.saime.app.data.health.RequestHealthPermissions
import fr.saime.app.data.health.healthConnectSettings
import fr.saime.app.data.usage.UsageAccess
import fr.saime.app.notif.NotificationAccess
import fr.saime.app.notif.rememberNotificationPermission
import fr.saime.app.ui.components.ButtonStyle
import fr.saime.app.ui.components.SaimeButton
import fr.saime.app.ui.components.SaimeCard
import fr.saime.app.ui.components.SaimeChip
import fr.saime.app.ui.components.SectionHeader
import fr.saime.app.ui.nav.AppNavigator
import fr.saime.app.ui.nav.PageScaffold
import fr.saime.app.ui.nav.Route
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing
import fr.saime.domain.engine.checkup.CheckIssue
import fr.saime.domain.engine.checkup.CheckItem
import fr.saime.domain.engine.checkup.CheckResult
import fr.saime.domain.engine.checkup.CheckState

/** État de chaque autorisation et de chaque source, et comment réparer ce qui ne va pas. */
@Composable
fun SourcesSettingsScreen(navigator: AppNavigator) {
    val viewModel = hiltViewModel<SourcesViewModel>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val checking by viewModel.checking.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var guideOpen by rememberSaveable { mutableStateOf(false) }

    // Après deux refus, le système répond sans rien afficher : le bouton mène alors à Santé Connect.
    var healthRefused by rememberSaveable { mutableStateOf(false) }
    val healthRequest = rememberLauncherForActivityResult(RequestHealthPermissions()) { granted ->
        healthRefused = granted.size < HealthReadPermission.entries.size
        viewModel.verify()
    }
    val notifications = rememberNotificationPermission()
    LaunchedEffect(notifications.granted) { viewModel.read() }
    LifecycleResumeEffect(viewModel) {
        viewModel.read()
        onPauseOrDispose {}
    }

    val repair: (CheckResult) -> Unit = { result ->
        when (result.item) {
            CheckItem.MI_FITNESS -> context.openMiFitness()
            CheckItem.STEPS, CheckItem.SLEEP, CheckItem.EXERCISE, CheckItem.HEALTH_BACKGROUND -> when {
                result.issue == CheckIssue.READ_FAILED -> viewModel.verify()
                result.issue == CheckIssue.ACCESS_MISSING && !healthRefused ->
                    healthRequest.launch(HealthReadPermission.entries.toSet())
                else -> context.startActivity(healthConnectSettings())
            }
            CheckItem.USAGE_STATS ->
                if (result.issue == CheckIssue.READ_FAILED) {
                    viewModel.verify()
                } else {
                    context.startActivity(UsageAccess(context).settingsIntent())
                }
            CheckItem.NOTIFICATIONS ->
                if (result.issue == CheckIssue.ACCESS_MISSING) {
                    notifications.request()
                } else {
                    context.startActivity(NotificationAccess(context).settingsIntent())
                }
            CheckItem.EXACT_ALARMS -> PhoneScreens.openExactAlarms(context)
            CheckItem.AUTOSTART -> PhoneScreens.openAutostart(context)
            CheckItem.BATTERY -> PhoneScreens.openBattery(context)
            CheckItem.LIVE_WATCH ->
                when (result.issue) {
                    CheckIssue.STOPPED -> viewModel.verify()
                    CheckIssue.FREEZABLE -> PhoneScreens.openBattery(context)
                    else -> navigator.open(Route.NotificationsSettings)
                }
        }
    }

    PageScaffold(stringResource(R.string.settings_sources_title), onBack = navigator::back) { padding ->
        state?.let {
            SourcesContent(
                state = it,
                checking = checking,
                healthRefused = healthRefused,
                onVerify = viewModel::verify,
                onRepair = repair,
                onOpenGuide = { guideOpen = true },
                modifier = Modifier.padding(padding),
            )
        }
    }
    if (guideOpen) {
        val installed = state?.checkup?.get(CheckItem.MI_FITNESS)?.issue != CheckIssue.NOT_INSTALLED
        MiFitnessGuideSheet(
            onOpenMiFitness = { context.openMiFitness() }.takeIf { installed },
            onDismiss = { guideOpen = false },
        )
    }
}

internal fun Context.openMiFitness() {
    packageManager.getLaunchIntentForPackage(HealthModule.MI_FITNESS)?.let(::startActivity)
}

@Composable
internal fun SourcesContent(
    state: SourcesState,
    checking: Boolean,
    healthRefused: Boolean,
    onVerify: () -> Unit,
    onRepair: (CheckResult) -> Unit,
    onOpenGuide: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        SummaryCard(state, checking, onVerify)
        CheckSection.entries.forEach { section ->
            SectionHeader(stringResource(section.title), Modifier.padding(top = Spacing.sm))
            section.items.forEach { item ->
                val result = state.checkup[item]
                CheckCard(result, state, healthRefused, onRepair = { onRepair(result) }) {
                    if (item == CheckItem.MI_FITNESS) {
                        SaimeButton(
                            stringResource(R.string.sources_action_guide),
                            onClick = onOpenGuide,
                            modifier = Modifier.fillMaxWidth(),
                            style = ButtonStyle.QUIET,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryCard(state: SourcesState, checking: Boolean, onVerify: () -> Unit) {
    val toFix = state.checkup.toFix
    val unverifiable = state.checkup.unverifiable
    SaimeCard(Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            Text(
                if (toFix == 0) {
                    stringResource(R.string.sources_all_good)
                } else {
                    pluralStringResource(R.plurals.sources_to_fix, toFix, toFix)
                },
                color = SaimeTheme.colors.text,
                style = MaterialTheme.typography.titleLarge,
            )
            if (unverifiable > 0) {
                Muted(pluralStringResource(R.plurals.sources_unverifiable, unverifiable, unverifiable))
            }
            val time = LocalResources.current.time(state.checkedAt.toLocalTime())
            Muted(stringResource(R.string.sources_checked_at, time))
        }
        SaimeButton(
            stringResource(if (checking) R.string.sources_checking else R.string.sources_check_all),
            onClick = onVerify,
            modifier = Modifier.fillMaxWidth(),
            enabled = !checking,
        )
    }
}

@Composable
private fun CheckCard(
    result: CheckResult,
    state: SourcesState,
    healthRefused: Boolean,
    onRepair: () -> Unit,
    extra: @Composable () -> Unit,
) {
    val lastData = LocalResources.current.lastData(result, state.checkedAt, state.zone)
    SaimeCard(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .semantics(mergeDescendants = true) {},
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(result.item.title),
                modifier = Modifier.weight(1f),
                color = SaimeTheme.colors.text,
                style = MaterialTheme.typography.titleMedium,
            )
            SaimeChip(stringResource(result.state.label), tone = result.state.tone)
        }
        result.explanation()?.let {
            Text(stringResource(it), color = SaimeTheme.colors.text, style = MaterialTheme.typography.bodyMedium)
        }
        if (healthRefused && result.issue == CheckIssue.ACCESS_MISSING && result.item in CheckItem.HEALTH) {
            Muted(stringResource(R.string.sources_health_refused))
        }
        if (lastData != null) Muted(lastData)
        result.action(healthRefused)?.let {
            SaimeButton(
                stringResource(it),
                onClick = onRepair,
                modifier = Modifier.fillMaxWidth(),
                style = result.state.buttonStyle,
            )
        }
        extra()
    }
}

/** Le bouton n'attire l'œil que s'il y a quelque chose à faire. */
private val CheckState.buttonStyle: ButtonStyle
    get() = when (this) {
        CheckState.TO_FIX, CheckState.LATE -> ButtonStyle.PRIMARY
        CheckState.UNVERIFIABLE -> ButtonStyle.SECONDARY
        CheckState.OK, CheckState.OFF -> ButtonStyle.QUIET
    }

@Composable
private fun Muted(text: String) =
    Text(text, color = SaimeTheme.colors.textMuted, style = MaterialTheme.typography.bodyMedium)
