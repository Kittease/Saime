package fr.saime.app.ui.goal.sleep

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.domain.engine.sleep.NightCheck
import fr.saime.domain.engine.sleep.NightDay
import fr.saime.domain.engine.sleep.NightInput
import fr.saime.domain.engine.sleep.NightOrigin
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalProgress
import fr.saime.domain.model.GoalStatus
import java.time.LocalTime
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "fr")
class SleepScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val none = NightDay(null, null, null, null, fromWatch = false)
    private val watch = NightDay(LocalTime.of(22, 50), LocalTime.of(6, 40), 470, NightOrigin.WATCH, fromWatch = true)

    private fun progress(goal: GoalId, status: GoalStatus, value: Int, target: Int) =
        GoalProgress(goal, status, value.toDouble(), target.toDouble(), ratio = 0f, halfDone = false)

    private fun assertShown(vararg texts: String) =
        texts.forEach { compose.onNodeWithText(it, useUnmergedTree = true).assertExists() }

    private fun assertHidden(vararg texts: String) =
        texts.forEach { compose.onNodeWithText(it, useUnmergedTree = true).assertDoesNotExist() }

    @Test
    fun `la nuit, son origine et ses boutons suivent la donnée`() {
        var night by mutableStateOf(none)
        var progress by mutableStateOf(progress(GoalId.SLEEP_DURATION, GoalStatus.UNKNOWN, 0, 450))
        var today by mutableStateOf(true)
        compose.setContent {
            SaimeTheme { Column { NightContent(night, progress, today, onEdit = {}, onClear = {}) } }
        }
        assertShown("En attente de la montre", "Saisir la nuit", "Ta nuit de ce soir comptera pour demain.")

        night = watch
        progress = progress(GoalId.SLEEP_DURATION, GoalStatus.MET, 470, 450)
        assertShown("22\u00A0h\u00A050", "6\u00A0h\u00A040", "7\u00A0h\u00A050", "Montre", "20\u00A0min de plus que ta cible", "Corriger la nuit")
        assertHidden("En attente de la montre", "Reprendre la mesure de la montre")

        night = watch.copy(origin = NightOrigin.MANUAL)
        progress = progress(GoalId.BEDTIME, GoalStatus.MISSED, 750, 660)
        today = false
        assertShown("Saisie", "Reprendre la mesure de la montre", "1\u00A0h\u00A030 après l'heure visée")
        assertHidden("Ta nuit de ce soir comptera pour demain.", "Effacer la saisie")

        night = night.copy(fromWatch = false)
        progress = progress(GoalId.BEDTIME, GoalStatus.MET, 670, 660)
        assertShown("Effacer la saisie", "10\u00A0min après l'heure visée, dans ta marge")
    }

    @Test
    fun `sans accès aux nuits, la page le dit et mène aux autorisations, saisie toujours possible`() {
        var night by mutableStateOf(none)
        var restored = 0
        compose.setContent {
            SaimeTheme {
                Column {
                    NightContent(
                        night,
                        progress(GoalId.SLEEP_DURATION, GoalStatus.UNKNOWN, 0, 450),
                        isToday = true,
                        onEdit = {},
                        onClear = {},
                        onRestoreAccess = { restored++ },
                    )
                }
            }
        }
        assertShown("Aucun accès à ton sommeil", "Saisir la nuit")
        assertHidden("En attente de la montre")
        compose.onNodeWithText("Autorisations et sources").performClick()
        assertEquals(1, restored)

        // La nuit déjà reçue reste affichée : c'est la prochaine qui manquerait.
        night = watch
        assertShown("Aucun accès à ton sommeil", "7\u00A0h\u00A050", "Montre")
    }

    @Test
    fun `une saisie incohérente dit pourquoi et ne s'enregistre pas`() {
        var result by mutableStateOf<NightCheck>(NightCheck.Valid(440))
        val input = NightInput(LocalTime.of(23, 40), LocalTime.of(7, 0))
        val saved = mutableListOf<NightInput>()
        compose.setContent {
            SaimeTheme {
                NightEditor(known = false, input, check = { result }, onSave = { saved += it })
            }
        }
        assertShown("23\u00A0h\u00A040", "7\u00A0h\u00A000", "7\u00A0h\u00A020 de sommeil")
        compose.onNodeWithText("Enregistrer").performScrollTo().assertIsEnabled().performClick()
        assertEquals(listOf(input), saved)

        mapOf(
            NightCheck.Invalid.WAKE_BEFORE_BEDTIME to "Le réveil doit être après le coucher.",
            NightCheck.Invalid.TOO_LONG to "Plus de 16\u00A0h de sommeil\u00A0: vérifie les deux heures.",
            NightCheck.Invalid.NOT_OVER to "Cette heure de réveil n'est pas encore passée.",
        ).forEach { (invalid, message) ->
            result = invalid
            assertShown(message)
            compose.onNodeWithText("Enregistrer").assertIsNotEnabled()
        }
    }
}
