package fr.saime.domain.engine.screentime

import fr.saime.domain.engine.screentime.UsageEventType.PAUSED
import fr.saime.domain.engine.screentime.UsageEventType.RESUMED
import fr.saime.domain.engine.screentime.UsageEventType.SCREEN_LEFT
import fr.saime.domain.engine.screentime.UsageEventType.STOPPED
import fr.saime.domain.time.FixedClock.Companion.PARIS
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private const val INSTA = "com.instagram.android"
private const val CHROME = "com.android.chrome"

class ScreenTimeEngineTest {
    private val today = LocalDate.of(2026, 12, 25)
    private val yesterday = today.minusDays(1)

    /** `at("10:00")` est aujourd'hui, `at("23:50", yesterday)` hier. */
    private fun at(time: String, day: LocalDate = today): Instant =
        LocalDateTime.parse("${day}T$time").atZone(PARIS).toInstant()

    private fun event(
        type: UsageEventType,
        time: String,
        day: LocalDate = today,
        app: String = INSTA,
        activity: String = "Main",
    ) = UsageEvent(at(time, day), type, app, activity)

    private fun screenLeft(time: String, day: LocalDate = today) = UsageEvent(at(time, day), SCREEN_LEFT)

    /** Prouve que le journal remonte avant hier. */
    private val oldEvent = screenLeft("12:00", yesterday.minusDays(1))

    private fun minutes(
        vararg events: UsageEvent,
        now: String = "18:00",
        day: LocalDate = today,
        app: String = INSTA,
    ): Double? = ScreenTimeEngine
        .dailyMinutes(events.toList(), setOf(INSTA, CHROME), listOf(yesterday, today), at(now), PARIS)[day]
        ?.getValue(app)

    @Test
    fun `les sessions simples s'additionnent, application par application`() {
        val events = arrayOf(
            event(RESUMED, "10:00"),
            event(PAUSED, "10:05"),
            event(STOPPED, "10:05:01"),
            event(RESUMED, "11:00", app = CHROME),
            event(PAUSED, "11:20", app = CHROME),
            event(RESUMED, "12:00"),
            event(PAUSED, "12:02:30"),
        )
        assertEquals(7.5, minutes(*events))
        assertEquals(20.0, minutes(*events, app = CHROME))
    }

    @Test
    fun `une session en cours compte jusqu'à maintenant`() {
        assertEquals(12.0, minutes(event(RESUMED, "10:00"), now = "10:12"))
    }

    @Test
    fun `une session à cheval sur minuit est coupée à minuit`() {
        val events = arrayOf(oldEvent, event(RESUMED, "23:50", yesterday), event(PAUSED, "00:07"))
        assertEquals(10.0, minutes(*events, day = yesterday))
        assertEquals(7.0, minutes(*events))
    }

    @Test
    fun `une session en cours depuis hier compte des deux côtés de minuit`() {
        val events = arrayOf(oldEvent, event(RESUMED, "23:50", yesterday))
        assertEquals(10.0, minutes(*events, now = "00:03", day = yesterday))
        assertEquals(3.0, minutes(*events, now = "00:03"))
    }

    @Test
    fun `des événements dans le désordre sont remis dans l'ordre`() {
        assertEquals(
            8.0,
            minutes(
                event(PAUSED, "12:03"),
                event(PAUSED, "10:05"),
                event(RESUMED, "12:00"),
                event(RESUMED, "10:00"),
            ),
        )
    }

    @Test
    fun `une reprise sans pause ne compte pas deux fois`() {
        assertEquals(10.0, minutes(event(RESUMED, "10:00"), event(RESUMED, "10:04"), event(PAUSED, "10:10")))
    }

    @Test
    fun `une pause sans reprise est ignorée`() {
        assertEquals(0.0, minutes(event(PAUSED, "10:00"), event(STOPPED, "10:01")))
    }

    @Test
    fun `une application jamais ouverte vaut 0`() {
        assertEquals(0.0, minutes())
        assertEquals(0.0, minutes(oldEvent, event(RESUMED, "10:00", app = CHROME), day = yesterday))
    }

    @Test
    fun `passer d'une activité à l'autre dans la même application ne coupe ni ne double la session`() {
        assertEquals(
            10.0,
            minutes(
                event(RESUMED, "10:00", activity = "Main"),
                event(PAUSED, "10:04", activity = "Main"),
                event(RESUMED, "10:04", activity = "Modal"),
                event(STOPPED, "10:04:01", activity = "Main"),
                event(RESUMED, "10:07", activity = "Main"),
                event(PAUSED, "10:07:01", activity = "Modal"),
                event(PAUSED, "10:10", activity = "Main"),
            ),
        )
    }

    @Test
    fun `l'arrêt tardif d'un premier exemplaire ne ferme pas le second de la même classe`() {
        assertEquals(
            10.0,
            minutes(
                event(RESUMED, "10:00", activity = "Modal"),
                event(PAUSED, "10:04", activity = "Modal"),
                event(RESUMED, "10:04", activity = "Modal"),
                event(STOPPED, "10:04:01", activity = "Modal"),
                event(PAUSED, "10:10", activity = "Modal"),
            ),
        )
    }

    @Test
    fun `une application tuée à l'écran, donc arrêtée sans pause, ferme la session`() {
        assertEquals(5.0, minutes(event(RESUMED, "10:00"), event(STOPPED, "10:05")))
        assertEquals(
            9.0,
            minutes(
                event(RESUMED, "10:00"),
                event(PAUSED, "10:04"),
                event(RESUMED, "10:04"),
                event(STOPPED, "10:09"),
            ),
        )
    }

    @Test
    fun `l'écran éteint ou verrouillé ferme la session, même sans pause`() {
        assertEquals(5.0, minutes(event(RESUMED, "10:00"), screenLeft("10:05"), event(PAUSED, "10:06")))
    }

    @Test
    fun `au réveil du téléphone, la session reprend à la réapparition de l'activité`() {
        assertEquals(
            8.0,
            minutes(event(RESUMED, "10:00"), screenLeft("10:05"), event(RESUMED, "11:00"), event(PAUSED, "11:03")),
        )
    }

    @Test
    fun `en écran partagé, les deux applications comptent`() {
        val events = arrayOf(
            event(RESUMED, "10:00"),
            event(RESUMED, "10:02", app = CHROME),
            event(PAUSED, "10:10"),
            event(PAUSED, "10:12", app = CHROME),
        )
        assertEquals(10.0, minutes(*events))
        assertEquals(10.0, minutes(*events, app = CHROME))
    }

    @Test
    fun `un jour passé dont le journal ne remonte pas au début est absent, jamais à 0`() {
        assertNull(minutes(day = yesterday))
        assertNull(minutes(event(RESUMED, "09:00", yesterday), event(PAUSED, "09:10", yesterday), day = yesterday))
        assertEquals(0.0, minutes(oldEvent, day = yesterday))
    }

    @Test
    fun `le jour du passage à l'heure d'été dure 23 heures`() {
        val springDay = LocalDate.of(2027, 3, 28)
        val result = ScreenTimeEngine.dailyMinutes(
            events = listOf(event(RESUMED, "00:00", springDay.minusDays(1)), event(PAUSED, "00:00", springDay.plusDays(1))),
            packages = setOf(INSTA),
            days = listOf(springDay),
            now = at("12:00", springDay.plusDays(1)),
            zone = PARIS,
        )
        assertEquals(23 * 60.0, result.getValue(springDay).getValue(INSTA))
    }
}

class ForegroundStateTest {
    private val start = Instant.parse("2026-12-25T10:00:00Z")

    private fun stateAfter(vararg events: Pair<UsageEventType, String>): ForegroundState =
        events.foldIndexed(ForegroundState()) { i, state, (type, app) ->
            state.after(UsageEvent(start.plusSeconds(60L * i), type, app, "Main"))
        }

    @Test
    fun `l'application au premier plan est la dernière apparue`() {
        assertNull(ForegroundState().current)
        assertEquals(INSTA, stateAfter(RESUMED to CHROME, PAUSED to CHROME, RESUMED to INSTA).current)
        // Transition : la nouvelle est annoncée avant la pause de l'ancienne.
        assertEquals(INSTA, stateAfter(RESUMED to CHROME, RESUMED to INSTA).current)
    }

    @Test
    fun `aucune application quand elle est quittée ou que l'écran s'éteint`() {
        assertNull(stateAfter(RESUMED to INSTA, PAUSED to INSTA).current)
        assertNull(stateAfter(RESUMED to INSTA, SCREEN_LEFT to "").current)
    }
}
