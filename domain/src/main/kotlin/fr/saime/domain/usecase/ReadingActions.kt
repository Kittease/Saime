package fr.saime.domain.usecase

import fr.saime.domain.model.Entry
import fr.saime.domain.model.EntryMeta
import fr.saime.domain.model.EntrySource
import fr.saime.domain.model.GoalId
import fr.saime.domain.repo.EntryRepository
import fr.saime.domain.repo.SettingsRepository
import fr.saime.domain.time.Clock
import java.time.LocalDate

class ReadingActions(
    private val clock: Clock,
    private val settings: SettingsRepository,
    private val entries: EntryRepository,
    private val gesture: UserGesture,
) {
    /** Ajoute un chapitre, rattaché au livre en cours s'il y en a un. */
    suspend fun addChapter(date: LocalDate = clock.today()): ActionResult = gesture.performOn(date) {
        val book = settings.get().currentBook
        entries.put(
            Entry(
                goal = GoalId.READING,
                date = date,
                at = clock.now(),
                value = 1.0,
                source = EntrySource.MANUAL,
                meta = if (book.isBlank()) emptyMap() else mapOf(EntryMeta.BOOK to book),
            ),
        )
        true
    }

    suspend fun removeLastChapter(date: LocalDate = clock.today()): ActionResult = gesture.performOn(date) {
        entries.deleteLatest(GoalId.READING, date) != null
    }

    /** Un titre vide retire le livre en cours. Les chapitres déjà lus gardent le leur. */
    suspend fun setCurrentBook(title: String): ActionResult = gesture.perform {
        val book = title.trim()
        val changed = settings.get().currentBook != book
        if (changed) settings.update { it.copy(currentBook = book) }
        changed
    }
}
