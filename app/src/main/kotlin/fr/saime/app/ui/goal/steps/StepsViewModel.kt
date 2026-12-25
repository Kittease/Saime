package fr.saime.app.ui.goal.steps

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import fr.saime.app.data.health.HealthConnect
import fr.saime.app.data.health.HealthReadPermission
import fr.saime.app.sync.DaySync
import fr.saime.domain.engine.day.StepsDay
import fr.saime.domain.repo.EntryRepository
import fr.saime.domain.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch

@HiltViewModel
class StepsViewModel @Inject constructor(
    private val clock: Clock,
    private val entries: EntryRepository,
    private val health: HealthConnect,
    private val sync: DaySync,
) : ViewModel() {

    private val _canRead = MutableStateFlow<Boolean?>(null)

    /** L'accès aux pas dans Santé Connect ; `null` tant qu'il n'a pas été lu. */
    val canRead: StateFlow<Boolean?> = _canRead.asStateFlow()

    /** Relu aussi chaque minute : une mesure devient ancienne sans que rien d'autre ne change. */
    fun day(today: LocalDate, target: Int): Flow<StepsDay> =
        combine(entries.observeRange(today.minusDays(1)..today), everyMinute()) { saved, _ ->
            StepsDay.of(today, saved, target, clock.now(), clock.zone())
        }.distinctUntilChanged()

    /** À chaque retour sur l'écran : l'accès se retire depuis Santé Connect. */
    fun checkAccess() {
        viewModelScope.launch { readAccess() }
    }

    /** La réponse à la demande d'autorisation : les pas s'affichent sans attendre la prochaine synchro. */
    fun onAccessAnswered() {
        viewModelScope.launch { if (readAccess()) sync.run("accès aux pas accordé") }
    }

    private suspend fun readAccess(): Boolean =
        health.canRead(HealthReadPermission.STEPS).also { _canRead.value = it }

    private fun everyMinute(): Flow<Unit> = flow {
        while (true) {
            emit(Unit)
            delay(1.minutes)
        }
    }
}
