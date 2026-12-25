package fr.saime.app.widget.today

import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetShapesTest {
    private val open = CircleShape(100.dp, 8.dp, opening = 84f)
    private val closed = CircleShape(69.dp, 6.dp, opening = 0f)

    @Test
    fun `les morceaux font le tour, quel que soit leur nombre`() {
        for (pieces in 1..7) {
            circleArcs(closed, pieces).run {
                assertEquals(-90f, first)
                assertEquals(360f, pieces * (sweep + gap), 0.01f)
                assertTrue(sweep > 0f)
            }
            // Avec une ouverture, de son bord gauche à son bord droit, sans écart après le dernier.
            circleArcs(open, pieces).run {
                assertEquals(132f, first)
                assertEquals(360f + 48f, start(pieces - 1) + sweep, 0.01f)
                assertTrue(sweep > 0f)
            }
        }
    }

    @Test
    fun `seuls les morceaux demandes sont dessines`() {
        val left = circleBitmap(open, pieces = 2, drawn = 0..0, density = 2f)
        assertEquals(200, left.width)
        assertEquals(255, left.getPixel(8, 100) ushr 24)
        assertEquals(0, left.getPixel(191, 100) ushr 24)
    }

    @Test
    fun `le niveau remplit sa part de la largeur`() {
        fun filled(ratio: Float) = levelBitmap(ratio).let { bitmap -> (0 until bitmap.width).count { bitmap.getPixel(it, 0) != 0 } }
        val width = levelBitmap(1f).width
        assertEquals(listOf(0, width / 4, width, width), listOf(0f, 0.25f, 1f, 2f).map(::filled))
    }
}
