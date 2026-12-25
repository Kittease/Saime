package fr.saime.app.ui.settings.sport

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import fr.saime.app.sync.TodayStateHolder
import fr.saime.domain.engine.sport.CycleEdit
import fr.saime.domain.engine.sport.DayCycle
import fr.saime.domain.engine.sport.PlannedStep
import fr.saime.domain.engine.sport.SportCycleEngine
import fr.saime.domain.repo.PlayerRepository
import fr.saime.domain.repo.SettingsRepository
import fr.saime.domain.time.Clock
import fr.saime.domain.usecase.SportActions
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SportSettingsState(
    /** Le cycle et l'étape due aujourd'hui. */
    val day: DayCycle,
    val preview: List<PlannedStep>,
)

@HiltViewModel
class SportSettingsViewModel @Inject constructor(
    settings: SettingsRepository,
    player: PlayerRepository,
    today: TodayStateHolder,
    private val clock: Clock,
    private val sport: SportActions,
) : ViewModel() {

    /**
     * Le cycle demandé, le temps de l'enregistrer : l'étape déplacée reste où le doigt l'a posée, et deux appuis
     * rapprochés s'enchaînent.
     */
    private val requested = MutableStateFlow<DayCycle?>(null)

    /** `null` le temps de lire les réglages. Le jour change avec le rafraîchissement de minuit. */
    val state: StateFlow<SportSettingsState?> =
        combine(settings.settings, player.state, requested, today.state) { saved, player, requested, _ ->
            val day = requested ?: DayCycle(saved.sportCycle, player.sportPosition)
            SportSettingsState(
                day,
                SportCycleEngine.preview(day.cycle, day.position, clock.today(), pause = saved.pause),
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), null)

    fun edit(edit: CycleEdit) {
        val after = edit.applyTo(requested.value ?: state.value?.day ?: return)
        requested.value = after
        viewModelScope.launch {
            sport.editCycle(edit)
            // Un autre changement a pu être demandé entre-temps : c'est à lui de rendre la main.
            requested.compareAndSet(after, null)
        }
    }

    private companion object {
        const val STOP_AFTER_MILLIS = 5_000L
    }
}
