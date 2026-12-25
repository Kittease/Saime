package fr.saime.app.ui.nav

import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import fr.saime.app.MainActivity
import fr.saime.domain.repo.SettingsRepository
import javax.inject.Inject
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Garde d'accueil dans la vraie application ; l'onglet Parcours sert de repère de la barre d'onglets. */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
@Config(application = HiltTestApplication::class)
class SaimeAppTest {

    @get:Rule(order = 0)
    val hilt = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val compose = createEmptyComposeRule()

    @Inject lateinit var settings: SettingsRepository

    @Before
    fun inject() = hilt.inject()

    private fun setOnboardingDone(done: Boolean) = runBlocking {
        settings.update { it.copy(onboardingDone = done) }
    }

    private fun awaitTabs(shown: Boolean) = compose.waitUntil(5_000) {
        val nodes = compose.onAllNodesWithText("Parcours").fetchSemanticsNodes()
        nodes.isNotEmpty() == shown
    }

    @Test
    fun `les onglets n'apparaissent qu'une fois l'accueil termine`() {
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.waitForIdle()
            compose.onNodeWithText("Parcours").assertDoesNotExist()
            setOnboardingDone(true)
            awaitTabs(shown = true)
            setOnboardingDone(false)
            awaitTabs(shown = false)
        }
    }

    @Test
    fun `l'accueil termine, l'application s'ouvre sur les onglets`() {
        setOnboardingDone(true)
        ActivityScenario.launch(MainActivity::class.java).use { awaitTabs(shown = true) }
    }
}
