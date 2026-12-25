package fr.saime.app.data.db

import android.app.Application
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.saime.domain.model.Entry
import fr.saime.domain.model.EntrySource
import fr.saime.domain.model.GoalId
import java.time.Instant
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class SaimeDatabaseTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val glass = Entry(
        goal = GoalId.WATER,
        date = LocalDate.of(2026, 12, 25),
        at = Instant.parse("2026-12-25T08:00:00Z"),
        value = 250.0,
        source = EntrySource.MANUAL,
    )

    private suspend fun <T> withRepository(block: suspend (RoomEntryRepository) -> T): T {
        val database = SaimeDatabase.open(context)
        return try {
            block(RoomEntryRepository(database.entryDao()))
        } finally {
            database.close()
        }
    }

    @Test
    fun `les données survivent à la fermeture de la base`() = runTest {
        val id = withRepository { it.put(glass) }

        assertEquals(glass.copy(id = id), withRepository { it.get(id) })
    }

    @Test
    fun `sans migration, une base d'un autre schéma refuse de s'ouvrir et garde ses données`() = runTest {
        val file = context.getDatabasePath(SaimeDatabase.FILE_NAME)
        file.parentFile!!.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(file, null).use {
            it.execSQL("CREATE TABLE entries (id INTEGER PRIMARY KEY, ancien TEXT)")
            it.execSQL("INSERT INTO entries VALUES (1, 'x')")
            it.version = 99
        }

        assertFailsWith<IllegalStateException> { withRepository { it.getDay(glass.date) } }

        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { database ->
            database.rawQuery("SELECT ancien FROM entries", null).use {
                assertTrue(it.moveToFirst())
                assertEquals("x", it.getString(0))
            }
        }
    }
}
