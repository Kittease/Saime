package fr.saime.domain.usecase

import fr.saime.domain.model.OnboardingStep
import fr.saime.domain.model.PlantStage
import fr.saime.domain.model.Settings
import fr.saime.domain.model.XpBonus
import fr.saime.domain.model.XpBonusReason
import fr.saime.domain.repo.InMemoryDayRepository
import fr.saime.domain.repo.InMemoryEntryRepository
import fr.saime.domain.repo.InMemoryPlayerRepository
import fr.saime.domain.repo.InMemorySettingsRepository
import fr.saime.domain.time.FixedClock
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class OnboardingActionsTest {
    private val today = LocalDate.of(2026, 12, 25)
    private val clock = FixedClock(today.atTime(10, 0))
    private val settings = InMemorySettingsRepository()
    private val days = InMemoryDayRepository()
    private val player = InMemoryPlayerRepository()
    private val refreshDay =
        RefreshDay(clock, settings, InMemoryEntryRepository(), days, player, emptySet(), emptySet())
    private val actions = OnboardingActions(clock, settings, player, UserGesture(clock, player, refreshDay))

    @Test
    fun `les étapes s'enchaînent dans l'ordre de la conception`() {
        val walked = generateSequence(OnboardingStep.WELCOME) { it.next }.toList()
        assertEquals(OnboardingStep.entries, walked)
        assertEquals(walked.reversed(), generateSequence(OnboardingStep.SEED_PLANTED) { it.previous }.toList())
        assertEquals(4, OnboardingStep.COMMITMENT.number)
    }

    @Test
    fun `l'étape atteinte est gardée, sans terminer l'accueil`() = runTest {
        actions.goTo(OnboardingStep.COMMITMENT)
        assertEquals(Settings(onboardingStep = OnboardingStep.COMMITMENT), settings.get())
    }

    @Test
    fun `s'engager garde la promesse et passe à la suite, y renoncer aussi`() = runTest {
        actions.commit(14)
        assertEquals(14, settings.get().streakCommitmentDays)
        assertEquals(OnboardingStep.PERMISSIONS, settings.get().onboardingStep)
        actions.commit(null)
        assertNull(settings.get().streakCommitmentDays)
        assertEquals(OnboardingStep.PERMISSIONS, settings.get().onboardingStep)
        assertFailsWith<IllegalArgumentException> { actions.commit(3) }
    }

    @Test
    fun `la graine plantée crédite 20 XP et commence le suivi aujourd'hui`() = runTest {
        refreshDay()
        val result = assertIs<ActionResult.Applied>(actions.finish()).refresh

        assertEquals(20, result.totalXp)
        assertEquals(PlantStage.SEED, result.level.stage)
        assertEquals(listOf(XpBonus(today, 20, XpBonusReason.SEED_PLANTED)), player.get().xpBonuses)
        assertTrue(settings.get().onboardingDone)
        assertEquals(today, settings.get().startDate)
        assertEquals(emptyList(), result.player.pendingCelebrations)
    }

    @Test
    fun `terminer deux fois ne crédite qu'une fois et garde le premier jour`() = runTest {
        actions.finish()
        clock.set(today.plusDays(1).atTime(9, 0))
        val result = assertIs<ActionResult.Applied>(actions.finish()).refresh
        assertEquals(1, player.get().xpBonuses.size)
        assertEquals(20, result.totalXp)
        assertEquals(today, settings.get().startDate)
    }

    @Test
    fun `un accueil commencé la veille au soir ne laisse aucune journée ratée`() = runTest {
        clock.set(today.minusDays(1).atTime(23, 50))
        refreshDay()
        assertFalse(settings.get().onboardingDone)
        clock.set(today.atTime(0, 10))
        val result = assertIs<ActionResult.Applied>(actions.finish()).refresh
        assertEquals(listOf(today), result.streak.days.map { it.date })
    }
}
