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
import kotlin.test.assertFalse

class LiveWatchTextsTest {
    private fun summary(settings: Settings = READY, waterMl: Int = 1_250, steps: Int? = 6_200) =
        LiveWatchTexts.summary(day(settings = settings, waterMl = waterMl, steps = steps), settings).title

    private fun usage(minutes: Long, seconds: Long = 0) = LiveUsage(
        TrackedApp("com.instagram.android", "Instagram", limitMinutes = 15),
        Duration.ofMinutes(minutes).plusSeconds(seconds),
    )

    @Test
    fun `le résumé donne les objectifs, les verres et les pas`() {
        assertEquals("Aujourd'hui 3/7 · 💧 5/8 · 👟 6\u202F200", summary())
    }

    @Test
    fun `les verres suivent leur taille, et un verre entamé ne compte pas`() {
        assertContains(summary(READY.copy(glassSizeMl = 300), waterMl = 1_250), "💧 4/7")
    }

    @Test
    fun `une mesure absente ou un objectif désactivé n'apparaît pas`() {
        assertEquals("Aujourd'hui 3/7 · 💧 5/8", summary(steps = null))
        assertContains(summary(steps = 0), "👟 0")
        val dry = READY.copy(enabledGoals = GoalId.entries.toSet() - GoalId.WATER)
        assertEquals("Aujourd'hui 3/6 · 👟 6\u202F200", summary(dry))
    }

    @Test
    fun `une journée en pause ne compte rien`() {
        assertEquals("Journée en pause", summary(READY.copy(pause = PausePeriod(LocalDate.of(2026, 12, 1)))))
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
        assertEquals("L'objectif est perdu, mais la journée reste gagnable à 5/7.", limit().text)
        assertEquals("L'objectif est perdu, mais la journée reste validée.", limit(chapters = 1, waterMl = 2_000).text)

        val strict = READY.copy(validationThreshold = 7)
        val lost = LiveWatchTexts.alert(LimitAlert.LIMIT, usage(16), day(settings = strict, screenMinutes = 16))
        assertFalse("gagnable" in lost.text, lost.text)
    }

    @Test
    fun `les relances disent le temps de trop`() {
        assertEquals("Instagram : 5 min de trop", LiveWatchTexts.alert(LimitAlert.REMINDER_1, usage(20, 1), day()).title)
        assertContains(LiveWatchTexts.alert(LimitAlert.REMINDER_2, usage(25, 1), day()).text, "10 min de trop")
        assertEquals("Instagram : 15 min de trop", LiveWatchTexts.alert(LimitAlert.REMINDER_3, usage(30, 1), day()).title)
    }
}
