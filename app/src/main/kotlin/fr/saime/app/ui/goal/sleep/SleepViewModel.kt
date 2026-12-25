package fr.saime.app.ui.goal.sleep

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import fr.saime.domain.engine.sleep.NightCheck
import fr.saime.domain.engine.sleep.NightDay
import fr.saime.domain.engine.sleep.NightInput
import fr.saime.domain.engine.sleep.wakeDateFor
import fr.saime.domain.model.GoalId
import fr.saime.domain.repo.EntryRepository
import fr.saime.domain.repo.SettingsRepository
import fr.saime.domain.time.Clock
import fr.saime.domain.usecase.NightActions
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/** La nuit qui compte pour une journée, et les heures que propose sa saisie. */
data class NightState(
    val night: NightDay,
    val suggested: NightInput,
    /** Jour du réveil : celui où la nuit s'enregistre, se saisit et se corrige. */
    val wakeDate: LocalDate,
    val today: LocalDate,
) {
    /** La nuit n'a pas commencé : le coucher de ce soir ne se saisit pas encore. */
    val upcoming: Boolean get() = wakeDate > today
}

@HiltViewModel
class SleepViewModel @Inject constructor(
    private val clock: Clock,
    private val entries: EntryRepository,
    private val settings: SettingsRepository,
    private val nights: NightActions,
) : ViewModel() {

    /**
     * La nuit que [goal] compte pour la journée du [day] : pour le coucher, celle qui la suit (conception §2.2).
     *
     * Lit directement les entrées : la nuit saisie s'affiche sans attendre la fin du rafraîchissement.
     */
    fun night(goal: GoalId, day: LocalDate): Flow<NightState> {
        val wakeDate = goal.wakeDateFor(day)
        return combine(entries.observeDay(wakeDate), settings.settings) { saved, settings ->
            val night = NightDay.of(saved, clock.zone())
            val suggested = NightInput.suggested(night, settings, wakeDate, clock.now(), clock.zone())
            NightState(night, suggested, wakeDate, clock.today())
        }
    }

    /** [date] : jour du réveil, ici et dans les gestes qui suivent. */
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
