package fr.saime.domain.backup

import fr.saime.domain.engine.streak.StreakEngine
import fr.saime.domain.engine.xp.XpEngine
import fr.saime.domain.model.DayOutcome
import fr.saime.domain.model.DaySummary
import java.time.LocalDate
import java.time.ZoneId

/** Ce que contient un fichier d'export, à montrer avant de remplacer les données. */
data class BackupPreview(
    val exportedOn: LocalDate,
    /** Première et dernière journée ; `null` si le fichier n'en contient aucune. */
    val period: ClosedRange<LocalDate>?,
    val dayCount: Int,
    val entryCount: Int,
    /** Série au moment de l'export. */
    val streak: Int,
    val level: Int,
    /** Des journées ont passé depuis : l'import les clôturera avec les seules mesures encore disponibles. */
    val isOutdated: Boolean,
) {
    companion object {
        fun of(backup: Backup, today: LocalDate, zone: ZoneId): BackupPreview {
            val days = backup.data.days
            val exportedOn = backup.exportedAt.atZone(zone).toLocalDate()
            return BackupPreview(
                exportedOn = exportedOn,
                period = if (days.isEmpty()) null else days.first().date..days.last().date,
                dayCount = days.size,
                entryCount = backup.data.entries.size,
                streak = streakOf(backup.data),
                level = XpEngine.levelProgress(XpEngine.totalXp(days, backup.data.player.xpBonuses)).level,
                isOutdated = exportedOn < today,
            )
        }

        private fun streakOf(data: AppData): Int {
            val last = data.days.lastOrNull() ?: return 0
            // Exporté avant le premier rafraîchissement du jour : la journée en cours manque, elle est encore vide.
            val current = if (last.closed) emptyDay(last.date.plusDays(1)) else last
            return StreakEngine.replay(data.days, current, data.player.freezeEvents).current
        }

        private fun emptyDay(date: LocalDate) = DaySummary(
            date = date,
            goals = emptyList(),
            metCount = 0,
            activeCount = 0,
            threshold = 0,
            closed = false,
            paused = false,
            outcome = DayOutcome.IN_PROGRESS,
            xp = 0,
        )
    }
}
