package fr.saime.app.ui.settings.notifications

import android.app.Application
import android.app.NotificationManager
import android.os.Bundle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import fr.saime.app.data.usage.NoUsageAccess
import fr.saime.app.debug.DebugActions
import fr.saime.app.notif.NotificationAccess
import fr.saime.app.notif.NotificationCenter
import fr.saime.app.notif.NotificationChannels
import fr.saime.app.notif.SaimeChannel
import fr.saime.app.sync.TodayStateHolder
import fr.saime.domain.model.NotificationIntensity
import fr.saime.domain.model.NotificationKind
import fr.saime.domain.model.NotificationKind.ANCHOR_READING
import fr.saime.domain.model.NotificationKind.STREAK_SAVER
import fr.saime.domain.model.NotificationKind.WIND_DOWN
import fr.saime.domain.repo.SettingsRepository
import fr.saime.domain.time.Clock
import fr.saime.domain.usecase.NotificationSettingsActions
import java.time.LocalTime
import javax.inject.Inject
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** L'aperçu de la journée type, sur le vrai graphe Hilt et le vrai planificateur. */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
@Config(application = HiltTestApplication::class)
class NotificationsSettingsViewModelTest {
    @get:Rule
    val hilt = HiltAndroidRule(this)

    @get:Rule
    val noUsageAccess = NoUsageAccess()

    @Inject lateinit var debug: DebugActions
    @Inject lateinit var settings: SettingsRepository
    @Inject lateinit var today: TodayStateHolder
    @Inject lateinit var clock: Clock
    @Inject lateinit var center: NotificationCenter
    @Inject lateinit var actions: NotificationSettingsActions
    @Inject lateinit var channels: NotificationChannels
    @Inject lateinit var access: NotificationAccess

    /** Le fil principal est pris par le test : le modèle de vue ne doit pas l'attendre. */
    @OptIn(ExperimentalCoroutinesApi::class)
    @Before
    fun prepare() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        hilt.inject()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @After
    fun resetMain() = Dispatchers.resetMain()

    private fun debug(action: String, vararg extras: Pair<String, String>) = runBlocking {
        val outcome = debug.run(action, Bundle().apply { extras.forEach { (key, value) -> putString(key, value) } })
        assertTrue(outcome.success, outcome.text)
    }

    /** Un mercredi à midi, sans donnée. */
    private fun viewModel(): NotificationsSettingsViewModel {
        debug("SET_TIME", "at" to "2027-01-06T12:00")
        debug("SEED", "scenario" to "fresh")
        return NotificationsSettingsViewModel(settings, today, clock, center, actions)
    }

    private suspend fun ReceiveTurbine<NotificationsSettingsState?>.awaitKinds(
        matches: (List<NotificationKind>) -> Boolean,
    ): TypicalDay {
        while (true) awaitItem()?.typicalDay?.takeIf { day -> matches(day.slots.map { it.kind }) }?.let { return it }
    }

    @Test
    fun `l'aperçu suit l'intensité et les types coupés`() = runBlocking {
        val viewModel = viewModel()
        viewModel.state.test {
            awaitKinds { it.size == 4 }

            actions.setIntensity(NotificationIntensity.INTENSE)
            val intense = awaitKinds { it.size == 6 }
            assertTrue(ANCHOR_READING in intense.slots.map { it.kind })
            assertEquals(LocalTime.of(22, 15), intense.slots.single { it.kind == WIND_DOWN }.at)

            actions.setKindEnabled(ANCHOR_READING, enabled = false)
            awaitKinds { ANCHOR_READING !in it }

            actions.setIntensity(NotificationIntensity.GENTLE)
            assertEquals(setOf(STREAK_SAVER, WIND_DOWN), awaitKinds { it.size == 2 }.slots.map { it.kind }.toSet())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `un canal coupé dans les réglages du téléphone est signalé`() {
        channels.create()
        assertEquals(emptyList(), access.blockedChannels())

        val manager = ApplicationProvider.getApplicationContext<Application>()
            .getSystemService(NotificationManager::class.java)
        manager.getNotificationChannel(SaimeChannel.STREAK.id).importance = NotificationManager.IMPORTANCE_NONE
        assertEquals(listOf(SaimeChannel.STREAK), access.blockedChannels())
    }
}
