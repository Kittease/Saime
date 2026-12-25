package fr.saime.app.ui.goal.sleep

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import fr.saime.domain.engine.sleep.NightCheck
import fr.saime.domain.engine.sleep.NightDay
import fr.saime.domain.engine.sleep.NightInput
import fr.saime.domain.repo.EntryRepository
import fr.saime.domain.repo.SettingsRepository
import fr.saime.domain.time.Clock
import fr.saime.domain.usecase.NightActions
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/** La nuit d'une journée, et les heures que propose sa saisie. */
data class NightState(val night: NightDay, val suggested: NightInput)

@HiltViewModel
class SleepViewModel @Inject constructor(
    private val clock: Clock,
    private val entries: EntryRepository,
    private val settings: SettingsRepository,
    private val nights: NightActions,
) : ViewModel() {

    /** Lit directement les entrées : la nuit saisie s'affiche sans attendre la fin du rafraîchissement. */
    fun night(date: LocalDate): Flow<NightState> =
        combine(entries.observeDay(date), settings.settings) { saved, settings ->
            val night = NightDay.of(saved, clock.zone())
            NightState(night, NightInput.suggested(night, settings, date, clock.now(), clock.zone()))
        }

    fun check(date: LocalDate, input: NightInput): NightCheck = input.check(date, clock.now(), clock.zone())

    /** N'enregistre rien si la saisie est incohérente. */
    fun save(date: LocalDate, input: NightInput) {
        val valid = check(date, input) as? NightCheck.Valid ?: return
        viewModelScope.launch { nights.saveNight(valid.sleepMinutes, input.bedtime, date) }
    }

    fun clearCorrection(date: LocalDate) {
        viewModelScope.launch { nights.clearCorrection(date) }
    }
}
