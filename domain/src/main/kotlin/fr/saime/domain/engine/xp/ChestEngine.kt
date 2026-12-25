package fr.saime.domain.engine.xp

import fr.saime.domain.model.Chest
import fr.saime.domain.model.ChestReward
import fr.saime.domain.model.DaySummary
import java.time.LocalDate
import java.util.Random

/** Coffres des journées parfaites (conception §4). */
object ChestEngine {
    /** Ce que donne un coffre à gel quand le stock de gels est plein. */
    const val FULL_STOCK_XP = 50

    private val SMALL_XP = 10..30
    private val LARGE_XP = 31..50

    /** Coffre gagné par [day], ou `null` : seule une journée clôturée peut être confirmée parfaite. */
    fun chestFor(day: DaySummary): Chest? =
        if (day.closed && day.activeCount > 0 && day.metCount == day.activeCount) Chest(earnedOn = day.date) else null

    /**
     * Contenu du coffre gagné le [earnedOn] : toujours le même pour une date donnée, sauf le gel, remplacé par de
     * l'XP si [freezeStockFull] à l'ouverture.
     */
    fun reward(earnedOn: LocalDate, freezeStockFull: Boolean): ChestReward {
        // java.util.Random et non kotlin.random.Random : son algorithme est figé par sa documentation.
        val random = Random(scramble(earnedOn.toEpochDay()))
        val draw = random.nextInt(100)
        return when {
            draw < 70 -> ChestReward.Xp(random.pick(SMALL_XP))
            draw < 90 -> ChestReward.Xp(random.pick(LARGE_XP))
            freezeStockFull -> ChestReward.Xp(FULL_STOCK_XP)
            else -> ChestReward.Freeze
        }
    }

    private fun Random.pick(range: IntRange): Int = range.first + nextInt(range.last - range.first + 1)

    /** Disperse les graines (SplitMix64) : deux jours qui se suivent donneraient sinon des tirages voisins. */
    private fun scramble(seed: Long): Long {
        var z = seed + -0x61c8864680b583ebL
        z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L
        z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L
        return z xor (z ushr 31)
    }
}
