package fr.saime.domain.engine.day

import fr.saime.domain.model.Entry
import fr.saime.domain.model.EntrySource
import fr.saime.domain.model.GoalId
import java.time.LocalDate

/** Les chapitres lus dans une journée, et depuis le début (conception §2.2). */
data class ReadingDay(
    val chapters: Int,
    /** Tous les chapitres lus depuis l'installation, quelle que soit la journée affichée. */
    val total: Int,
    /** Faux s'il n'y a aucun chapitre à retirer ce jour-là. */
    val canRemove: Boolean,
) {
    companion object {
        /** @param entries toutes les entrées de l'historique, tous objectifs confondus. */
        fun of(date: LocalDate, entries: List<Entry>): ReadingDay {
            val readings = entries.filter { it.goal == GoalId.READING }
            val day = readings.filter { it.date == date }
            return ReadingDay(
                chapters = day.chapters(),
                total = readings.chapters(),
                canRemove = day.any { it.source == EntrySource.MANUAL },
            )
        }

        private fun List<Entry>.chapters(): Int = sumOf { it.value }.toInt()
    }
}
