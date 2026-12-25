package fr.saime.domain.engine.mascot

import fr.saime.domain.engine.OutdatedWords
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Le catalogue suit `docs/ton.md`. */
class MascotLinesTest {
    private val catalog = MascotLines.catalog
    private val allTemplates = catalog.values.flatten()

    /** Chaque texte que l'utilisateur peut lire, avec les valeurs les plus variées et les plus longues. */
    private val allTexts: List<String> = allTemplates.flatMap { template ->
        VARIANTS.map { checkNotNull(it.render(template)) { template } }
    }.distinct()

    @Test
    fun `au moins 14 répliques par situation, 20 pour les plus fréquentes, toutes différentes`() {
        assertEquals(MascotSituation.entries.toSet(), catalog.keys)
        catalog.forEach { (situation, lines) ->
            val expected = if (situation in FREQUENT) 20 else 14
            assertTrue(lines.size >= expected, "$situation : ${lines.size}")
        }
        assertEquals(allTemplates.size, allTemplates.toSet().size)
    }

    @Test
    fun `90 caractères au plus, sans marqueur oublié ni ponctuation bancale`() {
        for (text in allTexts) {
            assertTrue(text.length <= 90, "${text.length} : $text")
            assertFalse(text.any { it in "{}" }, text)
            assertFalse("null" in text, text)
            assertFalse(Regex(" [,.!?:;]|  |,,|\\.\\.|^[, ]|\\s$").containsMatchIn(text), text)
            assertTrue(text.first().isUpperCase() || text.first().isDigit(), text)
            assertTrue(text.last() in ".!?", text)
        }
    }

    @Test
    fun `aucune tournure interdite par le guide de ton`() {
        val found = allTexts.flatMap { text ->
            FORBIDDEN.filter { it.containsMatchIn(text.replace('\u00A0', ' ')) }.map { "« $text » : ${it.pattern}" }
        }
        assertEquals(emptyList(), found)
    }

    @Test
    fun `une même chose garde le nom que lui donne le lexique`() {
        assertEquals(emptyMap(), allTexts.associateWith(OutdatedWords::termsMissedBy).filterValues { it.isNotEmpty() })
        val old = listOf(
            "Tu as 1 gel en réserve, si ce soir c'est trop juste.",
            "Ta série de 5 jours se rattrape aujourd'hui, avec 6 objectifs atteints.",
            "Le plus proche du but, c'est la lecture.",
            "C'est fait pour la lecture. Encore un et c'est bon.",
            "Le sport, c'est déjà fait. Il n'est même pas 11 h.",
        )
        assertEquals(emptyList(), old.filter { OutdatedWords.termsMissedBy(it).isEmpty() })
    }

    @Test
    fun `le guide interdit bien ce que disait l'ancien catalogue`() {
        val old = listOf(
            "Je rêve d'un grand jardin. Tu y es, et tu arroses.",
            "La nuit, les plantes grandissent et les humains récupèrent. Au lit ?",
            "Repose-toi. Je t'attends, bien au chaud dans mon pot.",
            "Nouvelle journée, terre toute fraîche. J'ai déjà les racines qui frétillent.",
            "Un petit effort de ta part, et c'est moi qui grandis. Avoue, c'est rentable.",
            "Ça bourgeonne, ça bourgeonne. Ne me laisse pas en bouton.",
            "Je tends une feuille vers la ligne d'arrivée. Tu pousses ?",
            "Il en manque un. Un seul. Je dis ça, je ne dis rien.",
            "Aucun reproche. Juste une plante qui a un peu soif.",
            "Tout est coché. J'en ai la feuille en cœur qui bat.",
            "Hier est au compost. Aujourd'hui, tout compte double.",
            "Joli rythme. Mes voisines de rebord de fenêtre sont jalouses.",
        )
        assertEquals(emptyList(), old.filter { line -> FORBIDDEN.none { it.containsMatchIn(line) } })
    }

    @Test
    fun `elle parle surtout de la journée, peu d'elle, et s'exclame rarement`() {
        catalog.forEach { (situation, lines) ->
            val botanical = lines.filter { BOTANICAL.containsMatchIn(it) }
            assertTrue(botanical.size * 3 <= lines.size, "$situation : $botanical")
            val exclaimed = lines.filter { '!' in it }
            assertTrue(exclaimed.size <= 1, "$situation : $exclaimed")
        }
        assertTrue(allTemplates.none { line -> line.count { it == '!' } > 1 })
        // « On » et les questions passent en petit nombre : partout, ils deviennent un tic.
        for (tic in listOf(Regex("\\bon\\b", RegexOption.IGNORE_CASE), Regex("\\?"))) {
            val count = allTemplates.count { tic.containsMatchIn(it) }
            assertTrue(count * 10 <= allTemplates.size, "${tic.pattern} : $count sur ${allTemplates.size}")
        }
    }

    @Test
    fun `sans rien à citer, il reste de quoi varier`() {
        val nothing = values(MARKERS.associateWith { null } + ("name" to ""))
        catalog.keys.forEach { situation ->
            assertTrue(MascotLines.of(situation, nothing).size >= 5, "$situation")
        }
    }

    @Test
    fun `une réplique qui citerait une valeur absente est écartée`() {
        assertNull(values(mapOf("streak" to null)).render("Série : {streak}."))
        assertEquals("Bonjour\u00A0!", values(mapOf("name" to "")).render("Bonjour{name} !"))
        assertEquals("Bonjour, {streak}\u00A0!", values(mapOf("name" to ", {streak}")).render("Bonjour{name} !"))
        assertEquals("La lecture, avant 11\u00A0h.", values(mapOf("done" to "la lecture")).render("{done}, avant 11 h."))
    }

    @Test
    fun `les répliques de pause ne réclament aucun objectif`() {
        val lines = catalog.getValue(MascotSituation.PAUSED)
        val asking = listOf("{idea}", "{remaining}", "{met}", "{closest}", "{perfect}")
        assertEquals(emptyList(), lines.filter { line -> asking.any { it in line } })
    }

    internal companion object {
        val FREQUENT = setOf(
            MascotSituation.MORNING,
            MascotSituation.SLOW_START,
            MascotSituation.MIDWAY,
            MascotSituation.VALIDATED,
        )

        private val LONGEST = mapOf(
            "name" to ", Marie-Antoinette-Zoé",
            "streak" to "1000 jours",
            "next" to "1001 jours",
            "lost" to "1000 jours",
            "repair" to "7 objectifs",
            "freezes" to "2 gels",
            "met" to "6 objectifs",
            "threshold" to "7",
            "remaining" to "6 objectifs",
            "perfect" to "6 objectifs",
            "idea" to "une synchro de la montre",
            "closest" to "la lecture",
            "done" to "la lecture",
            "steps" to "12 000 pas",
            "day" to "mercredi",
            "hour" to "22 h",
            "left" to "16 h",
            "early" to "",
            "evening" to "",
            "weekend" to "",
            "validated" to "",
        )
        val MARKERS = LONGEST.keys

        private fun values(changes: Map<String, String?>) = LineValues(LONGEST + changes)

        /** Aucune valeur ne manque : toutes les répliques sont proposées. */
        val COMPLETE = LineValues(LONGEST)

        private val VARIANTS = listOf(
            COMPLETE,
            values(mapOf("name" to "", "idea" to "un verre d'eau", "closest" to "l'eau", "done" to "les pas")),
            values(mapOf("name" to ", Camille", "idea" to "quelques pas", "closest" to "les pas", "done" to "le sport")),
            values(
                listOf("streak", "next", "lost").associateWith { "1 jour" } +
                    listOf("met", "remaining", "perfect").associateWith { "1 objectif" } +
                    mapOf("idea" to "la séance du jour", "closest" to "le sport", "done" to "l'eau"),
            ),
            values(mapOf("idea" to "un chapitre")),
        )

        private val BOTANICAL =
            Regex("feuille|racine|\\bpots?\\b|soleil|plante|pousse|fenêtre|jardin|\\bvert", RegexOption.IGNORE_CASE)

        /** Les interdits de `docs/ton.md`, et leurs proches voisins. */
        private val FORBIDDEN = listOf(
            // Le corps, le contact, le désir.
            "arros", "soif", "chaud", "chaleur", "frétill", "frisson", "caress", "touche", "câlin", "bisou", "embrass",
            "\\blit\\b", "je t'attend", "\\bt'attend", "redress", "dresse", "\\bgrandi", "gross", "gonfl", "tu pousses",
            "en bouton", "bourgeon", "rêve", "viens", "dans mes", "contre moi", "\\bnue?s?\\b", "envie de", "plaisir",
            // L'amour, la supplique, la culpabilité.
            "cœur", "jalou", "à nous deux", "aime", "abandonne", "sans toi", "grâce à toi", "me manque", "m'oubli",
            "déçu", "triste", "fane", "penche", "pique du nez", "promis", "s'il te plaît", "supplie",
            // Le calembour botanique et la métaphore.
            "compost", "\\bpots?\\b", "\\bterre\\b", "replant", "photosynth", "déracin", "graine", "tournesol", "cactus",
            "jardin", "repousse", "racine",
            // La chute qui se commente, la fausse modestie, la question complice.
            "avoue", "je dis ça", "je ne dis rien", "\\benfin,", "presque pas", "je fais semblant", "je ne juge",
            "je ne veux pas t'inquiéter", "dommage", ", non \\?", ", si \\?", "on s'y met", "on continue", "et si on",
            // L'emphase et la mise en scène.
            "incroyable", "magnifique", "parfaitement", "vraiment", "génial", "super\\b", "résultat :", "hé !", "psst",
            "—", "!.*!",
            // Un accord en genre, pour elle ou pour l'utilisateur.
            "\\bprête?\\b", "\\bcontente?\\b", "\\bfi(er|ère)\\b", "fatigué", "réveillée?\\b", "désolée?\\b", "\\bravie?\\b",
        ).map { Regex(it, RegexOption.IGNORE_CASE) }
    }
}
