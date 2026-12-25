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
import fr.saime.app.widget.today.RunQuickAction
import fr.saime.app.widget.today.TodayWidget
import fr.saime.domain.engine.day.QuickAction
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.PausePeriod
import fr.saime.domain.model.SportStepType
import fr.saime.domain.repo.PlayerRepository
import fr.saime.domain.repo.SettingsRepository
import fr.saime.domain.time.Clock
import fr.saime.domain.usecase.RefreshDay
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

    @Inject lateinit var widget: TodayWidget
    @Inject lateinit var settings: SettingsRepository
    @Inject lateinit var player: PlayerRepository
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

    private fun View.rings() = descriptions().filter { it.contains("\u00A0: ") }

    private suspend fun tap(action: QuickAction) {
        val callback: ActionCallback = RunQuickAction()
        callback.onAction(context, object : GlanceId {}, actionParametersOf(RunQuickAction.Action to action.name))
    }

    @Test
    fun `la journee entiere en 4x2`() = runTest {
        val view = view()
        assertEquals(listOf("0", "0/7", "+1\u00A0verre", "+1\u00A0chapitre", "Séance\u00A0faite"), view.texts())
        assertEquals(7, view.rings().size)
        assertTrue(view.descriptions().any { it.startsWith("La mascotte") })
    }

    @Test
    fun `en 4x1, ni mascotte ni texte de bouton`() = runTest {
        val view = view(height = 77)
        assertEquals(listOf("0", "0/7", "+", "+"), view.texts())
        assertEquals(7, view.rings().size)
        assertFalse(view.descriptions().any { it.startsWith("La mascotte") })
        assertContains(view.descriptions(), "Marquer la séance comme faite")
    }

    @Test
    fun `boutons et anneaux se décrivent une seule fois, sur un texte ou une image`() = runTest {
        tap(QuickAction.COMPLETE_SESSION)
        for (height in listOf(77, 168, 260)) {
            val leaves = view(height).all().filter { it !is ViewGroup }.mapNotNull { it.contentDescription?.toString() }
            assertEquals(leaves.distinct(), leaves, "$height")
            assertEquals(7, leaves.count { "\u00A0: " in it }, "$height")
            assertContains(leaves, "Ajouter un chapitre", "$height")
            // Séance faite : le texte suffit, sauf sans lui.
            assertEquals(height == 77, "Séance" in leaves, "$height")
        }
    }

    @Test
    fun `en 4x3, le compte est en toutes lettres`() = runTest {
        val view = view(height = 260)
        assertContains(view.texts(), "0/7 objectifs")
        assertEquals(7, view.rings().size)
    }

    @Test
    fun `chaque bouton enregistre son geste, qui compte comme une interaction`() = runTest {
        tap(QuickAction.ADD_GLASS)
        assertNotNull(player.get().lastOpenedAt)
        assertContains(view().rings(), "Hydratation\u00A0: 12\u00A0%")

        tap(QuickAction.ADD_CHAPTER)
        view().run {
            assertContains(rings(), "Lecture\u00A0: Atteint")
            assertContains(texts(), "1/7")
        }

        tap(QuickAction.COMPLETE_SESSION)
        view().run {
            assertContains(rings(), "Sport\u00A0: Atteint")
            assertContains(texts(), "2/7")
            assertContains(texts(), "Séance")
            assertFalse("Séance\u00A0faite" in texts())
        }
    }

    @Test
    fun `un verre d'une autre taille que d'habitude dit la sienne`() = runTest {
        assertContains(view().descriptions(), "Ajouter un verre de 25\u00A0cL")
        settings.update { it.copy(glassSizeMl = 330) }
        view().run {
            assertContains(texts(), "+33\u00A0cL")
            assertFalse("+1\u00A0verre" in texts())
            assertContains(descriptions(), "Ajouter un verre de 33\u00A0cL")
        }
    }

    @Test
    fun `en pause, la mention remplace le compte des objectifs dans chaque taille`() = runTest {
        settings.update { it.copy(pause = PausePeriod(clock.today(), until = null)) }
        refreshDay()
        for (height in listOf(77, 168, 260)) {
            val view = view(height)
            assertContains(view.texts(), "En pause")
            assertFalse(view.texts().any { "/7" in it }, "$height")
            assertFalse(view.descriptions().any { "pour valider" in it }, "$height")
        }
    }

    @Test
    fun `une mesure que Saime ne peut plus lire est signalee`() = runTest {
        // Sans Santé Connect dans l'environnement de test, ni les pas ni la nuit ne sont lisibles.
        val rings = view().rings()
        for (goal in listOf("Pas", "Sommeil", "Coucher")) assertContains(rings, "$goal\u00A0: Accès à rétablir")
        assertContains(rings, "Hydratation\u00A0: 0\u00A0%")
    }

    @Test
    fun `le compte s'accorde avec le nombre d'objectifs atteints`() = runTest {
        tap(QuickAction.ADD_CHAPTER)
        assertContains(view().descriptions(), "1 objectif atteint sur 7, 5 pour valider")
    }

    @Test
    fun `un jour de repos, la seance est cochee`() = runTest {
        val cycle = listOf(SportStepType.REST, SportStepType.CARDIO)
        settings.update { it.copy(sportCycle = it.sportCycle.copy(steps = cycle)) }
        assertContains(view().texts(), "Repos")
        assertFalse("Marquer la séance comme faite" in view().descriptions())
    }

    @Test
    fun `seuls les objectifs actifs ont un anneau et un bouton`() = runTest {
        settings.update { it.copy(enabledGoals = setOf(GoalId.STEPS, GoalId.WATER)) }
        assertEquals(2, view().rings().size)
        assertEquals(listOf("0", "0/2", "+1\u00A0verre"), view().texts())

        settings.update { it.copy(enabledGoals = emptySet()) }
        refreshDay()
        assertEquals(listOf("Aucun objectif actif."), view().texts())
    }
}
