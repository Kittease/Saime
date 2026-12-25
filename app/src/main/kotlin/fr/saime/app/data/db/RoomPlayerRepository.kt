package fr.saime.app.data.db

import android.util.Log
import androidx.datastore.core.DataStore
import androidx.room.withTransaction
import fr.saime.app.data.settings.PlayerCounters
import fr.saime.domain.model.Celebration
import fr.saime.domain.model.Chest
import fr.saime.domain.model.EarnedBadge
import fr.saime.domain.model.FreezeEvent
import fr.saime.domain.model.PlayerState
import fr.saime.domain.model.SaimeJson
import fr.saime.domain.model.XpBonus
import fr.saime.domain.repo.PlayerRepository
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.serialization.KSerializer

/**
 * `PlayerState` est réparti entre Room (listes, célébrations) et DataStore ([PlayerCounters]).
 *
 * Toute lecture et toute écriture passent par une transaction Room, y compris pour la partie DataStore : la
 * transaction sert de verrou. Deux mises à jour ne se croisent donc pas, un lecteur ne voit jamais une moitié
 * de changement, et un échec d'écriture de DataStore annule aussi la partie Room.
 */
class RoomPlayerRepository @Inject constructor(
    private val database: SaimeDatabase,
    private val counters: DataStore<PlayerCounters?>,
) : PlayerRepository {
    private val dao = database.playerDao()

    override val state: Flow<PlayerState> =
        merge(database.invalidationTracker.createFlow("player_events", "celebrations"), counters.data)
            .conflate()
            .map { get() }
            .distinctUntilChanged()

    override suspend fun get(): PlayerState = database.withTransaction { read() }

    override suspend fun update(transform: (PlayerState) -> PlayerState): PlayerState = database.withTransaction {
        val current = read()
        val next = transform(current).copy(pendingCelebrations = current.pendingCelebrations)
        PLAYER_LISTS.forEach { it.write(current, next) }
        // En dernier : si DataStore échoue, la transaction Room est annulée.
        if (next.counters() != current.counters()) counters.updateData { next.counters() }
        next
    }

    override suspend fun enqueueCelebrations(celebrations: List<Celebration>): List<Celebration> =
        database.withTransaction {
            celebrations.filter { dao.insertCelebrationIfNew(it.toEntity()) != -1L }
        }

    override suspend fun markCelebrationSeen(key: String) = dao.markCelebrationSeen(key)

    private suspend fun read(): PlayerState {
        val events = dao.getEvents().groupBy { it.type }
        val counters = counters.data.first() ?: PlayerCounters()
        return PlayerState(
            sportPosition = counters.sportPosition,
            sportCyclesCompleted = counters.sportCyclesCompleted,
            freezeEvents = FREEZES.read(events),
            xpBonuses = XP_BONUSES.read(events),
            badges = BADGES.read(events),
            chests = CHESTS.read(events),
            pendingCelebrations = dao.getPendingCelebrations()
                .mapNotNull { decodeOrNull(Celebration.serializer(), it.payload) },
            lastOpenedAt = counters.lastOpenedAt,
            lastClosure = counters.lastClosure,
            weeklyPlans = counters.weeklyPlans,
            bedtimeShiftedOn = counters.bedtimeShiftedOn,
        )
    }

    /** Ne réécrit que les listes qui ont changé. */
    private suspend fun <T> PlayerList<T>.write(current: PlayerState, next: PlayerState) {
        val items = select(next)
        if (items == select(current)) return
        dao.deleteEvents(type)
        dao.insertEvents(
            items.mapIndexed { position, item ->
                PlayerEventEntity(type, position, dateOf(item), SaimeJson.encodeToString(serializer, item))
            },
        )
    }

    private fun Celebration.toEntity() = CelebrationEntity(
        key = key,
        date = date,
        payload = SaimeJson.encodeToString(Celebration.serializer(), this),
    )

    private fun PlayerState.counters() =
        PlayerCounters(sportPosition, sportCyclesCompleted, lastOpenedAt, lastClosure, weeklyPlans, bedtimeShiftedOn)
}

/** Une liste de [PlayerState] et la façon dont elle se range dans `player_events`. */
private class PlayerList<T>(
    val type: PlayerEventType,
    val serializer: KSerializer<T>,
    val select: (PlayerState) -> List<T>,
    val dateOf: (T) -> LocalDate,
) {
    fun read(events: Map<PlayerEventType, List<PlayerEventEntity>>): List<T> =
        events[type].orEmpty().mapNotNull { decodeOrNull(serializer, it.payload) }
}

private val FREEZES =
    PlayerList(PlayerEventType.FREEZE, FreezeEvent.serializer(), PlayerState::freezeEvents, FreezeEvent::date)
private val XP_BONUSES =
    PlayerList(PlayerEventType.XP_BONUS, XpBonus.serializer(), PlayerState::xpBonuses, XpBonus::date)
private val BADGES =
    PlayerList(PlayerEventType.BADGE, EarnedBadge.serializer(), PlayerState::badges, EarnedBadge::date)
private val CHESTS =
    PlayerList(PlayerEventType.CHEST, Chest.serializer(), PlayerState::chests, Chest::earnedOn)
private val PLAYER_LISTS = listOf(FREEZES, XP_BONUSES, BADGES, CHESTS)

/** `null` pour une ligne illisible (badge inconnu d'une autre version…) : elle est ignorée, le reste se lit. */
internal fun <T> decodeOrNull(serializer: KSerializer<T>, json: String): T? = try {
    SaimeJson.decodeFromString(serializer, json)
} catch (e: RuntimeException) {
    Log.w("SaimeData", "Ligne ignorée : $json", e)
    null
}
