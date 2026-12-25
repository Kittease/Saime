package fr.saime.app.ui.goal.reading

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import fr.saime.domain.engine.day.ReadingDay
import fr.saime.domain.repo.EntryRepository
import fr.saime.domain.repo.SettingsRepository
import fr.saime.domain.usecase.ReadingActions
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@HiltViewModel
class ReadingViewModel @Inject constructor(
    private val entries: EntryRepository,
    private val settings: SettingsRepository,
    private val reading: ReadingActions,
) : ViewModel() {

    /** Titre du livre en cours, vide s'il n'y en a pas. */
    val book: Flow<String> = settings.settings.map { it.currentBook }.distinctUntilChanged()

    /**
     * Lit directement les entrées : le compteur suit l'appui, sans attendre la fin du rafraîchissement, qui interroge
     * toutes les sources.
     */
    fun day(date: LocalDate, today: LocalDate): Flow<ReadingDay> =
        entries.observeRange(LocalDate.EPOCH..today).map { ReadingDay.of(date, it) }.distinctUntilChanged()

    /** @param title contenu du champ, peut-être pas encore enregistré : le chapitre doit citer ce livre-là. */
    fun addChapter(date: LocalDate, title: String) {
        viewModelScope.launch {
            commitBook(title)
            reading.addChapter(date)
        }
    }

    fun removeLastChapter(date: LocalDate) {
        viewModelScope.launch { reading.removeLastChapter(date) }
    }

    fun saveBook(title: String) {
        viewModelScope.launch { commitBook(title) }
    }

    /** Quitter le champ sans rien changer n'est pas un geste : pas de rafraîchissement pour rien. */
    private suspend fun commitBook(title: String) {
        if (title.trim() != settings.get().currentBook) reading.setCurrentBook(title)
    }
}
