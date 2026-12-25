package fr.saime.domain.engine.recap

import fr.saime.domain.model.GoalId
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RecapTextsTest {
    private val monday = LocalDate.of(2026, 12, 21)

    @Test
    fun `21 plans, trois par objectif, tous différents et non vides`() {
        assertEquals(21, WeeklyPlans.all.size)
        for (goal in GoalId.entries) {
            val plans = WeeklyPlans.forGoal(goal)
            assertEquals(3, plans.size, "$goal")
            assertTrue(plans.all { it.goal == goal })
        }
        assertTrue(WeeklyPlans.all.all { it.text.isNotBlank() })
        assertEquals(21, WeeklyPlans.all.map { it.text }.toSet().size)
    }

    @Test
    fun `chaque plan dit si, puis alors`() {
        for (plan in WeeklyPlans.all) assertTrue(Regex("Si .+, alors .+\\.").matches(plan.text), plan.text)
    }

    @Test
    fun `un plan se retrouve par son identifiant`() {
        for (plan in WeeklyPlans.all) assertEquals(plan, WeeklyPlans.byId(plan.id))
        assertEquals(GoalId.SCREEN_TIME, WeeklyPlans.byId("screen_time_2")?.goal)
        assertNull(WeeklyPlans.byId("reading_4"))
    }

    @Test
    fun `chaque tendance a ses phrases, et tous les textes sont propres et courts`() {
        assertEquals(WeekTrend.entries.toSet(), RecapLines.catalog.keys)
        val texts = RecapLines.catalog.values.flatten() + WeeklyPlans.all.map { it.text }
        assertEquals(texts.size, texts.toSet().size)
        for (text in texts) {
            assertTrue(text.length <= 110, "${text.length} : $text")
            // Un signe double doit suivre une espace insécable.
            assertFalse(Regex(" [,.!?:;]|  |^ | $").containsMatchIn(text), text)
        }
    }

    @Test
    fun `deux semaines de suite ne donnent pas la même phrase, et toutes finissent par sortir`() {
        for (trend in WeekTrend.entries) {
            val picks = List(52) { RecapLines.pick(trend, monday.plusWeeks(it.toLong())) }
            picks.zipWithNext().forEach { (a, b) -> assertNotEquals(a, b) }
            assertEquals(RecapLines.catalog.getValue(trend).toSet(), picks.toSet())
        }
    }
}
