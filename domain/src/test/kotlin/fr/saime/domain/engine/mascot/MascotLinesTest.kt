package fr.saime.domain.engine.mascot

import fr.saime.domain.model.GoalId
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MascotLinesTest {
    private val firstDate = LocalDate.of(2026, 12, 25)

    /** Aucune valeur ne manque, et les plus longues possibles en pratique. */
    private val longest = values(name = "Marie-Antoinette-Zoé", streak = 1_000, met = 6, remaining = 6)

    /** Rien à citer : ni prénom, ni série, ni objectif. */
    private val nothing = values(name = " ", streak = 0, met = 0, remaining = 0, idea = null)

    private fun values(
        name: String = "Camille",
        streak: Int = 6,
        met: Int = 3,
        remaining: Int = 2,
        idea: GoalId? = GoalId.SLEEP_DURATION,
    ) = LineValues(name, streak, met, remaining, idea)

    private val allTemplates = MascotLines.catalog.values.flatten()

    @Test
    fun `chaque situation a au moins 6 répliques, toutes différentes`() {
        assertEquals(MascotSituation.entries.toSet(), MascotLines.catalog.keys)
        MascotLines.catalog.forEach { (situation, lines) ->
            assertTrue(lines.size >= 6, "$situation : ${lines.size}")
            assertNotEquals(0, lines.size % 7, "$situation : chaque réplique tomberait toujours le même jour")
        }
        assertEquals(allTemplates.size, allTemplates.toSet().size)
    }

    @Test
    fun `une fois rendues, elles sont propres et tiennent en 110 caractères`() {
        val ideas = GoalId.entries - GoalId.SCREEN_TIME
        val variants = ideas.map { values(idea = it) } +
            ideas.map { values(name = "", streak = 1, met = 1, remaining = 1, idea = it) } +
            longest
        for (template in allTemplates) {
            for (values in variants) {
                val text = checkNotNull(values.render(template)) { template }
                assertTrue(text.isNotBlank())
                assertFalse(text.any { it in "{}" }, text)
                assertFalse("null" in text, text)
                assertFalse(Regex(" [,.!?:;]|  |,,|^[, ]| $").containsMatchIn(text), text)
                assertTrue(text.length <= 110, "${text.length} : $text")
            }
        }
    }

    @Test
    fun `une réplique qui citerait une valeur absente est écartée, il en reste toujours`() {
        assertNull(nothing.render("Série : {streak}."))
        assertNull(nothing.render("Encore {remaining}."))
        assertNull(values(idea = GoalId.SCREEN_TIME).render("Et {idea} ?"))
        MascotLines.catalog.forEach { (situation, lines) ->
            assertTrue(lines.count { nothing.render(it) != null } >= 2, "$situation")
        }
    }

    @Test
    fun `singulier, pluriel et prénom facultatif`() {
        assertEquals("1\u00A0jour, 2\u00A0objectifs", values(streak = 1).render("{streak}, {remaining}"))
        assertEquals("Bonjour, Camille\u00A0!", values(name = " Camille ").render("Bonjour{name} !"))
        assertEquals("Bonjour\u00A0!", nothing.render("Bonjour{name} !"))
        assertEquals("Bonjour, {streak}\u00A0!", values(name = "{streak}").render("Bonjour{name} !"))
    }

    @Test
    fun `deux jours de suite dans la même situation ne donnent pas la même réplique`() {
        for (situation in MascotSituation.entries) for (values in listOf(values(), nothing)) {
            val year = List(366) { MascotLines.pick(situation, firstDate.plusDays(it.toLong()), values, previousId = null) }
            year.zipWithNext().forEach { (a, b) -> assertNotEquals(a.id, b.id) }
        }
    }

    @Test
    fun `deux tirages qui se suivent diffèrent quel que soit l'écart entre les dates`() {
        for (situation in MascotSituation.entries) for (gap in 0L..30L) {
            val first = MascotLines.pick(situation, firstDate, values(), previousId = null)
            val next = MascotLines.pick(situation, firstDate.plusDays(gap), values(), previousId = first.id)
            assertNotEquals(first.id, next.id, "$situation, $gap jours")
        }
    }

    @Test
    fun `toutes les répliques finissent par sortir`() {
        MascotLines.catalog.forEach { (situation, lines) ->
            val seen = List(lines.size) {
                MascotLines.pick(situation, firstDate.plusDays(it.toLong()), values(), previousId = null).id
            }
            assertEquals(lines.size, seen.toSet().size)
        }
    }

    @Test
    fun `le tirage d'une date est toujours le même`() {
        val picks = List(3) { MascotLines.pick(MascotSituation.MORNING, firstDate.plusDays(it.toLong()), values(), null).id }
        assertEquals(listOf("morning_5", "morning_6", "morning_7"), picks)
    }
}
