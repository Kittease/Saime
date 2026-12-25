package fr.saime.domain.backup

import fr.saime.domain.model.DayOutcome
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BackupPreviewTest {
    private val today = SampleBackup.TODAY
    private val paris = ZoneId.of("Europe/Paris")

    private fun preview(data: AppData, on: LocalDate = today) =
        BackupPreview.of(SampleBackup.backup.copy(data = data), on, paris)

    @Test
    fun `l'aperçu donne la période, la série, le niveau et le contenu`() {
        val preview = preview(SampleBackup.data)

        assertEquals(today, preview.exportedOn)
        assertEquals(today.minusDays(2)..today, preview.period)
        assertEquals(3, preview.dayCount)
        assertEquals(4, preview.entryCount)
        assertEquals(2, preview.streak)
        // 130 XP de journées et 45 de bonus : le niveau 2 commence à 100.
        assertEquals(2, preview.level)
        assertFalse(preview.isOutdated)
    }

    @Test
    fun `la journée en cours compte si elle est validée, et ne casse rien sinon`() {
        val days = SampleBackup.data.days
        val validated = days.last().copy(metCount = 2)
        assertEquals(3, preview(SampleBackup.data.copy(days = days.dropLast(1) + validated)).streak)
        // Exporté avant le premier rafraîchissement du jour : la dernière journée est clôturée.
        assertEquals(2, preview(SampleBackup.data.copy(days = days.dropLast(1))).streak)
    }

    @Test
    fun `une série perdue la veille vaut 0`() {
        val days = SampleBackup.data.days
        val missed = days.first().copy(metCount = 0, outcome = DayOutcome.MISSED)
        assertEquals(0, preview(SampleBackup.data.copy(days = listOf(missed, days.last()))).streak)
    }

    @Test
    fun `sans journée, il n'y a ni période ni série`() {
        val preview = preview(SampleBackup.data.copy(days = emptyList()))
        assertNull(preview.period)
        assertEquals(0, preview.streak)
        assertEquals(1, preview.level)
    }

    @Test
    fun `un export d'un jour précédent est signalé`() {
        assertTrue(preview(SampleBackup.data, on = today.plusDays(1)).isOutdated)
    }
}
