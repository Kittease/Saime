package fr.saime.app.ui.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import fr.saime.app.sync.TodayStateHolder
import fr.saime.app.ui.settings.goals.GoalsEditor
import fr.saime.app.ui.settings.sources.PhoneCheck
import fr.saime.app.widget.SaimeWidgets
import fr.saime.domain.engine.checkup.Checkup
import fr.saime.domain.engine.settings.GoalsEdit
import fr.saime.domain.model.OnboardingStep
import fr.saime.domain.model.Settings
import fr.saime.domain.repo.SettingsRepository
import fr.saime.domain.time.Clock
import fr.saime.domain.usecase.OnboardingActions
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Ce que l'accueil lit sur le téléphone. */
data class PhoneState(val checkup: Checkup, val widgetPlaced: Boolean)

data class OnboardingState(
    val settings: Settings,
    /** `null` tant que le téléphone n'a pas été lu. */
    val phone: PhoneState?,
)

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    settings: SettingsRepository,
    private val editor: GoalsEditor,
    private val actions: OnboardingActions,
    private val phoneCheck: PhoneCheck,
    private val widgets: SaimeWidgets,
    private val today: TodayStateHolder,
    private val clock: Clock,
) : ViewModel() {

    private val phone = MutableStateFlow<PhoneState?>(null)

    /** `null` le temps de lire les réglages. */
    val state: StateFlow<OnboardingState?> = combine(settings.settings, phone, ::OnboardingState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), null)

    private var reading: Job? = null

    fun edit(edit: GoalsEdit) = editor.edit(edit)

    fun goTo(step: OnboardingStep) {
        viewModelScope.launch { actions.goTo(step) }
    }

    fun commit(days: Int?) {
        viewModelScope.launch { actions.commit(days) }
    }

    fun finish() {
        viewModelScope.launch { actions.finish() }
    }

    /** À chaque retour sur l'accueil : un accès se donne depuis les écrans du téléphone. */
    fun readPhone() {
        reading?.cancel()
        reading = viewModelScope.launch {
            val facts = phoneCheck.read(today.state.value?.sources.orEmpty())
            phone.value = PhoneState(Checkup.of(facts, clock.now()), widgets.anyPlaced())
        }
    }

    fun requestWidget() {
        // La réponse n'apprend rien : le lanceur dit oui même quand il refuse.
        viewModelScope.launch { widgets.requestPin(TODAY_WIDGET) }
    }

    private companion object {
        const val STOP_AFTER_MILLIS = 5_000L
        const val TODAY_WIDGET = "today"
    }
}
