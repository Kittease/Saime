package fr.saime.domain.engine.badge

import fr.saime.domain.model.BadgeId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BadgeDefinitionTest {
    @Test
    fun `les 18 badges portent les noms de la conception`() {
        val names = listOf(
            "Première pousse", "Une semaine", "Deux semaines", "Un mois", "Cinquante jours", "Cent jours", "Un an",
            "Journée parfaite", "Semaine en or", "Phénix", "Bien hydraté", "Marcheur", "Lecteur",
            "Rat de bibliothèque", "Couche-tôt", "Marmotte", "Détox", "Athlète",
        )
        assertEquals(names, BadgeId.entries.map { it.definition.name })
    }

    @Test
    fun `chaque description est une phrase distincte qui annonce sa cible`() {
        val definitions = BadgeId.entries.map { it.definition }
        assertEquals(18, definitions.map { it.description }.toSet().size)
        definitions.forEach { definition ->
            assertTrue(definition.description.first().isUpperCase() && definition.description.endsWith("."))
            if (definition.target > 1) {
                val digits = definition.description.replace("\u00A0", "")
                assertTrue(definition.target.toString() in digits, definition.description)
            }
        }
    }

    @Test
    fun `un badge obtenu dit ce qui a été fait, plus ce qu'il faut faire`() {
        val definitions = BadgeId.entries.map { it.definition }
        assertEquals(18, definitions.map { it.earnedDescription }.toSet().size)
        definitions.forEach { definition ->
            val earned = definition.earnedDescription
            assertTrue(earned.startsWith("Tu as ") && earned.endsWith("."), earned)
        }
        assertEquals("Tu as tenu ton heure de coucher 5 fois.", BadgeId.EARLY_BIRD.definition.earnedDescription)
    }

    @Test
    fun `la progression s'affiche avec son unité et des milliers séparés`() {
        assertEquals("4/7 jours", BadgeProgress(4, 7, "jours").label)
        assertEquals("42\u00A0500/70\u00A0000 pas", BadgeProgress(42_500, 70_000, "pas").label)
    }
}
