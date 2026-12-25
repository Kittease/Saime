package fr.saime.domain.engine.streak

import fr.saime.domain.model.DayOutcome
import fr.saime.domain.model.DaySummary
import fr.saime.domain.model.FreezeEvent
import fr.saime.domain.model.FreezeEventKind
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalStatus
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * La série, rejouée en entier à partir de l'historique (conception §3) : corriger une journée passée suffit
 * à corriger la série, les gels et les réparations.
 */
object StreakEngine {
    const val MAX_FREEZES = 2
    const val FREEZE_EVERY = 7

    /** Nombre de journées, hors pause, pendant lesquelles une rupture peut être réparée. */
    const val REPAIR_WINDOW_DAYS = 2
    const val REPAIR_COOLDOWN_DAYS = 30
    const val SUCCESS_RATE_DAYS = 30

    /**
     * [closedDays] est chronologique et sans trou ; le résultat déjà calculé de ces journées
     * ([DaySummary.outcome]) est ignoré, comme les journées qui ne précèdent pas [today].
     *
     * [today] ne peut rien casser, mais compte dès qu'elle est validée : elle avance la série, peut gagner un gel
     * et réparer une rupture.
     *
     * Une journée dont le verdict dépend d'un coucher pas encore connu ([DaySummary.verdictPending]) suspend la série : elle
     * n'est ni ratée ni gelée, et la série n'avance plus, même si [today] est validée, tant que la nuit n'est pas reçue.
     * Rien de ce qui est montré ou gagné entre-temps ne peut ainsi être repris.
     *
     * De [freezeEvents], seuls `INITIAL`, `CHEST` et `RULE_CHANGE` sont lus. Le gel de départ est ajouté s'il manque.
     */
    fun replay(
        closedDays: List<DaySummary>,
        today: DaySummary,
        freezeEvents: List<FreezeEvent> = emptyList(),
    ): StreakResult {
        val past = closedDays.filter { it.date < today.date }
        require(past.zipWithNext().all { (a, b) -> a.date < b.date }) { "Journées en désordre ou en double" }

        val days = past + today
        val initial = freezeEvents.firstOrNull { it.kind == FreezeEventKind.INITIAL }
            ?: FreezeEvent(days.first().date, FreezeEventKind.INITIAL)
        val given = freezeEvents.filter { it.kind == FreezeEventKind.CHEST || it.kind == FreezeEventKind.RULE_CHANGE }

        val replay = Replay(days, given.map { it.date }).apply { run() }
        val steps = replay.steps
        val moves = steps.flatMap { step ->
            listOfNotNull(
                FreezeEvent(step.date, FreezeEventKind.EARNED).takeIf { step.earnedFreeze },
                FreezeEvent(step.date, FreezeEventKind.CONSUMED).takeIf { step.outcome == DayOutcome.FROZEN },
            )
        }
        val end = steps.last().after
        return StreakResult(
            days = steps.mapIndexed { index, step ->
                val comeback = steps.getOrNull(index - 1).leadsToComeback(step.date)
                StreakDay(step.date, step.outcome, step.after.streak, comeback)
            },
            current = end.streak,
            best = end.best,
            atRisk = end.streak > 0 && !today.paused && !today.validated,
            freezeStock = end.freezes,
            freezeEvents = (listOf(initial) + given + moves).sortedBy { it.date },
            repairs = replay.repairs,
            repairOffer = replay.offer,
            goals = GoalId.entries.associateWith { goalStreak(it, past, today) },
            pendingDay = past.lastOrNull { it.verdictPending }?.date,
        )
    }

    /**
     * Comme [replay], pour des journées enregistrées qui finissent par celle en cours ou, si elle manque, par une journée
     * clôturée : la suivante est alors encore vide.
     */
    fun replayRecorded(days: List<DaySummary>, freezeEvents: List<FreezeEvent>): StreakResult {
        val last = days.last()
        val current = if (last.closed) emptyDay(last.date.plusDays(1)) else last
        return replay(days, current, freezeEvents)
    }

    private fun emptyDay(date: LocalDate) = DaySummary(
        date = date,
        goals = emptyList(),
        metCount = 0,
        activeCount = 0,
        threshold = 0,
        closed = false,
        paused = false,
        outcome = DayOutcome.IN_PROGRESS,
        xp = 0,
    )

    private fun Step?.leadsToComeback(date: LocalDate): Boolean =
        this != null && this.date == date.minusDays(1) &&
            (outcome == DayOutcome.MISSED || outcome == DayOutcome.REPAIRED)

    /** Une journée en pause, ou sans l'objectif, ne compte pas : elle n'avance ni ne casse sa série. */
    private fun goalStreak(goal: GoalId, past: List<DaySummary>, today: DaySummary): GoalStreak {
        var current = 0
        var best = 0
        for (day in past) {
            current = when (day.reached(goal)) {
                true -> current + 1
                false -> 0
                null -> current
            }
            best = maxOf(best, current)
        }
        if (today.reached(goal) == true) current++

        val windowStart = today.date.minusDays(SUCCESS_RATE_DAYS.toLong())
        val recent = past.filter { it.date >= windowStart }.mapNotNull { it.reached(goal) }
        return GoalStreak(
            current = current,
            best = maxOf(best, current),
            successRate = if (recent.isEmpty()) null else recent.count { it }.toFloat() / recent.size,
        )
    }

    /** `null` si l'objectif ne compte pas ce jour-là, ou pas encore : coucher d'hier pas encore connu. */
    private fun DaySummary.reached(goal: GoalId): Boolean? {
        if (paused) return null
        val status = goals.find { it.goal == goal }?.status ?: return null
        if (closed && status == GoalStatus.UNKNOWN) return null
        return status == GoalStatus.MET || status == GoalStatus.ON_TRACK
    }
}

/** Sans objectif actif, il n'y a rien à valider. */
private val DaySummary.validated: Boolean get() = activeCount > 0 && metCount >= threshold

private val DaySummary.perfect: Boolean get() = validated && metCount == activeCount

/** Seuil + 1, ou tous les objectifs actifs quand le seuil les demande déjà tous. */
private val DaySummary.repairThreshold: Int get() = minOf(threshold + 1, activeCount)

private val DaySummary.repairs: Boolean get() = validated && metCount >= repairThreshold

/** Ce qui se transmet d'une journée à la suivante. [suspended] : le verdict d'une journée passée est encore attendu. */
private data class State(val streak: Int, val best: Int, val freezes: Int, val suspended: Boolean = false)

private data class Step(
    val date: LocalDate,
    val outcome: DayOutcome,
    val after: State,
    val earnedFreeze: Boolean = false,
)

/** Une rupture encore réparable ; [index] est la première journée ratée. */
private data class Break(val index: Int, val lostStreak: Int, val daysLeft: Int)

/** Un rejeu ; [days] finit par la journée en cours. */
private class Replay(private val days: List<DaySummary>, private val givenFreezes: List<LocalDate>) {
    val steps = mutableListOf<Step>()
    val repairs = mutableListOf<StreakRepair>()

    /** Ce que la journée en cours peut encore réparer. */
    var offer: RepairOffer? = null
        private set

    fun run() {
        var openBreak: Break? = null
        for (index in days.indices) {
            val day = days[index]
            val streakBefore = stateBefore(index).streak
            steps += step(index)
            if (day.paused) continue

            val candidate = openBreak
            if (candidate != null && day.repairs && repairAllowedOn(day.date)) {
                repair(candidate, index)
                openBreak = null
            } else if (steps[index].outcome == DayOutcome.MISSED && streakBefore > 0) {
                openBreak = Break(index, streakBefore, StreakEngine.REPAIR_WINDOW_DAYS)
            } else if (candidate != null) {
                if (index == days.lastIndex && repairAllowedOn(day.date)) {
                    offer = RepairOffer(candidate.lostStreak, day.repairThreshold, lastChance = candidate.daysLeft == 1)
                }
                openBreak = candidate.copy(daysLeft = candidate.daysLeft - 1).takeIf { it.daysLeft > 0 }
            }
        }
    }

    private fun stateBefore(index: Int): State =
        steps.getOrNull(index - 1)?.after ?: State(streak = 0, best = 0, freezes = 1)

    private fun repairAllowedOn(date: LocalDate): Boolean {
        val last = repairs.lastOrNull() ?: return true
        return ChronoUnit.DAYS.between(last.date, date) >= StreakEngine.REPAIR_COOLDOWN_DAYS
    }

    /** Rejoue les journées depuis la rupture, jusqu'à celle qui répare comprise, comme si rien n'avait cassé. */
    private fun repair(broken: Break, repairIndex: Int) {
        val missed = (broken.index until repairIndex).filter { steps[it].outcome == DayOutcome.MISSED }
        while (steps.size > broken.index) steps.removeAt(steps.lastIndex)
        for (index in broken.index..repairIndex) steps += step(index, repaired = index in missed)
        repairs += StreakRepair(days[repairIndex].date, broken.lostStreak, missed.map { days[it].date })
    }

    private fun step(index: Int, repaired: Boolean = false): Step {
        val day = days[index]
        val before = stateBefore(index).withGivenFreezes(index)
        val inProgress = index == days.lastIndex
        return when {
            day.paused -> Step(day.date, if (inProgress) DayOutcome.IN_PROGRESS else DayOutcome.PAUSED, before)
            day.validated -> advance(day, before, inProgress)
            inProgress -> Step(day.date, DayOutcome.IN_PROGRESS, before)
            day.verdictPending -> Step(day.date, DayOutcome.IN_PROGRESS, before.copy(suspended = true))
            repaired -> Step(day.date, DayOutcome.REPAIRED, before)
            before.streak > 0 && before.freezes > 0 ->
                Step(day.date, DayOutcome.FROZEN, before.copy(freezes = before.freezes - 1))
            else -> Step(day.date, DayOutcome.MISSED, before.copy(streak = 0))
        }
    }

    private fun advance(day: DaySummary, before: State, inProgress: Boolean): Step {
        val streak = if (before.suspended) before.streak else before.streak + 1
        val earned = !before.suspended && streak % StreakEngine.FREEZE_EVERY == 0 && before.freezes < StreakEngine.MAX_FREEZES
        return Step(
            date = day.date,
            outcome = when {
                inProgress -> DayOutcome.IN_PROGRESS
                day.perfect -> DayOutcome.PERFECT
                else -> DayOutcome.VALIDATED
            },
            after = State(streak, maxOf(before.best, streak), before.freezes + if (earned) 1 else 0),
            earnedFreeze = earned,
        )
    }

    /** Un gel de coffre sert dès le jour de son ouverture, un gel rendu dès sa date. */
    private fun State.withGivenFreezes(index: Int): State {
        val previous = days.getOrNull(index - 1)?.date
        val opened = givenFreezes.count { it <= days[index].date && (previous == null || it > previous) }
        return copy(freezes = minOf(freezes + opened, StreakEngine.MAX_FREEZES))
    }
}
