package fr.saime.app.ui.mascot

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.saime.app.ui.theme.DarkSaimeColors
import fr.saime.app.ui.theme.LightSaimeColors
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.domain.model.MascotMood
import java.io.File
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MascotTest {

    @get:Rule
    val compose = createComposeRule()

    private var mood by mutableStateOf(MascotMood.NEUTRAL)
    private val poses = mutableListOf<MascotPose>()
    private val loops = mutableListOf<Float>()

    @Composable
    private fun Record() {
        val pose by animatedPose(mood)
        val loop by animatedIdle()
        poses += pose
        loops += loop
    }

    private fun show(reduced: Boolean) {
        compose.mainClock.autoAdvance = false
        compose.setContent { SaimeTheme(reducedMotion = reduced) { Record() } }
        compose.mainClock.advanceTimeBy(1_000)
    }

    private fun changeMood(to: MascotMood, afterMillis: Long) {
        mood = to
        // L'horloge est figée : sans animation en cours, rien d'autre ne signalerait le changement.
        Snapshot.sendApplyNotifications()
        compose.mainClock.advanceTimeBy(afterMillis)
    }

    @Test
    fun `au repos la mascotte bouge sans arret`() {
        show(reduced = false)
        assertTrue(loops.distinct().size > 20, "$loops")
    }

    @Test
    fun `un changement d'humeur passe par des poses intermediaires`() {
        show(reduced = false)
        changeMood(MascotMood.WILTING, afterMillis = 3_000)
        assertTrue(poses.distinct().size > 10)
        assertEquals(MascotMood.WILTING.pose, poses.last())
    }

    @Test
    fun `une transition interrompue repart de la pose affichee`() {
        show(reduced = false)
        changeMood(MascotMood.WILTING, afterMillis = 150)
        val interrupted = poses.last()
        assertTrue(interrupted.vitality in 0.05f..0.95f, "$interrupted")
        val before = poses.size
        changeMood(MascotMood.RADIANT, afterMillis = 48)
        val next = poses.drop(before).first { it != interrupted }
        assertTrue(abs(next.bend - interrupted.bend) < 30f, "$interrupted puis $next")
        compose.mainClock.advanceTimeBy(3_000)
        assertEquals(MascotMood.RADIANT.pose, poses.last())
    }

    @Test
    fun `avec les animations reduites elle est immobile et change d'humeur d'un coup`() {
        show(reduced = true)
        changeMood(MascotMood.WILTING, afterMillis = 3_000)
        assertEquals(listOf(0f), loops.distinct())
        assertEquals(listOf(MascotMood.NEUTRAL.pose, MascotMood.WILTING.pose), poses.distinct())
    }

    @Test
    fun `la boucle de repos se referme sans saut`() {
        val start = MascotIdle(0f)
        val end = MascotIdle(1f)
        assertEquals(start.breath, end.breath, 0.001f)
        assertEquals(start.sway, end.sway, 0.001f)
        assertEquals(start.twinkle(2), end.twinkle(2), 0.001f)
        assertEquals(start.drift(1), end.drift(1), 0.001f)
        assertEquals(1f, start.blink)
        assertEquals(1f, end.blink)
    }

    @Test
    fun `chaque forme ressort sur les fonds clairs et sombres`() {
        val shapes = with(MascotPalette) {
            mapOf(
                "graine" to (seed to seedOutline),
                "terre" to (soil to soilOutline),
                "coeur" to (heart to leafOutline),
                "feuille" to (leaf to leafOutline),
                "coeur fané" to (wiltedHeart to wiltedOutline),
                "feuille fanée" to (wiltedLeaf to wiltedOutline),
                "étincelle" to (sun to sunOutline),
                "larme" to (tear to tearOutline),
                "sommeil" to (sleep to sleep),
            )
        }
        for (theme in listOf(LightSaimeColors, DarkSaimeColors)) {
            for (background in listOf(theme.background, theme.surface)) {
                shapes.forEach { (name, colors) ->
                    val best = maxOf(contrast(colors.first, background), contrast(colors.second, background))
                    assertTrue(best >= 3f, "$name sur $background : $best")
                }
            }
        }
    }

    @Test
    fun `aucune image matricielle dans les ressources`() {
        val bitmaps = File("src").walk().filter { it.extension.lowercase() in setOf("png", "webp", "jpg", "jpeg", "gif") }
        assertEquals(emptyList(), bitmaps.toList())
    }

    private fun contrast(a: Color, b: Color): Float {
        val (dark, light) = listOf(a.luminance(), b.luminance()).sorted()
        return (light + 0.05f) / (dark + 0.05f)
    }
}
