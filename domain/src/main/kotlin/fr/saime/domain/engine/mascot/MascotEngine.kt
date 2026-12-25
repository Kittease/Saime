package fr.saime.domain.engine.mascot

import fr.saime.domain.engine.streak.StreakResult
import fr.saime.domain.engine.xp.XpEngine
import fr.saime.domain.model.Chest
import fr.saime.domain.model.DayOutcome
import fr.saime.domain.model.DaySummary
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalProgress
import fr.saime.domain.model.GoalStatus
import fr.saime.domain.model.MascotMood
import fr.saime.domain.model.PlantStage
import fr.saime.domain.model.Settings
import java.time.LocalTime

/** Ce que la mascotte montre et dit à un moment donné. */
data class MascotState(
    val mood: MascotMood,
    val stage: PlantStage,
    val situation: MascotSituation,
    val line: MascotLine,
)

/** Une réplique prête à afficher. */
data class MascotLine(
    /** Identifiant stable de la réplique dans le catalogue, quelles que soient les valeurs qu'elle cite. */
    val id: String,
    val text: String,
)

/** De quoi parle la mascotte. Plus fin que l'humeur : plusieurs situations partagent la même. */
enum class MascotSituation {
    /** Heures de silence. */
    NIGHT,

    /** Avant 11 h, journée pas encore presque validée. */
    MORNING,

    /** Passé 11 h, moins de la moitié du seuil. */
    SLOW_START,

    /** Au moins la moitié du seuil. */
    MIDWAY,

    /** Il ne manque qu'un objectif. */
    ALMOST_VALIDATED,
    VALIDATED,
    PERFECT,

    /** Après 18 h, série à perdre et journée encore gagnable. */
    STREAK_IN_DANGER,

    /** Lendemain d'une série perdue, avant le premier objectif atteint. */
    AFTER_BREAK,
    CHEST_TO_OPEN,

    /** « Retour gagnant » : l'XP du jour est doublé. */
    COMEBACK,

    /** Trop d'objectifs perdus : le seuil ne peut plus être atteint. */
    OUT_OF_REACH,
}

/** Humeur, stade et réplique de la mascotte (conception §5). */
object MascotEngine {
    val EVENING: LocalTime = LocalTime.of(18, 0)
    val MORNING_END: LocalTime = LocalTime.of(11, 0)

    /**
     * @param streak rejeu de la série avec cette même journée [today].
     * @param time heure locale, dans la journée [today].
     * @param previousLineId réplique à ne pas redire : la dernière montrée avant aujourd'hui dans cette situation,
     * ou celle affichée quand on en veut une autre. Sans elle, la réplique ne change pas de la journée tant que la
     * situation reste la même, et diffère de celle de la veille.
     */
    fun state(
        today: DaySummary,
        streak: StreakResult,
        time: LocalTime,
        level: Int,
        settings: Settings,
        chests: List<Chest> = emptyList(),
        previousLineId: String? = null,
    ): MascotState {
        val moment = Moment(
            today = today,
            streak = streak,
            quiet = settings.isQuiet(time),
            time = time,
            chestToOpen = chests.any { it.openedOn == null && it.availableOn <= today.date },
        )
        val situation = moment.situation()
        val values = LineValues(
            firstName = settings.firstName,
            streak = streak.current,
            metCount = today.metCount,
            remaining = today.remaining,
            idea = nextIdea(today.goals),
        )
        return MascotState(
            mood = moment.mood(),
            stage = XpEngine.stageOf(level),
            situation = situation,
            line = MascotLines.pick(situation, today.date, values, previousLineId),
        )
    }

    private class Moment(
        val today: DaySummary,
        val streak: StreakResult,
        val quiet: Boolean,
        val time: LocalTime,
        val chestToOpen: Boolean,
    ) {
        private val validated = today.activeCount > 0 && today.metCount >= today.threshold
        private val perfect = validated && today.metCount == today.activeCount
        private val halfway = today.activeCount > 0 && today.metCount * 2 >= today.threshold
        private val streakInDanger = streak.atRisk && time >= EVENING
        private val afterBreak = streak.lostYesterday && !today.paused && today.goals.none { it.earned }
        private val reachable = today.goals.count { !it.lost } >= today.threshold

        fun mood(): MascotMood = when {
            quiet -> MascotMood.ASLEEP
            validated -> MascotMood.RADIANT
            streakInDanger || afterBreak -> MascotMood.WILTING
            halfway -> MascotMood.HAPPY
            else -> MascotMood.NEUTRAL
        }

        fun situation(): MascotSituation = when {
            quiet -> MascotSituation.NIGHT
            perfect -> MascotSituation.PERFECT
            validated -> MascotSituation.VALIDATED
            afterBreak -> MascotSituation.AFTER_BREAK
            streakInDanger && reachable -> MascotSituation.STREAK_IN_DANGER
            chestToOpen -> MascotSituation.CHEST_TO_OPEN
            !reachable -> MascotSituation.OUT_OF_REACH
            today.metCount > 0 && today.remaining == 1 -> MascotSituation.ALMOST_VALIDATED
            streak.today.comeback -> MascotSituation.COMEBACK
            time < MORNING_END -> MascotSituation.MORNING
            halfway -> MascotSituation.MIDWAY
            else -> MascotSituation.SLOW_START
        }
    }

    /** L'objectif à proposer : le plus avancé, et à égalité le plus vite fait. */
    private fun nextIdea(goals: List<GoalProgress>): GoalId? {
        val open = goals.filter { !it.lost && it.status in setOf(GoalStatus.PENDING, GoalStatus.UNKNOWN) }
        return QUICKEST_FIRST.mapNotNull { id -> open.find { it.goal == id } }.maxByOrNull { it.ratio }?.goal
    }

    private val QUICKEST_FIRST = listOf(
        GoalId.WATER,
        GoalId.READING,
        GoalId.SPORT,
        GoalId.STEPS,
        GoalId.SLEEP_DURATION,
        GoalId.BEDTIME,
    )
}

private val DaySummary.remaining: Int get() = (threshold - metCount).coerceAtLeast(0)

/** Hier a fait tomber une série d'au moins un jour. */
private val StreakResult.lostYesterday: Boolean
    get() {
        val yesterday = days.getOrNull(days.lastIndex - 1) ?: return false
        val dayBefore = days.getOrNull(days.lastIndex - 2) ?: return false
        return yesterday.date == today.date.minusDays(1) &&
            yesterday.outcome == DayOutcome.MISSED && dayBefore.streak > 0
    }

/**
 * Vraiment gagné aujourd'hui. Le temps d'écran encore sous sa limite et le sport d'un jour de repos comptent dès
 * minuit sans que rien n'ait été fait : ils ne suffisent pas à consoler d'une série perdue.
 */
private val GoalProgress.earned: Boolean
    get() = status == GoalStatus.MET && !(goal == GoalId.SPORT && target <= 0 && value <= 0)

/** Ne peut plus être atteint : une nuit trop courte reste `PENDING` jusqu'à la clôture, mais elle est passée. */
private val GoalProgress.lost: Boolean
    get() = status == GoalStatus.MISSED || (goal == GoalId.SLEEP_DURATION && status == GoalStatus.PENDING)

/** Du début du silence à l'heure de lever, que le silence commence avant ou après minuit. */
private fun Settings.isQuiet(time: LocalTime): Boolean {
    val start = notifications.quietStart
    return if (start <= wakeTime) time >= start && time < wakeTime else time >= start || time < wakeTime
}
