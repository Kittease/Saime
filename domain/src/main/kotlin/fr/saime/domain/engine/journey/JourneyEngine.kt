package fr.saime.domain.engine.journey

import fr.saime.domain.engine.recap.WeeklyRecap
import fr.saime.domain.engine.recap.WeeklyRecapEngine
import fr.saime.domain.engine.streak.StreakEngine
import fr.saime.domain.engine.streak.StreakResult
import fr.saime.domain.model.DayOutcome
import fr.saime.domain.model.DaySummary
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters

/** Le chemin parcouru (conception §7, « Parcours »), lu dans des journées déjà calculées. */
object JourneyEngine {
    private const val DAYS_PER_WEEK = 7

    /**
     * Calendrier de [month], ramené entre le mois de la première journée de [days] et celui de [today].
     *
     * @param days tout l'historique, dans l'ordre chronologique, journée en cours comprise.
     */
    fun month(month: YearMonth, days: List<DaySummary>, today: LocalDate): CalendarMonth {
        val last = YearMonth.from(today)
        val first = minOf(days.firstOrNull()?.let { YearMonth.from(it.date) } ?: last, last)
        val shown = month.coerceIn(first, last)
        val byDate = days.associateBy { it.date }

        val blanks = List<CalendarDay?>(shown.atDay(1).dayOfWeek.value - 1) { null }
        val cells = (1..shown.lengthOfMonth()).map { dayOfMonth ->
            val date = shown.atDay(dayOfMonth)
            val summary = byDate[date]?.takeIf { date <= today }
            CalendarDay(date, statusOf(date, summary, today), summary)
        }
        val weeks = (blanks + cells).chunked(DAYS_PER_WEEK) { week ->
            week + List(DAYS_PER_WEEK - week.size) { null }
        }
        return CalendarMonth(shown, weeks, hasPrevious = shown > first, hasNext = shown < last)
    }

    /**
     * Journées à valider avant de gagner un gel, au moins 1 ; `null` si le stock est plein. Aujourd'hui en fait partie
     * tant qu'elle n'est pas validée.
     */
    fun daysToNextFreeze(streak: StreakResult): Int? =
        if (streak.freezeStock >= StreakEngine.MAX_FREEZES) {
            null
        } else {
            StreakEngine.FREEZE_EVERY - streak.current % StreakEngine.FREEZE_EVERY
        }

    /** `null` sans engagement. */
    fun commitment(targetDays: Int?, streak: StreakResult): CommitmentProgress? {
        if (targetDays == null || targetDays <= 0) return null
        val kept = streak.best >= targetDays
        return CommitmentProgress(targetDays, if (kept) targetDays else streak.current, kept)
    }

    /** Bilans des semaines terminées, de la plus récente à la première. [days] : comme pour [month]. */
    fun pastRecaps(days: List<DaySummary>, today: LocalDate): List<WeeklyRecap> {
        val first = days.firstOrNull()?.date ?: return emptyList()
        return generateSequence(mondayOf(today).minusWeeks(1)) { it.minusWeeks(1) }
            .takeWhile { it >= mondayOf(first) }
            .map { WeeklyRecapEngine.recap(it, days) }
            .toList()
    }

    private fun statusOf(date: LocalDate, summary: DaySummary?, today: LocalDate): CalendarStatus = when {
        date > today -> CalendarStatus.UPCOMING
        summary == null -> CalendarStatus.UNTRACKED
        // Une pause n'attend pas minuit : la journée ne comptera pas.
        summary.paused -> CalendarStatus.PAUSED
        else -> when (summary.outcome) {
            DayOutcome.IN_PROGRESS -> if (date < today) CalendarStatus.AWAITING_NIGHT else CalendarStatus.IN_PROGRESS
            DayOutcome.PERFECT -> CalendarStatus.PERFECT
            DayOutcome.VALIDATED -> CalendarStatus.VALIDATED
            DayOutcome.FROZEN -> CalendarStatus.FROZEN
            DayOutcome.REPAIRED -> CalendarStatus.REPAIRED
            DayOutcome.PAUSED -> CalendarStatus.PAUSED
            DayOutcome.MISSED -> CalendarStatus.MISSED
        }
    }

    private fun mondayOf(date: LocalDate): LocalDate =
        date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
}
