package fr.saime.domain.usecase

import fr.saime.domain.model.NotificationIntensity
import fr.saime.domain.model.NotificationKind
import fr.saime.domain.model.NotificationSettings
import fr.saime.domain.model.Settings
import fr.saime.domain.repo.InMemoryDayRepository
import fr.saime.domain.repo.InMemoryEntryRepository
import fr.saime.domain.repo.InMemoryPlayerRepository
import fr.saime.domain.repo.InMemorySettingsRepository
import fr.saime.domain.source.DayListener
import fr.saime.domain.time.FixedClock
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlinx.coroutines.test.runTest

class NotificationSettingsActionsTest {
    private val clock = FixedClock("2026-12-25T12:00")
    private val initial = Settings(onboardingDone = true, startDate = clock.today())
    private val settings = InMemorySettingsRepository(initial)
    private val player = InMemoryPlayerRepository()

    /** Les réglages vus par les abonnés à chaque rafraîchissement : ceux dont se sert le planificateur. */
    private val seen = mutableListOf<NotificationSettings>()
    private val listener = DayListener { _, _ -> seen += settings.get().notifications }
    private val refreshDay =
        RefreshDay(clock, settings, InMemoryEntryRepository(), InMemoryDayRepository(), player, emptySet(), setOf(listener))
    private val actions = NotificationSettingsActions(settings, UserGesture(clock, player, refreshDay))

    @Test
    fun `l'intensité s'enregistre avant de prévenir le planificateur, sans toucher au reste`() = runTest {
        assertIs<ActionResult.Applied>(actions.setIntensity(NotificationIntensity.INTENSE))

        val expected = initial.notifications.copy(intensity = NotificationIntensity.INTENSE)
        assertEquals(initial.copy(notifications = expected), settings.get())
        assertEquals(listOf(expected), seen)
    }

    @Test
    fun `un type se coupe puis se rétablit, indépendamment des autres`() = runTest {
        actions.setKindEnabled(NotificationKind.ANCHOR_READING, enabled = false)
        actions.setKindEnabled(NotificationKind.BEHIND_WATER, enabled = false)
        actions.setKindEnabled(NotificationKind.ANCHOR_READING, enabled = true)

        assertEquals(setOf(NotificationKind.BEHIND_WATER), settings.get().notifications.disabledKinds)
        assertIs<ActionResult.Unchanged>(actions.setKindEnabled(NotificationKind.ANCHOR_READING, enabled = true))
    }

    @Test
    fun `l'adieu ne se coupe pas`() = runTest {
        assertFalse(NotificationKind.FAREWELL in CONFIGURABLE_KINDS)
        assertFailsWith<IllegalArgumentException> { actions.setKindEnabled(NotificationKind.FAREWELL, enabled = false) }
    }

    @Test
    fun `un silence incohérent n'est pas enregistré`() = runTest {
        assertIs<ActionResult.Applied>(actions.setQuietStart(LocalTime.of(23, 15)))

        assertIs<ActionResult.Unchanged>(actions.setQuietStart(initial.wakeTime))
        assertIs<ActionResult.Unchanged>(actions.setQuietStart(LocalTime.NOON))

        assertEquals(LocalTime.of(23, 15), settings.get().notifications.quietStart)
    }
}
