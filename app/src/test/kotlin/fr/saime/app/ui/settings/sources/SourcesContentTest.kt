package fr.saime.app.ui.settings.sources

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.domain.engine.checkup.CheckFacts
import fr.saime.domain.engine.checkup.CheckIssue
import fr.saime.domain.engine.checkup.CheckItem
import fr.saime.domain.engine.checkup.Checkup
import fr.saime.domain.engine.checkup.WatchAppLink
import fr.saime.domain.time.FixedClock
import java.time.Duration
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "fr")
class SourcesContentTest {
    @get:Rule
    val compose = createComposeRule()

    private val clock = FixedClock("2026-12-25T15:00")
    private val healthy = CheckFacts(
        watchApp = WatchAppLink.CONNECTED,
        healthConnectAvailable = true,
        granted = CheckItem.entries.toSet(),
        lastData = mapOf(CheckItem.STEPS to clock.now() - Duration.ofHours(1)),
        watchReceivedAt = clock.now(),
        liveWatchRunning = true,
    )

    private var facts by mutableStateOf(healthy)
    private var checking by mutableStateOf(false)
    private var refused by mutableStateOf(false)
    private val clicks = mutableListOf<Any>()

    private fun show() = compose.setContent {
        SaimeTheme {
            val now = clock.now()
            SourcesContent(
                SourcesState(Checkup.of(facts, now), now.atZone(clock.zone()).toLocalDateTime(), clock.zone()),
                checking,
                refused,
                onVerify = { clicks += "vérifier" },
                onRepair = { clicks += it.item },
                onOpenGuide = { clicks += "guide" },
            )
        }
    }

    /** Les espaces insécables comptent comme des espaces. */
    private fun text(expected: String) = compose.onNode(
        SemanticsMatcher("texte « $expected »") { node ->
            node.config.getOrElse(SemanticsProperties.Text) { emptyList() }
                .any { it.text.replace(Regex("[\\u00A0\\u202F]"), " ") == expected }
        },
    )

    @Test
    fun `tout accordé, seul le démarrage automatique reste à vérifier`() {
        show()
        text("Tout est en ordre").assertExists()
        text("1 point reste à vérifier à la main.").assertExists()
        text("Vérifié à 15 h 00").assertExists()
        text("À vérifier à la main").assertExists()
        text("À corriger").assertDoesNotExist()
        compose.onAllNodesWithText("OK").assertCountEquals(CheckItem.entries.size - 1)
        text("Dernière donnée : aujourd'hui à 14 h 00").assertExists()
        compose.onAllNodesWithText("Aucune donnée reçue de ta montre").assertCountEquals(2)
    }

    @Test
    fun `un accès manquant s'explique et son bouton le répare`() {
        facts = healthy.copy(granted = healthy.granted - CheckItem.STEPS)
        show()
        text("1 point à corriger").assertExists()
        text("Je n'ai pas le droit de lire tes pas.").assertExists()
        compose.onNodeWithText("Autoriser").performScrollTo().performClick()

        refused = true
        compose.onNodeWithText("Ouvrir Santé Connect").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf<Any>(CheckItem.STEPS, CheckItem.STEPS), clicks) }
    }

    @Test
    fun `des pas non additionnés ne se confondent pas avec une absence de donnée`() {
        facts = healthy.copy(failures = mapOf(CheckItem.STEPS to CheckIssue.STEPS_NOT_COUNTED))
        show()
        compose.onNodeWithText("Santé Connect ne les additionne pas", substring = true).assertExists()
        text("Ouvrir Santé Connect").assertExists()
    }

    @Test
    fun `une montre silencieuse propose Mi Fitness et son guide`() {
        facts = healthy.copy(watchReceivedAt = clock.now() - Duration.ofDays(1))
        show()
        text("En retard").assertExists()
        text("Dernier envoi de ta montre : hier à 15 h 00").assertExists()
        text("Tout est en ordre").assertExists()
        compose.onNodeWithText("Ouvrir Mi Fitness").performScrollTo().performClick()
        compose.onNodeWithText("Guide Mi Fitness").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf<Any>(CheckItem.MI_FITNESS, "guide"), clicks) }

        facts = healthy.copy(watchApp = WatchAppLink.NOT_INSTALLED)
        text("Ouvrir Mi Fitness").assertDoesNotExist()
    }

    @Test
    fun `batterie restreinte, la veille prévient qu'elle peut manquer une visite`() {
        facts = healthy.copy(granted = healthy.granted - CheckItem.BATTERY)
        show()
        text("2 points à corriger").assertExists()
        compose.onNodeWithText("pas de compte à rebours ni d'alerte", substring = true).assertExists()
        compose.onNodeWithText("Je surveille ton temps d'écran en direct.").assertDoesNotExist()
    }

    @Test
    fun `une vérification en cours ne se relance pas`() {
        show()
        compose.onNodeWithText("Tout vérifier").performClick()
        checking = true
        compose.onNodeWithText("Vérification…").assertIsNotEnabled()
        compose.runOnIdle { assertEquals(listOf<Any>("vérifier"), clicks) }
    }
}
