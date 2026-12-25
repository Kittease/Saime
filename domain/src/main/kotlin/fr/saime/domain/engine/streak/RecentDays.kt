package fr.saime.domain.engine.streak

import fr.saime.domain.model.DayOutcome
import java.time.LocalDate

/** La pastille d'un jour passé, là où la place ne permet pas de distinguer tous les résultats. */
enum class DayMark {
    /** La série a avancé, ou a été rétablie. */
    DONE,

    /** Ratée, mais protégée par un gel. */
    FROZEN,
    MISSED,

    /** La journée n'a pas compté. */
    PAUSED,

    /** Son verdict attend la nuit qui l'a suivie (conception §3.3). */
    PENDING,

    /** Avant le premier jour suivi. */
    NONE,
}

/** Un jour passé ; [outcome] est `null` avant le premier jour suivi. */
data class RecentDay(val date: LocalDate, val outcome: DayOutcome?) {
    val mark: DayMark get() = markOf(outcome)
}

fun markOf(outcome: DayOutcome?): DayMark = when (outcome) {
    DayOutcome.VALIDATED, DayOutcome.PERFECT, DayOutcome.REPAIRED -> DayMark.DONE
    DayOutcome.FROZEN -> DayMark.FROZEN
    DayOutcome.MISSED -> DayMark.MISSED
    DayOutcome.PAUSED -> DayMark.PAUSED
    DayOutcome.IN_PROGRESS -> DayMark.PENDING
    null -> DayMark.NONE
}

/** Les [count] jours avant aujourd'hui, du plus ancien à hier. */
fun StreakResult.recentDays(count: Int): List<RecentDay> {
    val outcomes = days.associate { it.date to it.outcome }
    return (count downTo 1).map { ago ->
        val date = today.date.minusDays(ago.toLong())
        RecentDay(date, outcomes[date])
    }
}
