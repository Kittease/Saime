package fr.saime.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import fr.saime.domain.model.GoalId
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test

class SaimeColorsTest {

    private fun SaimeColors.fromDesign() =
        listOf(background, surface, text, sprout, sproutDeep, coral, sun, outline)

    private fun colors(vararg rgb: Long) = rgb.map { Color(0xFF000000 or it) }

    private fun contrast(a: Color, b: Color): Float {
        val (dark, light) = listOf(a.luminance(), b.luminance()).sorted()
        return (light + 0.05f) / (dark + 0.05f)
    }

    private fun assertReadable(text: Color, on: Color, case: String) {
        val ratio = contrast(text, on)
        assertTrue(ratio >= 4.5f, "$case : $ratio")
    }

    @Test
    fun `les couleurs claires sont celles de la conception`() = assertEquals(
        colors(0xFFF8EC, 0xFFFFFF, 0x2B3A2E, 0x4CAF6A, 0x2E8B4E, 0xFF6B5E, 0xFFC53D, 0xE8E2D5),
        LightSaimeColors.fromDesign(),
    )

    @Test
    fun `les couleurs sombres sont celles de la conception`() = assertEquals(
        colors(0x14201A, 0x1E2E25, 0xF1EFE6, 0x62C47F, 0x3B9A5B, 0xFF8377, 0xFFD166, 0x2F4337),
        DarkSaimeColors.fromDesign(),
    )

    @Test
    fun `les couleurs des objectifs sont celles de la conception`() = assertEquals(
        mapOf(
            GoalId.STEPS to Color(0xFF4CAF6A),
            GoalId.SCREEN_TIME to Color(0xFFFF6B5E),
            GoalId.READING to Color(0xFFF2A541),
            GoalId.SPORT to Color(0xFFFF8A3D),
            GoalId.SLEEP_DURATION to Color(0xFF7B6CF6),
            GoalId.BEDTIME to Color(0xFF5567D8),
            GoalId.WATER to Color(0xFF4DB6F5),
        ),
        GoalId.entries.associateWith { it.visuals.color },
    )

    @Test
    fun `le calcul de contraste suit la formule WCAG`() {
        assertEquals(21f, contrast(Color.Black, Color.White), 0.01f)
        assertEquals(4.48f, contrast(Color(0xFF777777), Color.White), 0.01f)
    }

    @Test
    fun `les textes sont lisibles sur tous leurs fonds`() {
        val themes = mapOf("clair" to LightSaimeColors, "sombre" to DarkSaimeColors, "focus" to FocusSaimeColors)
        themes.forEach { (theme, colors) ->
            listOf("fond" to colors.background, "surface" to colors.surface, "contour" to colors.outline)
                .forEach { (name, background) ->
                    assertReadable(colors.text, background, "texte sur $name, $theme")
                    assertReadable(colors.textMuted, background, "texte secondaire sur $name, $theme")
                }
            listOf(colors.sprout, colors.coral, colors.sun).forEach { accent ->
                assertReadable(colors.onAccent, accent, "texte sur $accent, $theme")
                listOf(colors.background, colors.surface).forEach {
                    assertReadable(colors.text, accent.soft().compositeOver(it), "texte sur $accent pâle, $theme")
                }
            }
        }
    }
}
