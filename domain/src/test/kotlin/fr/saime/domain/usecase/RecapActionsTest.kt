package fr.saime.domain.usecase

import fr.saime.domain.model.ChosenPlan
import fr.saime.domain.repo.InMemoryDayRepository
import fr.saime.domain.repo.InMemoryEntryRepository
import fr.saime.domain.repo.InMemoryPlayerRepository
import fr.saime.domain.repo.InMemorySettingsRepository
import fr.saime.domain.time.FixedClock
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlinx.coroutines.test.runTest

class RecapActionsTest {
    private val monday = LocalDate.of(2026, 12, 21)
    private val clock = FixedClock("2026-12-27T19:05")
    private val player = InMemoryPlayerRepository()
    private val refreshDay = RefreshDay(
        clock, InMemorySettingsRepository(), InMemoryEntryRepository(), InMemoryDayRepository(), player,
        emptySet(), emptySet(),
    )
    private val actions = RecapActions(clock, player, UserGesture(clock, player, refreshDay))

    @Test
    fun `le plan choisi est enregistré, et l'état du jour en tient compte`() = runTest {
        val result = assertIs<ActionResult.Applied>(actions.choosePlan(monday, "sport_1"))
        assertEquals(listOf(ChosenPlan(monday, "sport_1")), result.refresh.player.weeklyPlans)
        assertEquals(clock.now(), player.get().lastOpenedAt)
    }

    @Test
    fun `un autre plan remplace le premier, le même ne change rien`() = runTest {
        actions.choosePlan(monday, "sport_1")
        assertIs<ActionResult.Applied>(actions.choosePlan(monday, "sport_3"))
        assertIs<ActionResult.Unchanged>(actions.choosePlan(monday, "sport_3"))
        assertEquals(listOf(ChosenPlan(monday, "sport_3")), player.get().weeklyPlans)
    }

    @Test
    fun `chaque semaine garde son plan, quel que soit le jour donné`() = runTest {
        actions.choosePlan(monday.plusDays(6), "sport_1")
        actions.choosePlan(monday.minusDays(1), "water_1")
        assertEquals(
            listOf(ChosenPlan(monday.minusWeeks(1), "water_1"), ChosenPlan(monday, "sport_1")),
            player.get().weeklyPlans,
        )
    }

    @Test
    fun `une semaine à venir ou trop ancienne est refusée`() = runTest {
        assertEquals(ActionResult.Refused(Refusal.DAY_IN_FUTURE), actions.choosePlan(monday.plusWeeks(1), "sport_1"))
        assertEquals(ActionResult.Refused(Refusal.DAY_LOCKED), actions.choosePlan(monday.minusWeeks(2), "sport_1"))
        assertEquals(emptyList(), player.get().weeklyPlans)
    }

    @Test
    fun `un plan inconnu est une erreur`() = runTest {
        assertFailsWith<IllegalArgumentException> { actions.choosePlan(monday, "sport_9") }
    }
}
