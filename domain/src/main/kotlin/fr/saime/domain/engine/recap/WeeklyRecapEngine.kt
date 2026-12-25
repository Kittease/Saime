package fr.saime.domain.engine.recap

import fr.saime.domain.engine.day.DayEvaluation
import fr.saime.domain.model.DaySummary
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalProgress
import fr.saime.domain.model.GoalStatus
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** Compare une semaine à la précédente (conception §7, « Bilan hebdomadaire »). */
object WeeklyRecapEngine {

    /** Journées à fournir à [recap] pour la semaine qui contient [date] : la précédente et elle. */
    fun daysNeeded(date: LocalDate): ClosedRange<LocalDate> {
        val monday = mondayOf(date)
        return monday.minusWeeks(1)..monday.plusDays(6)
    }

    /**
     * Bilan de la semaine qui contient [date]. Les journées de [days] hors de [daysNeeded] sont ignorées, et il peut
     * en manquer.
     *
     * Le bilan se lit dès le dimanche soir : dans une journée non clôturée, ce qui est atteint ou perdu compte déjà,
     * ce qui est encore en attente ne compte ni pour ni contre.
     */
    fun recap(date: LocalDate, days: List<DaySummary>): WeeklyRecap {
        val monday = mondayOf(date)
        val week = days.weekFrom(monday)
        val previous = days.weekFrom(monday.minusWeeks(1))

        val validated = compare(week, previous) { day -> day.decided(day.evaluation.validated) }
        val perfect = compare(week, previous) { day -> day.decided(day.evaluation.perfect) }
        val trend = trendOf(validated.change, perfect.change)
        val goals = GoalId.entries
            .filter { goal -> week.active.any { it.progress(goal) != null } }
            .map { goal ->
                GoalRecap(
                    goal = goal,
                    days = compare(week, previous) { it.reached(goal) },
                    average = week.average(goal),
                    previousAverage = previous.average(goal),
                )
            }

        return WeeklyRecap(
            weekStart = monday,
            validated = validated,
            perfect = perfect,
            xp = week.days.sumOf { it.xp },
            goals = goals,
            weakest = weakest(goals, stillTracked = week.active.lastOrNull()?.goals.orEmpty().map { it.goal }),
            bestProgress = bestProgress(goals),
            trend = trend,
            message = RecapLines.pick(trend, monday),
        )
    }

    private fun mondayOf(date: LocalDate): LocalDate =
        date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    private class Week(val days: List<DaySummary>) {
        /** Une journée en pause ne compte pas, même si des objectifs y sont atteints. */
        val active: List<DaySummary> = days.filterNot { it.paused }

        fun average(goal: GoalId): Double? = active
            .filter { it.reached(goal) != null }
            .mapNotNull { it.progress(goal) }
            .filter { it.measured }
            .map { it.value }
            .takeIf { it.isNotEmpty() }
            ?.average()
    }

    private fun List<DaySummary>.weekFrom(monday: LocalDate) =
        Week(filter { it.date in monday..monday.plusDays(6) }.sortedBy { it.date })

    /** [result] : réussi ou raté, `null` si le jour ne compte pas. */
    private fun compare(week: Week, previous: Week, result: (DaySummary) -> Boolean?): DayCount {
        val now = week.results(result)
        val before = previous.results(result)
        val common = now.keys intersect before.keys
        return DayCount(
            reached = now.values.count { it },
            counted = now.size,
            change = if (common.isEmpty()) {
                null
            } else {
                common.count { now.getValue(it) } - common.count { before.getValue(it) }
            },
        )
    }

    private fun Week.results(result: (DaySummary) -> Boolean?): Map<DayOfWeek, Boolean> = buildMap {
        for (day in active) result(day)?.let { put(day.date.dayOfWeek, it) }
    }

    /** À nombre de journées validées égal, les journées parfaites départagent. */
    private fun trendOf(validatedChange: Int?, perfectChange: Int?): WeekTrend {
        if (validatedChange == null) return WeekTrend.NO_COMPARISON
        val change = if (validatedChange != 0) validatedChange else perfectChange ?: 0
        return when {
            change > 0 -> WeekTrend.BETTER
            change < 0 -> WeekTrend.WORSE
            else -> WeekTrend.SAME
        }
    }

    /**
     * Le moins souvent réussi ; à égalité, le plus en baisse, puis l'ordre de [GoalId]. Un objectif désactivé en cours
     * de semaine n'a plus besoin de plan.
     */
    private fun weakest(goals: List<GoalRecap>, stillTracked: List<GoalId>): GoalId? = goals
        .filter { it.goal in stillTracked && it.days.reached < it.days.counted }
        .minWithOrNull(compareBy({ it.days.rate }, { it.days.change ?: 0 }))
        ?.goal

    /** La plus forte hausse ; à égalité, le plus souvent réussi, puis l'ordre de [GoalId]. */
    private fun bestProgress(goals: List<GoalRecap>): GoalId? = goals
        .filter { (it.days.change ?: 0) > 0 }
        .minWithOrNull(compareByDescending<GoalRecap> { it.days.change }.thenByDescending { it.days.rate })
        ?.goal

    private val DaySummary.evaluation get() = DayEvaluation(goals, threshold)

    private fun DaySummary.progress(goal: GoalId): GoalProgress? = goals.find { it.goal == goal }

    /** Tant que la journée n'est pas clôturée, un résultat pas encore atteint peut encore l'être. */
    private fun DaySummary.decided(reached: Boolean): Boolean? = if (reached || closed) reached else null

    /** `null` si l'objectif n'est pas suivi ce jour-là, ou pas encore joué. */
    private fun DaySummary.reached(goal: GoalId): Boolean? {
        val progress = progress(goal) ?: return null
        return when (progress.status) {
            GoalStatus.MET, GoalStatus.ON_TRACK -> true
            GoalStatus.MISSED -> false
            // Une nuit trop courte reste `PENDING` jusqu'à la clôture, mais elle est passée.
            GoalStatus.PENDING -> if (closed || goal == GoalId.SLEEP_DURATION) false else null
            GoalStatus.UNKNOWN -> if (closed) false else null
        }
    }

    /**
     * Une donnée automatique jamais reçue vaut 0 et devient `MISSED` à la clôture : ce n'est pas une mesure, et elle
     * fausserait la moyenne. Pour une saisie manuelle, 0 veut bien dire « rien fait ».
     */
    private val GoalProgress.measured: Boolean
        get() = when (goal) {
            GoalId.READING, GoalId.SPORT, GoalId.WATER -> true
            GoalId.STEPS, GoalId.SCREEN_TIME, GoalId.SLEEP_DURATION, GoalId.BEDTIME ->
                value > 0 || status == GoalStatus.MET || status == GoalStatus.ON_TRACK
        }
}
