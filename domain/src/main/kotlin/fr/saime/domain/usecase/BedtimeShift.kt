package fr.saime.domain.usecase

import fr.saime.domain.engine.streak.StreakEngine
import fr.saime.domain.model.DaySummary
import fr.saime.domain.model.FreezeEvent
import fr.saime.domain.model.FreezeEventKind
import fr.saime.domain.model.PlayerState
import fr.saime.domain.model.XpBonus
import fr.saime.domain.model.XpBonusReason
import java.time.LocalDate

/**
 * Jusqu'à la 0.2.0, le coucher comptait pour le jour du réveil. Tout l'historique est donc rejugé une fois avec celui de la
 * nuit suivante (conception §3.3), ce qui peut retirer des objectifs atteints ou une journée validée. Ceci rend ce que le
 * joueur y perdrait : ni son XP ni son stock de gels ne baissent.
 *
 * @param saved journées telles qu'elles étaient enregistrées, dans l'ordre chronologique.
 * @param player état d'avant le rejeu.
 */
internal class BedtimeShift(private val saved: List<DaySummary>, private val player: PlayerState) {

    /**
     * Gels à ajouter pour que [rejudged] en laisse autant en stock que [saved]. Seules les journées que [saved] avait déjà
     * jugées se comparent : un gel consommé par une absence est une autre histoire.
     */
    fun freezesLost(rejudged: List<DaySummary>, today: LocalDate): List<FreezeEvent> {
        val before = saved.filter { it.closed || it.date == today }
        val dates = before.map { it.date }.toSet()
        val after = rejudged.filter { it.date in dates }
        if (before.isEmpty() || after.size != before.size) return emptyList()

        val lost = stock(before) - stock(after)
        val from = if (before.last().closed) before.last().date.plusDays(1) else before.last().date
        return List(lost.coerceAtLeast(0)) { FreezeEvent(from, FreezeEventKind.RULE_CHANGE) }
    }

    /** Bonus qui ramène l'XP au moins à ce qu'il était ; `null` s'il n'a pas baissé. */
    fun xpLost(rejudged: List<DaySummary>, today: LocalDate): XpBonus? {
        val lost = saved.sumOf { it.xp } - rejudged.sumOf { it.xp }
        return if (lost > 0) XpBonus(today, lost, XpBonusReason.RULE_CHANGE) else null
    }

    private fun stock(days: List<DaySummary>): Int = StreakEngine.replayRecorded(days, player.freezeEvents).freezeStock
}
