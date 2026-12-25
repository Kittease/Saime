package fr.saime.domain.model

import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** `Settings()` porte les valeurs par défaut de `docs/conception.md`. */
class SettingsDefaultsTest {
    private val settings = Settings()

    @Test
    fun `les sept objectifs sont actifs`() = assertEquals(
        setOf(
            GoalId.STEPS,
            GoalId.SCREEN_TIME,
            GoalId.READING,
            GoalId.SPORT,
            GoalId.SLEEP_DURATION,
            GoalId.BEDTIME,
            GoalId.WATER,
        ),
        settings.enabledGoals,
    )

    @Test
    fun `cible de 10 000 pas`() = assertEquals(10_000, settings.targets.steps)

    @Test
    fun `cible d'un chapitre`() = assertEquals(1, settings.targets.readingChapters)

    @Test
    fun `cible de 7 h 30 de sommeil`() = assertEquals(7 * 60 + 30, settings.targets.sleepMinutes)

    @Test
    fun `coucher visé à 23 h`() = assertEquals(LocalTime.of(23, 0), settings.targets.bedtime)

    @Test
    fun `tolérance de coucher de 15 min`() = assertEquals(15, settings.bedtimeToleranceMinutes)

    @Test
    fun `cible de 2 L d'eau`() = assertEquals(2_000, settings.targets.waterMl)

    @Test
    fun `verre de 25 cL`() = assertEquals(250, settings.glassSizeMl)

    @Test
    fun `journée validée à partir de 5 objectifs`() = assertEquals(5, settings.validationThreshold)

    @Test
    fun `cycle cardio, renfo, repos`() = assertEquals(
        listOf(SportStepType.CARDIO, SportStepType.STRENGTH, SportStepType.REST),
        settings.sportCycle.steps,
    )

    @Test
    fun `Instagram seule application suivie, 15 min`() = assertEquals(
        listOf(TrackedApp("com.instagram.android", "Instagram", 15)),
        settings.trackedApps,
    )

    @Test
    fun `lever à 7 h 30`() = assertEquals(LocalTime.of(7, 30), settings.wakeTime)

    @Test
    fun `intensité Standard, 4 notifications par jour`() {
        assertEquals(NotificationIntensity.STANDARD, settings.notifications.intensity)
        assertEquals(4, settings.notifications.intensity.dailyBudget)
    }

    @Test
    fun `silence à partir de 22 h 30`() =
        assertEquals(LocalTime.of(22, 30), settings.notifications.quietStart)

    @Test
    fun `tous les rappels sont actifs`() = assertTrue(settings.notifications.disabledKinds.isEmpty())

    @Test
    fun `veille en direct active`() = assertTrue(settings.notifications.liveWatch)

    @Test
    fun `mode pause inactif`() = assertNull(settings.pause)

    @Test
    fun `rien n'est renseigné avant l'accueil`() {
        assertEquals("", settings.firstName)
        assertEquals("", settings.currentBook)
        assertNull(settings.streakCommitmentDays)
        assertFalse(settings.onboardingDone)
        assertNull(settings.startDate)
    }

    @Test
    fun `minuteur de 25, 5 et 15 min, pause longue tous les 4 focus`() {
        assertEquals(25, settings.focus.focusMinutes)
        assertEquals(5, settings.focus.shortBreakMinutes)
        assertEquals(15, settings.focus.longBreakMinutes)
        assertEquals(4, settings.focus.focusesPerCycle)
    }

    @Test
    fun `la pause s'enchaîne seule, pas le focus, avec son, vibration et écran allumé`() {
        assertTrue(settings.focus.autoStartBreak)
        assertFalse(settings.focus.autoStartFocus)
        assertTrue(settings.focus.endSound)
        assertTrue(settings.focus.endVibration)
        assertTrue(settings.focus.keepScreenOn)
    }
}
