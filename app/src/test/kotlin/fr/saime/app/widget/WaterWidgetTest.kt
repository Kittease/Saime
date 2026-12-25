package fr.saime.app.widget

import android.app.AlarmManager
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.action.actionParametersOf
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.compose
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.Configuration
import androidx.work.Worker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import fr.saime.app.data.usage.NoUsageAccess
import fr.saime.app.sync.TodayStateHolder
import fr.saime.app.widget.water.AddGlass
import fr.saime.app.widget.water.WaterWidget
import fr.saime.app.widget.water.WaterWidgetReceiver
import fr.saime.domain.model.GoalId
import fr.saime.domain.repo.PlayerRepository
import fr.saime.domain.repo.SettingsRepository
import fr.saime.domain.time.Clock
import fr.saime.domain.usecase.RefreshDay
import fr.saime.domain.usecase.WaterActions
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager.ScheduledAlarm

/** Le widget Verre d'eau et le socle, sur le vrai graphe Hilt : ce qu'il affiche, son bouton, son passage à minuit. */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
@Config(application = HiltTestApplication::class, qualifiers = "fr")
class WaterWidgetTest {
    @get:Rule
    val hilt = HiltAndroidRule(this)

    @get:Rule
    val noUsageAccess = NoUsageAccess()

    @Inject lateinit var widget: WaterWidget
    @Inject lateinit var widgets: SaimeWidgets
    @Inject lateinit var water: WaterActions
    @Inject lateinit var settings: SettingsRepository
    @Inject lateinit var player: PlayerRepository
    @Inject lateinit var today: TodayStateHolder
    @Inject lateinit var refreshDay: RefreshDay
    @Inject lateinit var clock: Clock

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val alarms = shadowOf(context.getSystemService(AlarmManager::class.java))

    @Before
    fun inject() = hilt.inject()

    private suspend fun view(): View =
        widget.compose(context, size = DpSize(144.dp, 77.dp)).apply(context, FrameLayout(context))

    private suspend fun shown(): List<String> = view().texts()

    private fun View.described(): List<View> = listOfNotNull(takeIf { it.contentDescription != null }) +
        if (this is ViewGroup) (0 until childCount).flatMap { getChildAt(it).described() } else emptyList()

    private fun View.texts(): List<String> = when (this) {
        is TextView -> listOf(text.toString().replace('\u00A0', ' '))
        is ViewGroup -> (0 until childCount).flatMap { getChildAt(it).texts() }
        else -> emptyList()
    }

    /**
     * Pose le widget. Glance le redessine dans un travail WorkManager qui durerait plus que le test, puis échouerait
     * dans le suivant, sa base fermée : le travail est bien demandé, mais ne fait rien. [shown] dessine sans lui.
     */
    private fun place() {
        val idle = object : WorkerFactory() {
            override fun createWorker(context: Context, className: String, parameters: WorkerParameters) =
                IdleWorker(context, parameters)
        }
        WorkManagerTestInitHelper.initializeTestWorkManager(
            context,
            Configuration.Builder()
                .setWorkerFactory(idle)
                .setExecutor(SynchronousExecutor())
                .setTaskExecutor(SynchronousExecutor())
                .build(),
        )
        val manager = shadowOf(AppWidgetManager.getInstance(context))
        manager.addBoundWidget(
            1,
            AppWidgetProviderInfo().apply {
                provider = ComponentName(context, WaterWidgetReceiver::class.java)
            },
        )
    }

    @Test
    fun `dans un processus neuf, il calcule d'abord la journée`() = runTest {
        assertNull(today.state.value)
        assertEquals(listOf("Eau", "0 / 2 L", "+25 cL"), shown())
        assertNotNull(today.state.value)
    }

    @Test
    fun `il montre l'eau du jour, puis que la cible est atteinte`() = runTest {
        repeat(5) { water.addGlass() }
        assertEquals(listOf("Eau", "1,25 L / 2 L", "+25 cL"), shown())

        repeat(3) { water.addGlass() }
        assertEquals(listOf("Atteint", "2 L / 2 L", "+25 cL"), shown())

        water.addGlass()
        assertEquals(listOf("Atteint", "2,25 L / 2 L", "+25 cL"), shown())
    }

    @Test
    fun `sous un litre, l'eau s'écrit comme dans l'application`() = runTest {
        repeat(3) { water.addGlass() }
        assertContains(shown(), "75 cL / 2 L")
    }

    @Test
    fun `la description du bouton est sur son texte, jamais sur un conteneur`() = runTest {
        val described = view().described()
        assertEquals(listOf("Ajouter un verre de 25 cL"), described.map { it.contentDescription.toString().replace('\u00A0', ' ') })
        assertEquals("+25 cL", (described.single() as TextView).text.toString().replace('\u00A0', ' '))
    }

    @Test
    fun `le bouton suit la taille du verre`() = runTest {
        settings.update { it.copy(glassSizeMl = 330) }
        assertContains(shown(), "+33 cL")
    }

    @Test
    fun `objectif désactivé, il n'y a plus de bouton`() = runTest {
        settings.update { it.copy(enabledGoals = it.enabledGoals - GoalId.WATER) }
        assertEquals(listOf("Objectif désactivé"), shown())
    }

    @Test
    fun `le bouton ajoute un verre et compte comme une interaction`() = runTest {
        place()
        val callback: ActionCallback = AddGlass()
        callback.onAction(context, GlanceAppWidgetManager(context).getGlanceIdBy(1), actionParametersOf())

        assertContains(shown(), "25 cL / 2 L")
        assertNotNull(player.get().lastOpenedAt)
    }

    @Test
    fun `un widget posé passe à la nouvelle journée à minuit`() = runTest {
        refreshDay()
        assertEquals(emptyList(), alarms.scheduledAlarms.filter { it.isMidnight() })

        place()
        assertTrue(widgets.anyPlaced())
        assertEquals(emptyList(), refreshDay().listenerFailures)

        val alarm = alarms.scheduledAlarms.single { it.isMidnight() }
        assertEquals(AlarmManager.RTC, alarm.type)
        val midnight = clock.today().plusDays(1).atStartOfDay(clock.zone()).toInstant()
        val late = Duration.between(midnight, Instant.ofEpochMilli(alarm.triggerAtMs))
        assertTrue(late in Duration.ZERO..Duration.ofSeconds(2), "$late")
    }

    private fun ScheduledAlarm.isMidnight() =
        shadowOf(operation).savedIntent.component?.className == MidnightReceiver::class.java.name

    private class IdleWorker(context: Context, parameters: WorkerParameters) : Worker(context, parameters) {
        override fun doWork(): Result = Result.success()
    }
}
