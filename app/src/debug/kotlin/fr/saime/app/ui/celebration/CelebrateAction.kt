package fr.saime.app.ui.celebration

import android.os.Bundle
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoMap
import dagger.multibindings.IntoSet
import dagger.multibindings.StringKey
import fr.saime.app.debug.DebugAction
import fr.saime.app.debug.optional
import fr.saime.app.debug.required
import fr.saime.domain.engine.celebration.CelebrationStep
import fr.saime.domain.engine.xp.ChestEngine
import fr.saime.domain.model.BadgeId
import fr.saime.domain.model.Celebration
import fr.saime.domain.model.Chest
import fr.saime.domain.model.ChestReward
import fr.saime.domain.model.GoalId
import fr.saime.domain.repo.PlayerRepository
import fr.saime.domain.usecase.RefreshDay
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow

/** Relie `CELEBRATE` à l'application. Une demande faite application fermée attend son ouverture. */
@Singleton
class DebugCelebrationFeed @Inject constructor() : CelebrationFeed {
    private val requests = Channel<CelebrationStep>(Channel.UNLIMITED)

    override fun steps(): Flow<CelebrationStep> = requests.receiveAsFlow()

    fun show(step: CelebrationStep) {
        requests.trySend(step)
    }
}

/**
 * `CELEBRATE --es kind day_validated` : montre une célébration, sans toucher à la file. Options : `--ei streak`,
 * `--ei level`, `--es badge READER`, `--es goal WATER`, `--ei count` (gels consommés), `--es reward freeze` (coffre).
 *
 * Tout est factice, sauf le coffre, qui s'ouvre pour de bon : il est ajouté à une date d'avant l'historique.
 */
class CelebrateAction @Inject constructor(
    private val feed: DebugCelebrationFeed,
    private val refreshDay: RefreshDay,
    private val player: PlayerRepository,
) : DebugAction {
    override suspend fun run(extras: Bundle): String {
        val kind = extras.required("kind").lowercase()
        val day = refreshDay()
        val today = day.today.date
        val streak = extras.optional("streak")?.toInt() ?: 7
        val celebration = when (kind) {
            "goal_met" -> Celebration.GoalMet(today, extras.choice("goal", GoalId.WATER))
            "day_validated" -> Celebration.DayValidated(today, streak)
            "day_perfect" -> Celebration.DayPerfect(today)
            "chest_available" -> Celebration.ChestAvailable(addChest(day.streak.days.first().date, extras))
            "level_up" -> Celebration.LevelUp(today, extras.optional("level")?.toInt() ?: 4)
            "badge_earned" -> Celebration.BadgeEarned(today, extras.choice("badge", BadgeId.READER))
            "streak_milestone" -> Celebration.StreakMilestone(today, streak)
            "freeze_earned" -> Celebration.FreezeEarned(today)
            "freeze_used" -> Celebration.FreezeUsed(today.minusDays(1), streak)
            "streak_repaired" -> Celebration.StreakRepaired(today, streak)
            "streak_lost" -> Celebration.StreakLost(today.minusDays(1), streak)
            else -> throw IllegalArgumentException("célébration inconnue « $kind », au choix : $KINDS")
        }
        feed.show(
            if (celebration is Celebration.GoalMet) {
                CelebrationStep.Goals(celebration.date, listOf(celebration.goal), setOf(celebration.key))
            } else {
                CelebrationStep.Full(celebration, count = extras.optional("count")?.toInt() ?: 1)
            },
        )
        return "${celebration.key} à l'écran, ou à la prochaine ouverture"
    }

    /** Un coffre jamais ouvert, dont le contenu est celui demandé par `--es reward xp|freeze`. */
    private suspend fun addChest(historyStart: LocalDate, extras: Bundle): LocalDate {
        val wanted = extras.optional("reward")?.lowercase() ?: "xp"
        require(wanted == "xp" || wanted == "freeze") { "contenu inconnu « $wanted », au choix : xp, freeze" }
        val known = player.get().chests.map { it.earnedOn }.toSet()
        val date = generateSequence(historyStart.minusDays(1)) { it.minusDays(1) }.first { date ->
            date !in known && (ChestEngine.reward(date, freezeStockFull = false) is ChestReward.Freeze) == (wanted == "freeze")
        }
        player.update { it.copy(chests = it.chests + Chest(earnedOn = date)) }
        return date
    }

    private inline fun <reified T : Enum<T>> Bundle.choice(key: String, default: T): T {
        val name = optional(key) ?: return default
        return requireNotNull(enumValues<T>().find { it.name.equals(name, ignoreCase = true) }) {
            "« $name » inconnu pour $key, au choix : ${enumValues<T>().joinToString()}"
        }
    }

    private companion object {
        val KINDS = listOf(
            "goal_met", "day_validated", "day_perfect", "chest_available", "level_up", "badge_earned",
            "streak_milestone", "freeze_earned", "freeze_used", "streak_repaired", "streak_lost",
        )
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class CelebrationDebugModule {
    @Binds
    @IntoSet
    abstract fun feed(impl: DebugCelebrationFeed): CelebrationFeed

    @Binds
    @IntoMap
    @StringKey("CELEBRATE")
    abstract fun celebrate(impl: CelebrateAction): DebugAction
}
