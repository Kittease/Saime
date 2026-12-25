package fr.saime.domain.engine.celebration

import fr.saime.domain.model.BadgeId
import fr.saime.domain.model.Celebration
import fr.saime.domain.model.GoalId
import java.time.LocalDate

/** Une chose à montrer, seule à l'écran. */
sealed interface CelebrationStep {
    /** Célébrations que cette étape montre, à marquer comme vues avec elle. */
    val keys: Set<String>

    /** Retour léger : les objectifs atteints d'un coup, sans interrompre l'utilisateur. */
    data class Goals(
        /** Jour du dernier de ces objectifs : le temps d'écran d'hier n'est gagné qu'à minuit, son coucher au matin. */
        val date: LocalDate,
        val goals: List<GoalId>,
        override val keys: Set<String>,
    ) : CelebrationStep

    /** Plein écran. */
    data class Full(
        val celebration: Celebration,
        /** Badge gagné par le même événement, annoncé sur le même écran. */
        val badge: BadgeId? = null,
        /** Événements de ce type résumés par cet écran : deux gels consommés pendant une absence, par exemple. */
        val count: Int = 1,
        override val keys: Set<String> = setOf(celebration.key),
    ) : CelebrationStep
}

/** Ce qui se montre, et dans quel ordre, à partir des célébrations en attente (conception §7). */
object CelebrationEngine {

    /**
     * Les étapes racontent les jours dans l'ordre, et chaque journée des nouvelles de la nuit aux récompenses.
     *
     * Un événement ne donne qu'un écran : le badge d'un palier s'annonce avec le palier. Après une absence, seul le
     * dernier événement d'un type se montre, car il contient les autres (niveau 5 après niveau 4). Les objectifs du dernier
     * jour se montrent à part de ceux d'avant.
     */
    fun steps(pending: List<Celebration>): List<CelebrationStep> {
        val goals = pending.filterIsInstance<Celebration.GoalMet>()
        val events = pending.filter { it !is Celebration.GoalMet && it !is Celebration.BadgeEarned }
            .groupBy { if (it is Celebration.ChestAvailable) it.key else it.rank }
            .values.map { same -> same.sortedWith(compareBy({ it.date }, { it.progress })) }

        val badges = pending.filterIsInstance<Celebration.BadgeEarned>().associateBy { it.badge }.toMutableMap()
        val dated = mutableListOf<Dated>()
        for (same in events) {
            val shown = same.last()
            val badge = shown.badge?.let(badges::remove)
            val keys = (same + listOfNotNull(badge)).map { it.key }.toSet()
            dated += Dated(shown.date, shown.rank, CelebrationStep.Full(shown, badge?.badge, same.size, keys))
        }
        badges.values.mapTo(dated) { Dated(it.date, it.rank, CelebrationStep.Full(it)) }
        // Une même nuit donne le coucher d'hier et le sommeil d'aujourd'hui : chacun se fête à sa date.
        val latest = goals.maxOfOrNull { it.date }
        goals.groupBy { it.date == latest }.values.forEach { same ->
            val date = same.maxOf { it.date }
            val step = CelebrationStep.Goals(date, same.map { it.goal }.distinct(), same.map { it.key }.toSet())
            dated += Dated(date, same.first().rank, step)
        }
        return dated.sortedWith(compareBy({ it.date }, { it.rank })).map { it.step }
    }

    private class Dated(val date: LocalDate, val rank: Int, val step: CelebrationStep)

    /** Place dans la journée ; différente pour chaque type. */
    private val Celebration.rank: Int
        get() = when (this) {
            is Celebration.StreakLost -> 0
            is Celebration.FreezeUsed -> 1
            is Celebration.GoalMet -> 2
            // Avant la journée validée, qui avance la série rétablie.
            is Celebration.StreakRepaired -> 3
            is Celebration.DayValidated -> 4
            is Celebration.FreezeEarned -> 5
            is Celebration.StreakMilestone -> 6
            is Celebration.DayPerfect -> 7
            is Celebration.BadgeEarned -> 8
            is Celebration.LevelUp -> 9
            is Celebration.ChestAvailable -> 10
        }

    /** Départage deux événements du même jour. */
    private val Celebration.progress: Int
        get() = when (this) {
            is Celebration.LevelUp -> level
            is Celebration.StreakMilestone -> streak
            else -> 0
        }

    /** Badge que cet événement donne la première fois (conception §4). */
    private val Celebration.badge: BadgeId?
        get() = when (this) {
            is Celebration.DayPerfect -> BadgeId.PERFECT_DAY
            is Celebration.StreakRepaired -> BadgeId.PHOENIX
            is Celebration.StreakMilestone -> when (streak) {
                3 -> BadgeId.STREAK_3
                7 -> BadgeId.STREAK_7
                14 -> BadgeId.STREAK_14
                30 -> BadgeId.STREAK_30
                50 -> BadgeId.STREAK_50
                100 -> BadgeId.STREAK_100
                365 -> BadgeId.STREAK_365
                else -> null
            }
            else -> null
        }
}
