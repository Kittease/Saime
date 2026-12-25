package fr.saime.domain.engine.notif

import fr.saime.domain.engine.notif.QuietStartCheck.OUT_OF_RANGE
import fr.saime.domain.engine.notif.QuietStartCheck.SAME_AS_WAKE
import fr.saime.domain.engine.notif.QuietStartCheck.VALID
import fr.saime.domain.model.Settings
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals

class QuietHoursTest {
    private val wake = LocalTime.of(7, 30)

    private fun check(start: String, wakeTime: LocalTime = wake) = QuietHours.check(LocalTime.parse(start), wakeTime)

    @Test
    fun `le silence par défaut est accepté`() {
        val settings = Settings()
        assertEquals(VALID, QuietHours.check(settings.notifications.quietStart, settings.wakeTime))
    }

    @Test
    fun `un début égal à la fin est refusé, même dans la plage du soir`() {
        assertEquals(SAME_AS_WAKE, check("07:30"))
        assertEquals(SAME_AS_WAKE, check("02:00", wakeTime = LocalTime.of(2, 0)))
    }

    @Test
    fun `le début est accepté de 18 h à 3 h, bornes comprises`() {
        listOf("18:00", "22:30", "23:59", "00:00", "03:00").forEach { assertEquals(VALID, check(it), it) }
        listOf("17:59", "03:01", "07:29", "07:31", "12:00").forEach { assertEquals(OUT_OF_RANGE, check(it), it) }
    }
}
