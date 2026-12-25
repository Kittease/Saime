package fr.saime.app.ui.journey

import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.saime.app.sync.TodayStateHolder
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.domain.model.Entry
import fr.saime.domain.model.EntryKeys
import fr.saime.domain.model.EntrySource
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.Settings
import fr.saime.domain.repo.InMemoryDayRepository
import fr.saime.domain.repo.InMemoryEntryRepository
import fr.saime.domain.repo.InMemoryPlayerRepository
import fr.saime.domain.repo.InMemorySettingsRepository
import fr.saime.domain.time.FixedClock
import fr.saime.domain.usecase.RefreshDay
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** L'écran sur un vrai rafraîchissement : six journées à 5/7 depuis le 28 novembre, puis le 4 décembre à 1/7. */
@RunWith(AndroidJUnit4::class)
class JourneyScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val start = LocalDate.of(2026, 11, 28)
    private val clock = FixedClock("2026-12-04T10:00")
    private val settings = InMemorySettingsRepository()
    private val entries = InMemoryEntryRepository()
    private val days = InMemoryDayRepository()
    private val refreshDay =
        RefreshDay(clock, settings, entries, days, InMemoryPlayerRepository(), emptySet(), emptySet())
    private var openedRecap: LocalDate? = null

    @Before
    fun show() {
        runBlocking {
            settings.update { Settings(onboardingDone = true, startDate = start, streakCommitmentDays = 14) }
            repeat(6) { validate(start.plusDays(it.toLong())) }
            add(GoalId.STEPS, LocalDate.of(2026, 12, 4), 12_000)
            refreshDay()
        }
        val viewModel = JourneyViewModel(TodayStateHolder(refreshDay), settings, days)
        compose.setContent {
            SaimeTheme(reducedMotion = true) {
                val state by viewModel.state.collectAsStateWithLifecycle()
                state?.let {
                    JourneyContent(it, viewModel::showPreviousMonth, viewModel::showNextMonth, { openedRecap = it.weekStart })
                }
            }
        }
        compose.waitUntil(5_000) { viewModel.state.value != null }
    }

    private suspend fun add(goal: GoalId, date: LocalDate, value: Int, key: String? = null) {
        val at = date.atTime(8, 0).atZone(clock.zone()).toInstant()
        entries.put(Entry(0, goal, date, at, value.toDouble(), EntrySource.DEBUG, key))
    }

    /** Tout sauf l'hydratation et le coucher. */
    private suspend fun validate(date: LocalDate) {
        add(GoalId.STEPS, date, 10_500, EntryKeys.DAY)
        add(GoalId.SCREEN_TIME, date, 8, "com.instagram.android")
        add(GoalId.READING, date, 1)
        add(GoalId.SPORT, date, 30)
        add(GoalId.SLEEP_DURATION, date, 460, EntryKeys.NIGHT)
    }

    private fun scrollTo(text: String) =
        compose.onNode(hasScrollAction()).performScrollToNode(hasText(text, substring = true))

    @Test
    fun `serie, prochain gel et engagement`() {
        scrollTo("Encore 1\u00A0jour avant un gel").assertExists()
        compose.onNodeWithText("Engagement\u00A0: 14\u00A0jours").assertExists()
        compose.onNodeWithText("6 sur 14").assertExists()
    }

    @Test
    fun `toucher un jour montre ses objectifs`() {
        scrollTo("Décembre 2026")
        compose.onNodeWithContentDescription("Mercredi 2 décembre\u00A0: Validée").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("5 objectifs sur 7").assertExists()
        compose.onNodeWithText("Instagram\u00A0: 8\u00A0min · cible 15\u00A0min", substring = true).assertExists()
        // La nuit n'a pas d'heure de coucher : ce n'est pas un coucher à midi.
        compose.onNodeWithText("Aucune mesure reçue", substring = true).assertExists()
    }

    @Test
    fun `navigation entre les mois`() {
        scrollTo("Décembre 2026")
        compose.onNodeWithContentDescription("Mois suivant").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Mois précédent").performClick()
        compose.waitUntil(5_000) {
            runCatching { compose.onNodeWithText("Novembre 2026").assertExists() }.isSuccess
        }
        compose.onNodeWithContentDescription("Mois précédent").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Vendredi 27 novembre\u00A0: Avant Saime").assertExists()
        compose.onNodeWithContentDescription("Samedi 28 novembre\u00A0: Validée").assertExists()
        compose.onNodeWithContentDescription("Mois suivant").performClick()
        compose.waitUntil(5_000) {
            runCatching { compose.onNodeWithText("Décembre 2026").assertExists() }.isSuccess
        }
    }

    @Test
    fun `un bilan passe s'ouvre`() {
        // Le vendredi 4 décembre, seule la semaine du 23 au 29 novembre est terminée.
        scrollTo("Du 23 novembre au 29 novembre")
        compose.onNodeWithText("Du 23 novembre au 29 novembre", substring = true).performClick()
        compose.waitForIdle()
        assertEquals(LocalDate.of(2026, 11, 23), openedRecap)
    }
}
