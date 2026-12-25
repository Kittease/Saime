package fr.saime.app.ui.celebration

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import fr.saime.app.sync.TodayStateHolder
import fr.saime.domain.engine.celebration.CelebrationEngine
import fr.saime.domain.engine.celebration.CelebrationStep
import fr.saime.domain.engine.streak.RepairOffer
import fr.saime.domain.model.BadgeId
import fr.saime.domain.model.Celebration
import fr.saime.domain.model.ChestReward
import fr.saime.domain.model.GoalId
import fr.saime.domain.usecase.ActionResult
import fr.saime.domain.usecase.RefreshResult
import fr.saime.domain.usecase.RewardActions
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/** Ce qui est à l'écran. Figé à l'affichage : un rafraîchissement ne change pas un écran en cours de lecture. */
sealed interface CelebrationScene {
    /** Distingue deux scènes, même identiques. */
    val id: Int

    data class Goals(
        override val id: Int,
        val goals: List<GoalId>,
        val date: LocalDate,
        val today: LocalDate,
    ) : CelebrationScene

    data class Full(
        override val id: Int,
        val celebration: Celebration,
        val badge: BadgeId?,
        val count: Int,
        val facts: CelebrationFacts,
        /** Contenu du coffre, une fois ouvert. */
        val reward: ChestReward? = null,
    ) : CelebrationScene
}

/** Ce que les écrans disent de l'état du jour, en plus de l'événement. */
data class CelebrationFacts(
    val today: LocalDate,
    val level: Int,
    val xpRemaining: Int,
    val bestStreak: Int,
    val freezeStock: Int,
    /** Objectifs actifs. */
    val goals: List<GoalId>,
    val repairOffer: RepairOffer?,
    /** L'XP du jour est doublé. */
    val comeback: Boolean,
) {
    constructor(day: RefreshResult) : this(
        today = day.today.date,
        level = day.level.level,
        xpRemaining = day.level.xpRemaining,
        bestStreak = day.streak.best,
        freezeStock = day.streak.freezeStock,
        goals = day.today.goals.map { it.goal },
        repairOffer = day.streak.repairOffer,
        comeback = day.streak.today.comeback,
    )
}

/** Montre les célébrations en attente une à une. Une célébration affichée est aussitôt marquée comme vue. */
@HiltViewModel
class CelebrationViewModel @Inject constructor(
    private val today: TodayStateHolder,
    private val rewards: RewardActions,
    feeds: Set<@JvmSuppressWildcards CelebrationFeed>,
) : ViewModel() {

    private val _scene = MutableStateFlow<CelebrationScene?>(null)
    val scene: StateFlow<CelebrationScene?> = _scene.asStateFlow()

    /** Affichées, mais que l'état du jour présente encore comme en attente. */
    private val shown = mutableSetOf<String>()
    private val extra = ArrayDeque<CelebrationStep>()
    private var visible = false
    private var lastId = 0
    private var opening = false

    init {
        feeds.forEach { feed ->
            viewModelScope.launch {
                feed.steps().collect { step ->
                    extra += step
                    showNext()
                }
            }
        }
    }

    /** À garder en cours tant que l'application est visible : rien de nouveau ne s'affiche en dehors. */
    suspend fun present() {
        visible = true
        try {
            combine(today.state, today.upToDate) { day, _ -> day }.collect { day ->
                if (day != null) dropOpenedChest(day)
                showNext()
            }
        } finally {
            visible = false
        }
    }

    /** Un coffre ouvert entre-temps depuis sa carte y montre déjà son contenu : inutile de le révéler deux fois. */
    private fun dropOpenedChest(day: RefreshResult) {
        val scene = _scene.value as? CelebrationScene.Full ?: return
        if (scene.celebration !is Celebration.ChestAvailable || scene.reward != null || opening) return
        val opened = day.player.chests.any { it.earnedOn == scene.celebration.date && it.openedOn != null }
        if (opened) _scene.value = null
    }

    /** Termine [scene] et passe à la suivante. Sans effet si elle n'est déjà plus à l'écran. */
    fun dismiss(scene: CelebrationScene) {
        if (_scene.value?.id != scene.id) return
        _scene.value = null
        showNext()
    }

    /** Ouvre le coffre à l'écran. Un coffre qui n'existe plus ferme simplement la scène. */
    fun openChest(scene: CelebrationScene.Full) {
        if (opening || scene.reward != null) return
        opening = true
        viewModelScope.launch {
            val reward = try {
                rewardOf(rewards.openChest(scene.celebration.date), scene.celebration.date)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Coffre non ouvert", e)
                null
            } finally {
                opening = false
            }
            val current = _scene.value
            if (current !is CelebrationScene.Full || current.id != scene.id) return@launch
            if (reward == null) dismiss(current) else _scene.value = current.copy(reward = reward)
        }
    }

    private fun rewardOf(result: ActionResult, earnedOn: LocalDate): ChestReward? = when (result) {
        is ActionResult.Applied -> result.refresh
        is ActionResult.Unchanged -> result.refresh
        is ActionResult.Refused -> null
    }?.player?.chests?.find { it.earnedOn == earnedOn }?.reward

    private fun showNext() {
        val day = today.state.value ?: return
        if (!visible || !today.upToDate.value || _scene.value != null) return
        val pending = day.player.pendingCelebrations
        shown.retainAll(pending.map { it.key }.toSet())
        val step = extra.removeFirstOrNull()
            ?: CelebrationEngine.steps(pending.filter { it.key !in shown }).firstOrNull()
            ?: return

        val id = ++lastId
        _scene.value = when (step) {
            is CelebrationStep.Goals -> CelebrationScene.Goals(id, step.goals, step.date, day.today.date)
            is CelebrationStep.Full ->
                CelebrationScene.Full(id, step.celebration, step.badge, step.count, CelebrationFacts(day))
        }
        markSeen(step.keys.filter { key -> pending.any { it.key == key } }.toSet())
    }

    private fun markSeen(keys: Set<String>) {
        if (keys.isEmpty()) return
        shown += keys
        viewModelScope.launch {
            try {
                rewards.markCelebrationsSeen(keys)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Elle reviendra au prochain lancement.
                Log.e(TAG, "Célébration non marquée comme vue", e)
            }
        }
    }

    private companion object {
        const val TAG = "SaimeCelebration"
    }
}
