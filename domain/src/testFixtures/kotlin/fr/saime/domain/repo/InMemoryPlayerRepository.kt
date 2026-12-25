package fr.saime.domain.repo

import fr.saime.domain.model.Celebration
import fr.saime.domain.model.PlayerState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet

class InMemoryPlayerRepository(initial: PlayerState = PlayerState()) : PlayerRepository {
    private data class Stored(val state: PlayerState, val knownKeys: Set<String>)

    private val stored = MutableStateFlow(Stored(initial, initial.pendingCelebrations.map { it.key }.toSet()))

    override val state: Flow<PlayerState> = stored.map { it.state }.distinctUntilChanged()

    override suspend fun update(transform: (PlayerState) -> PlayerState): PlayerState =
        stored.updateAndGet { current ->
            val pending = current.state.pendingCelebrations
            current.copy(state = transform(current.state).copy(pendingCelebrations = pending))
        }.state

    override suspend fun enqueueCelebrations(celebrations: List<Celebration>): List<Celebration> {
        while (true) {
            val current = stored.value
            val new = celebrations.filterNot { it.key in current.knownKeys }.distinctBy { it.key }
            val next = Stored(
                state = current.state.copy(pendingCelebrations = current.state.pendingCelebrations + new),
                knownKeys = current.knownKeys + new.map { it.key },
            )
            if (stored.compareAndSet(current, next)) return new
        }
    }

    override suspend fun markCelebrationSeen(key: String) = stored.update { current ->
        val pending = current.state.pendingCelebrations.filterNot { it.key == key }
        current.copy(state = current.state.copy(pendingCelebrations = pending))
    }
}
