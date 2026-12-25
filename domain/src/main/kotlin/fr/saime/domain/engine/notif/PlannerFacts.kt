package fr.saime.domain.engine.notif

import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalProgress
import fr.saime.domain.model.NotificationLogEntry
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

internal val PlannerInput.date: LocalDate get() = now.atZone(zone).toLocalDate()

internal val PlannerInput.sentToday: List<NotificationLogEntry>
    get() = log.filter { it.sentAt.atZone(zone).toLocalDate() == date }

internal fun PlannerInput.goal(goal: GoalId): GoalProgress? = today.goals.find { it.goal == goal }

internal fun PlannerInput.rescuePath(): List<RescueStep>? {
    val midnight: Instant = date.plusDays(1).atStartOfDay(zone).toInstant()
    return rescuePath(today, settings, minutesLeft = Duration.between(now, midnight).toMinutes())
}

/** La journée est perdue, mais un gel gardera la série. */
internal fun PlannerInput.freezeCovers(): Boolean =
    !today.validated && today.activeCount > 0 && rescuePath() == null &&
        streak.current > 0 && streak.freezesInStock > 0
