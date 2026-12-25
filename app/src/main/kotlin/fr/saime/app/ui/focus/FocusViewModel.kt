package fr.saime.app.ui.focus

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import fr.saime.app.focus.FocusCenter
import fr.saime.app.sync.TodayStateHolder
import fr.saime.domain.engine.focus.FocusAction
import fr.saime.domain.engine.focus.FocusStatus
import fr.saime.domain.engine.focus.completedCount
import fr.saime.domain.model.FocusSettings
import fr.saime.domain.model.PlantStage
import fr.saime.domain.repo.FocusRepository
import fr.saime.domain.repo.SettingsRepository
import fr.saime.domain.time.Clock
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class FocusUiState(
    val status: FocusStatus,
    val settings: FocusSettings,
    val completedToday: Int,
    /** Fuseau de l'heure de fin. */
    val zone: ZoneId,
    /** La taille de la mascotte ; `null` tant que la journée n'a pas été lue. */
    val plant: PlantStage?,
)

/** Le minuteur Pomodoro à l'écran : l'état vient de [FocusCenter], les gestes y retournent. */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class FocusViewModel @Inject constructor(
    private val center: FocusCenter,
    private val clock: Clock,
    settings: SettingsRepository,
    focus: FocusRepository,
    today: TodayStateHolder,
) : ViewModel() {
    private val started = SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS)
    private val status = center.status.stateIn(viewModelScope, started, null).filterNotNull()

    /** Relu à chaque seconde : le compte repart de zéro à minuit. */
    private val completedToday = status
        .map { clock.today() }
        .distinctUntilChanged()
        .flatMapLatest(focus::observeDay)
        .map { it.completedCount }

    /** `null` le temps de lire le minuteur. */
    val state: StateFlow<FocusUiState?> =
        combine(status, settings.settings.map { it.focus }, completedToday, today.state) { status, rules, completed, day ->
            FocusUiState(status, rules, completed, clock.zone(), day?.level?.stage)
        }.stateIn(viewModelScope, started, null)

    fun perform(action: FocusAction) {
        viewModelScope.launch { center.perform(action) }
    }

    fun onShown() = center.onShown()

    private companion object {
        const val STOP_AFTER_MILLIS = 5_000L
    }
}
