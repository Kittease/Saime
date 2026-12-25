package fr.saime.domain.usecase

import fr.saime.domain.model.Entry
import fr.saime.domain.model.EntrySource
import fr.saime.domain.model.GoalId
import fr.saime.domain.repo.EntryRepository
import fr.saime.domain.repo.SettingsRepository
import fr.saime.domain.time.Clock
import java.time.LocalDate

class WaterActions(
    private val clock: Clock,
    private val settings: SettingsRepository,
    private val entries: EntryRepository,
    private val gesture: UserGesture,
) {
    /** Ajoute un verre, à la taille réglée. */
    suspend fun addGlass(date: LocalDate = clock.today()): ActionResult = gesture.performOn(date) {
        entries.put(
            Entry(
                goal = GoalId.WATER,
                date = date,
                at = clock.now(),
                value = settings.get().glassSizeMl.toDouble(),
                source = EntrySource.MANUAL,
            ),
        )
        true
    }

    suspend fun undoLastGlass(date: LocalDate = clock.today()): ActionResult = gesture.performOn(date) {
        entries.deleteLatest(GoalId.WATER, date) != null
    }
}
