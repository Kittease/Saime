package fr.saime.domain.repo

import fr.saime.domain.engine.focus.FocusChange
import fr.saime.domain.model.FocusSession
import fr.saime.domain.model.FocusTimer
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class InMemoryFocusRepository(initial: FocusTimer = FocusTimer.Idle) : FocusRepository {
    private val current = MutableStateFlow(initial)
    private val log = MutableStateFlow(emptyMap<Instant, FocusSession>())
    private val mutex = Mutex()

    override val timer: StateFlow<FocusTimer> = current.asStateFlow()

    override suspend fun update(transform: (FocusTimer) -> FocusChange): FocusChange = mutex.withLock {
        transform(current.value).also {
            addSessions(it.sessions)
            current.value = it.timer
        }
    }

    override fun observeDay(date: LocalDate): Flow<List<FocusSession>> =
        log.map { it.within(date..date) }.distinctUntilChanged()

    override suspend fun getSessions(range: ClosedRange<LocalDate>): List<FocusSession> = log.value.within(range)

    override suspend fun addSessions(sessions: List<FocusSession>) =
        log.update { log -> log + sessions.associateBy { it.startedAt } }

    private fun Map<Instant, FocusSession>.within(range: ClosedRange<LocalDate>) =
        values.filter { it.date in range }.sortedBy { it.startedAt }
}
