package fr.saime.domain.engine

import fr.saime.domain.engine.badge.definition
import fr.saime.domain.engine.notif.NotificationAction
import fr.saime.domain.engine.notif.NotificationPlanner
import fr.saime.domain.engine.notif.NotificationTexts
import fr.saime.domain.engine.notif.READY
import fr.saime.domain.engine.notif.STREAK_OF_12
import fr.saime.domain.engine.notif.WEDNESDAY
import fr.saime.domain.engine.notif.day
import fr.saime.domain.engine.notif.input
import fr.saime.domain.engine.notif.instant
import fr.saime.domain.engine.recap.RecapLines
import fr.saime.domain.engine.recap.WeeklyPlans
import fr.saime.domain.engine.screentime.LimitAlert
import fr.saime.domain.engine.screentime.LiveUsage
import fr.saime.domain.engine.screentime.LiveWatchTexts
import fr.saime.domain.model.BadgeId
import fr.saime.domain.model.Chest
import fr.saime.domain.model.NotificationKind
import fr.saime.domain.model.PlayerState
import fr.saime.domain.model.SportStepType
import java.time.Duration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Garde-fou de `docs/ton.md` sur les textes de `:domain`, sauf ceux de la mascotte et le résumé de la notification
 * permanente. Un texte refusé se réécrit ; un motif ne se retire que si le guide change.
 */
class ToneTest {
    /** Tournure du guide → motif, sans tenir compte de la casse. `(?U)` : une lettre accentuée compte dans un mot. */
    private val forbidden = mapOf(
        "métaphore végétale" to
            """\b(pots?|compost|terreau|terre|tiges?|feuilles?|racines?|graines?|récoltes?|soleil|plantes?)\b|frétill""" +
            """|\b(re|dé)?plant(er|ons)\b|\b(re)?pouss(e|es|er|é|ait|ais)\b|\bgrandi|\bfan(e|er|é)\b|\breverdi|\barros""",
        "corps de la mascotte" to """\bsoif\b|au chaud|au frais|je rêve de toi|je me redresse|viens donc|au lit\s*\?""",
        "chute qui se commente" to """je dis ça|je ne dis rien|\bavoue|enfin, presque|je note\.|je ne juge pas|promis\b""",
        "fausse modestie" to """je fais semblant|je crois que je parle trop""",
        "mascotte qui parle d'elle" to """\bil me (manque|faut)\b|\bje te connais\b|je suis (toujours )?là\b""",
        "emphase" to """incroyable|magnifique|formidable|parfaitement|\bvraiment\b|j'adore""",
        "« on » complice" to """\bon\b|\bensemble\b|à nous deux""",
        "question rhétorique" to """,\s*non\s*\?|\bet si\b|ce serait dommage|c'est comme ça que""",
        "phrase qui s'excuse" to """je ne veux pas|je ne voudrais pas|désolé""",
        "mise en scène" to """\b(résultat|verdict|conclusion)\s*:|\s[—–]\s""",
        "interpellation" to """\bhé\b|\ballez\b|\bcoucou\b""",
        "supplique ou reproche" to
            """\bt'attend|m'oubli|abandonn|grâce à toi|sans toi|compte(nt)? sur toi|j'y croyais|\btu me manques""",
    ).mapValues { (_, pattern) -> Regex("(?U)$pattern", RegexOption.IGNORE_CASE) }

    /** « Pousse » est ici le nom du stade de la plante, pas une image : le badge est connu sous ce nom. */
    private val allowed = setOf("Première pousse")

    private fun faults(text: String): List<String> = buildList {
        if (text !in allowed) forbidden.forEach { (name, pattern) -> if (pattern.containsMatchIn(text)) add(name) }
        val endings = Regex("""[.!?…]+(?=\s|$)""").findAll(text).map { it.value }.toList()
        if (endings.zipWithNext().any { (a, b) -> '!' in a && '!' in b }) add("points d'exclamation en série")
    }

    /** Chaque texte tel que l'utilisateur le lit : titre et corps d'une notification se suivent. */
    private fun texts(): List<String> = notifications() + screenTimeAlerts() + badges() +
        RecapLines.catalog.values.flatten() + WeeklyPlans.all.map { it.text } + NotificationAction.entries.map { it.label }

    private fun notifications(): List<String> {
        val evening = instant(WEDNESDAY, "21:15")
        val named = READY.copy(firstName = "Alex", currentBook = "Dune")
        val chest = PlayerState(lastOpenedAt = evening, chests = listOf(Chest(earnedOn = WEDNESDAY.minusDays(1))))
        val lost = day(sleepMinutes = 300, bedtimeMinutes = 800, screenMinutes = 40)
        val states = listOf(
            input(evening, named, streak = STREAK_OF_12, player = chest),
            input(evening, named, today = day(dueStep = SportStepType.REST)),
            input(evening, named, today = day(sleepMinutes = null, settings = READY.copy(enabledGoals = emptySet()))),
            input(evening, named, today = lost, streak = STREAK_OF_12.copy(freezesInStock = 1)),
            input(evening, named, today = day(chapters = 1, sessions = 1, bedtimeMinutes = null), streak = STREAK_OF_12),
        )
        val rendered = states.flatMap { state ->
            NotificationTexts.all.mapNotNull { text ->
                NotificationPlanner.compose(text.kind, state, text.id)?.takeIf { it.variant == text.id }
            }
        }
        assertEquals(NotificationTexts.all.map { it.id }.toSet(), rendered.map { it.variant }.toSet())
        return rendered.map { it.title.asSentence() + it.text }.distinct()
    }

    private fun String.asSentence(): String = if (last() in ".!?…") "$this " else "$this. "

    private fun screenTimeAlerts(): List<String> {
        val app = READY.trackedApps.first()
        val days = listOf(
            day(),
            day(chapters = 1, waterMl = 2_000, steps = 11_000),
            day(settings = READY.copy(validationThreshold = 7), screenMinutes = 16),
        )
        val usages = listOf(9L, 14L, 16L, 25L).map { LiveUsage(app, Duration.ofMinutes(it).plusSeconds(1)) }
        val alerts = LimitAlert.entries.flatMap { alert -> days.map { LiveWatchTexts.alert(alert, usages.last(), it) } }
        return (alerts + usages.map(LiveWatchTexts::countdown)).map { it.title.asSentence() + it.text }.distinct()
    }

    private fun badges(): List<String> =
        BadgeId.entries.map { it.definition }.flatMap { listOf(it.name, it.description, it.earnedDescription) }

    @Test
    fun `aucun texte n'emploie une tournure interdite par le guide de ton`() {
        val faulty = texts().associateWith(::faults).filterValues { it.isNotEmpty() }
        assertTrue(faulty.isEmpty(), faulty.entries.joinToString("\n", prefix = "\n") { (text, faults) -> "$faults $text" })
    }

    @Test
    fun `une même chose garde le nom que lui donne le lexique`() {
        val faulty = texts().associateWith { OutdatedWords.termsMissedBy(it) }.filterValues { it.isNotEmpty() }
        assertTrue(faulty.isEmpty(), faulty.entries.joinToString("\n", prefix = "\n") { (text, terms) -> "$terms $text" })
    }

    @Test
    fun `une notification reste courte, et son titre ne s'exclame pas`() {
        for (kind in NotificationKind.entries - NotificationKind.MORNING_BRIEF) {
            for (text in NotificationTexts.all.filter { it.kind == kind }) {
                assertTrue(text.body.length <= 110, "${text.body.length} : ${text.body}")
                assertTrue('!' !in text.title, text.title)
            }
        }
    }

    @Test
    fun `le lexique refuse les anciens mots, sans gêner les phrases voisines`() {
        val refused = mapOf(
            "Plus de journées réussies que la semaine précédente." to "atteint, raté",
            "Combien de jours réussis pour chaque objectif." to "atteint, raté",
            "L'objectif est perdu, mais la journée reste validée." to "atteint, raté",
            "La journée reste gagnable à 5/7." to "journée validée",
            "Le point du matin" to "résumé du matin",
            "Tu as 1 gel en réserve." to "gel, en stock",
            "En réserve\u00A0: 1 gel." to "gel, en stock",
            "Objectif\u00A0: dormir avant 23\u00A0h." to "coucher visé",
            "Dormir avant 23\u00A0h. Le prochain épisode peut attendre demain." to "coucher visé",
            "Ferme l'appli." to "application",
            "La lecture, c'est fait." to "atteint, raté",
        )
        for ((text, term) in refused) assertEquals(listOf(term), OutdatedWords.termsMissedBy(text), text)

        val accepted = listOf(
            "Pour dormir avant 23\u00A0h, c'est le moment de ralentir.",
            "Rien à rattraper ce soir. Un gel protège ta série de 6 jours.",
            "Un passage dans l'application les relance.",
        )
        for (text in accepted) assertEquals(emptyList(), OutdatedWords.termsMissedBy(text), text)
    }

    @Test
    fun `le garde-fou reconnaît les textes d'avant et les exemples du guide`() {
        val refused = listOf(
            "Nouvelle journée, terre toute fraîche.",
            "C'est dans le pot !",
            "Elle reste due tant qu'elle n'est pas faite. Je dis ça, je ne dis rien.",
            "Avoue, c'est rentable.",
            "On s'y met ?",
            "Ce serait dommage de s'arrêter là, non ?",
            "Bravo ! Journée validée !",
            "Je ne veux pas t'inquiéter, mais il manque un objectif.",
            "Résultat : une série de 6.",
            "J'ai soif pour deux",
            "Ça pousse. Cette semaine dépasse la précédente, et ma feuille en frétille.",
            "Ton verre d'eau t'attend !",
            "Moi, j'y croyais",
            "Il me manque 2 verres pour finir la journée.",
        )
        for (text in refused) assertTrue(faults(text).isNotEmpty(), text)

        val accepted = listOf(
            "Série de 6 jours : il manque 1 objectif avant minuit.",
            "75 cL sur 2 L. Un verre ?",
            "Bravo ! Journée validée.",
            "Ton niveau et tes badges restent enregistrés.",
        )
        for (text in accepted) assertEquals(emptyList(), faults(text), text)
        assertNotNull(texts().find { it.startsWith("Série en danger. Série de 12 jours") })
    }
}
