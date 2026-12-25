package fr.saime.domain.engine.recap

import java.time.LocalDate

/**
 * La synthèse de la semaine par la mascotte. Les phrases ne citent aucun chiffre et restent vraies de 0 à 7 journées
 * validées. Pas d'accord en genre.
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
            "Voilà notre semaine. Je n'ai rien à quoi la comparer, alors je la garde comme point de départ.",
            "Pas de comparaison cette fois. Je plante un repère, on se mesurera la semaine prochaine.",
            "Je note tout dans mon carnet de plante. La prochaine fois, on pourra comparer.",
        ),
        WeekTrend.BETTER to listOf(
            "Mieux que la semaine dernière. J'ai pris une feuille, et je sais à qui je la dois.",
            "Ça pousse. Cette semaine dépasse la précédente, et ma feuille en frétille.",
            "La semaine dernière est battue. Je savais bien que le terreau était bon.",
        ),
        WeekTrend.SAME to listOf(
            "Même récolte que la semaine dernière. Un petit plan, et on fait pencher la balance.",
            "Match nul avec la semaine dernière. Je propose de jouer la revanche.",
            "Ni plus, ni moins que la semaine dernière. Les racines, ça travaille sans se voir.",
        ),
        WeekTrend.WORSE to listOf(
            "Semaine plus maigre que la précédente. Mes racines tiennent, on choisit un plan et on repart.",
            "On a moins poussé que la semaine dernière. Ça arrive, même aux grands arbres.",
            "Un peu moins de soleil que la semaine dernière. Un seul petit plan peut suffire à le faire revenir.",
        ),
    )
}
