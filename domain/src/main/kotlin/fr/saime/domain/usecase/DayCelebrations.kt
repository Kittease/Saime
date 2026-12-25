package fr.saime.domain.usecase

import fr.saime.domain.engine.streak.StreakResult
import fr.saime.domain.model.Celebration
import fr.saime.domain.model.Chest
import fr.saime.domain.model.DayOutcome
import fr.saime.domain.model.DaySummary
import fr.saime.domain.model.EarnedBadge
import fr.saime.domain.model.FreezeEvent
import fr.saime.domain.model.FreezeEventKind
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalProgress
import fr.saime.domain.model.GoalStatus
import fr.saime.domain.model.ProgressDetail
import fr.saime.domain.model.SportStepType
import java.time.LocalDate

private val STREAK_MILESTONES = setOf(3, 7, 14, 30, 50, 100, 365)

/**
 * Ce qu'il y a à fêter au vu de l'état recalculé.
 *
 * L'essentiel se déduit de l'état seul : la même victoire revient à chaque rafraîchissement, et c'est la file qui
 * écarte les clés déjà connues.
 */
internal class DayCelebrations(
    /** Journées clôturées puis aujourd'hui. */
    private val days: List<DaySummary>,
    private val streak: StreakResult,
    private val chests: List<Chest>,
    private val level: Int,
    private val newBadges: List<EarnedBadge>,
    /** Mouvements de gels connus avant ce rafraîchissement. */
    private val knownFreezeEvents: List<FreezeEvent>,
) {
    private val today = days.last()
    private val byDate = days.associateBy { it.date }
    private val streakByDate = streak.days.associateBy { it.date }

    /**
     * Tant que le verdict d'hier attend sa nuit, la série n'est pas connue : la journée validée d'aujourd'hui attend avec
     * elle, et se fête au plus tard demain.
     *
     * @param settled journées clôturées ou rejouées par ce rafraîchissement.
     * @param completed journées dont ce rafraîchissement vient d'apprendre le coucher, ou qu'il ne viendra pas.
     */
    fun due(settled: Set<LocalDate>, completed: Set<LocalDate> = emptySet()): List<Celebration> {
        val yesterday = today.date.minusDays(1)
        val since = (settled + completed + yesterday).min()
        val recent = days.filter {
            it.date == today.date || (it.date == yesterday && it.date in settled) || it.date in completed
        }

        return buildList {
            streakBreaks(since)
            for (day in recent) victories(day)
            chests.filter { it.openedOn == null && it.availableOn <= today.date }
                .mapTo(this) { Celebration.ChestAvailable(it.earnedOn) }
            streak.repairs.filter { it.date >= since }
                .mapTo(this) { Celebration.StreakRepaired(it.date, it.restoredStreak) }
            addAll(milestones(completed))
            newFreezes(since).mapTo(this) { Celebration.FreezeEarned(it.date) }
            newBadges.mapTo(this) { Celebration.BadgeEarned(it.date, it.badge) }
            if (level > 1) add(Celebration.LevelUp(today.date, level))
        }.sortedBy { it.date }
    }

    /**
     * Vrai si cette célébration en attente concerne une journée passée et qu'une donnée tardive l'a démentie : le
     * gel a été rendu, la série n'est plus perdue… Celles d'aujourd'hui restent, car une clé retirée ne revient pas
     * alors que la journée peut encore être regagnée. De même pour les victoires d'hier tant que son coucher manque.
     */
    fun isRefuted(celebration: Celebration): Boolean {
        val day = byDate[celebration.date]?.takeIf { it.closed } ?: return false
        val badNews = celebration is Celebration.StreakLost || celebration is Celebration.FreezeUsed
        if (day.awaitsBedtime && !badNews) return false
        val streakDay = streakByDate.getValue(day.date)
        return when (celebration) {
            is Celebration.GoalMet -> day.goals.none { it.goal == celebration.goal && it.status == GoalStatus.MET }
            is Celebration.DayValidated -> !day.evaluation.validated
            is Celebration.DayPerfect -> !day.evaluation.perfect
            is Celebration.ChestAvailable -> chests.none { it.earnedOn == day.date }
            is Celebration.FreezeUsed -> streakDay.outcome != DayOutcome.FROZEN
            is Celebration.StreakLost -> streakDay.outcome != DayOutcome.MISSED
            is Celebration.StreakRepaired -> streak.repairs.none { it.date == day.date }
            is Celebration.StreakMilestone -> streakDay.streak != celebration.streak
            is Celebration.FreezeEarned -> earnedFreezes.none { it.date == day.date }
            is Celebration.BadgeEarned, is Celebration.LevelUp -> false
        }
    }

    private fun MutableList<Celebration>.victories(day: DaySummary) {
        day.goals.filter { it.status == GoalStatus.MET && !it.isRestDay }
            .mapTo(this) { Celebration.GoalMet(day.date, it.goal) }
        if (day.paused) return
        if (day.evaluation.validated && (day.date != today.date || streak.pendingDay == null)) {
            add(Celebration.DayValidated(day.date, streakByDate.getValue(day.date).streak))
        }
        if (day.evaluation.perfect) add(Celebration.DayPerfect(day.date))
    }

    private fun MutableList<Celebration>.streakBreaks(since: LocalDate) {
        streak.days.forEachIndexed { index, day ->
            if (day.date < since) return@forEachIndexed
            val before = streak.days.getOrNull(index - 1)?.streak ?: 0
            when {
                day.outcome == DayOutcome.FROZEN -> add(Celebration.FreezeUsed(day.date, day.streak))
                day.outcome == DayOutcome.MISSED && before > 0 -> add(Celebration.StreakLost(day.date, before))
                else -> Unit
            }
        }
    }

    /**
     * Le palier où se trouve la série, daté du jour où elle l'a atteint. S'y ajoute celui d'une journée de [completed] : la
     * série, suspendue jusque-là, peut avancer de deux jours d'un coup et ne pas s'y arrêter.
     */
    private fun milestones(completed: Set<LocalDate>): List<Celebration> {
        val passed = streak.days.zipWithNext()
            .filter { (before, day) -> day.date in completed && day.streak > before.streak }
            .map { (_, day) -> Celebration.StreakMilestone(day.date, day.streak) }
        val current = streak.days.asReversed().takeWhile { it.streak == streak.current }.last()
            .let { Celebration.StreakMilestone(it.date, it.streak) }
        return (passed + current).distinct().filter { it.streak in STREAK_MILESTONES }
    }

    private val earnedFreezes = streak.freezeEvents.filter { it.kind == FreezeEventKind.EARNED }

    /**
     * Une donnée tardive peut avancer d'un jour un gel déjà fêté : seuls ceux qui augmentent le total sont nouveaux.
     */
    private fun newFreezes(since: LocalDate): List<FreezeEvent> {
        val known = knownFreezeEvents.filter { it.kind == FreezeEventKind.EARNED }
        return (earnedFreezes - known.toSet())
            .takeLast((earnedFreezes.size - known.size).coerceAtLeast(0))
            .filter { it.date >= since }
    }
}

/** Un jour de repos est atteint d'office : il n'y a rien à fêter. */
private val GoalProgress.isRestDay: Boolean
    get() = goal == GoalId.SPORT && detail[ProgressDetail.DUE_STEP] == SportStepType.REST.name
