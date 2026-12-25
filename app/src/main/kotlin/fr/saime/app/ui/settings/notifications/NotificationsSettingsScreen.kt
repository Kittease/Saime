package fr.saime.app.ui.settings.notifications

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.saime.app.R
import fr.saime.app.notif.NotificationAccess
import fr.saime.app.notif.SaimeChannel
import fr.saime.app.notif.rememberNotificationPermission
import fr.saime.app.screentime.LiveWatchCard
import fr.saime.app.ui.components.SectionHeader
import fr.saime.app.ui.nav.AppNavigator
import fr.saime.app.ui.nav.PageScaffold
import fr.saime.app.ui.nav.Route
import fr.saime.app.ui.theme.Spacing
import fr.saime.domain.model.NotificationIntensity
import fr.saime.domain.model.NotificationKind
import java.time.LocalTime

/** Intensité, journée type, silence et types de rappel. Chaque changement s'enregistre aussitôt. */
@Composable
fun NotificationsSettingsScreen(navigator: AppNavigator) {
    val viewModel = hiltViewModel<NotificationsSettingsViewModel>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val permission = rememberNotificationPermission()
    val blockedChannels = rememberBlockedChannels(context)
    PageScaffold(stringResource(R.string.settings_notifications_title), onBack = navigator::back) { padding ->
        state?.let {
            NotificationsSettingsContent(
                state = it,
                block = when {
                    !permission.granted -> SystemBlock.All
                    blockedChannels.isNotEmpty() -> SystemBlock.Channels(blockedChannels)
                    else -> null
                },
                actions = NotificationsSettingsEvents(
                    onAllow = permission::request,
                    onOpenPhoneSettings = { context.startActivity(NotificationAccess(context).settingsIntent()) },
                    onIntensity = viewModel::setIntensity,
                    onKind = viewModel::setKindEnabled,
                    onQuietStart = viewModel::setQuietStart,
                    onOpen = navigator::open,
                ),
                modifier = Modifier.padding(padding),
                liveWatch = { LiveWatchCard() },
            )
        }
    }
}

/** Ce que le téléphone empêche d'apparaître. */
internal sealed interface SystemBlock {
    data object All : SystemBlock

    data class Channels(val channels: List<SaimeChannel>) : SystemBlock
}

internal class NotificationsSettingsEvents(
    val onAllow: () -> Unit = {},
    val onOpenPhoneSettings: () -> Unit = {},
    val onIntensity: (NotificationIntensity) -> Unit = {},
    val onKind: (NotificationKind, Boolean) -> Unit = { _, _ -> },
    val onQuietStart: (LocalTime) -> Unit = {},
    val onOpen: (Route) -> Unit = {},
)

/** Relu à chaque retour sur l'écran : ils se changent dans les réglages du téléphone. */
@Composable
private fun rememberBlockedChannels(context: Context): List<SaimeChannel> {
    val access = remember(context) { NotificationAccess(context) }
    var blocked by remember { mutableStateOf(access.blockedChannels()) }
    LifecycleResumeEffect(access) {
        blocked = access.blockedChannels()
        onPauseOrDispose {}
    }
    return blocked
}

@Composable
internal fun NotificationsSettingsContent(
    state: NotificationsSettingsState,
    block: SystemBlock?,
    actions: NotificationsSettingsEvents,
    modifier: Modifier = Modifier,
    liveWatch: @Composable () -> Unit = {},
) {
    val settings = state.settings
    var pickingQuietStart by rememberSaveable { mutableStateOf(false) }
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        if (block != null) BlockedCard(block, actions.onAllow, actions.onOpenPhoneSettings)

        SectionHeader(stringResource(R.string.notif_settings_intensity_title))
        IntensityOptions(settings.notifications.intensity, actions.onIntensity)

        SectionHeader(stringResource(R.string.notif_settings_preview_title), Modifier.padding(top = Spacing.md))
        TypicalDayCard(state.typicalDay)

        SectionHeader(stringResource(R.string.notif_settings_quiet_title), Modifier.padding(top = Spacing.md))
        QuietCard(
            settings = settings,
            onEditStart = { pickingQuietStart = true },
            onEditRhythm = { actions.onOpen(Route.GoalsSettings) },
        )

        SectionHeader(stringResource(R.string.notif_settings_kinds_title), Modifier.padding(top = Spacing.md))
        KindsCard(settings, actions.onKind)
        liveWatch()
    }
    if (pickingQuietStart) {
        QuietStartSheet(
            initial = settings.notifications.quietStart,
            wakeTime = settings.wakeTime,
            onSave = {
                pickingQuietStart = false
                actions.onQuietStart(it)
            },
            onDismiss = { pickingQuietStart = false },
        )
    }
}
