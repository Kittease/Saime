package fr.saime.app.ui.goal

import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import dagger.Component
import dagger.Module
import dagger.Provides
import dagger.hilt.migration.DisableInstallInCheck
import dagger.multibindings.IntoMap
import fr.saime.app.ui.nav.AppNavigator
import fr.saime.app.ui.nav.Route
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.domain.model.GoalId
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Graphe Dagger à part, où seule l'hydratation fournit son écran : le vrai graphe changera avec chaque objectif. */
@Component(modules = [GoalDetailModule::class, WaterOnlyModule::class])
interface WaterOnlyComponent {
    fun registry(): GoalDetailRegistry
}

@Module
@DisableInstallInCheck
object WaterOnlyModule {
    @Provides
    @IntoMap
    @GoalKey(GoalId.WATER)
    fun water(): GoalDetailScreen = GoalDetailScreen { goal, _ -> Text("écran fourni pour $goal") }
}

@RunWith(AndroidJUnit4::class)
class GoalDetailRegistryTest {

    @get:Rule
    val compose = createComposeRule()

    private val registry = DaggerWaterOnlyComponent.create().registry()

    private object NoNavigation : AppNavigator {
        override fun open(route: Route) = Unit
        override fun back() = Unit
    }

    @Test
    fun `le registre rend l'ecran fourni, et l'ecran par defaut pour les autres objectifs`() {
        var goal by mutableStateOf(GoalId.WATER)
        compose.setContent {
            SaimeTheme { registry.screenFor(goal).Content(goal, NoNavigation) }
        }
        compose.onNodeWithText("écran fourni pour WATER").assertIsDisplayed()

        val defaultTitles = mapOf(
            GoalId.STEPS to "Pas",
            GoalId.SCREEN_TIME to "Temps d'écran",
            GoalId.READING to "Lecture",
            GoalId.SPORT to "Sport",
            GoalId.SLEEP_DURATION to "Sommeil",
            GoalId.BEDTIME to "Coucher",
        )
        defaultTitles.forEach { (other, title) ->
            goal = other
            compose.waitForIdle()
            compose.onNodeWithText(title).assertIsDisplayed()
            compose.onNodeWithText("écran fourni pour $other").assertDoesNotExist()
        }
    }
}
