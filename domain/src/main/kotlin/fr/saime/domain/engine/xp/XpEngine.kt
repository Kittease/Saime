package fr.saime.domain.engine.xp

import fr.saime.domain.model.DaySummary
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalProgress
import fr.saime.domain.model.GoalStatus
import fr.saime.domain.model.PlantStage
import fr.saime.domain.model.XpBonus
import kotlin.math.pow
import kotlin.math.roundToInt

/** Où en est le joueur dans son niveau. */
data class LevelProgress(
    /** À partir de 1. */
    val level: Int,
    val stage: PlantStage,
    /** XP gagné depuis le début de ce niveau. */
    val xpInLevel: Int,
    /** XP à gagner en tout pour franchir ce niveau. */
    val xpForNextLevel: Int,
) {
    /** « Plus que X XP » : toujours au moins 1. */
    val xpRemaining: Int get() = xpForNextLevel - xpInLevel

    /** Remplissage de la barre d'XP, de 0 inclus à 1 exclu. */
    val ratio: Float get() = xpInLevel.toFloat() / xpForNextLevel
}

/** XP des journées, niveaux et stades de la plante (conception §4). */
object XpEngine {
    const val GOAL_MET_XP = 10
    const val GOAL_HALF_DONE_XP = 5
    const val DAY_VALIDATED_XP = 20
    const val DAY_PERFECT_XP = 30
    const val COMEBACK_FACTOR = 2

    /** Bonus de la fin de l'accueil, pour ne pas démarrer à zéro. */
    const val SEED_PLANTED_XP = 20

    /**
     * XP de [day], recalculé depuis ses objectifs ; [DaySummary.xp] est ignoré. [comeback] : jour de « retour
     * gagnant », le lendemain d'une journée ratée.
     *
     * Avant la clôture, le temps d'écran peut encore se perdre : il ne rapporte rien, et les bonus de journée ne
     * sont comptés que si les autres objectifs suffisent à les obtenir. L'XP affiché ne peut donc pas baisser
     * parce qu'une limite est dépassée en soirée. L'XP partiel attend lui aussi la clôture : une nuit trop courte est
     * ratée dès le matin, mais une correction peut encore la changer.
     *
     * La pause ne concerne que la série : un objectif atteint pendant une pause rapporte son XP.
     */
    fun dayXp(day: DaySummary, comeback: Boolean): Int {
        val settled = day.goals.filter { day.closed || it.goal != GoalId.SCREEN_TIME }
        val met = settled.count { it.isMet }
        var xp = settled.sumOf { goalXp(it, day.closed) }
        if (met > 0 && met >= day.threshold) xp += DAY_VALIDATED_XP
        if (met > 0 && met == day.goals.size) xp += DAY_PERFECT_XP
        return if (comeback) xp * COMEBACK_FACTOR else xp
    }

    /** XP total : il n'est stocké nulle part. */
    fun totalXp(days: List<DaySummary>, bonuses: List<XpBonus>): Int =
        days.sumOf { it.xp } + bonuses.sumOf { it.amount }

    /** XP nécessaire pour passer de [level] au niveau suivant. */
    fun xpToLeave(level: Int): Int = (100 * level.toDouble().pow(1.5)).roundToInt()

    fun levelProgress(totalXp: Int): LevelProgress {
        var level = 1
        var xpInLevel = totalXp.coerceAtLeast(0)
        while (xpInLevel >= xpToLeave(level)) {
            xpInLevel -= xpToLeave(level)
            level++
        }
        return LevelProgress(level, stageOf(level), xpInLevel, xpToLeave(level))
    }

    fun stageOf(level: Int): PlantStage = when {
        level <= 1 -> PlantStage.SEED
        level <= 3 -> PlantStage.SPROUT
        level <= 6 -> PlantStage.SHOOT
        level <= 10 -> PlantStage.SEEDLING
        level <= 15 -> PlantStage.SHRUB
        level <= 24 -> PlantStage.YOUNG_TREE
        else -> PlantStage.BLOOMING_TREE
    }

    private fun goalXp(goal: GoalProgress, closed: Boolean): Int = when {
        goal.isMet -> GOAL_MET_XP
        closed && goal.status == GoalStatus.MISSED && goal.halfDone -> GOAL_HALF_DONE_XP
        else -> 0
    }

    private val GoalProgress.isMet get() = status == GoalStatus.MET || status == GoalStatus.ON_TRACK
}
