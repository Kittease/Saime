package fr.saime.app.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import fr.saime.domain.model.Entry
import fr.saime.domain.model.EntrySource
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.Settings
import fr.saime.domain.repo.DayRepository
import fr.saime.domain.repo.EntryRepository
import fr.saime.domain.repo.NotificationLogRepository
import fr.saime.domain.repo.PlayerRepository
import fr.saime.domain.repo.SettingsRepository
import fr.saime.domain.repo.SuggestionRepository
import fr.saime.domain.time.Clock
import fr.saime.domain.time.SystemClock
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Provider
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Le vrai graphe Hilt : chaque dépôt s'injecte et fonctionne sur les vrais fichiers. */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
@Config(application = HiltTestApplication::class)
class DataGraphTest {
    @get:Rule
    val hilt = HiltAndroidRule(this)

    @Inject lateinit var entries: Provider<EntryRepository>
    @Inject lateinit var days: DayRepository
    @Inject lateinit var player: PlayerRepository
    @Inject lateinit var settings: Provider<SettingsRepository>
    @Inject lateinit var suggestions: SuggestionRepository
    @Inject lateinit var notificationLog: NotificationLogRepository
    @Inject lateinit var clock: Clock
    @Inject lateinit var initializer: StorageInitializer

    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Before
    fun inject() = hilt.inject()

    @Test
    fun `les dépôts injectés partagent le même stockage`() = runTest {
        val day = LocalDate.of(2026, 12, 25)
        val glass = Entry(
            goal = GoalId.WATER,
            date = day,
            at = Instant.EPOCH,
            value = 250.0,
            source = EntrySource.MANUAL,
        )
        entries.get().put(glass)
        settings.get().update { it.copy(firstName = "Zoé") }
        player.update { it.copy(sportPosition = 1) }

        assertEquals(1, entries.get().getDay(day).size)
        assertEquals("Zoé", settings.get().get().firstName)
        assertEquals(1, player.get().sportPosition)
        assertNull(days.getDay(day))
        assertEquals(emptyList(), suggestions.observePending(day).first())
        assertEquals(emptyList(), notificationLog.getSince(Instant.EPOCH))
    }

    @Test
    fun `la préparation du stockage crée la base et les réglages sans les écraser ensuite`() = runTest {
        initializer.start().join()

        assertTrue(context.getDatabasePath("saime.db").exists())
        assertTrue(context.filesDir.resolve("datastore/settings.json").exists())
        assertEquals(Settings(), settings.get().get())

        settings.get().update { it.copy(firstName = "Zoé") }
        initializer.start().join()
        assertEquals("Zoé", settings.get().get().firstName)
    }

    @Test
    fun `sans remplacement, l'horloge est celle du téléphone`() {
        assertSame(SystemClock, clock)
    }
}
