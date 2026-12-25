package fr.saime.app.ui.journey.badges

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.icon
import fr.saime.domain.engine.badge.BadgeProgress
import fr.saime.domain.engine.badge.BadgeResult
import fr.saime.domain.engine.badge.definition
import fr.saime.domain.model.BadgeId
import fr.saime.domain.model.EarnedBadge
import java.time.LocalDate
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BadgesSectionTest {

    @get:Rule
    val compose = createComposeRule()

    /** Dans une liste paresseuse, comme sur l'écran Parcours. */
    private fun show(vararg earned: EarnedBadge) {
        val progress = (BadgeId.entries - earned.map { it.badge }.toSet()).associateWith {
            BadgeProgress(0, it.definition.target, it.definition.unit)
        } + (BadgeId.WELL_HYDRATED to BadgeProgress(4, 7, "jours"))
        compose.setContent {
            SaimeTheme(reducedMotion = true) {
                LazyColumn { item { BadgesSection(BadgeResult(earned.toList(), emptyList(), progress)) } }
            }
        }
    }

    @Test
    fun `chaque badge a son propre symbole`() {
        assertEquals(BadgeId.entries.size, BadgeId.entries.map { it.icon }.toSet().size)
    }

    @Test
    fun `un badge obtenu montre sa date et les autres leur progression`() {
        show(EarnedBadge(BadgeId.STREAK_3, LocalDate.of(2026, 12, 1)))
        compose.onNodeWithText("1 sur 18").assertExists()
        compose.onNodeWithText("Première pousse")
            .assert(hasText("1er décembre"))
            .assert(hasStateDescription("Obtenu"))
        compose.onNodeWithText("Bien hydraté")
            .assert(hasText("4/7 jours"))
            .assert(hasStateDescription("À obtenir"))
    }

    @Test
    fun `sans aucun badge les dix-huit sont a obtenir`() {
        show()
        compose.onNodeWithText("0 sur 18").assertExists()
        BadgeId.entries.forEach {
            compose.onNodeWithText(it.definition.name).assert(hasStateDescription("À obtenir"))
        }
    }

    @Test
    fun `toucher un badge a obtenir montre sa condition`() {
        show()
        compose.onNodeWithText("Bien hydraté").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Atteins ton objectif d'hydratation 7 jours d'affilée.").assertExists()
    }

    @Test
    fun `la fiche d'un badge obtenu donne sa date avec l'annee`() {
        show(EarnedBadge(BadgeId.STREAK_3, LocalDate.of(2026, 12, 1)))
        compose.onNodeWithText("Première pousse").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Obtenu le 1er décembre 2026").assertExists()
    }
}
