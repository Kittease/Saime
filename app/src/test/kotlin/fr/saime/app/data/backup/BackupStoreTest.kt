package fr.saime.app.data.backup

import android.app.Application
import androidx.datastore.core.DataStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.saime.app.data.db.DatabaseRule
import fr.saime.app.data.db.RoomDayRepository
import fr.saime.app.data.db.RoomEntryRepository
import fr.saime.app.data.db.RoomNotificationLogRepository
import fr.saime.app.data.db.RoomPlayerRepository
import fr.saime.app.data.db.RoomSuggestionRepository
import fr.saime.app.data.settings.DataStoreSettingsRepository
import fr.saime.app.data.settings.PlayerCounters
import fr.saime.app.data.settings.jsonDataStore
import fr.saime.domain.backup.AppData
import fr.saime.domain.backup.SampleBackup
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.PlayerState
import fr.saime.domain.model.Settings
import java.io.IOException
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Sur les vrais dépôts : Room en mémoire et fichiers DataStore. */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class BackupStoreTest {
    @get:Rule
    val room = DatabaseRule()

    @get:Rule
    val folder = TemporaryFolder()

    private val counters by lazy {
        jsonDataStore(folder.root.resolve("player.json"), PlayerCounters.serializer(), ::PlayerCounters)
    }
    private val settings by lazy {
        val file = folder.root.resolve("settings.json")
        DataStoreSettingsRepository(jsonDataStore(file, Settings.serializer(), ::Settings))
    }
    private val entries by lazy { RoomEntryRepository(room.database.entryDao()) }
    private val player by lazy { RoomPlayerRepository(room.database, counters) }

    private fun store(counters: DataStore<PlayerCounters?> = this.counters) = BackupStore(
        room.database,
        settings,
        entries,
        RoomDayRepository(room.database.dayDao()),
        RoomPlayerRepository(room.database, counters),
        RoomSuggestionRepository(room.database.suggestionDao()),
        RoomNotificationLogRepository(room.database.notificationLogDao()),
    )

    /** Toutes les parties diffèrent de [SampleBackup]. */
    private val other = with(SampleBackup.data) {
        AppData(
            settings = Settings(firstName = "Léo"),
            player = PlayerState(sportPosition = 2, pendingCelebrations = seenCelebrations),
            entries = entries.take(1).map { it.copy(id = 12, value = 500.0) },
            days = days.take(1),
            seenCelebrations = player.pendingCelebrations,
            suggestions = suggestions.takeLast(1).map { it.copy(id = "c") },
            notifications = notifications.takeLast(1),
        )
    }

    @Test
    fun `importer dans une base vide redonne exactement les mêmes données`() = runTest {
        store().replace(SampleBackup.data)

        assertEquals(SampleBackup.data, store().read())
        assertEquals(SampleBackup.settings, settings.get())
        assertEquals(SampleBackup.data.player, player.get())
    }

    @Test
    fun `importer remplace tout ce qui existait`() = runTest {
        store().replace(other)
        assertEquals(other, store().read())

        store().replace(SampleBackup.data)

        assertEquals(SampleBackup.data, store().read())
    }

    @Test
    fun `une célébration déjà vue avant l'export ne revient pas après l'import`() = runTest {
        store().replace(SampleBackup.data)

        assertEquals(emptyList(), player.enqueueCelebrations(SampleBackup.data.seenCelebrations))
    }

    @Test
    fun `une notification importée ne reprend pas l'identifiant d'une ancienne`() = runTest {
        store().replace(SampleBackup.data)
        val log = RoomNotificationLogRepository(room.database.notificationLogDao())
        val before = log.getSince(Instant.EPOCH).map { it.id }

        store().replace(SampleBackup.data)

        val after = log.getSince(Instant.EPOCH).map { it.id }
        assertEquals(emptySet(), before.toSet() intersect after.toSet())
    }

    @Test
    fun `une écriture qui échoue laisse toutes les données d'avant`() = runTest {
        store().replace(other)
        val broken = object : DataStore<PlayerCounters?> by counters {
            override suspend fun updateData(transform: suspend (t: PlayerCounters?) -> PlayerCounters?) =
                throw IOException("disque plein")
        }

        assertFailsWith<IOException> { store(broken).replace(SampleBackup.data) }

        assertEquals(other, store().read())
        assertEquals(GoalId.WATER, entries.get(12)?.goal)
    }
}
