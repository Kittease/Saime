package fr.saime.domain.engine.xp

import fr.saime.domain.model.DayOutcome
import fr.saime.domain.model.DaySummary
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalProgress
import fr.saime.domain.model.GoalStatus
import java.time.LocalDate

internal fun goal(id: GoalId, status: GoalStatus, halfDone: Boolean = false) =
    GoalProgress(goal = id, status = status, value = 0.0, target = 1.0, ratio = 0f, halfDone = halfDone)

internal fun day(
    goals: List<GoalProgress>,
    closed: Boolean = true,
    threshold: Int = 5,
    paused: Boolean = false,
    xp: Int = 0,
): DaySummary = DaySummary(
    date = LocalDate.of(2026, 12, 24),
    goals = goals,
    metCount = goals.count { it.status == GoalStatus.MET || it.status == GoalStatus.ON_TRACK },
    activeCount = goals.size,
    threshold = threshold,
    closed = closed,
    paused = paused,
    outcome = DayOutcome.IN_PROGRESS,
    xp = xp,
)

/** Les sept objectifs : les [met] premiers atteints, les autres ratés. */
internal fun closedDay(met: Int, paused: Boolean = false): DaySummary =
    day(GoalId.entries.mapIndexed { i, id -> goal(id, if (i < met) GoalStatus.MET else GoalStatus.MISSED) }, paused = paused)

/** Journée en cours : temps d'écran dans l'état [screen], [otherMet] autres objectifs atteints, le reste en attente. */
internal fun openDay(screen: GoalProgress, otherMet: Int): DaySummary {
    val others = (GoalId.entries - GoalId.SCREEN_TIME)
        .mapIndexed { i, id -> goal(id, if (i < otherMet) GoalStatus.MET else GoalStatus.PENDING) }
    return day(others + screen, closed = false)
}
