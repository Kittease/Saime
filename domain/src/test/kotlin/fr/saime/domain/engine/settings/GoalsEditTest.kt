package fr.saime.domain.engine.settings

import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalTargets
import fr.saime.domain.model.PausePeriod
import fr.saime.domain.model.Settings
import java.time.LocalDate
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GoalsEditTest {
    private val today = LocalDate.of(2026, 12, 25)
    private val defaults = Settings()

    private fun Settings.after(vararg edits: GoalsEdit) = edits.fold(this) { it, edit -> edit.applyTo(it, today) }
    private fun Settings.stepped(setting: NumberSetting, up: Boolean, times: Int = 1) =
        after(*Array(times) { GoalsEdit.Step(setting, up) })

    /** Toutes les valeurs que les appuis peuvent donner, de la plus petite à la plus grande. */
    private fun reachable(setting: NumberSetting, from: Settings = defaults): List<Int> {
        val lowest = generateSequence(from) { s -> s.stepped(setting, up = false).takeIf { it != s } }.last()
        return generateSequence(lowest) { s -> s.stepped(setting, up = true).takeIf { it != s } }
            .map(setting::valueIn).toList()
    }

    // --- Cibles

    @Test
    fun `chaque réglage reste entre des bornes raisonnables`() {
        val bounds = NumberSetting.entries.associateWith { reachable(it).let { all -> all.first() to all.last() } }
        assertEquals(
            mapOf(
                NumberSetting.STEPS to (1_000 to 50_000),
                NumberSetting.CHAPTERS to (1 to 20),
                NumberSetting.SLEEP_MINUTES to (240 to 720),
                NumberSetting.BEDTIME_TOLERANCE to (0 to 60),
                NumberSetting.WATER_ML to (500 to 5_000),
                NumberSetting.GLASS_ML to (100 to 1_000),
                NumberSetting.THRESHOLD to (1 to 7),
            ),
            bounds,
        )
    }

    @Test
    fun `les valeurs par défaut sont atteignables`() {
        NumberSetting.entries.forEach { assertTrue(it.valueIn(defaults) in reachable(it), it.name) }
        TimeSetting.entries.forEach { assertTrue(it.accepts(it.valueIn(defaults)), it.name) }
    }

    @Test
    fun `quatre appuis passent la cible de 10 000 à 8 000 pas`() {
        assertEquals(
            defaults.copy(targets = GoalTargets(steps = 8_000)),
            defaults.stepped(NumberSetting.STEPS, up = false, times = 4),
        )
    }

    @Test
    fun `la taille du verre passe par 33 cL entre 30 et 35`() {
        val sizes = reachable(NumberSetting.GLASS_ML)
        assertEquals(listOf(300, 330, 350), sizes.slice(sizes.indexOf(330) - 1..sizes.indexOf(330) + 1))
        assertEquals(330, defaults.stepped(NumberSetting.GLASS_ML, up = true, times = 2).glassSizeMl)
    }

    @Test
    fun `une valeur hors des crans rejoint le cran voisin`() {
        val odd = defaults.copy(targets = GoalTargets(steps = 8_200), glassSizeMl = 2_000)
        assertEquals(8_500, odd.stepped(NumberSetting.STEPS, up = true).targets.steps)
        assertEquals(8_000, odd.stepped(NumberSetting.STEPS, up = false).targets.steps)
        assertNull(NumberSetting.GLASS_ML.above(odd))
        assertEquals(1_000, odd.stepped(NumberSetting.GLASS_ML, up = false).glassSizeMl)
    }

    // --- Activation et seuil

    @Test
    fun `le seuil ne dépasse pas le nombre d'objectifs actifs`() {
        val six = defaults.after(GoalsEdit.SetEnabled(GoalId.READING, enabled = false))
        assertEquals((1..6).toList(), reachable(NumberSetting.THRESHOLD, from = six))
    }

    @Test
    fun `le seuil choisi revient avec l'objectif réactivé`() {
        val seven = defaults.stepped(NumberSetting.THRESHOLD, up = true, times = 2)
        val six = seven.after(GoalsEdit.SetEnabled(GoalId.READING, enabled = false))
        assertEquals(6, NumberSetting.THRESHOLD.valueIn(six))
        assertEquals(5, six.stepped(NumberSetting.THRESHOLD, up = false).validationThreshold)
        assertEquals(seven, six.after(GoalsEdit.SetEnabled(GoalId.READING, enabled = true)))
    }

    @Test
    fun `sans application suivie, le temps d'écran ne compte pas dans le seuil`() {
        val settings = defaults.copy(trackedApps = emptyList(), validationThreshold = 7)
        assertEquals(6, NumberSetting.THRESHOLD.valueIn(settings))
        assertNull(NumberSetting.THRESHOLD.above(settings))
    }

    @Test
    fun `le dernier objectif actif ne se désactive pas`() {
        val two = defaults.copy(enabledGoals = setOf(GoalId.WATER, GoalId.READING))
        val one = two.after(GoalsEdit.SetEnabled(GoalId.READING, enabled = false))
        assertEquals(setOf(GoalId.WATER), one.enabledGoals)
        assertFalse(one.canDisable(GoalId.WATER))
        assertEquals(one, one.after(GoalsEdit.SetEnabled(GoalId.WATER, enabled = false)))

        // Un temps d'écran sans application ne suffit pas à remplir une journée.
        val hollow = one.copy(enabledGoals = one.enabledGoals + GoalId.SCREEN_TIME, trackedApps = emptyList())
        assertFalse(hollow.canDisable(GoalId.WATER))
        assertTrue(hollow.canDisable(GoalId.SCREEN_TIME))
    }

    // --- Rythme

    @Test
    fun `un coucher à midi est refusé, un coucher après minuit accepté`() {
        fun bedtime(hour: Int, minute: Int = 0) =
            defaults.after(GoalsEdit.SetTime(TimeSetting.BEDTIME, LocalTime.of(hour, minute))).targets.bedtime
        assertEquals(LocalTime.of(23, 0), bedtime(12))
        assertEquals(LocalTime.of(23, 0), bedtime(19, 59))
        assertEquals(LocalTime.of(23, 0), bedtime(3, 1))
        assertEquals(LocalTime.of(20, 0), bedtime(20))
        assertEquals(LocalTime.of(0, 30), bedtime(0, 30))
        assertEquals(LocalTime.of(3, 0), bedtime(3))
    }

    @Test
    fun `l'heure de lever va de 4 h à midi`() {
        fun wake(hour: Int, minute: Int = 0) =
            defaults.after(GoalsEdit.SetTime(TimeSetting.WAKE, LocalTime.of(hour, minute))).wakeTime
        assertEquals(LocalTime.of(7, 30), wake(3, 59))
        assertEquals(LocalTime.of(7, 30), wake(12, 1))
        assertEquals(LocalTime.of(4, 0), wake(4))
        assertEquals(LocalTime.NOON, wake(12))
    }

    @Test
    fun `le prénom est gardé sans ses espaces superflus`() {
        assertEquals("Camille", defaults.after(GoalsEdit.SetFirstName(" Camille ")).firstName)
    }

    // --- Pause

    @Test
    fun `la pause commence aujourd'hui, avec ou sans date de fin`() {
        assertEquals(PausePeriod(today), defaults.after(GoalsEdit.Pause()).pause)
        assertEquals(PausePeriod(today, today), defaults.after(GoalsEdit.Pause(until = today)).pause)
        assertNull(defaults.after(GoalsEdit.Pause(until = today.minusDays(1))).pause)
    }

    @Test
    fun `changer la fin d'une pause en cours garde son début`() {
        val since = today.minusDays(3)
        val paused = defaults.copy(pause = PausePeriod(since, today.plusDays(2)))
        assertEquals(PausePeriod(since, today), paused.after(GoalsEdit.Pause(until = today)).pause)
        assertEquals(PausePeriod(since), paused.after(GoalsEdit.Pause()).pause)
        assertEquals(paused, paused.after(GoalsEdit.Pause(until = today.minusDays(1))))
    }

    @Test
    fun `une pause déjà finie ne se prolonge pas, une nouvelle commence`() {
        val over = defaults.copy(pause = PausePeriod(today.minusDays(9), today.minusDays(5)))
        assertNull(over.pauseOn(today))
        assertEquals(PausePeriod(today), over.after(GoalsEdit.Pause()).pause)
        assertEquals(over, over.after(GoalsEdit.Resume))
    }

    @Test
    fun `reprendre garde en pause les journées passées`() {
        assertNull(defaults.after(GoalsEdit.Pause(), GoalsEdit.Resume).pause)
        val since = today.minusDays(3)
        val resumed = defaults.copy(pause = PausePeriod(since)).after(GoalsEdit.Resume)
        assertEquals(PausePeriod(since, today.minusDays(1)), resumed.pause)
        assertNull(resumed.pauseOn(today))
    }
}
