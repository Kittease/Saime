package fr.saime.app.ui.settings.sources

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import fr.saime.app.sync.DaySync
import fr.saime.app.sync.TodayStateHolder
import fr.saime.domain.engine.checkup.CheckItem
import fr.saime.domain.engine.checkup.CheckState
import fr.saime.domain.engine.checkup.Checkup
import fr.saime.domain.time.Clock
import java.time.LocalDateTime
import java.time.ZoneId
import javax.inject.Inject
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class SourcesState(
    val checkup: Checkup,
    val checkedAt: LocalDateTime,
    val zone: ZoneId,
)

@HiltViewModel
class SourcesViewModel @Inject constructor(
    private val phone: PhoneCheck,
    private val today: TodayStateHolder,
    private val sync: DaySync,
    private val clock: Clock,
) : ViewModel() {

    private val _state = MutableStateFlow<SourcesState?>(null)

    /** `null` tant que rien n'a été lu. */
    val state: StateFlow<SourcesState?> = _state.asStateFlow()

    private val _checking = MutableStateFlow(false)

    /** Une vérification complète est en cours. */
    val checking: StateFlow<Boolean> = _checking.asStateFlow()

    private var reading: Job? = null

    init {
        // Chaque rafraîchissement de la journée dit si les sources répondent.
        viewModelScope.launch { today.state.collect { read() } }
    }

    /** À chaque retour sur la page : une autorisation se change depuis les réglages du téléphone. */
    fun read() {
        reading?.cancel()
        reading = viewModelScope.launch {
            readOnce()
            // Le rafraîchissement qui vient de finir a pu lancer le service de veille : il lui faut un instant.
            if (_state.value?.checkup?.get(CheckItem.LIVE_WATCH)?.state == CheckState.TO_FIX) {
                delay(SERVICE_START)
                readOnce()
            }
        }
    }

    /** « Tout vérifier », ou un accès qui vient d'être donné : relit aussi les sources elles-mêmes. */
    fun verify() {
        if (_checking.value) return
        _checking.value = true
        viewModelScope.launch {
            try {
                sync.run("vérification des sources")
                readOnce()
            } finally {
                _checking.value = false
            }
        }
    }

    private suspend fun readOnce() {
        val facts = phone.read(today.state.value?.sources.orEmpty())
        val now = clock.now()
        val zone = clock.zone()
        _state.value = SourcesState(Checkup.of(facts, now), now.atZone(zone).toLocalDateTime(), zone)
    }

    private companion object {
        val SERVICE_START = 2.seconds
    }
}
