package fr.saime.domain.engine.screentime

import fr.saime.domain.engine.notif.READY
import fr.saime.domain.engine.notif.day
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.PausePeriod
import fr.saime.domain.model.Settings
import fr.saime.domain.model.TrackedApp
import java.time.Duration
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LiveWatchTextsTest {
    /** Les espaces insécables du volume sont lus comme des espaces ordinaires. */
    private fun summary(settings: Settings = READY, waterMl: Int = 1_250, steps: Int? = 6_200) =
        LiveWatchTexts.summary(day(settings = settings, waterMl = waterMl, steps = steps))
            .let { it.copy(text = it.text.replace('\u00A0', ' ')) }

    private fun usage(minutes: Long, seconds: Long = 0) = LiveUsage(
        TrackedApp("com.instagram.android", "Instagram", limitMinutes = 15),
        Duration.ofMinutes(minutes).plusSeconds(seconds),
    )

    @Test
    fun `le résumé donne les objectifs en titre, l'eau et les pas dessous`() {
        assertEquals(LiveText("Aujourd'hui 3/7", "💧 1,25 L / 2 L · 👟 6\u202F200"), summary())
    }

    @Test
    fun `l'eau s'écrit en volume, sous un litre comme au-dessus`() {
        assertEquals("💧 0 / 2 L", summary(waterMl = 0, steps = null).text)
        assertEquals("💧 75 cL / 2 L", summary(waterMl = 750, steps = null).text)
        assertEquals("💧 1 L / 2 L", summary(waterMl = 1_000, steps = null).text)
        assertEquals("💧 1,5 L / 2 L", summary(waterMl = 1_500, steps = null).text)
    }

    @Test
    fun `cible d'eau atteinte ou dépassée, le volume bu reste affiché`() {
        assertEquals(LiveText("Aujourd'hui 4/7", "💧 2 L / 2 L"), summary(waterMl = 2_000, steps = null))
        assertEquals("💧 2,25 L / 2 L", summary(waterMl = 2_250, steps = null).text)
    }

    @Test
    fun `la taille du verre ne change que le volume bu`() {
        assertEquals("💧 99 cL / 2 L", summary(READY.copy(glassSizeMl = 330), waterMl = 3 * 330, steps = null).text)
        assertEquals("💧 1,32 L / 2 L", summary(READY.copy(glassSizeMl = 330), waterMl = 4 * 330, steps = null).text)
    }

    @Test
    fun `une mesure absente ou un objectif désactivé n'apparaît pas`() {
        assertEquals("💧 1,25 L / 2 L", summary(steps = null).text)
        assertContains(summary(steps = 0).text, "👟 0")
        val dry = READY.copy(enabledGoals = GoalId.entries.toSet() - GoalId.WATER)
        assertEquals(LiveText("Aujourd'hui 3/6", "👟 6\u202F200"), summary(dry))
        assertEquals(LiveText("Aujourd'hui 3/6"), summary(dry, steps = null))
    }

    @Test
    fun `le titre et le texte tiennent en 36 caractères dans le pire cas`() {
        val thirsty = READY.copy(targets = READY.targets.copy(waterMl = 2_250))
        val longest = summary(thirsty, waterMl = 1_250, steps = 12_000)
        assertEquals("💧 1,25 L / 2,25 L · 👟 12\u202F000", longest.text)
        assertTrue(longest.title.length <= 36 && longest.text.length <= 36)
    }

    @Test
    fun `une journée en pause ne compte rien`() {
        assertEquals(LiveText("Journée en pause"), summary(READY.copy(pause = PausePeriod(LocalDate.of(2026, 12, 1)))))
    }

    @Test
    fun `le compte à rebours et le temps passé font toujours la limite`() {
        assertEquals(LiveText("Instagram : 6 min restantes", "9 min sur 15 aujourd'hui"), LiveWatchTexts.countdown(usage(9)))
        assertEquals(LiveText("Instagram : 6 min restantes", "9 min sur 15 aujourd'hui"), LiveWatchTexts.countdown(usage(9, 59)))
        assertEquals("Instagram : 1 min restante", LiveWatchTexts.countdown(usage(14, 30)).title)
        assertEquals("Instagram : 1 min restante", LiveWatchTexts.countdown(usage(15)).title)
        assertEquals("Instagram : limite atteinte", LiveWatchTexts.countdown(usage(15, 1)).title)
        assertEquals("Instagram : limite dépassée de 3 min", LiveWatchTexts.countdown(usage(18, 20)).title)
    }

    @Test
    fun `l'alerte des deux tiers dit ce qu'il reste`() {
        val alert = LiveWatchTexts.alert(LimitAlert.TWO_THIRDS, usage(10, 1), day())
        assertEquals("Instagram : plus que 5 min", alert.title)
        assertContains(alert.text, "15 min")
    }

    @Test
    fun `à la limite, l'alerte ne promet que ce qui est encore possible`() {
        fun limit(chapters: Int = 0, waterMl: Int = 0, sessions: Int = 0, sleep: Int = 480, bedtime: Int = 650) =
            LiveWatchTexts.alert(
                LimitAlert.LIMIT,
                usage(15, 2),
                day(
                    screenMinutes = 16, chapters = chapters, waterMl = waterMl, sessions = sessions, steps = 11_000,
                    sleepMinutes = sleep, bedtimeMinutes = bedtime,
                ),
            )
        assertEquals("Instagram : limite atteinte", limit().title)
        assertEquals("Objectif raté. Tu peux encore valider la journée à 5/7.", limit().text)
        assertEquals("Objectif raté, mais la journée reste validée.", limit(chapters = 1, waterMl = 2_000).text)

        val strict = READY.copy(validationThreshold = 7)
        val lost = LiveWatchTexts.alert(LimitAlert.LIMIT, usage(16), day(settings = strict, screenMinutes = 16))
        assertEquals("Objectif raté pour aujourd'hui. Le compteur repart à zéro demain.", lost.text)
    }

    @Test
    fun `les relances disent le temps de trop`() {
        assertEquals("Instagram : 5 min de trop", LiveWatchTexts.alert(LimitAlert.REMINDER_1, usage(20, 1), day()).title)
        assertContains(LiveWatchTexts.alert(LimitAlert.REMINDER_2, usage(25, 1), day()).text, "10 min de trop")
        assertEquals("Instagram : 15 min de trop", LiveWatchTexts.alert(LimitAlert.REMINDER_3, usage(30, 1), day()).title)
    }
}
