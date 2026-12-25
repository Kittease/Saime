package fr.saime.domain.engine

/**
 * Les mots que le lexique de `docs/ton.md` écarte, par terme à employer. Une même chose garde un même nom dans les
 * écrans, les notifications et les répliques. À tenir à jour avec le tableau du guide.
 */
internal object OutdatedWords {
    private val byTerm = mapOf(
        "objectif" to """\bhabitudes?\b|\bdéfis?\b""",
        "cible" to """\bbut\b""",
        // « Pour dormir avant 23 h » reste une phrase ; « Dormir avant 23 h » nommerait la cible.
        "coucher visé" to """\bendormie? avant\b|(^|[.:]\s*)dormir avant\b""",
        "marge" to """\btolérance""",
        "limite" to """\bquotas?\b""",
        "atteint, raté" to """\bréussi(e|s|es)?\b|\bobjectif[^.]*\bperdu""",
        "sous la limite" to """en bonne voie""",
        "pas encore mesuré" to """en attente de données""",
        "journée validée" to """\bjournées? gagnées?\b|\bgagnable""",
        "série" to """\bflammes?\b""",
        "record" to """meilleur score""",
        "gel, en stock" to """en réserve\b|\bjokers?\b""",
        // On peut rattraper une journée, pas une série.
        "réparer" to """\bsérie[^.]*\b(rattrap|sauv)|\b(rattrap|sauv)[^.]*\bsérie""",
        "coffre" to """\bcadeaux?\b""",
        "badge" to """\btrophées?\b""",
        "engagement" to """\bpromesses?\b""",
        // Le nom seulement : « les relance » est le verbe.
        "rappel" to """\b(une|la|de|des) relances?\b|\brelances\b""",
        "résumé du matin" to """\bbrief\b|point du matin""",
        "bilan de la semaine" to """\brécap""",
        "veille en direct" to """suivi en direct|service de veille""",
        "heures de silence" to """ne pas déranger""",
        "séance bonus" to """séances? en bonus""",
        "mesure" to """données? reçues?""",
        "application" to """\bapp(li)?s?\b""",
        "Santé Connect" to """health connect""",
        "données d'utilisation" to """statistiques d'usage""",
        "minuteur" to """\bchronomètres?\b|\btimers?\b""",
        "focus" to """\btomates?\b|\bsessions? de (travail|focus)""",
        "suspendre" to """\b(met(s|tre|tez)?|mis(e|es)?) en pause\b""",
    ).mapValues { (_, pattern) -> Regex("(?U)$pattern", RegexOption.IGNORE_CASE) }

    /** Courant à l'oral, donc permis à la mascotte ; ailleurs, l'état d'un objectif s'appelle « atteint ». */
    private val spokenOnly = Regex("""(?U)\bc'est (déjà )?fait\b""", RegexOption.IGNORE_CASE)

    /** Les termes du lexique que [text] aurait dû employer. [spoken] : une réplique de la mascotte. */
    fun termsMissedBy(text: String, spoken: Boolean = false): List<String> {
        val plain = text.replace('\u00A0', ' ')
        val missed = byTerm.filterValues { it.containsMatchIn(plain) }.keys
        return if (!spoken && spokenOnly.containsMatchIn(plain)) (missed + "atteint, raté").toList() else missed.toList()
    }
}
