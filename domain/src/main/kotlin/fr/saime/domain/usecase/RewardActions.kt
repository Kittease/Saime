package fr.saime.domain.usecase

import fr.saime.domain.engine.streak.StreakEngine
import fr.saime.domain.engine.xp.ChestEngine
import fr.saime.domain.model.Celebration
import fr.saime.domain.model.Chest
import fr.saime.domain.model.ChestReward
import fr.saime.domain.model.FreezeEvent
import fr.saime.domain.model.FreezeEventKind
import fr.saime.domain.model.PlayerState
import fr.saime.domain.model.XpBonus
import fr.saime.domain.model.XpBonusReason
import fr.saime.domain.repo.PlayerRepository
import fr.saime.domain.time.Clock
import java.time.LocalDate

class RewardActions(
    private val clock: Clock,
    private val player: PlayerRepository,
    private val refreshDay: RefreshDay,
    private val gesture: UserGesture,
) {
    /**
     * Ouvre le coffre gagné le [earnedOn] et crédite son contenu, à lire ensuite dans [Chest.reward]. Sans effet s'il
     * est déjà ouvert ou s'il n'existe pas.
     */
    suspend fun openChest(earnedOn: LocalDate): ActionResult {
        val today = clock.today()
        if (Chest(earnedOn).availableOn > today) return ActionResult.Refused(Refusal.CHEST_NOT_AVAILABLE)
        return gesture.perform {
            // Le stock de gels se lit dans la série rejouée : il ne se déduit pas des mouvements enregistrés.
            val freezeStockFull = refreshDay().streak.freezeStock >= StreakEngine.MAX_FREEZES
            val reward = ChestEngine.reward(earnedOn, freezeStockFull)
            var opened = false
            player.update { state ->
                opened = state.chests.any { it.earnedOn == earnedOn && it.openedOn == null }
                if (opened) state.withOpenedChest(earnedOn, today, reward) else state
            }
            // Un coffre ouvert depuis un autre écran n'est plus à annoncer.
            if (opened) player.markCelebrationSeen(Celebration.ChestAvailable(earnedOn).key)
            opened
        }
    }

    /** Retire la célébration de la file : elle ne reviendra pas. */
    suspend fun markCelebrationSeen(key: String): ActionResult = markCelebrationsSeen(setOf(key))

    /** Comme [markCelebrationSeen], pour celles qui se montrent ensemble : un seul rafraîchissement. */
    suspend fun markCelebrationsSeen(keys: Set<String>): ActionResult = gesture.perform {
        val pending = player.get().pendingCelebrations.map { it.key }.filter { it in keys }
        pending.forEach { player.markCelebrationSeen(it) }
        pending.isNotEmpty()
    }
}

private fun PlayerState.withOpenedChest(earnedOn: LocalDate, today: LocalDate, reward: ChestReward): PlayerState {
    val opened = copy(
        chests = chests.map { if (it.earnedOn == earnedOn) it.copy(openedOn = today, reward = reward) else it },
    )
    return when (reward) {
        is ChestReward.Xp ->
            opened.copy(xpBonuses = xpBonuses + XpBonus(today, reward.amount, XpBonusReason.CHEST))
        ChestReward.Freeze ->
            opened.copy(freezeEvents = freezeEvents + FreezeEvent(today, FreezeEventKind.CHEST))
    }
}
