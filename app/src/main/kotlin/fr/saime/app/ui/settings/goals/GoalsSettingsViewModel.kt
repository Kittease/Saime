package fr.saime.app.ui.settings.goals

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import fr.saime.app.sync.TodayStateHolder
import fr.saime.domain.engine.settings.GoalsEdit
import fr.saime.domain.model.Settings
import fr.saime.domain.repo.SettingsRepository
import fr.saime.domain.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn

data class GoalsSettingsState(
    val settings: Settings,
    /** Dit si la pause est en cours, et borne sa date de fin. */
    val today: LocalDate,
)

@HiltViewModel
class GoalsSettingsViewModel @Inject constructor(
    settings: SettingsRepository,
    todayState: TodayStateHolder,
    clock: Clock,
    private val editor: GoalsEditor,
) : ViewModel() {

    /** `null` le temps de lire les réglages. Le jour change avec le rafraîchissement de minuit. */
    val state: StateFlow<GoalsSettingsState?> =
        combine(settings.settings, todayState.state) { saved, _ -> GoalsSettingsState(saved, clock.today()) }
            .distinctUntilChanged()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), null)

    fun edit(edit: GoalsEdit) = editor.edit(edit)

    private companion object {
        const val STOP_AFTER_MILLIS = 5_000L
    }
}
