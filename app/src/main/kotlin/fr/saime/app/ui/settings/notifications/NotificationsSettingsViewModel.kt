package fr.saime.app.ui.settings.notifications

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import fr.saime.app.notif.NotificationCenter
import fr.saime.app.sync.TodayStateHolder
import fr.saime.domain.model.NotificationIntensity
import fr.saime.domain.model.NotificationKind
import fr.saime.domain.model.Settings
import fr.saime.domain.repo.SettingsRepository
import fr.saime.domain.time.Clock
import fr.saime.domain.usecase.NotificationSettingsActions
import java.time.LocalTime
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class NotificationsSettingsState(
    val settings: Settings,
    /** `null` tant que la journée n'a pas été rafraîchie une première fois. */
    val typicalDay: TypicalDay?,
)

/** Les rappels d'aujourd'hui si tout restait à faire. */
data class TypicalDay(val slots: List<Slot>, val paused: Boolean) {
    data class Slot(val kind: NotificationKind, val at: LocalTime)
}

@HiltViewModel
class NotificationsSettingsViewModel @Inject constructor(
    settings: SettingsRepository,
    today: TodayStateHolder,
    private val clock: Clock,
    private val notifications: NotificationCenter,
    private val actions: NotificationSettingsActions,
) : ViewModel() {

    /** `null` le temps de lire les réglages. L'aperçu les suit sans attendre la fin du rafraîchissement. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<NotificationsSettingsState?> =
        combine(settings.settings, today.state, ::Pair)
            .mapLatest { (saved, refresh) ->
                NotificationsSettingsState(
                    settings = saved,
                    typicalDay = refresh?.let {
                        val slots = notifications.typicalDay(it)
                            .map { slot -> TypicalDay.Slot(slot.kind, slot.at.atZone(clock.zone()).toLocalTime()) }
                        TypicalDay(slots, paused = saved.pause?.contains(clock.today()) == true)
                    },
                )
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), null)

    fun setIntensity(intensity: NotificationIntensity) {
        viewModelScope.launch { actions.setIntensity(intensity) }
    }

    fun setKindEnabled(kind: NotificationKind, enabled: Boolean) {
        viewModelScope.launch { actions.setKindEnabled(kind, enabled) }
    }

    fun setQuietStart(start: LocalTime) {
        viewModelScope.launch { actions.setQuietStart(start) }
    }

    private companion object {
        const val STOP_AFTER_MILLIS = 5_000L
    }
}
