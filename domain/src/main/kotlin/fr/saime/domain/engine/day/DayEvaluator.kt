package fr.saime.domain.engine.day

import fr.saime.domain.model.Entry
import fr.saime.domain.model.EntrySource
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalProgress
import fr.saime.domain.model.GoalStatus
import fr.saime.domain.model.ProgressDetail
import fr.saime.domain.model.Settings
import fr.saime.domain.model.SportStepType
import fr.saime.domain.model.TrackedApp
import fr.saime.domain.time.bedtimeToMinutes

private const val HALF = 0.5

/** Évalue les objectifs d'une journée (conception §2 et §3). */
object DayEvaluator {

    /**
     * @param entries entrées de la journée évaluée, et d'elle seule.
     * @param dueStep étape du cycle de sport due ce jour-là.
     * @param closed journée clôturée : plus aucun objectif ne reste en attente.
     */
    fun evaluate(
        settings: Settings,
        entries: List<Entry>,
        dueStep: SportStepType,
        closed: Boolean,
    ): DayEvaluation {
        val byGoal = entries.groupBy { it.goal }
        val goals = settings.activeGoals
            .map { evaluateGoal(it, settings, byGoal[it].orEmpty(), dueStep) }
            .map { if (closed) it.copy(status = it.status.onceClosed()) else it }
        return DayEvaluation(goals, threshold = minOf(settings.validationThreshold, goals.size))
    }

    /**
     * Minutes passées dans une application, telles que l'objectif les compte ; `null` si elles n'ont pas été mesurées.
     *
     * @param entries entrées de la journée, tous objectifs confondus.
     */
    fun screenMinutes(entries: List<Entry>, packageName: String): Double? =
        entries.filter { it.goal == GoalId.SCREEN_TIME && it.key == packageName }.preferred()?.value

    private fun evaluateGoal(
        goal: GoalId,
        settings: Settings,
        entries: List<Entry>,
        dueStep: SportStepType,
    ): GoalProgress {
        val targets = settings.targets
        return when (goal) {
            GoalId.STEPS -> atLeast(goal, entries.preferred()?.value, targets.steps)
            GoalId.SCREEN_TIME -> screenTime(settings.trackedApps, entries)
            GoalId.READING -> atLeast(goal, entries.sumOf { it.value }, targets.readingChapters)
            GoalId.SPORT -> sport(sessions = entries.size, dueStep)
            // La nuit est finie quand sa mesure arrive : trop courte, elle ne se rattrape plus.
            GoalId.SLEEP_DURATION ->
                atLeast(goal, entries.preferred()?.value, targets.sleepMinutes, below = GoalStatus.MISSED)
            GoalId.BEDTIME -> bedtime(settings, entries.preferred()?.value)
            GoalId.WATER -> atLeast(goal, entries.sumOf { it.value }, targets.waterMl)
        }
    }

    /**
     * Objectif à atteindre en montant ; [value] est `null` tant que la donnée automatique manque. [below] : état sous
     * la cible, avant la clôture.
     */
    private fun atLeast(
        goal: GoalId,
        value: Double?,
        target: Int,
        detail: Map<String, String> = emptyMap(),
        below: GoalStatus = GoalStatus.PENDING,
    ) = GoalProgress(
        goal = goal,
        status = when {
            value == null -> GoalStatus.UNKNOWN
            value >= target -> GoalStatus.MET
            else -> below
        },
        value = value ?: 0.0,
        target = target.toDouble(),
        ratio = when {
            value == null -> 0f
            target <= 0 -> 1f
            else -> bounded(value / target)
        },
        halfDone = value != null && value >= target * HALF,
        detail = detail,
    )

    /** Compte des séances, pas des minutes : une seule suffit. Un jour de repos n'en demande aucune. */
    private fun sport(sessions: Int, dueStep: SportStepType) = atLeast(
        goal = GoalId.SPORT,
        value = sessions.toDouble(),
        target = if (dueStep == SportStepType.REST) 0 else 1,
        detail = mapOf(ProgressDetail.DUE_STEP to dueStep.name),
    )

    /**
     * Une application sans entrée n'a pas été mesurée (accès aux statistiques refusé) : l'objectif reste
     * `UNKNOWN`, sauf si une autre a déjà dépassé sa limite. La limite elle-même est encore permise.
     */
    private fun screenTime(apps: List<TrackedApp>, entries: List<Entry>): GoalProgress {
        val usages = apps.map { AppUsage(it, screenMinutes(entries, it.packageName)) }
        val worst = usages.maxBy { it.consumed }
        val allMeasured = usages.all { it.minutes != null }
        return GoalProgress(
            goal = GoalId.SCREEN_TIME,
            status = when {
                worst.consumed > 1 -> GoalStatus.MISSED
                allMeasured -> GoalStatus.ON_TRACK
                else -> GoalStatus.UNKNOWN
            },
            value = worst.minutes ?: 0.0,
            target = worst.app.limitMinutes.toDouble(),
            ratio = bounded(worst.consumed),
            halfDone = allMeasured && worst.consumed < 2,
            detail = mapOf(ProgressDetail.WORST_PACKAGE to worst.app.packageName),
        )
    }

    /** La marge est la tolérance : `ratio` vaut 0 jusqu'à l'heure cible, 1 quand elle est épuisée. */
    private fun bedtime(settings: Settings, value: Double?): GoalProgress {
        val target = bedtimeToMinutes(settings.targets.bedtime)
        val tolerance = settings.bedtimeToleranceMinutes
        val onTime = value != null && value <= target + tolerance
        return GoalProgress(
            goal = GoalId.BEDTIME,
            status = when {
                value == null -> GoalStatus.UNKNOWN
                onTime -> GoalStatus.MET
                else -> GoalStatus.MISSED
            },
            value = value ?: 0.0,
            target = target.toDouble(),
            ratio = when {
                value == null || value <= target -> 0f
                onTime -> bounded((value - target) / tolerance)
                else -> 1f
            },
            // Un coucher ne se fait pas à moitié : pas d'XP partiel quand il est raté.
            halfDone = onTime,
        )
    }

    private class AppUsage(val app: TrackedApp, val minutes: Double?) {
        /** Part de la limite consommée, au-delà de 1 si elle est dépassée. */
        val consumed: Double = when {
            minutes == null || minutes <= 0 -> 0.0
            app.limitMinutes <= 0 -> Double.POSITIVE_INFINITY
            else -> minutes / app.limitMinutes
        }
    }
}

/**
 * Les objectifs qui comptent dans la journée, dans l'ordre de [GoalId]. Sans application suivie, le temps d'écran n'a
 * rien à mesurer.
 */
val Settings.activeGoals: List<GoalId>
    get() = GoalId.entries.filter { it in enabledGoals && (it != GoalId.SCREEN_TIME || trackedApps.isNotEmpty()) }

private fun GoalStatus.onceClosed(): GoalStatus = when (this) {
    GoalStatus.PENDING, GoalStatus.UNKNOWN -> GoalStatus.MISSED
    GoalStatus.ON_TRACK -> GoalStatus.MET
    GoalStatus.MET, GoalStatus.MISSED -> this
}

/** L'entrée qui fait foi pour une valeur unique : `DEBUG`, puis `MANUAL`, puis la plus récente des automatiques. */
internal fun List<Entry>.preferred(): Entry? =
    maxWithOrNull(compareBy<Entry> { it.source.priority }.thenBy { it.at })

private val EntrySource.priority: Int
    get() = when (this) {
        EntrySource.DEBUG -> 2
        EntrySource.MANUAL -> 1
        EntrySource.HEALTH_CONNECT, EntrySource.USAGE_STATS -> 0
    }

private fun bounded(ratio: Double): Float = ratio.coerceIn(0.0, 1.0).toFloat()
