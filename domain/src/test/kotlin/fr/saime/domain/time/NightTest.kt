package fr.saime.domain.time

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NightTest {
    private val zone = FixedClock.PARIS
    private val tuesday = LocalDate.of(2026, 12, 22)

    private val bedtimes = mapOf(
        LocalTime.of(23, 10) to 670,
        LocalTime.of(0, 30) to 750,
        LocalTime.of(21, 45) to 585,
        LocalTime.MIDNIGHT to 720,
        LocalTime.NOON to 0,
        LocalTime.of(11, 59) to 1439,
    )

    private fun nightDate(start: String, end: String) = nightDateOf(instant(start), instant(end), zone)

    private fun instant(local: String): Instant = LocalDateTime.parse(local).atZone(zone).toInstant()

    @Test
    fun `une heure de coucher devient des minutes depuis midi la veille`() =
        bedtimes.forEach { (time, minutes) -> assertEquals(minutes, bedtimeToMinutes(time), "$time") }

    @Test
    fun `des minutes depuis midi la veille redeviennent une heure de coucher`() =
        bedtimes.forEach { (time, minutes) -> assertEquals(time, minutesToBedtime(minutes), "$minutes") }

    @Test
    fun `la nuit du lundi 23 h au mardi 7 h compte pour le mardi`() =
        assertEquals(tuesday, nightDate("2026-12-21T23:00", "2026-12-22T07:00"))

    @Test
    fun `un coucher après minuit compte pour le jour du réveil`() =
        assertEquals(tuesday, nightDate("2026-12-22T00:30", "2026-12-22T08:00"))

    @Test
    fun `une grasse matinée finie après midi reste une nuit`() =
        assertEquals(tuesday, nightDate("2026-12-22T04:00", "2026-12-22T12:30"))

    @Test
    fun `une sieste de l'après-midi n'est pas une nuit`() {
        assertNull(nightDate("2026-12-22T14:00", "2026-12-22T15:30"))
        assertNull(nightDate("2026-12-22T12:00", "2026-12-22T12:20"))
        assertNull(nightDate("2026-12-22T19:00", "2026-12-22T20:00"))
    }

    @Test
    fun `le passage à l'heure d'été ne décale pas la nuit`() = assertEquals(
        LocalDate.of(2026, 3, 29),
        nightDate("2026-03-28T23:00", "2026-03-29T07:00"),
    )

    @Test
    fun `une nuit de changement d'heure, le coucher est l'heure lue sur l'horloge`() {
        fun bedtime(utc: String) = bedtimeToMinutes(Instant.parse(utc).atZone(zone).toLocalTime())
        // Le 25 octobre 2026, 2 h 30 existe deux fois ; le 29 mars, 2 h 30 n'existe pas.
        assertEquals(bedtimeToMinutes(LocalTime.of(2, 30)), bedtime("2026-10-25T00:30:00Z"))
        assertEquals(bedtimeToMinutes(LocalTime.of(2, 30)), bedtime("2026-10-25T01:30:00Z"))
        assertEquals(bedtimeToMinutes(LocalTime.of(3, 30)), bedtime("2026-03-29T01:30:00Z"))
        assertEquals(bedtimeToMinutes(LocalTime.of(23, 10)), bedtime("2026-10-24T21:10:00Z"))
    }
}
