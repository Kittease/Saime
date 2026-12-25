package fr.saime.domain.engine.sleep

import fr.saime.domain.time.FixedClock.Companion.PARIS
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals

class SleepEngineTest {
    private val christmas = LocalDate.of(2026, 12, 25)

    private fun at(local: String): Instant = LocalDateTime.parse(local).atZone(PARIS).toInstant()

    private fun span(start: String, end: String) = TimeSpan(at(start), at(end))

    private fun session(start: String, end: String, vararg awake: TimeSpan) =
        SleepSession(span(start, end), awake.toList())

    private fun night(start: String, end: String, asleepMinutes: Long) =
        Night(at(start), at(end), Duration.ofMinutes(asleepMinutes))

    private fun nights(vararg sessions: SleepSession) = SleepEngine.nights(sessions.toList(), PARIS)

    @Test
    fun `la nuit du 24 au 25 compte pour le 25`() = assertEquals(
        mapOf(christmas to night("2026-12-24T22:50", "2026-12-25T06:40", 470)),
        nights(session("2026-12-24T22:50", "2026-12-25T06:40")),
    )

    @Test
    fun `les phases d'éveil sont retirées de la durée, pas de la nuit`() = assertEquals(
        mapOf(christmas to night("2026-12-24T23:00", "2026-12-25T07:00", 440)),
        nights(
            session(
                "2026-12-24T23:00",
                "2026-12-25T07:00",
                span("2026-12-24T23:00", "2026-12-24T23:10"),
                span("2026-12-25T03:00", "2026-12-25T03:30"),
            ),
        ),
    )

    @Test
    fun `deux sessions rapprochées font une seule nuit, sans compter l'intervalle`() = assertEquals(
        mapOf(christmas to night("2026-12-24T23:00", "2026-12-25T07:00", 460)),
        // Dans le désordre : Health Connect ne promet rien quand la montre envoie en retard.
        nights(
            session("2026-12-25T03:20", "2026-12-25T07:00"),
            session("2026-12-24T23:00", "2026-12-25T03:00"),
        ),
    )

    @Test
    fun `une nuit coupée avant minuit garde son premier coucher`() = assertEquals(
        mapOf(christmas to night("2026-12-24T22:00", "2026-12-25T06:00", 450)),
        nights(
            session("2026-12-24T22:00", "2026-12-24T23:30"),
            session("2026-12-25T00:00", "2026-12-25T06:00"),
        ),
    )

    @Test
    fun `une heure d'éveil ne coupe pas la nuit, une minute de plus si`() {
        val first = session("2026-12-24T23:00", "2026-12-25T01:00")

        assertEquals(
            night("2026-12-24T23:00", "2026-12-25T07:00", 420),
            nights(first, session("2026-12-25T02:00", "2026-12-25T07:00"))[christmas],
        )
        assertEquals(
            night("2026-12-25T02:01", "2026-12-25T07:00", 299),
            nights(first, session("2026-12-25T02:01", "2026-12-25T07:00"))[christmas],
        )
    }

    @Test
    fun `la nuit principale est celle où l'on a le plus dormi, pas la plus longue`() = assertEquals(
        night("2026-12-24T21:00", "2026-12-25T01:00", 240),
        nights(
            session("2026-12-24T21:00", "2026-12-25T01:00"),
            session("2026-12-25T03:00", "2026-12-25T08:00", span("2026-12-25T04:00", "2026-12-25T06:00")),
        )[christmas],
    )

    @Test
    fun `des sessions qui se recouvrent ne comptent qu'une fois`() = assertEquals(
        night("2026-12-24T23:00", "2026-12-25T07:00", 460),
        nights(
            session("2026-12-24T23:00", "2026-12-25T07:00", span("2026-12-25T03:00", "2026-12-25T03:20")),
            session("2026-12-24T23:00", "2026-12-25T05:00", span("2026-12-25T03:00", "2026-12-25T03:20")),
        )[christmas],
    )

    @Test
    fun `une sieste de l'après-midi ou du soir est ignorée`() {
        val night = session("2026-12-24T23:00", "2026-12-25T07:00")
        val nap = session("2026-12-25T14:00", "2026-12-25T15:30")
        val evening = session("2026-12-25T19:00", "2026-12-25T20:00")

        assertEquals(emptyMap(), nights(nap, evening))
        assertEquals(nights(night), nights(night, nap, evening))
    }

    @Test
    fun `une sieste du matin n'est pas une nuit, une nuit blanche rattrapée si`() {
        assertEquals(emptyMap(), nights(session("2026-12-25T10:00", "2026-12-25T11:30")))
        assertEquals(
            night("2026-12-25T07:00", "2026-12-25T13:00", 360),
            nights(session("2026-12-25T07:00", "2026-12-25T13:00"))[christmas],
        )
    }

    @Test
    fun `une nuit très courte reste une nuit`() = assertEquals(
        night("2026-12-25T05:30", "2026-12-25T07:00", 90),
        nights(session("2026-12-25T05:30", "2026-12-25T07:00"))[christmas],
    )

    @Test
    fun `chaque jour a sa nuit`() = assertEquals(
        mapOf(
            christmas.minusDays(1) to night("2026-12-23T23:30", "2026-12-24T07:00", 450),
            christmas to night("2026-12-25T00:30", "2026-12-25T08:00", 450),
        ),
        nights(
            session("2026-12-23T23:30", "2026-12-24T07:00"),
            session("2026-12-25T00:30", "2026-12-25T08:00"),
        ),
    )

    @Test
    fun `le passage à l'heure d'été retire une heure de sommeil`() = assertEquals(
        night("2026-03-28T23:00", "2026-03-29T07:00", 420),
        nights(session("2026-03-28T23:00", "2026-03-29T07:00"))[LocalDate.of(2026, 3, 29)],
    )

    @Test
    fun `aucune session, aucune nuit`() = assertEquals(emptyMap(), nights())
}
