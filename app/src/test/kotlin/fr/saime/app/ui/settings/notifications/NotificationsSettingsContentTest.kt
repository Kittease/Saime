package fr.saime.app.ui.settings.notifications

import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.saime.app.notif.SaimeChannel
import fr.saime.app.ui.nav.Route
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.NotificationIntensity
import fr.saime.domain.model.NotificationKind
import fr.saime.domain.model.Settings
import java.time.LocalTime
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "fr-rFR-w384dp-h800dp")
class NotificationsSettingsContentTest {
    @get:Rule
    val compose = createComposeRule()

    private val calls = mutableListOf<Any>()
    private var state by mutableStateOf(NotificationsSettingsState(Settings(), typicalDay = null))

    private fun show(block: SystemBlock? = null) = compose.setContent {
        SaimeTheme {
            NotificationsSettingsContent(
                state,
                block,
                NotificationsSettingsEvents(
                    onAllow = { calls += "autoriser" },
                    onOpenPhoneSettings = { calls += "réglages" },
                    onIntensity = { calls += it },
                    onKind = { kind, enabled -> calls += kind to enabled },
                    onQuietStart = { calls += it },
                    onOpen = { calls += it },
                ),
            )
        }
    }

    /** L'interrupteur d'un type : l'aperçu porte les mêmes noms. */
    private fun kind(name: String) = compose.onNode(hasText(name) and isToggleable())

    @Test
    fun `l'intensité choisie est sélectionnée, un appui en choisit une autre`() {
        show()
        compose.onNodeWithText("Standard · 4 par jour au plus").assertIsSelected()
        compose.onNodeWithText("Intense · 6 par jour au plus").performClick()
        assertEquals(listOf<Any>(NotificationIntensity.INTENSE), calls)
    }

    @Test
    fun `l'aperçu donne l'heure de chaque rappel, ou dit pourquoi il est vide`() {
        val slot = TypicalDay.Slot(NotificationKind.WIND_DOWN, LocalTime.of(22, 15))
        state = state.copy(typicalDay = TypicalDay(listOf(slot), paused = false))
        show()
        compose.onNode(hasText("22\u00A0h\u00A015") and hasText("Heure du coucher")).performScrollTo().assertIsDisplayed()

        state = state.copy(typicalDay = TypicalDay(emptyList(), paused = false))
        compose.onNodeWithText("Aucun rappel avec ces réglages").assertExists()

        state = state.copy(typicalDay = TypicalDay(emptyList(), paused = true))
        compose.onNodeWithText("Mode pause\u00A0: aucun rappel").assertExists()
    }

    @Test
    fun `un type se coupe, sauf si son objectif est déjà désactivé`() {
        val settings = Settings(enabledGoals = GoalId.entries.toSet() - GoalId.WATER)
        state = state.copy(
            settings = settings.copy(
                notifications = settings.notifications.copy(disabledKinds = setOf(NotificationKind.ANCHOR_SPORT)),
            ),
        )
        show()
        kind("Lecture").performScrollTo().assertIsOn().performClick()
        kind("Sport").performScrollTo().assertIsOff().performClick()
        kind("Retard sur l'eau").assertIsOff().assertIsNotEnabled()
        compose.onNodeWithText("Objectif Hydratation désactivé", substring = true).assertExists()
        assertEquals(
            listOf<Any>(NotificationKind.ANCHOR_READING to false, NotificationKind.ANCHOR_SPORT to true),
            calls,
        )
    }

    @Test
    fun `lever et coucher visé sont rappelés et mènent au rythme`() {
        show()
        compose.onNodeWithText("23\u00A0h\u00A000").performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("Changer\u00A0: Fin, à ton lever").performScrollTo().performClick()
        assertEquals(listOf<Any>(Route.GoalsSettings), calls)
    }

    @Test
    fun `un silence qui commence à l'heure du lever ne s'enregistre pas`() {
        var initial by mutableStateOf(LocalTime.of(7, 30))
        compose.setContent {
            SaimeTheme {
                key(initial) {
                    QuietStartEditor(initial, wakeTime = LocalTime.of(7, 30), onSave = { calls += it })
                }
            }
        }
        val save = compose.onNodeWithText("Enregistrer")
        save.assertIsNotEnabled()
        compose.onNodeWithText("il ne peut pas commencer à la même heure", substring = true).assertExists()

        initial = LocalTime.NOON
        save.assertIsNotEnabled()
        compose.onNodeWithText("Choisis une heure entre 18\u00A0h\u00A000 et 3\u00A0h\u00A000.").assertExists()

        initial = LocalTime.of(23, 0)
        compose.onNodeWithText("Silence de 23\u00A0h\u00A000 à 7\u00A0h\u00A030").assertExists()
        save.performScrollTo().assertIsEnabled().performClick()
        assertEquals(listOf<Any>(LocalTime.of(23, 0)), calls)
    }

    @Test
    fun `notifications bloquées - demander l'autorisation ou ouvrir les réglages`() {
        show(SystemBlock.All)
        compose.onNodeWithText("Tes notifications sont bloquées").assertIsDisplayed()
        compose.onNodeWithText("Autoriser les notifications").performClick()
        compose.onNodeWithText("Ouvrir les réglages du téléphone").performClick()
        assertEquals(listOf<Any>("autoriser", "réglages"), calls)
    }

    @Test
    fun `canaux coupés - ils sont nommés`() {
        show(SystemBlock.Channels(listOf(SaimeChannel.STREAK, SaimeChannel.RECAP)))
        compose.onNodeWithText("Série en danger, Bilan de la semaine", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Ouvrir les réglages du téléphone").performClick()
        assertEquals(listOf<Any>("réglages"), calls)
    }

    @Test
    fun `sans blocage, aucun avertissement`() {
        show()
        compose.onNodeWithText("Ouvrir les réglages du téléphone").assertDoesNotExist()
    }
}
