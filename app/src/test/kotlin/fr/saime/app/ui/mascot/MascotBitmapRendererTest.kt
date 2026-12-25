package fr.saime.app.ui.mascot

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.graphics.createBitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.saime.domain.model.MascotMood
import fr.saime.domain.model.PlantStage
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/** Dessine pour de vrai (moteur graphique natif) : sans lui, Robolectric rend des images vides. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MascotBitmapRendererTest {

    private val combinations = PlantStage.entries.flatMap { stage -> MascotMood.entries.map { stage to it } }

    private fun Bitmap.pixels() = IntArray(width * height).also { getPixels(it, 0, width, 0, 0, width, height) }

    private fun distance(a: Int, b: Int) = abs(Color.alpha(a) - Color.alpha(b)) +
        abs(Color.red(a) - Color.red(b)) + abs(Color.green(a) - Color.green(b)) + abs(Color.blue(a) - Color.blue(b))

    @Test
    fun `chaque combinaison rend une image non vide a la taille demandee`() {
        assertEquals(35, combinations.size)
        for ((stage, mood) in combinations) {
            for (size in listOf(24, 96, 257)) {
                val bitmap = MascotBitmapRenderer.render(stage, mood, size)
                assertEquals(size to size, bitmap.width to bitmap.height, "$stage $mood")
                val drawn = bitmap.pixels().count { Color.alpha(it) > 200 } / (size * size).toFloat()
                assertTrue(drawn in 0.12f..0.8f, "$stage $mood en $size px : part dessinée $drawn")
            }
        }
    }

    /** Un instant de l'animation de repos, que le rendu des widgets ne montre pas. */
    private fun frame(stage: PlantStage, mood: MascotMood, size: Int, loop: Float): Bitmap {
        val bitmap = createBitmap(size, size)
        CanvasDrawScope().draw(
            density = Density(1f),
            layoutDirection = LayoutDirection.Ltr,
            canvas = Canvas(bitmap.asImageBitmap()),
            size = Size(size.toFloat(), size.toFloat()),
        ) { drawMascot(stage, mood.pose, MascotIdle(loop)) }
        return bitmap
    }

    private fun Bitmap.touchesEdge(): Boolean {
        val last = width - 1
        return (0..last).any { i ->
            listOf(getPixel(i, 0), getPixel(0, i), getPixel(last, i), getPixel(i, last)).any { Color.alpha(it) > 0 }
        }
    }

    @Test
    fun `rien ne touche le bord de l'image, meme en mouvement`() {
        for ((stage, mood) in combinations) {
            assertFalse(MascotBitmapRenderer.render(stage, mood, 200).touchesEdge(), "$stage $mood")
            for (step in 0 until 24) {
                assertFalse(frame(stage, mood, 200, step / 24f).touchesEdge(), "$stage $mood, image $step")
            }
        }
    }

    @Test
    fun `une plante fanee perd ses couleurs vives`() {
        // Rose de la fleur, vert du feuillage et corail des fruits ne survivent pas à la fanaison.
        val vivid = mapOf(
            PlantStage.SEEDLING to MascotPalette.flower,
            PlantStage.SHRUB to MascotPalette.leaf,
            PlantStage.YOUNG_TREE to MascotPalette.leaf,
            PlantStage.BLOOMING_TREE to MascotPalette.fruit,
        )
        for ((stage, color) in vivid) {
            fun share(mood: MascotMood) = MascotBitmapRenderer.render(stage, mood, 200).pixels()
                .count { distance(it, color.toArgb()) < 12 }
            assertTrue(share(MascotMood.HAPPY) > 400, "$stage contente : ${share(MascotMood.HAPPY)}")
            assertEquals(0, share(MascotMood.WILTING), "$stage fanée")
        }
    }

    @Test
    fun `deux combinaisons ne se ressemblent jamais`() {
        val size = 96
        val images = combinations.associateWith { (stage, mood) -> MascotBitmapRenderer.render(stage, mood, size).pixels() }
        combinations.forEachIndexed { index, first ->
            combinations.drop(index + 1).forEach { second ->
                val a = images.getValue(first)
                val b = images.getValue(second)
                val different = a.indices.count { distance(a[it], b[it]) > 90 } / a.size.toFloat()
                assertTrue(different > 0.02f, "$first et $second : $different")
            }
        }
    }

    @Test
    fun `une taille nulle est refusee`() {
        assertFailsWith<IllegalArgumentException> { MascotBitmapRenderer.render(PlantStage.SEED, MascotMood.HAPPY, 0) }
    }
}
