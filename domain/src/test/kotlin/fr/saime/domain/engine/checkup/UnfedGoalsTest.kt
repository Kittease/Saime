package fr.saime.domain.engine.checkup

import fr.saime.domain.model.GoalId
import fr.saime.domain.model.Settings
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals

class UnfedGoalsTest {
    private fun unfed(granted: Set<CheckItem>, settings: Settings = Settings(), available: Boolean = true) =
        Checkup.of(CheckFacts(WatchAppLink.CONNECTED, available, granted), Instant.EPOCH)
            .unfedGoals(CheckItem.entries, settings)

    private val everything = CheckItem.entries.toSet()

    @Test
    fun `sans aucun accès, les quatre objectifs automatiques restent vides`() {
        val automatic = listOf(GoalId.STEPS, GoalId.SCREEN_TIME, GoalId.SLEEP_DURATION, GoalId.BEDTIME)
        assertEquals(automatic, unfed(emptySet()))
        assertEquals(automatic - GoalId.SCREEN_TIME, unfed(everything - CheckItem.HEALTH, available = false))
    }

    @Test
    fun `un accès partiel ne prive que ses objectifs`() {
        assertEquals(emptyList(), unfed(everything))
        assertEquals(listOf(GoalId.SLEEP_DURATION, GoalId.BEDTIME), unfed(everything - CheckItem.SLEEP))
        assertEquals(emptyList(), unfed(everything - CheckItem.EXERCISE - CheckItem.HEALTH_BACKGROUND))
    }

    @Test
    fun `un objectif désactivé n'est pas signalé`() {
        val settings = Settings(enabledGoals = GoalId.entries.toSet() - GoalId.STEPS)
        assertEquals(emptyList(), unfed(everything - CheckItem.STEPS, settings))
    }
}
