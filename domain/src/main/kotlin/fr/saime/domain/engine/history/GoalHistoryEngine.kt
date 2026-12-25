package fr.saime.domain.engine.history

import fr.saime.domain.model.DaySummary
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalStatus
import java.time.LocalDate

/** L'historique d'un objectif, jour par jour (conception §7, détail d'un objectif). */
object GoalHistoryEngine {
    const val HISTORY_DAYS = 30

    /** Les [HISTORY_DAYS] derniers jours, [today] compris. */
    fun window(today: LocalDate): ClosedRange<LocalDate> = today.minusDays(HISTORY_DAYS - 1L)..today

    /**
     * @param days journées enregistrées ; celles hors de la fenêtre sont ignorées, une journée absente est sans donnée.
     * @param firstDay premier jour suivi : une journée antérieure est sans donnée, même si elle est enregistrée.
     */
    fun history(goal: GoalId, days: List<DaySummary>, firstDay: LocalDate, today: LocalDate): GoalHistory {
        val byDate = days.associateBy { it.date }
        val window = window(today)
        val dates = generateSequence(window.start) { it.plusDays(1) }.takeWhile { it <= window.endInclusive }
        return GoalHistory(goal, dates.map { date -> goalDay(goal, date, byDate[date].takeIf { date >= firstDay }) }.toList())
    }

    private fun goalDay(goal: GoalId, date: LocalDate, day: DaySummary?): GoalDay {
        val progress = day?.goals?.find { it.goal == goal } ?: return GoalDay(date, GoalDayResult.NO_DATA, progress = null)
        val result = when {
            day.paused -> GoalDayResult.PAUSED
            else -> when (progress.status) {
                GoalStatus.MET, GoalStatus.ON_TRACK -> GoalDayResult.REACHED
                GoalStatus.MISSED -> GoalDayResult.MISSED
                GoalStatus.PENDING -> if (day.closed) GoalDayResult.MISSED else GoalDayResult.OPEN
                // Une journée clôturée n'attend plus que son coucher.
                GoalStatus.UNKNOWN -> GoalDayResult.OPEN
            }
        }
        return GoalDay(date, result, progress)
    }
}
