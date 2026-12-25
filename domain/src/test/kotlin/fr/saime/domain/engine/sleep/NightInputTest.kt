package fr.saime.domain.engine.sleep

import fr.saime.domain.model.Settings
import fr.saime.domain.time.FixedClock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals

class NightInputTest {
    private val zone = FixedClock.PARIS
    private val date = LocalDate.of(2026, 12, 25)
    private val noNight = NightDay(null, null, null, null, fromWatch = false)

    private fun at(local: String): Instant = LocalDateTime.parse(local).atZone(zone).toInstant()

    private fun check(bedtime: String, wake: String, date: LocalDate = this.date, now: Instant = at("2026-12-25T23:59")) =
        NightInput(LocalTime.parse(bedtime), LocalTime.parse(wake)).check(date, now, zone)

    @Test
    fun `la durée enjambe minuit`() {
        assertEquals(NightCheck.Valid(440), check("23:40", "07:00"))
        assertEquals(NightCheck.Valid(470), check("22:50", "06:40"))
    }

    @Test
    fun `un coucher après minuit compte depuis le jour du réveil`() {
        assertEquals(NightCheck.Valid(450), check("00:30", "08:00"))
        assertEquals(NightCheck.Valid(480), check("00:00", "08:00"))
    }

    @Test
    fun `un réveil avant le coucher, ou au même moment, est refusé`() {
        assertEquals(NightCheck.Invalid.WAKE_BEFORE_BEDTIME, check("08:00", "07:00"))
        assertEquals(NightCheck.Invalid.WAKE_BEFORE_BEDTIME, check("07:00", "07:00"))
    }

    @Test
    fun `une nuit de plus de 16 h est refusée`() {
        assertEquals(NightCheck.Valid(16 * 60), check("18:00", "10:00"))
        assertEquals(NightCheck.Invalid.TOO_LONG, check("18:00", "10:01"))
        assertEquals(NightCheck.Invalid.TOO_LONG, check("23:00", "22:00"))
    }

    @Test
    fun `un réveil à venir est refusé`() {
        val now = at("2026-12-25T06:30")
        assertEquals(NightCheck.Invalid.NOT_OVER, check("23:00", "07:00", now = now))
        assertEquals(NightCheck.Valid(450), check("23:00", "06:30", now = now))
        assertEquals(NightCheck.Valid(480), check("23:00", "07:00", date.minusDays(1), now))
    }

    @Test
    fun `le changement d'heure compte le temps vraiment dormi`() {
        val later = at("2027-01-01T00:00")
        assertEquals(NightCheck.Valid(420), check("23:00", "07:00", LocalDate.of(2026, 3, 29), later))
        assertEquals(NightCheck.Valid(540), check("23:00", "07:00", LocalDate.of(2026, 10, 25), later))
    }

    @Test
    fun `la saisie part du rythme réglé, sans réveil à venir`() {
        fun suggested(now: String, date: LocalDate = this.date) =
            NightInput.suggested(noNight, Settings(), date, at(now), zone)

        val habit = NightInput(LocalTime.of(23, 0), LocalTime.of(7, 30))
        assertEquals(habit, suggested("2026-12-25T10:00"))
        assertEquals(habit.copy(wake = LocalTime.of(6, 12)), suggested("2026-12-25T06:12:40"))
        assertEquals(habit, suggested("2026-12-25T06:12", date.minusDays(1)))
    }

    @Test
    fun `une correction part de la nuit connue`() {
        val night = NightDay(LocalTime.of(0, 30), LocalTime.of(8, 5), 440, NightOrigin.WATCH, fromWatch = true)
        assertEquals(
            NightInput(LocalTime.of(0, 30), LocalTime.of(8, 5)),
            NightInput.suggested(night, Settings(), date, at("2026-12-25T10:00"), zone),
        )
    }
}
