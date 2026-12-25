package fr.saime.app.ui.goal.sport

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import fr.saime.app.sync.TodayStateHolder
import fr.saime.domain.engine.sport.SessionInput
import fr.saime.domain.engine.sport.SportDay
import fr.saime.domain.engine.sport.sportCycleOn
import fr.saime.domain.model.SportStepType
import fr.saime.domain.model.Suggestion
import fr.saime.domain.repo.EntryRepository
import fr.saime.domain.repo.SettingsRepository
import fr.saime.domain.repo.SuggestionRepository
import fr.saime.domain.time.Clock
import fr.saime.domain.usecase.SportActions
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Ce que montre la saisie du sport. [day] : voir [SportViewModel.day]. */
data class SportState(val day: SportDay?, val pending: List<Suggestion>)

@HiltViewModel
class SportViewModel @Inject constructor(
    private val clock: Clock,
    private val today: TodayStateHolder,
    private val entries: EntryRepository,
    private val settings: SettingsRepository,
    private val suggestions: SuggestionRepository,
    private val sport: SportActions,
) : ViewModel() {

    /**
     * Lit directement les entrées : la séance s'affiche dès l'appui, sans attendre la fin du rafraîchissement. `null` si
     * une séance ajoutée ce jour-là ne compterait plus.
     */
    fun day(date: LocalDate): Flow<SportDay?> =
        combine(entries.observeDay(date), settings.settings, today.state.filterNotNull()) { saved, settings, refresh ->
            refresh.player.sportCycleOn(date, refresh.today.date, settings)
                ?.let { SportDay.of(date, saved, it, clock.zone()) }
        }.distinctUntilChanged()

    /** Séances de la montre en attente d'une réponse, de [since] à [date]. */
    fun pending(since: LocalDate, date: LocalDate): Flow<List<Suggestion>> =
        suggestions.observePending(since).map { pending -> pending.filter { it.date <= date } }

    /** Les deux à la fois : une séance proposée après coup décalerait la page. */
    fun state(since: LocalDate, date: LocalDate): Flow<SportState> = combine(day(date), pending(since, date), ::SportState)

    fun completeDueSession(date: LocalDate) {
        viewModelScope.launch { sport.completeDueSession(date) }
    }

    fun addSession(date: LocalDate, input: SessionInput) {
        viewModelScope.launch { sport.addSession(input.type, input.durationMinutes, date) }
    }

    fun removeSession(id: Long) {
        viewModelScope.launch { sport.removeSession(id) }
    }

    fun acceptSuggestion(id: String, type: SportStepType) {
        viewModelScope.launch { sport.acceptSuggestion(id, type) }
    }

    fun dismissSuggestion(id: String) {
        viewModelScope.launch { sport.dismissSuggestion(id) }
    }
}
