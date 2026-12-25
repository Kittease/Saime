package fr.saime.domain.engine.screentime

import fr.saime.domain.engine.screentime.LimitAlert.LIMIT
import fr.saime.domain.engine.screentime.LimitAlert.REMINDER_1
import fr.saime.domain.engine.screentime.LimitAlert.REMINDER_2
import fr.saime.domain.engine.screentime.LimitAlert.REMINDER_3
import fr.saime.domain.engine.screentime.LimitAlert.TWO_THIRDS
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.NotificationSettings
import fr.saime.domain.model.PausePeriod
import fr.saime.domain.model.Settings
import fr.saime.domain.model.TrackedApp
import fr.saime.domain.time.FixedClock.Companion.PARIS
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LiveWatchEngineTest {
    private val insta = TrackedApp("com.instagram.android", "Instagram", limitMinutes = 15)
    private val settings = Settings(onboardingDone = true)
    private val today = LocalDate.of(2026, 12, 25)

    private fun usage(minutes: Long, seconds: Long = 0, app: TrackedApp = insta) =
        LiveUsage(app, Duration.ofMinutes(minutes).plusSeconds(seconds))

    @Test
    fun `une seule visite, seconde par seconde, donne cinq alertes et pas une de plus`() {
        val sent = mutableListOf<Pair<LimitAlert, Long>>()
        for (second in 0L..3 * 60 * 60) {
            LiveWatchEngine.alertDue(usage(0, second), sent.lastOrNull()?.first)?.let { sent += it to second }
        }
        val expected = listOf(
            TWO_THIRDS to 10 * 60L,
            // La quinzième minute est encore permise.
            LIMIT to 15 * 60L + 1,
            REMINDER_1 to 20 * 60L,
            REMINDER_2 to 25 * 60L,
            REMINDER_3 to 30 * 60L,
        )
        assertEquals(expected, sent)
    }

    @Test
    fun `une alerte déjà envoyée ne revient pas quand on rouvre l'application`() {
        assertNull(LiveWatchEngine.alertDue(usage(12), TWO_THIRDS))
        assertNull(LiveWatchEngine.alertDue(usage(17), LIMIT))
        assertEquals(REMINDER_1, LiveWatchEngine.alertDue(usage(20), LIMIT))
    }

    @Test
    fun `des paliers franchis d'un coup ne font qu'une alerte`() {
        assertEquals(LIMIT, LiveWatchEngine.alertDue(usage(16), last = null))
        assertEquals(REMINDER_2, LiveWatchEngine.alertDue(usage(26), last = TWO_THIRDS))
    }

    @Test
    fun `une limite de 2 min garde ses deux tiers, une limite nulle est perdue dès l'ouverture`() {
        val short = insta.copy(limitMinutes = 2)
        assertNull(LiveWatchEngine.alertDue(usage(1, 19, short), last = null))
        assertEquals(TWO_THIRDS, LiveWatchEngine.alertDue(usage(1, 20, short), last = null))
        assertEquals(LIMIT, LiveWatchEngine.alertDue(usage(0, 1, insta.copy(limitMinutes = 0)), last = null))
    }

    @Test
    fun `seule une application suivie est surveillée, et seulement si l'objectif compte ce jour-là`() {
        assertEquals(insta, LiveWatchEngine.watchedApp(insta.packageName, settings, today))
        assertNull(LiveWatchEngine.watchedApp("com.android.chrome", settings, today))
        assertNull(LiveWatchEngine.watchedApp(null, settings, today))

        val withoutGoal = settings.copy(enabledGoals = GoalId.entries.toSet() - GoalId.SCREEN_TIME)
        assertNull(LiveWatchEngine.watchedApp(insta.packageName, withoutGoal, today))
        val paused = settings.copy(pause = PausePeriod(from = today))
        assertNull(LiveWatchEngine.watchedApp(insta.packageName, paused, today))
        assertEquals(insta, LiveWatchEngine.watchedApp(insta.packageName, paused, today.minusDays(1)))
    }

    @Test
    fun `la veille attend la fin de l'accueil et suit son réglage`() {
        assertTrue(LiveWatchEngine.isOn(settings))
        assertFalse(LiveWatchEngine.isOn(settings.copy(onboardingDone = false)))
        assertFalse(LiveWatchEngine.isOn(settings.copy(notifications = NotificationSettings(liveWatch = false))))
    }

    @Test
    fun `le premier déverrouillage est le premier après l'heure de lever, une fois par jour`() {
        val wake = LocalTime.of(7, 30)
        fun first(now: String, last: String? = null) =
            LiveWatchEngine.isFirstUnlock(at(now), last?.let(::at), wake, PARIS)

        assertFalse(first("2026-12-25T07:29"))
        assertTrue(first("2026-12-25T07:30"))
        assertTrue(first("2026-12-25T07:42", last = "2026-12-24T07:35"))
        assertFalse(first("2026-12-25T09:00", last = "2026-12-25T07:42"))
        // Après minuit, on est encore dans la soirée de la veille.
        assertFalse(first("2026-12-26T00:30", last = "2026-12-25T07:42"))
        // L'horloge a été reculée depuis.
        assertTrue(first("2026-12-25T08:00", last = "2026-12-27T07:42"))
    }

    private fun at(time: String): Instant = LocalDateTime.parse(time).atZone(PARIS).toInstant()
}
