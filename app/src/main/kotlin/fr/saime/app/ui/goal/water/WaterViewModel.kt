package fr.saime.app.ui.goal.water

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import fr.saime.domain.engine.day.WaterDay
import fr.saime.domain.repo.EntryRepository
import fr.saime.domain.repo.SettingsRepository
import fr.saime.domain.time.Clock
import fr.saime.domain.usecase.WaterActions
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

@HiltViewModel
class WaterViewModel @Inject constructor(
    private val clock: Clock,
    private val entries: EntryRepository,
    private val settings: SettingsRepository,
    private val water: WaterActions,
) : ViewModel() {

    /**
     * Lit directement les entrées : un verre se remplit dès l'appui, sans attendre la fin du rafraîchissement, qui
     * interroge toutes les sources.
     */
    fun day(date: LocalDate, targetMl: Double): Flow<WaterDay> =
        combine(entries.observeDay(date), settings.settings) { saved, settings ->
            WaterDay.of(date, saved, targetMl, settings.glassSizeMl, clock.zone())
        }

    fun addGlass(date: LocalDate) {
        viewModelScope.launch { water.addGlass(date) }
    }

    fun undoLastGlass(date: LocalDate) {
        viewModelScope.launch { water.undoLastGlass(date) }
    }
}
