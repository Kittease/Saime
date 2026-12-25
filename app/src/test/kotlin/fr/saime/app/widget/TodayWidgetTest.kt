package fr.saime.app.widget

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.action.actionParametersOf
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.compose
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import fr.saime.app.data.usage.NoUsageAccess
import fr.saime.app.widget.today.RunQuickAction
import fr.saime.app.widget.today.TodayWidget
import fr.saime.domain.engine.day.QuickAction
import fr.saime.domain.model.DayOutcome
import fr.saime.domain.model.DaySummary
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalProgress
import fr.saime.domain.model.GoalStatus
import fr.saime.domain.model.PausePeriod
import fr.saime.domain.model.SportStepType
import fr.saime.domain.repo.DayRepository
import fr.saime.domain.repo.PlayerRepository
import fr.saime.domain.repo.SettingsRepository
import fr.saime.domain.time.Clock
import fr.saime.domain.usecase.RefreshDay
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale
import javax.inject.Inject
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Le widget Aujourd'hui, sur le vrai graphe Hilt : ce qu'il affiche dans chaque taille, et ses trois boutons. */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
@Config(application = HiltTestApplication::class, qualifiers = "fr")
class TodayWidgetTest {
    @get:Rule
    val hilt = HiltAndroidRule(this)

    @get:Rule
    val noUsageAccess = NoUsageAccess()

    @Inject lateinit var widget: TodayWidget
    @Inject lateinit var settings: SettingsRepository
    @Inject lateinit var player: PlayerRepository
    @Inject lateinit var days: DayRepository
    @Inject lateinit var refreshDay: RefreshDay
    @Inject lateinit var clock: Clock

    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Before
    fun inject() = hilt.inject()

    private suspend fun view(height: Int = 168): View =
        widget.compose(context, size = DpSize(324.dp, height.dp)).apply(context, FrameLayout(context))

    private fun View.all(): List<View> =
        listOf(this) + if (this is ViewGroup) (0 until childCount).flatMap { getChildAt(it).all() } else emptyList()

    private fun View.texts() = all().filterIsInstance<TextView>().map { it.text.toString() }

    private fun View.descriptions() = all().mapNotNull { it.contentDescription?.toString() }

    private fun View.measures() = descriptions().filter { d -> listOf("Pas", "Temps d'écran", "Sommeil", "Coucher").any { d.startsWith("$it\u00A0: ") } }

    private fun View.week() = descriptions().filter { d -> DAYS.any { d.startsWith("$it\u00A0: ") } }

    private suspend fun tap(action: QuickAction) {
        val callback: ActionCallback = RunQuickAction()
        callback.onAction(context, object : GlanceId {}, actionParametersOf(RunQuickAction.Action to action.name))
    }

    /** Une journée passée et clôturée, il y a [ago] jours. */
    private fun past(ago: Long, met: Int, paused: Boolean = false): DaySummary {
        val goals = GoalId.entries.mapIndexed { index, goal ->
            GoalProgress(goal, if (index < met) GoalStatus.MET else GoalStatus.MISSED, 0.0, 1.0, 0f, halfDone = false)
        }
        return DaySummary(
            clock.today().minusDays(ago), goals, met, goals.size, threshold = 5, closed = true, paused, DayOutcome.IN_PROGRESS, xp = 0,
        )
    }

    /** Remplace l'historique par ces journées, la première étant la plus ancienne. */
    private suspend fun history(vararg past: DaySummary) {
        settings.update { it.copy(startDate = past.first().date) }
        // Des journées déjà jugées avec le coucher de leur propre soirée.
        player.update { it.copy(bedtimeShiftedOn = past.first().date) }
        days.save(past.toList())
        refreshDay()
    }

    @Test
    fun `la journee entiere en 4x2`() = runTest {
        val view = view()
        val initials = (6L downTo 1L).map { clock.today().minusDays(it).dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.FRENCH) }
        assertEquals(
            listOf("0", "Encore 5") + initials +
                listOf("Cardio", "Sport", "0", "chapitre", "0\u00A0L", "sur 2\u00A0L") + listOf("Accès", "Accès", "Accès", "Accès"),
            view.texts(),
        )
        assertEquals(4, view.measures().size)
        assertTrue(view.descriptions().any { it.startsWith("La mascotte") })
        assertContains(view.descriptions(), "0 objectif atteint sur 7, 5 pour valider")
    }

    @Test
    fun `en 4x1, ni mesures ni jours passes, mais l'acces manquant est signale`() = runTest {
        val view = view(height = 77)
        assertEquals(listOf("0", "Encore 5", "Cardio", "Sport", "0", "chapitre", "0\u00A0L", "Eau"), view.texts())
        assertEquals(emptyList(), view.measures() + view.week())
        assertContains(view.descriptions(), "Accès à rétablir")
        assertTrue(view.descriptions().any { it.startsWith("La mascotte") })
    }

    @Test
    fun `sport, lecture, eau dans chaque taille`() = runTest {
        val buttons = listOf("Marquer la séance comme faite", "Ajouter un chapitre", "Ajouter un verre de 25\u00A0cL")
        for (height in HEIGHTS) assertEquals(buttons, view(height).descriptions().filter { it in buttons }, "$height")
    }

    @Test
    fun `une description n'est posee que sur un texte ou une image, une seule fois`() = runTest {
        tap(QuickAction.ADD_CHAPTER)
        for (height in HEIGHTS) {
            val leaves = view(height).all().filter { it !is ViewGroup }.mapNotNull { it.contentDescription?.toString() }
            assertEquals(leaves.distinct(), leaves, "$height")
            assertEquals(leaves, view(height).descriptions(), "$height")
        }
    }

    @Test
    fun `chaque bouton enregistre son geste, qui compte comme une interaction`() = runTest {
        tap(QuickAction.ADD_GLASS)
        assertNotNull(player.get().lastOpenedAt)
        assertContains(view().texts(), "25\u00A0cL")

        tap(QuickAction.ADD_CHAPTER)
        view().run {
            assertContains(texts(), "Encore 4")
            assertContains(descriptions(), "1 objectif atteint sur 7, 5 pour valider")
        }

        tap(QuickAction.COMPLETE_SESSION)
        view().run {
            assertContains(texts(), "Encore 3")
            assertFalse("Marquer la séance comme faite" in descriptions())
        }
    }

    @Test
    fun `chapitre s'accorde avec le nombre`() = runTest {
        fun View.reading() = texts().run { indexOfFirst { it.startsWith("chapitre") }.let { get(it - 1) to get(it) } }
        for (expected in listOf("0" to "chapitre", "1" to "chapitre", "2" to "chapitres", "3" to "chapitres")) {
            for (height in HEIGHTS) assertEquals(expected, view(height).reading(), "$height")
            tap(QuickAction.ADD_CHAPTER)
        }
    }

    @Test
    fun `validee, puis parfaite`() = runTest {
        settings.update { it.copy(enabledGoals = setOf(GoalId.READING, GoalId.SPORT, GoalId.WATER), validationThreshold = 2) }
        tap(QuickAction.ADD_CHAPTER)
        for (height in HEIGHTS) assertContains(view(height).texts(), "Encore 1", "$height")
        tap(QuickAction.COMPLETE_SESSION)
        for (height in HEIGHTS) view(height).texts().run {
            assertContains(this, "Validée", "$height")
            assertEquals("1", first(), "la série, $height")
        }
        repeat(8) { tap(QuickAction.ADD_GLASS) }
        for (height in HEIGHTS) assertContains(view(height).texts(), "Parfaite", "$height")
        assertContains(view().texts(), "2\u00A0L")
    }

    @Test
    fun `un verre d'une autre taille que d'habitude dit la sienne`() = runTest {
        settings.update { it.copy(glassSizeMl = 330) }
        tap(QuickAction.ADD_GLASS)
        view().run {
            assertContains(texts(), "33\u00A0cL")
            assertContains(descriptions(), "Ajouter un verre de 33\u00A0cL")
        }
    }

    @Test
    fun `en pause, rien ne manque pour valider`() = runTest {
        settings.update { it.copy(pause = PausePeriod(clock.today(), until = null)) }
        refreshDay()
        for (height in HEIGHTS) {
            val view = view(height)
            assertContains(view.texts(), "En pause")
            assertFalse(view.texts().any { "Encore" in it }, "$height")
            assertFalse(view.descriptions().any { "pour valider" in it }, "$height")
        }
    }

    @Test
    fun `une mesure que Saime ne peut plus lire est signalee`() = runTest {
        // Sans Santé Connect dans l'environnement de test, ni les pas ni la nuit ne sont lisibles.
        for (goal in listOf("Pas", "Sommeil", "Coucher")) assertContains(view().measures(), "$goal\u00A0: Accès à rétablir")
    }

    @Test
    fun `un jour de repos, la seance est cochee`() = runTest {
        val cycle = listOf(SportStepType.REST, SportStepType.CARDIO)
        settings.update { it.copy(sportCycle = it.sportCycle.copy(steps = cycle)) }
        assertContains(view().texts(), "Repos")
        assertFalse("Marquer la séance comme faite" in view().descriptions())
    }

    @Test
    fun `les six jours passes, du plus ancien a hier`() = runTest {
        history(past(5, met = 7), past(4, met = 0), past(3, met = 5), past(2, met = 0, paused = true), past(1, met = 0))
        fun name(ago: Long) = clock.today().minusDays(ago).dayOfWeek.getDisplayName(TextStyle.FULL, Locale.FRENCH)
        val expected = listOf("Avant Saime", "Parfaite", "Gel utilisé", "Validée", "Pause", "Ratée")
            .mapIndexed { index, outcome -> "${name(6L - index)}\u00A0: $outcome" }
        for (height in listOf(168, 260)) assertEquals(expected, view(height).week(), "$height")
    }

    @Test
    fun `une serie a trois chiffres s'affiche en entier`() = runTest {
        history(*(128L downTo 1L).map { past(it, met = 5) }.toTypedArray())
        for (height in HEIGHTS) assertEquals("128", view(height).texts().first(), "$height")
    }

    @Test
    fun `seuls les objectifs actifs ont une mesure ou un bouton`() = runTest {
        settings.update { it.copy(enabledGoals = setOf(GoalId.STEPS, GoalId.WATER)) }
        view().run {
            assertEquals(1, measures().size)
            assertContains(texts(), "Encore 2")
            assertFalse(texts().any { it == "Sport" || it.startsWith("chapitre") })
        }
        for (only in listOf(GoalId.STEPS, GoalId.WATER)) {
            settings.update { it.copy(enabledGoals = setOf(only)) }
            refreshDay()
            for (height in HEIGHTS) assertContains(view(height).texts(), "Encore 1", "$only, $height")
        }

        settings.update { it.copy(enabledGoals = emptySet()) }
        refreshDay()
        assertEquals(listOf("Aucun objectif actif."), view().texts())
    }

    private companion object {
        /** 4×1, 4×2, 4×3. */
        val HEIGHTS = listOf(77, 168, 260)
        val DAYS = DayOfWeek.entries.map { it.getDisplayName(TextStyle.FULL, Locale.FRENCH) }
    }
}
