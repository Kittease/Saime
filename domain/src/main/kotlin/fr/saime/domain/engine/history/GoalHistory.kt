package fr.saime.domain.engine.history

import fr.saime.domain.engine.day.measured
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalProgress
import fr.saime.domain.model.GoalStatus
import java.time.LocalDate
import kotlin.math.ceil

/** Ce qu'une journée a donné pour un objectif. */
enum class GoalDayResult {
    /** `MET`, ou `ON_TRACK` pour la journée en cours. */
    REACHED,
    MISSED,

    /** Pas encore joué : journée en cours, ou coucher d'hier dont la nuit n'est pas encore reçue. */
    OPEN,

    /** Mode pause : la journée ne compte pas. */
    PAUSED,

    /** Journée d'avant l'installation, ou pendant laquelle l'objectif n'était pas suivi. */
    NO_DATA,
}

data class GoalDay(
    val date: LocalDate,
    val result: GoalDayResult,
    /** `null` si et seulement si [result] vaut `NO_DATA`. */
    val progress: GoalProgress?,
) {
    /** `null` sans mesure : rien à montrer, ou donnée automatique jamais reçue (la journée est alors ratée quand même). */
    val value: Double? get() = progress?.takeIf { it.measured }?.value

    /**
     * Remplissage de l'anneau du jour, de 0 à 1. Pour le coucher, `ratio` est la part de tolérance consommée, donc 0
     * quand tout va bien : l'anneau est plein ou vide selon que l'heure est tenue.
     */
    val ringFill: Float
        get() = when {
            progress == null -> 0f
            progress.goal != GoalId.BEDTIME -> progress.ratio
            progress.status == GoalStatus.MET -> 1f
            else -> 0f
        }
}

/** Les derniers jours d'un objectif, prêts pour une courbe. */
data class GoalHistory(
    val goal: GoalId,
    /** Une ligne par jour, sans trou, dans l'ordre chronologique ; finit par aujourd'hui. */
    val days: List<GoalDay>,
) {
    init {
        require(days.isNotEmpty()) { "Un historique contient au moins aujourd'hui" }
    }

    val today: GoalDay get() = days.last()
    val yesterday: GoalDay? get() = days.getOrNull(days.lastIndex - 1)

    /**
     * La saisie d'hier a un sens. Le jour de l'installation, ou si l'objectif n'était pas suivi hier, elle serait
     * enregistrée sans apparaître dans aucune journée.
     */
    val yesterdayEditable: Boolean
        get() = goal.hasManualEntry && yesterday?.let { it.result != GoalDayResult.NO_DATA } == true

    /**
     * Cible à tracer : la dernière connue, donc celle d'aujourd'hui. Un jour de repos n'en a pas (0) : c'est alors
     * celle de la dernière séance due. `null` s'il n'y en a aucune.
     */
    val target: Double? get() = days.lastOrNull { it.progress.hasTarget }?.progress?.target

    val scale: ChartScale get() = ChartScale.of(goal, days.mapNotNull { it.value } + listOfNotNull(target))

    /** Heures rondes à écrire sur l'axe vertical, dans l'unité de l'objectif. Seul le coucher se lit comme une heure. */
    val hourMarks: List<Int> get() = if (goal == GoalId.BEDTIME) scale.hourMarks() else emptyList()

    fun day(date: LocalDate): GoalDay? = days.find { it.date == date }

    /** Les [count] derniers jours, aujourd'hui compris. */
    fun lastDays(count: Int): GoalHistory = copy(days = days.takeLast(count))

    private val GoalProgress?.hasTarget: Boolean get() = this != null && target > 0
}

/** L'utilisateur peut saisir ou corriger la valeur lui-même (conception §2). */
val GoalId.hasManualEntry: Boolean
    get() = when (this) {
        GoalId.READING, GoalId.SPORT, GoalId.SLEEP_DURATION, GoalId.BEDTIME, GoalId.WATER -> true
        GoalId.STEPS, GoalId.SCREEN_TIME -> false
    }

/** Axe vertical d'une courbe, de [floor] à [ceiling]. */
data class ChartScale(val floor: Double, val ceiling: Double) {
    /** Hauteur de [value], de 0 (bas de la courbe) à 1. */
    fun position(value: Double): Float = ((value - floor) / (ceiling - floor)).coerceIn(0.0, 1.0).toFloat()

    /** Heures rondes de l'axe, en minutes : toutes, ou une sur deux, trois… s'il y en aurait trop pour les lire. */
    fun hourMarks(): List<Int> {
        val hours = ceil(floor / MINUTES_PER_HOUR).toInt()..(ceiling / MINUTES_PER_HOUR).toInt()
        val step = (hours.count() + MAX_HOUR_MARKS - 1) / MAX_HOUR_MARKS
        return hours.step(step.coerceAtLeast(1)).map { it * MINUTES_PER_HOUR }
    }

    companion object {
        private const val MAX_HOUR_MARKS = 6

        /** De la place au-dessus de la plus haute valeur, pour que la ligne de cible reste visible. */
        private const val HEADROOM = 1.1
        private const val MINUTES_PER_HOUR = 60

        /**
         * L'axe part de 0, sauf pour le coucher, compté depuis midi : il part d'une heure ronde, au moins une heure
         * avant la valeur la plus tôt, sinon un quart d'heure d'écart ne se verrait pas.
         */
        fun of(goal: GoalId, values: List<Double>): ChartScale {
            val lowest = values.minOrNull() ?: 0.0
            val highest = values.maxOrNull() ?: 0.0
            val floor = if (goal == GoalId.BEDTIME) {
                ((lowest.toInt() / MINUTES_PER_HOUR - 1) * MINUTES_PER_HOUR).coerceAtLeast(0).toDouble()
            } else {
                0.0
            }
            return ChartScale(floor, if (highest > floor) floor + (highest - floor) * HEADROOM else floor + 1)
        }
    }
}
