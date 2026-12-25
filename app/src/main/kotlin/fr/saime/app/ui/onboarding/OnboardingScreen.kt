package fr.saime.app.ui.onboarding

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.saime.app.data.health.HealthReadPermission
import fr.saime.app.data.health.RequestHealthPermissions
import fr.saime.app.data.health.healthConnectSettings
import fr.saime.app.data.usage.UsageAccess
import fr.saime.app.notif.rememberNotificationPermission
import fr.saime.app.ui.nav.AppNavigator
import fr.saime.app.ui.nav.Route
import fr.saime.app.ui.settings.goals.TimeSheet
import fr.saime.app.ui.settings.sources.MiFitnessGuideSheet
import fr.saime.app.ui.settings.sources.PhoneScreens
import fr.saime.app.ui.settings.sources.openMiFitness
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.domain.engine.checkup.CheckIssue
import fr.saime.domain.engine.checkup.CheckItem
import fr.saime.domain.engine.settings.GoalsEdit
import fr.saime.domain.engine.settings.TimeSetting
import fr.saime.domain.model.OnboardingStep

private const val FADE_MILLIS = 180

/** Part de la largeur parcourue par une étape qui entre ou qui sort. */
private const val SLIDE_FRACTION = 6

/** Tout ce que l'on peut faire pendant l'accueil. */
internal class OnboardingGestures(
    val goTo: (OnboardingStep) -> Unit = {},
    val edit: (GoalsEdit) -> Unit = {},
    val open: (Route) -> Unit = {},
    val commit: (Int?) -> Unit = {},
    val grant: (AccessGrant) -> Unit = {},
    val requestWidget: () -> Unit = {},
    val finish: () -> Unit = {},
)

/** Ce qui s'accorde ou se règle hors de Saime. */
internal enum class AccessGrant { NOTIFICATIONS, HEALTH, USAGE, AUTOSTART, BATTERY, MI_FITNESS, MI_FITNESS_GUIDE }

/**
 * Premier lancement (conception §7). Une étape par page ; celle où l'on en est est enregistrée.
 *
 * L'écran ne navigue pas à la fin : `Settings.onboardingDone` suffit pour arriver sur Aujourd'hui.
 */
@Composable
fun OnboardingScreen(navigator: AppNavigator) {
    val viewModel = hiltViewModel<OnboardingViewModel>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    var guideOpen by rememberSaveable { mutableStateOf(false) }
    val grant = rememberGrant(viewModel::readPhone, onOpenGuide = { guideOpen = true })
    val context = LocalContext.current

    val gestures = remember(viewModel, navigator, grant) {
        OnboardingGestures(
            goTo = viewModel::goTo,
            edit = viewModel::edit,
            open = navigator::open,
            commit = viewModel::commit,
            grant = grant,
            requestWidget = viewModel::requestWidget,
            finish = viewModel::finish,
        )
    }
    state?.let { shown ->
        OnboardingContent(shown, gestures)
        if (guideOpen) {
            val installed = shown.phone?.checkup?.get(CheckItem.MI_FITNESS)?.issue != CheckIssue.NOT_INSTALLED
            MiFitnessGuideSheet(
                onOpenMiFitness = { context.openMiFitness() }.takeIf { installed },
                onDismiss = { guideOpen = false },
            )
        }
    }
}

/** Ouvre la demande ou l'écran du téléphone qui correspond, et fait relire son état au retour. */
@Composable
private fun rememberGrant(onRead: () -> Unit, onOpenGuide: () -> Unit): (AccessGrant) -> Unit {
    val context = LocalContext.current
    // Après deux refus, le système répond sans rien afficher : le bouton mène alors à Santé Connect.
    var healthRefused by rememberSaveable { mutableStateOf(false) }
    val health = rememberLauncherForActivityResult(RequestHealthPermissions()) { granted ->
        healthRefused = granted.size < HealthReadPermission.entries.size
        onRead()
    }
    val notifications = rememberNotificationPermission()
    LaunchedEffect(notifications.granted) { onRead() }
    LifecycleResumeEffect(Unit) {
        onRead()
        onPauseOrDispose {}
    }
    return remember(context, health, notifications) {
        { grant: AccessGrant ->
            when (grant) {
                AccessGrant.NOTIFICATIONS -> notifications.request()
                AccessGrant.HEALTH ->
                    if (healthRefused) {
                        context.startActivity(healthConnectSettings())
                    } else {
                        health.launch(HealthReadPermission.entries.toSet())
                    }
                AccessGrant.MI_FITNESS_GUIDE -> onOpenGuide()
                else -> context.openScreen(grant)
            }
        }
    }
}

private fun Context.openScreen(grant: AccessGrant) = when (grant) {
    AccessGrant.USAGE -> startActivity(UsageAccess(this).settingsIntent())
    AccessGrant.AUTOSTART -> PhoneScreens.openAutostart(this)
    AccessGrant.BATTERY -> PhoneScreens.openBattery(this)
    AccessGrant.MI_FITNESS -> openMiFitness()
    AccessGrant.NOTIFICATIONS, AccessGrant.HEALTH, AccessGrant.MI_FITNESS_GUIDE -> Unit
}

@Composable
internal fun OnboardingContent(state: OnboardingState, gestures: OnboardingGestures) {
    val step = state.settings.onboardingStep
    var picking by rememberSaveable { mutableStateOf<TimeSetting?>(null) }
    BackHandler(enabled = step.previous != null) { step.previous?.let(gestures.goTo) }

    OnboardingFrame(step, onBack = step.previous?.let { previous -> { gestures.goTo(previous) } }) {
        val reduced = SaimeTheme.motion.reduced
        AnimatedContent(
            targetState = step,
            transitionSpec = {
                if (reduced) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    val direction = if (targetState > initialState) 1 else -1
                    (fadeIn(tween(FADE_MILLIS)) + slideInHorizontally { direction * it / SLIDE_FRACTION }) togetherWith
                        (fadeOut(tween(FADE_MILLIS)) + slideOutHorizontally { -direction * it / SLIDE_FRACTION })
                }
            },
            label = "step",
        ) { shown ->
            // Un double appui sur la page qui sort redemande la même étape : il n'en saute aucune.
            val onNext = { shown.next?.let(gestures.goTo) ?: Unit }
            when (shown) {
                OnboardingStep.WELCOME -> WelcomeStep(state.settings, gestures.edit, onNext)
                OnboardingStep.GOALS ->
                    GoalsStep(state.settings, gestures.edit, gestures.open, onPickTime = { picking = it }, onNext)
                OnboardingStep.RHYTHM -> RhythmStep(state.settings, onPickTime = { picking = it }, onNext)
                OnboardingStep.COMMITMENT -> CommitmentStep(state.settings, gestures.commit)
                OnboardingStep.PERMISSIONS ->
                    PermissionsStep(state.settings, state.phone?.checkup, gestures.grant, onNext)
                OnboardingStep.BACKGROUND -> BackgroundStep(state.phone?.checkup, gestures.grant, onNext)
                OnboardingStep.WATCH -> WatchStep(state.phone?.checkup, gestures.grant, onNext)
                OnboardingStep.WIDGET ->
                    WidgetStep(state.phone?.widgetPlaced == true, gestures.requestWidget, onNext)
                OnboardingStep.SEED_PLANTED -> SeedPlantedStep(state.settings.firstName, gestures.finish)
            }
        }
    }
    picking?.let { setting ->
        TimeSheet(
            setting = setting,
            initial = setting.valueIn(state.settings),
            onSave = {
                picking = null
                gestures.edit(GoalsEdit.SetTime(setting, it))
            },
            onDismiss = { picking = null },
        )
    }
}
