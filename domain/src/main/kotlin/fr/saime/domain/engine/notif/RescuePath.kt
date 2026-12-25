package fr.saime.domain.engine.notif

import fr.saime.domain.model.DaySummary
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalProgress
import fr.saime.domain.model.GoalStatus
import fr.saime.domain.model.Settings
import kotlin.math.ceil

private const val MINUTES_PER_GLASS = 5
private const val MINUTES_PER_CHAPTER = 20
private const val MINUTES_PER_SESSION = 45
private const val STEPS_PER_MINUTE = 100

/**
 * Ce que « coûte » un coucher à l'heure : il ne se vérifie que le lendemain. Un geste plus court, noté tout de suite, passe
 * avant ; une séance ou une longue marche, après.
 */
private const val BEDTIME_COST_MINUTES = 26

/** Ce qu'il reste à faire pour atteindre un objectif : des verres, des chapitres, une séance, des pas ou un coucher. */
internal data class RescueStep(val goal: GoalId, val amount: Int, val minutes: Int)

internal val DaySummary.validated: Boolean get() = activeCount > 0 && metCount >= threshold

/**
 * Le chemin le moins coûteux vers la validation, du plus facile au plus long. `null` si la journée est déjà
 * validée, ou si elle ne peut plus l'être en [minutesLeft] minutes. Tout ce qui accompagne un coucher doit être fait avant
 * lui : [minutesToBedtime] est le temps qui reste jusqu'à l'heure limite, marge comprise.
 */
internal fun rescuePath(
    today: DaySummary,
    settings: Settings,
    minutesLeft: Long,
    minutesToBedtime: Long,
): List<RescueStep>? {
    val missing = today.threshold - today.metCount
    if (today.validated || missing <= 0) return null
    val steps = today.goals.mapNotNull { it.rescueStep(settings) }.sortedBy { it.minutes }
    val (bedtime, gestures) = steps.partition { it.goal == GoalId.BEDTIME }
    val withBedtime = steps.take(missing).takeIf { path ->
        val before = (path - bedtime.toSet()).sumOf(RescueStep::minutes)
        path.size == missing && minutesToBedtime >= 0 && before <= minOf(minutesLeft, minutesToBedtime)
    }
    val withoutBedtime = gestures.take(missing)
        .takeIf { it.size == missing && it.sumOf(RescueStep::minutes) <= minutesLeft }
    // Sans coucher à proposer, les deux chemins sont le même, et l'heure limite n'y compte pas.
    return if (bedtime.isEmpty()) withoutBedtime else withBedtime ?: withoutBedtime
}

/** `null` si l'objectif est atteint, perdu, ou ne dépend plus de l'utilisateur (nuit passée, donnée absente). */
private fun GoalProgress.rescueStep(settings: Settings): RescueStep? {
    if (status != GoalStatus.PENDING) return null
    return when (goal) {
        GoalId.WATER -> glassesLeft(settings).let { RescueStep(goal, it, it * MINUTES_PER_GLASS) }
        GoalId.READING -> unitsLeft().let { RescueStep(goal, it, it * MINUTES_PER_CHAPTER) }
        GoalId.SPORT -> RescueStep(goal, 1, MINUTES_PER_SESSION)
        GoalId.STEPS -> unitsLeft().let { RescueStep(goal, it, ceil(it / STEPS_PER_MINUTE.toDouble()).toInt()) }
        GoalId.BEDTIME -> RescueStep(goal, 1, BEDTIME_COST_MINUTES)
        GoalId.SCREEN_TIME, GoalId.SLEEP_DURATION -> null
    }
}

internal fun GoalProgress.unitsLeft(): Int = ceil(target - value).toInt().coerceAtLeast(0)

internal fun GoalProgress.glassesLeft(settings: Settings): Int =
    ceil((target - value) / settings.glassSizeMl.coerceAtLeast(1)).toInt().coerceAtLeast(0)
