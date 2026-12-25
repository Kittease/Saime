package fr.saime.domain.engine.mascot

import fr.saime.domain.engine.streak.StreakResult
import fr.saime.domain.model.DaySummary
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalProgress
import fr.saime.domain.model.GoalStatus
import java.time.DayOfWeek
import java.time.LocalTime

/**
 * Ce que les répliques peuvent citer : la valeur de chaque marqueur, ou `null` s'il n'y a rien à citer, ce qui écarte
 * les répliques qui l'emploient.
 *
 * | Marqueur | Exemple | Absent |
 * |---|---|---|
 * | `{name}` | « , Camille », ou rien sans prénom | jamais |
 * | `{streak}`, `{next}` | « 6 jours » ; la série une fois la journée validée | sans série ; journée validée |
 * | `{lost}`, `{repair}` | « 5 jours » perdus, « 6 objectifs » à atteindre pour les retrouver | rien à réparer |
 * | `{freezes}` | « 1 gel » | sans gel, ou sans série à protéger |
 * | `{met}`, `{threshold}`, `{remaining}` | « 3 objectifs » sur « 5 », il manque « 2 objectifs » | à zéro ; en pause, rien ne manque |
 * | `{perfect}` | « 2 objectifs » de plus pour une journée parfaite | journée parfaite, ou devenue impossible |
 * | `{idea}` | « un verre d'eau » : une chose à faire | rien à proposer |
 * | `{closest}` | « la lecture » : l'objectif en attente le plus avancé | aucun n'est commencé |
 * | `{done}` | « le sport » : un objectif gagné aujourd'hui | aucun |
 * | `{steps}` | « 6 000 pas », arrondi en dessous | moins de 1 000 |
 * | `{day}`, `{hour}` | « vendredi », « 15 h » | jamais |
 * | `{left}` | « 4 h » pleines avant minuit | moins d'une heure |
 *
 * `{early}` (de 4 h à 11 h), `{evening}` (de 18 h à minuit), `{weekend}` et `{validated}` n'écrivent rien : ils
 * réservent la réplique à ces moments-là.
 */
data class LineValues(private val byMarker: Map<String, String?>) {

    /** Texte final, ou `null` si une valeur manque. */
    internal fun render(template: String): String? {
        if (MARKER.findAll(template).any { byMarker.getValue(it.groupValues[1]) == null }) return null
        return template
            .replace(BREAKABLE_SPACE, NBSP)
            .replace(MARKER) { byMarker.getValue(it.groupValues[1]).orEmpty() }
            .replaceFirstChar(Char::uppercaseChar)
    }

    internal companion object {
        private const val NBSP = "\u00A0"
        private val MARKER = Regex("\\{(\\w+)\\}")

        /** Un signe double ou l'unité d'une heure ne doit pas se retrouver seul au début d'une ligne de la bulle. */
        private val BREAKABLE_SPACE = Regex(" (?=[!?:;])|(?<=\\d) (?=h\\b)")

        fun of(today: DaySummary, streak: StreakResult, time: LocalTime, firstName: String): LineValues {
            val remaining = (today.threshold - today.metCount).coerceAtLeast(0)
            val perfectPossible = today.goals.none { it.status == GoalStatus.MISSED }
            val steps = today.goals.find { it.goal == GoalId.STEPS }?.value ?: 0.0
            return LineValues(
                mapOf(
                    // Le prénom se met en apostrophe, virgule comprise : sans prénom, la phrase reste correcte.
                    "name" to firstName.trim().let { if (it.isEmpty()) "" else ", $it" },
                    "streak" to counted(streak.current, "jour"),
                    "next" to if (remaining > 0) counted(streak.current + 1, "jour") else null,
                    "lost" to streak.repairOffer?.let { counted(it.lostStreak, "jour") },
                    "repair" to streak.repairOffer?.let { counted(it.goalsNeeded, "objectif") },
                    "freezes" to if (streak.current > 0) counted(streak.freezeStock, "gel") else null,
                    "met" to counted(today.metCount, "objectif"),
                    "threshold" to today.threshold.takeIf { it > 0 }?.toString(),
                    "remaining" to if (today.paused) null else counted(remaining, "objectif"),
                    "perfect" to if (perfectPossible) counted(today.activeCount - today.metCount, "objectif") else null,
                    "idea" to today.goals.leading(evening = time.hour >= 18)?.let { action(it.goal) },
                    "closest" to today.goals.leading(evening = false)?.takeIf { it.ratio > 0 }?.let { name(it.goal) },
                    "done" to DONE_FIRST.firstOrNull { id -> today.goals.any { it.goal == id && it.earned } }?.let(::name),
                    "steps" to thousands(steps),
                    "day" to DAYS.getValue(today.date.dayOfWeek),
                    "hour" to "${time.hour}${NBSP}h",
                    "left" to (23 - time.hour).takeIf { it > 0 }?.let { "$it${NBSP}h" },
                    "early" to blankIf(time.hour in 4..10),
                    "evening" to blankIf(time.hour >= 18),
                    "weekend" to blankIf(today.date.dayOfWeek >= DayOfWeek.SATURDAY),
                    "validated" to blankIf(today.activeCount > 0 && !today.paused && remaining == 0),
                ),
            )
        }

        private fun blankIf(condition: Boolean): String? = if (condition) "" else null

        private fun counted(count: Int, noun: String): String? = when {
            count <= 0 -> null
            count == 1 -> "1$NBSP$noun"
            else -> "$count$NBSP${noun}s"
        }

        private fun thousands(steps: Double): String? =
            (steps / 1_000).toInt().takeIf { it > 0 }?.let { "$it${NBSP}000${NBSP}pas" }

        /**
         * L'objectif à proposer : le plus avancé, et à égalité le plus vite fait. Le coucher vient en dernier, et ne se
         * propose que le soir.
         */
        private fun List<GoalProgress>.leading(evening: Boolean): GoalProgress? {
            val open = filter { it.status == GoalStatus.PENDING || it.status == GoalStatus.UNKNOWN }
                .filter { evening || it.goal != GoalId.BEDTIME }
            return QUICKEST_FIRST.mapNotNull { id -> open.find { it.goal == id } }.maxByOrNull { it.ratio }
        }

        private fun action(goal: GoalId): String? = when (goal) {
            GoalId.WATER -> "un verre d'eau"
            GoalId.READING -> "un chapitre"
            GoalId.SPORT -> "la séance du jour"
            GoalId.STEPS -> "quelques pas"
            GoalId.SLEEP_DURATION -> "une synchro de la montre"
            GoalId.BEDTIME -> "un coucher à l'heure"
            GoalId.SCREEN_TIME -> null
        }

        /** Pas le sommeil : une nuit encore attendue n'avance pas, et une nuit passée n'est pas un geste du jour. */
        private fun name(goal: GoalId): String? = when (goal) {
            GoalId.WATER -> "l'eau"
            GoalId.READING -> "la lecture"
            GoalId.SPORT -> "le sport"
            GoalId.STEPS -> "les pas"
            GoalId.SLEEP_DURATION, GoalId.BEDTIME, GoalId.SCREEN_TIME -> null
        }

        private val QUICKEST_FIRST = listOf(
            GoalId.WATER,
            GoalId.READING,
            GoalId.SPORT,
            GoalId.STEPS,
            GoalId.SLEEP_DURATION,
            GoalId.BEDTIME,
        )

        /** Du plus remarquable au plus courant. */
        private val DONE_FIRST = listOf(GoalId.SPORT, GoalId.READING, GoalId.STEPS, GoalId.WATER)

        /** Écrits ici : les noms de jours de la JVM dépendent de la langue du téléphone. */
        private val DAYS = mapOf(
            DayOfWeek.MONDAY to "lundi",
            DayOfWeek.TUESDAY to "mardi",
            DayOfWeek.WEDNESDAY to "mercredi",
            DayOfWeek.THURSDAY to "jeudi",
            DayOfWeek.FRIDAY to "vendredi",
            DayOfWeek.SATURDAY to "samedi",
            DayOfWeek.SUNDAY to "dimanche",
        )
    }
}
