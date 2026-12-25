package fr.saime.app.ui.goal.screentime

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.saime.app.R
import fr.saime.app.ui.components.ButtonStyle
import fr.saime.app.ui.components.ProgressBar
import fr.saime.app.ui.components.SaimeButton
import fr.saime.app.ui.components.SaimeCard
import fr.saime.app.ui.goal.common.GoalDetailScaffold
import fr.saime.app.ui.goal.common.duration
import fr.saime.app.ui.nav.AppNavigator
import fr.saime.app.ui.nav.Route
import fr.saime.app.ui.theme.Dimens
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing
import fr.saime.domain.engine.screentime.AppScreenTime
import fr.saime.domain.engine.screentime.LostScreenTime
import fr.saime.domain.model.GoalId

/** Détail du temps d'écran : le temps du jour de chaque application suivie, face à sa limite. */
@Composable
fun ScreenTimeScreen(navigator: AppNavigator) {
    val viewModel = hiltViewModel<ScreenTimeViewModel>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val choose = { navigator.open(Route.AppsSettings) }
    GoalDetailScaffold(
        GoalId.SCREEN_TIME,
        onBack = navigator::back,
        accessLost = state?.accessLost == true,
        input = {
            state?.let {
                ScreenTimeContent(
                    it,
                    loadIcon = viewModel::icon,
                    onOpenAccess = { context.startActivity(viewModel.accessSettings()) },
                    onChoose = choose,
                )
            }
        },
        extra = {
            // Sans application suivie, l'objectif est inactif et la saisie absente : il faut pouvoir en choisir une.
            if (state?.apps?.isEmpty() == true) {
                SaimeCard(Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.tracked_apps_none), style = MaterialTheme.typography.bodyMedium)
                }
                ChooseButton(choose)
            }
        },
    )
}

@Composable
internal fun ScreenTimeContent(
    state: ScreenTimeState,
    loadIcon: suspend (String) -> ImageBitmap?,
    onOpenAccess: () -> Unit,
    onChoose: () -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        if (state.accessLost) AccessCard(measured = state.apps.any { it.minutes != null }, onOpenAccess)
        state.lost?.let { LostCard(it, state.today.threshold, state.today.activeCount) }
        SaimeCard(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.lg)) {
                state.apps.forEach { key(it.app.packageName) { AppLine(it, loadIcon) } }
            }
        }
        ChooseButton(onChoose)
    }
}

@Composable
private fun ChooseButton(onChoose: () -> Unit) = SaimeButton(
    stringResource(R.string.screen_time_choose),
    onClick = onChoose,
    modifier = Modifier.fillMaxWidth(),
    style = ButtonStyle.SECONDARY,
)

@Composable
private fun AppLine(usage: AppScreenTime, loadIcon: suspend (String) -> ImageBitmap?) {
    val resources = LocalResources.current
    val colors = SaimeTheme.colors
    val type = MaterialTheme.typography
    val limit = resources.duration(usage.app.limitMinutes)
    Row(
        Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(usage.app.packageName, loadIcon)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Text(usage.app.label, color = colors.text, style = type.titleMedium)
            Text(
                usage.wholeMinutes
                    ?.let { stringResource(R.string.screen_time_usage, resources.duration(it), limit) }
                    ?: stringResource(R.string.screen_time_not_measured),
                color = colors.textMuted,
                style = type.bodyMedium,
            )
            ProgressBar(usage.ratio, if (usage.exceeded) colors.coral else colors.sprout)
        }
    }
}

@Composable
private fun LostCard(lost: LostScreenTime, threshold: Int, activeCount: Int) = NoticeCard(
    stringResource(R.string.screen_time_exceeded),
    when (lost) {
        LostScreenTime.DAY_VALIDATED -> stringResource(R.string.screen_time_lost_validated)
        LostScreenTime.DAY_WINNABLE -> stringResource(R.string.screen_time_lost_winnable, threshold, activeCount)
        LostScreenTime.DAY_OUT_OF_REACH -> stringResource(R.string.screen_time_lost_out_of_reach)
    },
)

/** @param measured une mesure du jour, prise avant la coupure, compte encore. */
@Composable
private fun AccessCard(measured: Boolean, onOpenAccess: () -> Unit) = NoticeCard(
    stringResource(R.string.screen_time_access_title),
    stringResource(if (measured) R.string.screen_time_access_lost else R.string.screen_time_access_never),
) {
    SaimeButton(
        stringResource(R.string.screen_time_access_open),
        onClick = onOpenAccess,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun NoticeCard(title: String, text: String, action: @Composable () -> Unit = {}) {
    val colors = SaimeTheme.colors
    SaimeCard(Modifier.fillMaxWidth()) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Warning, contentDescription = null, Modifier.size(Dimens.icon), tint = colors.coral)
            Text(title, color = colors.text, style = MaterialTheme.typography.titleMedium)
        }
        Text(text, color = colors.text, style = MaterialTheme.typography.bodyMedium)
        action()
    }
}
