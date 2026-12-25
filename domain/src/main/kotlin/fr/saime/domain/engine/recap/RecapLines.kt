package fr.saime.domain.engine.recap

import java.time.LocalDate

/**
 * La synthèse de la semaine, dans la bulle de la mascotte. Les phrases ne citent aucun chiffre et restent vraies de 0 à
 * 7 journées validées, et pour un bilan relu des semaines plus tard. Pas d'accord en genre.
 */
internal object RecapLines {

    /** Les phrases d'une même tendance se suivent de semaine en semaine : le choix ne dépend que de la date. */
    fun pick(trend: WeekTrend, monday: LocalDate): String {
        val lines = catalog.getValue(trend)
        return lines[Math.floorMod(Math.floorDiv(monday.toEpochDay(), 7L), lines.size)]
    }

    val catalog: Map<WeekTrend, List<String>> = mapOf(
        // Aussi après une semaine entière en pause : ne pas parler de « première semaine ».
        WeekTrend.NO_COMPARISON to listOf(
            "Pas de comparaison possible avec la semaine d'avant.",
            "Rien à comparer cette fois. Cette semaine servira de repère.",
            "Il manque une semaine de comparaison. Voici déjà le détail par objectif.",
        ),
        WeekTrend.BETTER to listOf(
            "Mieux que la semaine d'avant.",
            "Plus de journées validées que la semaine précédente. Bien joué.",
            "Un cran au-dessus de la semaine précédente.",
        ),
        WeekTrend.SAME to listOf(
            "Autant de journées validées que la semaine d'avant.",
            "Match nul avec la semaine précédente.",
            "Même résultat que la semaine d'avant. Le détail par objectif dit ce qui a changé.",
        ),
        WeekTrend.WORSE to listOf(
            "Moins bien que la semaine d'avant. Ça arrive.",
            "Moins de journées validées que la semaine précédente. Un plan peut aider pour la suivante.",
            "Semaine en dessous de la précédente. Commence par remonter un seul objectif.",
        ),
    )
}
