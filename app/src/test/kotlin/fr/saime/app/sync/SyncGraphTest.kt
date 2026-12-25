package fr.saime.app.sync

import android.content.Context
import androidx.hilt.work.HiltWorkerFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.ListenableWorker
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import fr.saime.app.data.usage.NoUsageAccess
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.SportStepType
import fr.saime.domain.repo.PlayerRepository
import fr.saime.domain.usecase.ActionResult
import fr.saime.domain.usecase.NightActions
import fr.saime.domain.usecase.ReadingActions
import fr.saime.domain.usecase.RefreshDay
import fr.saime.domain.usecase.RewardActions
import fr.saime.domain.usecase.SportActions
import fr.saime.domain.usecase.WaterActions
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Provider
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Le vrai graphe Hilt, sur les vrais dépôts : les actions, l'état du jour et le travail périodique. */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
@Config(application = HiltTestApplication::class)
class SyncGraphTest {
    @get:Rule
    val hilt = HiltAndroidRule(this)

    @get:Rule
    val noUsageAccess = NoUsageAccess()

    @Inject lateinit var refreshDay: Provider<RefreshDay>
    @Inject lateinit var today: TodayStateHolder
    @Inject lateinit var water: WaterActions
    @Inject lateinit var reading: ReadingActions
    @Inject lateinit var sport: SportActions
    @Inject lateinit var night: NightActions
    @Inject lateinit var rewards: RewardActions
    @Inject lateinit var player: PlayerRepository
    @Inject lateinit var workerFactory: HiltWorkerFactory

    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Before
    fun inject() = hilt.inject()

    @Test
    fun `une seule instance de RefreshDay est partagée`() {
        assertSame(refreshDay.get(), refreshDay.get())
    }

    @Test
    fun `chaque action met à jour l'état du jour`() = runTest {
        assertNull(today.state.value)

        water.addGlass()
        reading.addChapter()
        sport.addSession(SportStepType.CARDIO, durationMinutes = 30)
        night.saveNight(sleepMinutes = 480)

        val state = assertNotNull(today.state.value)
        assertEquals(
            mapOf(GoalId.WATER to 250.0, GoalId.READING to 1.0, GoalId.SPORT to 1.0, GoalId.SLEEP_DURATION to 480.0),
            state.today.goals.filter { it.value > 0 }.associate { it.goal to it.value },
        )
        assertEquals(state.player, player.get())

        val seen = state.player.pendingCelebrations.first().key
        assertIs<ActionResult.Applied>(rewards.markCelebrationSeen(seen))
        assertEquals(state.player.pendingCelebrations.drop(1), today.state.value?.player?.pendingCelebrations)
    }

    @Test
    fun `le travail périodique rafraîchit la journée`() = runTest {
        val worker = TestListenableWorkerBuilder<SyncWorker>(context).setWorkerFactory(workerFactory).build()

        assertEquals(ListenableWorker.Result.success(), worker.doWork())

        assertNotNull(today.state.value)
        // Un passage en arrière-plan n'est pas une interaction de l'utilisateur.
        assertNull(player.get().lastOpenedAt)
    }

    @Test
    fun `le travail est programmé une seule fois, toutes les 15 minutes`() {
        WorkManagerTestInitHelper.initializeTestWorkManager(context)

        SyncWorker.schedule(context)
        val first = scheduled().single()
        SyncWorker.schedule(context)

        assertEquals(first.id, scheduled().single().id)
        assertEquals(TimeUnit.MINUTES.toMillis(15), first.periodicityInfo?.repeatIntervalMillis)
    }

    private fun scheduled(): List<WorkInfo> =
        WorkManager.getInstance(context).getWorkInfosForUniqueWork(SyncWorker.UNIQUE_NAME).get()
}
