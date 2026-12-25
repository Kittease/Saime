package fr.saime.domain.engine.badge

import fr.saime.domain.engine.day.DayEvaluation
import fr.saime.domain.engine.streak.StreakEngine
import fr.saime.domain.engine.streak.StreakResult
import fr.saime.domain.model.BadgeId
import fr.saime.domain.model.DayOutcome
import fr.saime.domain.model.DaySummary
import fr.saime.domain.model.EarnedBadge
import fr.saime.domain.model.Entry
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalStatus
import fr.saime.domain.model.PlayerState
import java.time.LocalDate

/**
 * Les badges, déduits de l'historique (conception §4). Un badge obtenu l'est pour toujours, même si une
 * correction de l'historique défait ensuite sa condition.
 */
object BadgeEngine {
    private const val WALKER_DAYS = 7

    /** Fixe : la condition du badge ne suit pas la cible réglée par l'utilisateur. */
    private const val MARMOT_MINUTES = 7 * 60 + 30

    /**
     * [closedDays] et [today] suivent les règles de [StreakEngine.replay]. De [entries], seules les lectures
     * servent : il faut toutes celles de l'historique, pas seulement celles du jour. [player] est l'état après la
     * clôture des journées passées, cycles de sport compris.
     *
     * Un badge ne se reprend pas : un temps d'écran seulement « en bonne voie » aujourd'hui n'aide donc à en
     * obtenir aucun avant la clôture. Tout le reste compte dès que c'est fait.
     */
    fun evaluate(
        closedDays: List<DaySummary>,
        today: DaySummary,
        entries: List<Entry>,
        player: PlayerState,
    ): BadgeResult {
        val settledToday = today.withoutProvisional()
        val history = History(
            days = closedDays.filter { it.date < today.date } + settledToday,
            streak = StreakEngine.replay(closedDays, settledToday, player.freezeEvents),
            entries = entries.filter { it.date <= today.date },
            sportCycles = player.sportCyclesCompleted,
        )

        val owned = player.badges.map { it.badge }.toSet()
        val new = mutableListOf<EarnedBadge>()
        val progress = mutableMapOf<BadgeId, BadgeProgress>()
        for (badge in BadgeId.entries - owned) {
            val target = badge.definition.target
            val points = history.pointsOf(badge)
            val reached = points.firstOrNull { it.value >= target }
            if (reached != null) {
                new += EarnedBadge(badge, reached.date)
            } else {
                progress[badge] = BadgeProgress(points.lastOrNull()?.value ?: 0, target, badge.definition.unit)
            }
        }
        return BadgeResult(earned = player.badges + new, new = new, progress = progress)
    }

    private fun DaySummary.withoutProvisional(): DaySummary {
        val settled = goals.map { if (it.status == GoalStatus.ON_TRACK) it.copy(status = GoalStatus.PENDING) else it }
        return copy(goals = settled, metCount = settled.count { it.status == GoalStatus.MET })
    }

    /** Avancement vers un badge à la fin de [date]. */
    private data class Point(val date: LocalDate, val value: Int)

    /** [days] finit par la journée en cours, et [streak] a une ligne pour chacune. */
    private class History(
        val days: List<DaySummary>,
        val streak: StreakResult,
        val entries: List<Entry>,
        val sportCycles: Int,
    ) {
        /** Le badge est obtenu au premier point qui atteint sa cible ; le dernier dit où l'on en est. */
        fun pointsOf(badge: BadgeId): List<Point> = when (badge) {
            BadgeId.STREAK_3, BadgeId.STREAK_7, BadgeId.STREAK_14, BadgeId.STREAK_30,
            BadgeId.STREAK_50, BadgeId.STREAK_100, BadgeId.STREAK_365,
            -> streak.days.map { Point(it.date, it.streak) }
            BadgeId.PERFECT_DAY -> days.map { Point(it.date, if (it.evaluation.perfect) 1 else 0) }
            BadgeId.GOLDEN_WEEK -> weeks()
            BadgeId.PHOENIX -> rebirths(badge.definition.target)
            BadgeId.WELL_HYDRATED -> run(GoalId.WATER)
            BadgeId.WALKER -> days.map { Point(it.date, stepsUntil(it.date)) }
            BadgeId.READER, BadgeId.BOOKWORM -> chapters()
            BadgeId.EARLY_BIRD -> total { it.met(GoalId.BEDTIME) == true }
            BadgeId.MARMOT -> total { it.valueOf(GoalId.SLEEP_DURATION) >= MARMOT_MINUTES }
            BadgeId.DETOX -> run(GoalId.SCREEN_TIME)
            BadgeId.ATHLETE -> listOf(Point(days.last().date, sportCycles))
        }

        /**
         * Journées validées depuis lundi ; 0 dès qu'il en manque une, la semaine étant perdue. Une journée gelée,
         * réparée ou en pause n'est pas validée. La journée en cours ne fait rien perdre.
         */
        private fun weeks(): List<Point> {
            var count = 0
            return days.map { day ->
                val weekdaysBefore = day.date.dayOfWeek.value - 1
                if (weekdaysBefore == 0) count = 0
                when {
                    count == weekdaysBefore && day.evaluation.validated && !day.paused -> count++
                    day !== days.last() -> count = 0
                }
                Point(day.date, count)
            }
        }

        /** Jours de série depuis la dernière rupture ; une réparation donne [target] d'un coup. */
        private fun rebirths(target: Int): List<Point> {
            val repairDates = streak.repairs.map { it.date }.toSet()
            var broken = false
            var before = 0
            return streak.days.map { day ->
                if (day.outcome == DayOutcome.MISSED && before > 0) broken = true
                before = day.streak
                Point(
                    day.date,
                    when {
                        day.date in repairDates -> target
                        broken -> day.streak
                        else -> 0
                    },
                )
            }
        }

        /** Jours d'affilée où [goal] est atteint, avec les règles des séries par objectif de [StreakEngine]. */
        private fun run(goal: GoalId): List<Point> {
            var count = 0
            return days.map { day ->
                val met = if (day.paused) null else day.met(goal)
                when {
                    met == true -> count++
                    met == false && day !== days.last() -> count = 0
                }
                Point(day.date, count)
            }
        }

        private fun total(counts: (DaySummary) -> Boolean): List<Point> {
            var count = 0
            return days.map { day ->
                if (counts(day)) count++
                Point(day.date, count)
            }
        }

        private fun chapters(): List<Point> {
            var sum = 0.0
            return entries.filter { it.goal == GoalId.READING }.sortedBy { it.date }.map { entry ->
                sum += entry.value
                Point(entry.date, sum.toInt())
            }
        }

        private val stepsByDate = days.associate { it.date to it.valueOf(GoalId.STEPS) }

        private fun stepsUntil(date: LocalDate): Int =
            (0L until WALKER_DAYS).sumOf { stepsByDate[date.minusDays(it)] ?: 0.0 }.toInt()

        private val DaySummary.evaluation get() = DayEvaluation(goals, threshold)

        /** `null` si l'objectif n'est pas suivi ce jour-là. */
        private fun DaySummary.met(goal: GoalId): Boolean? =
            goals.find { it.goal == goal }?.let { it.status == GoalStatus.MET }

        private fun DaySummary.valueOf(goal: GoalId): Double = goals.find { it.goal == goal }?.value ?: 0.0
    }
}
