package fr.saime.app.data.health

import androidx.health.connect.client.time.TimeRangeFilter
import fr.saime.domain.model.Entry
import fr.saime.domain.model.EntrySource
import fr.saime.domain.model.GoalId
import fr.saime.domain.repo.EntryRepository
import java.time.LocalDate

/** De [first] à minuit à la fin de [last], à l'heure locale. */
internal fun wholeDays(first: LocalDate, last: LocalDate): TimeRangeFilter =
    TimeRangeFilter.between(first.atStartOfDay(), last.plusDays(1).atStartOfDay())

/**
 * Enregistre ce que Health Connect contient de [goals] pour [days]. N'écrit que ce qui change, et retire une mesure
 * effacée de Health Connect.
 */
internal suspend fun EntryRepository.replaceMeasures(goals: Set<GoalId>, days: List<LocalDate>, measured: List<Entry>) {
    val saved = getRange(days.min()..days.max())
        .filter { it.goal in goals && it.source == EntrySource.HEALTH_CONNECT && it.date in days }
    val changed = measured - saved.map { it.copy(id = 0) }.toSet()
    if (changed.isNotEmpty()) putAll(changed)

    val found = measured.map { it.goal to it.date }.toSet()
    saved.filter { (it.goal to it.date) !in found }.forEach { delete(it.id) }
}
