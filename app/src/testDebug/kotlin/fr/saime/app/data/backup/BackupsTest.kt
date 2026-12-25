package fr.saime.app.data.backup

import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import fr.saime.app.data.usage.NoUsageAccess
import fr.saime.app.debug.DebugActions
import fr.saime.app.debug.DebugClock
import fr.saime.app.ui.settings.data.DataOutcome
import fr.saime.app.ui.settings.data.DataSettingsState
import fr.saime.app.ui.settings.data.DataSettingsViewModel
import fr.saime.domain.backup.AppData
import java.io.File
import javax.inject.Inject
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Export et import sur le vrai graphe Hilt, avec les données d'un scénario de debug. */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
@Config(application = HiltTestApplication::class)
class BackupsTest {
    @get:Rule
    val hilt = HiltAndroidRule(this)

    @get:Rule
    val noUsageAccess = NoUsageAccess()

    @get:Rule
    val folder = TemporaryFolder()

    @Inject lateinit var actions: DebugActions
    @Inject lateinit var backups: Backups
    @Inject lateinit var store: BackupStore
    @Inject lateinit var clock: DebugClock

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val file by lazy { File(folder.root, "export.json") }
    private val viewModel by lazy { DataSettingsViewModel(context, backups, clock) }

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        hilt.inject()
        clock.reset()
    }

    @After
    fun resetMain() = Dispatchers.resetMain()

    private suspend fun run(action: String, vararg extras: Pair<String, String>): String {
        val outcome = actions.run(action, Bundle().apply { extras.forEach { (key, value) -> putString(key, value) } })
        assertTrue(outcome.success, outcome.text)
        return outcome.text
    }

    /** `DUMP`, sans l'heure ni ce que le processus a fait. */
    private suspend fun dump(): Map<String, Any> =
        (Json.parseToJsonElement(run("DUMP")) as JsonObject).filterKeys { it !in VOLATILE }

    /** Les données, sans la date de dernière interaction, que l'import met à jour. */
    private suspend fun data(): AppData =
        store.read().let { it.copy(player = it.player.copy(lastOpenedAt = null)) }

    private suspend fun DataSettingsViewModel.settled(): DataSettingsState = state.first { !it.busy }

    @Test
    fun `un mois exporté puis importé après RESET redonne les mêmes données et le même DUMP`() = runTest {
        run("SEED", "scenario" to "month")
        val data = data()
        val dump = dump()
        run("EXPORT", "path" to file.path)

        run("RESET")
        assertNotEquals(dump["streak"], dump()["streak"])
        run("IMPORT", "path" to file.path)

        assertEquals(data, data())
        assertEquals(dump, dump())
    }

    @Test
    fun `un fichier refusé ne modifie rien`() = runTest {
        run("SEED", "scenario" to "streak6")
        run("EXPORT", "path" to file.path)
        val text = file.readText()
        run("SEED", "scenario" to "month")
        val before = store.read()

        val refused = mapOf(
            text.dropLast(text.length / 3) to DataOutcome.UNREADABLE,
            text.replace("\"version\": 2", "\"version\": 3") to DataOutcome.NEWER_VERSION,
        )
        for ((content, outcome) in refused) {
            file.writeText(content)
            viewModel.open(Uri.fromFile(file))
            assertEquals(DataSettingsState(outcome = outcome), viewModel.settled())
            val imported = actions.run("IMPORT", Bundle().apply { putString("path", file.path) })
            assertFalse(imported.success)
            assertContains(imported.text, outcome.name)
        }

        assertEquals(before, store.read())
    }

    @Test
    fun `annuler l'aperçu ne modifie rien, le confirmer remplace les données`() = runTest {
        run("SEED", "scenario" to "streak6")
        val exported = data()
        viewModel.export(Uri.fromFile(file))
        assertEquals(DataOutcome.EXPORTED, viewModel.settled().outcome)
        run("SEED", "scenario" to "month")
        val before = store.read()

        viewModel.open(Uri.fromFile(file))
        val preview = assertNotNull(viewModel.settled().preview)
        assertEquals(6, preview.streak)
        assertEquals(clock.today().minusDays(6)..clock.today(), preview.period)
        viewModel.cancelImport()
        viewModel.confirmImport()
        assertEquals(DataSettingsState(), viewModel.settled())
        assertEquals(before, store.read())

        viewModel.open(Uri.fromFile(file))
        viewModel.settled()
        viewModel.confirmImport()
        assertEquals(DataOutcome.IMPORTED, viewModel.settled().outcome)
        assertEquals(exported, data())
    }

    @Test
    fun `un fichier introuvable est signalé`() = runTest {
        viewModel.open(Uri.fromFile(File(folder.root, "absent.json")))
        assertEquals(DataOutcome.UNREADABLE, viewModel.settled().outcome)
    }

    private companion object {
        val VOLATILE = setOf("now", "clockOffset", "notifications", "watch")
    }
}
