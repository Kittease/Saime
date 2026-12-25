package fr.saime.app.data.focus

import android.app.Application
import androidx.datastore.core.DataStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.turbine.test
import fr.saime.app.data.db.DatabaseRule
import fr.saime.app.data.settings.jsonDataStore
import fr.saime.domain.engine.focus.FocusAction
import fr.saime.domain.engine.focus.FocusChange
import fr.saime.domain.engine.focus.FocusEngine
import fr.saime.domain.model.FocusSession
import fr.saime.domain.model.FocusSettings
import fr.saime.domain.model.FocusTimer
import fr.saime.domain.time.FixedClock
import java.io.IOException
import java.time.Duration
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class StoredFocusRepositoryTest {
    @get:Rule
    val room = DatabaseRule()

    @get:Rule
    val folder = TemporaryFolder()

    private val clock = FixedClock("2026-12-25T23:50")
    private val today = clock.today()
    private val file by lazy { folder.root.resolve("datastore/focus.json") }
    private val journal get() = room.database.focusSessionDao()

    private fun start(timer: FocusTimer) =
        FocusEngine.apply(FocusAction.START, timer, FocusSettings(), clock.now(), clock.zone())

    private fun settle(timer: FocusTimer) = FocusEngine.settle(timer, FocusSettings(), clock.now(), clock.zone())

    /** Ouvre le fichier, puis le referme, comme si le processus mourait : un second appel relit le disque. */
    private suspend fun <T> withStore(block: suspend (DataStore<FocusTimer?>) -> T): T {
        val job = Job()
        val scope = CoroutineScope(Dispatchers.IO + job)
        return try {
            block(jsonDataStore(file, FocusTimer.serializer(), { FocusTimer.Idle }, scope))
        } finally {
            job.cancelAndJoin()
        }
    }

    private suspend fun <T> withRepository(block: suspend (StoredFocusRepository) -> T): T =
        withStore { block(StoredFocusRepository(it, journal)) }

    @Test
    fun `sans fichier, rien n'est en cours`() = runTest {
        assertEquals(FocusTimer.Idle, withRepository { it.getTimer() })
    }

    @Test
    fun `le minuteur se relit à l'identique après la mort du processus`() = runTest {
        val change = withRepository { it.update(::start) }

        assertIs<FocusTimer.Running>(change.timer)
        assertEquals(change.timer, withRepository { it.getTimer() })
    }

    @Test
    fun `un fichier illisible remet le minuteur au repos et reste utilisable`() = runTest {
        file.parentFile!!.mkdirs()
        val broken = listOf("", "pas du json", """{"type":"disparu"}""", """{"type":"running","endsAt":"hier"}""")
        for (content in broken) {
            file.writeText(content)
            assertEquals(FocusTimer.Idle, withRepository { it.getTimer() }, content)
        }
        assertIs<FocusTimer.Running>(withRepository { it.update(::start) }.timer)
    }

    @Test
    fun `un focus fini après minuit est au journal du jour où il a commencé`() = runTest {
        withRepository { repository ->
            repository.update(::start)
            repository.observeDay(today).test {
                assertEquals(emptyList(), awaitItem())
                clock.advance(Duration.ofMinutes(25))
                val sessions = repository.update(::settle).sessions
                assertEquals(1, sessions.size)
                assertEquals(sessions, awaitItem())
                cancelAndIgnoreRemainingEvents()
            }
            assertEquals(emptyList(), repository.getSessions(today.plusDays(1)..today.plusDays(1)))
        }
    }

    @Test
    fun `des appels simultanés ne donnent chaque fin qu'une fois`() = runTest {
        withRepository { repository ->
            repository.update(::start)
            clock.advance(Duration.ofMinutes(25))
            val changes = withContext(Dispatchers.Default) {
                List(20) { async { repository.update(::settle) } }.awaitAll()
            }
            assertEquals(1, changes.sumOf { it.ended.size })
        }
    }

    @Test
    fun `tué entre le journal et le minuteur, le focus fini n'est noté qu'une fois`() = runTest {
        withRepository { it.update(::start) }
        clock.advance(Duration.ofMinutes(25))
        withStore { store ->
            val dying = object : DataStore<FocusTimer?> by store {
                override suspend fun updateData(transform: suspend (t: FocusTimer?) -> FocusTimer?) =
                    store.updateData { transform(it).let { throw IOException("processus tué") } }
            }
            assertFailsWith<IOException> { StoredFocusRepository(dying, journal).update(::settle) }
        }

        clock.advance(Duration.ofMinutes(1))
        val sessions: List<FocusSession> = withRepository { repository ->
            val change: FocusChange = repository.update(::settle)
            assertEquals(1, change.ended.size)
            repository.getSessions(today..today)
        }
        assertEquals(1, sessions.size)
    }
}
