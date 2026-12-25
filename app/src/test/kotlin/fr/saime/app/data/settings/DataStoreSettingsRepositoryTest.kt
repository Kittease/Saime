package fr.saime.app.data.settings

import android.app.Application
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.turbine.test
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.NotificationKind
import fr.saime.domain.model.NotificationSettings
import fr.saime.domain.model.PausePeriod
import fr.saime.domain.model.Settings
import fr.saime.domain.model.SportCycle
import fr.saime.domain.model.SportStepType
import fr.saime.domain.model.TrackedApp
import java.time.LocalDate
import java.time.LocalTime
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class DataStoreSettingsRepositoryTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val file by lazy { folder.root.resolve("datastore/settings.json") }

    /** Ouvre le fichier, puis le referme : un second appel relit ce qui est sur le disque. */
    private suspend fun <T> withRepository(block: suspend (DataStoreSettingsRepository) -> T): T {
        val job = Job()
        val store = jsonDataStore(file, Settings.serializer(), ::Settings, CoroutineScope(Dispatchers.IO + job))
        return try {
            block(DataStoreSettingsRepository(store))
        } finally {
            job.cancelAndJoin()
        }
    }

    private suspend fun readFrom(json: String): Settings {
        file.parentFile!!.mkdirs()
        file.writeText(json)
        return withRepository { it.get() }
    }

    private val custom = Settings(
        enabledGoals = setOf(GoalId.WATER, GoalId.SPORT),
        glassSizeMl = 330,
        sportCycle = SportCycle(listOf(SportStepType.REST, SportStepType.CARDIO)),
        trackedApps = listOf(TrackedApp("a.b", "Été", 20)),
        wakeTime = LocalTime.of(6, 45),
        notifications = NotificationSettings(disabledKinds = setOf(NotificationKind.WIND_DOWN), liveWatch = false),
        pause = PausePeriod(LocalDate.of(2026, 12, 25)),
        firstName = "Zoé",
        streakCommitmentDays = 30,
        onboardingDone = true,
        startDate = LocalDate.of(2026, 12, 1),
    )

    @Test
    fun `sans fichier, les réglages sont ceux par défaut`() = runTest {
        assertEquals(Settings(), withRepository { it.get() })
    }

    @Test
    fun `les réglages se relisent à l'identique après réouverture`() = runTest {
        assertEquals(custom, withRepository { it.update { custom } })

        assertEquals(custom, withRepository { it.get() })
    }

    @Test
    fun `des mises à jour simultanées ne se perdent pas`() = runTest {
        withRepository { repository ->
            withContext(Dispatchers.Default) {
                repeat(100) { launch { repository.update { it.copy(glassSizeMl = it.glassSizeMl + 1) } } }
            }
            assertEquals(350, repository.get().glassSizeMl)
        }
    }

    @Test
    fun `le flux émet la nouvelle valeur`() = runTest {
        withRepository { repository ->
            repository.settings.test {
                assertEquals(Settings(), awaitItem())
                repository.update { it.copy(firstName = "Zoé") }
                assertEquals("Zoé", awaitItem().firstName)
                expectNoEvents()
            }
        }
    }

    @Test
    fun `un fichier corrompu redonne les valeurs par défaut et reste utilisable`() = runTest {
        for (corrupted in listOf("", "pas du json", "{\"glassSizeMl\": 33", "[]", "null", "12")) {
            assertEquals(Settings(), readFrom(corrupted), "contenu : $corrupted")
        }
        assertTrue(file.readText().startsWith("{"), "le fichier corrompu est remplacé")

        withRepository { it.update { custom } }
        assertEquals(custom, withRepository { it.get() })
    }

    @Test
    fun `une valeur inconnue dans une liste est retirée sans emporter le reste`() = runTest {
        val json = """
            {
              "firstName": "Zoé",
              "enabledGoals": ["WATER", "DISPARU", "SPORT"],
              "notifications": {"liveWatch": false, "disabledKinds": ["DISPARU", "WIND_DOWN"]}
            }
        """

        val expected = Settings(
            firstName = "Zoé",
            enabledGoals = setOf(GoalId.WATER, GoalId.SPORT),
            notifications = NotificationSettings(liveWatch = false, disabledKinds = setOf(NotificationKind.WIND_DOWN)),
        )
        assertEquals(expected, readFrom(json))
    }

    @Test
    fun `un champ illisible reprend son défaut, un objet incomplet disparaît`() = runTest {
        val json = """
            {
              "firstName": "Zoé",
              "wakeTime": "25:99",
              "glassSizeMl": {"a": 1},
              "pause": {"from": "hier"},
              "trackedApps": [{"packageName": "a.b"}, {"packageName": "c.d", "label": "C", "limitMinutes": 5}]
            }
        """

        val expected = Settings(firstName = "Zoé", trackedApps = listOf(TrackedApp("c.d", "C", 5)))
        assertEquals(expected, readFrom(json))
    }
}
