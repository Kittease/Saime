package fr.saime.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.createBitmap
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.saime.app.ui.theme.LightSaimeColors
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.hypot
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode
import org.w3c.dom.Element

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LauncherIconTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val icon = context.getDrawable(context.applicationInfo.icon) as AdaptiveIconDrawable

    private fun Drawable.render(size: Int): Bitmap = createBitmap(size, size).also {
        setBounds(0, 0, size, size)
        draw(Canvas(it))
    }

    @Test
    fun `le dessin tient dans la zone sure et la remplit`() {
        val size = 1080
        val center = size / 2f
        for ((name, layer) in listOf("couleur" to icon.foreground, "monochrome" to assertNotNull(icon.monochrome))) {
            val bitmap = layer.render(size)
            var reach = 0f
            for (y in 0 until size) for (x in 0 until size) {
                if (Color.alpha(bitmap.getPixel(x, y)) > 0) reach = maxOf(reach, hypot(x + 0.5f - center, y + 0.5f - center))
            }
            // Le système garantit un cercle de 66 dp sur les 108 de l'icône.
            val radius = reach * 108 / size
            assertTrue(radius in 27f..33f, "$name : rayon $radius")
        }
    }

    @Test
    fun `le fond est le creme de la charte`() {
        assertEquals(LightSaimeColors.background.toArgb(), (icon.background as ColorDrawable).color)
    }

    @Test
    fun `le logo en SVG a les memes traces que l'icone`() {
        val vector = parse(File("src/main/res/drawable/ic_launcher_foreground.xml"))
        val svg = parse(File("../docs/logo.svg"))
        val expected = shapes(vector, "group") { groupOf(it) }
        assertTrue(expected.size > 10)
        assertEquals(expected, shapes(svg, "g") { transformOf(it) })
    }

    /** Un tracé, avec les transformations (dx, dy, rotation, échelle) qui s'y appliquent, de l'extérieur vers l'intérieur. */
    private data class Shape(
        val transforms: List<List<Float>>,
        val path: String,
        val fill: String,
        val fillAlpha: String,
        val stroke: String,
        val strokeWidth: String,
        val strokeAlpha: String,
    )

    private fun parse(file: File): Element =
        DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).documentElement

    private fun shapes(root: Element, groupTag: String, transform: (Element) -> List<Float>): List<Shape> {
        fun visit(element: Element, transforms: List<List<Float>>): List<Shape> {
            val nodes = element.childNodes
            return (0 until nodes.length).mapNotNull { nodes.item(it) as? Element }.flatMap { child ->
                when (child.tagName) {
                    groupTag -> visit(child, transforms + listOf(transform(child)))
                    "path" -> listOf(
                        Shape(
                            transforms = transforms,
                            path = child.first("android:pathData", "d"),
                            fill = child.first("android:fillColor", "fill"),
                            fillAlpha = child.first("android:fillAlpha", "fill-opacity"),
                            stroke = child.first("android:strokeColor", "stroke"),
                            strokeWidth = child.first("android:strokeWidth", "stroke-width"),
                            strokeAlpha = child.first("android:strokeAlpha", "stroke-opacity"),
                        ),
                    )
                    else -> emptyList()
                }
            }
        }
        return visit(root, emptyList())
    }

    private fun Element.first(vararg names: String) = names.map(::getAttribute).firstOrNull(String::isNotEmpty).orEmpty()

    private fun groupOf(group: Element): List<Float> {
        fun value(name: String, default: Float) = group.getAttribute("android:$name").toFloatOrNull() ?: default
        assertEquals(value("scaleX", 1f), value("scaleY", 1f))
        return listOf(value("translateX", 0f), value("translateY", 0f), value("rotation", 0f), value("scaleX", 1f))
    }

    private fun transformOf(group: Element): List<Float> {
        val steps = Regex("""(\w+)\(([^)]*)\)""").findAll(group.getAttribute("transform"))
            .associate { it.groupValues[1] to it.groupValues[2].split(' ').map(String::toFloat) }
        val (dx, dy) = steps["translate"] ?: listOf(0f, 0f)
        return listOf(dx, dy, steps["rotate"]?.single() ?: 0f, steps["scale"]?.single() ?: 1f)
    }
}
