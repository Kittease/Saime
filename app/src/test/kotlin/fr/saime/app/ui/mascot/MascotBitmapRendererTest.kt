package fr.saime.app.ui.mascot

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.saime.domain.model.MascotMood
import fr.saime.domain.model.PlantStage
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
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

    @Test
    fun `rien ne touche le bord de l'image`() {
        val size = 200
        for ((stage, mood) in combinations) {
            val bitmap = MascotBitmapRenderer.render(stage, mood, size)
            val touched = (0 until size).filter { i ->
                listOf(bitmap.getPixel(i, 0), bitmap.getPixel(0, i), bitmap.getPixel(size - 1, i), bitmap.getPixel(i, size - 1))
                    .any { Color.alpha(it) > 0 }
            }
            assertTrue(touched.isEmpty(), "$stage $mood")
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
