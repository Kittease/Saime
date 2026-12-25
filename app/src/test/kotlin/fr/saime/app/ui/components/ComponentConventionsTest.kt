package fr.saime.app.ui.components

import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test

/** Règles du système de design, vérifiées dans les sources (les tests tournent depuis `app/`). */
class ComponentConventionsTest {

    private val components = kotlinFiles("src/main/kotlin/fr/saime/app/ui/components")

    private fun kotlinFiles(path: String): List<File> =
        File(path).walk().filter { it.extension == "kt" }.toList().also { assertTrue(it.isNotEmpty(), path) }

    @Test
    fun `aucun composant n'ecrit de couleur ou de taille en dur`() {
        val hardcoded = Regex("""\d\.(dp|sp)\b|Color\(0x|Color\.[A-Z]""")
        val offenders = components.flatMap { file ->
            file.readLines().filter(hardcoded::containsMatchIn).map { "${file.name} : ${it.trim()}" }
        }
        assertEquals(emptyList(), offenders)
    }

    @Test
    fun `chaque composant public est dans la galerie`() {
        val composable = Regex("""@Composable\nfun (\w+)\(""")
        val names = components.flatMap { file -> composable.findAll(file.readText()).map { it.groupValues[1] } }
        val gallery = kotlinFiles("src/debug/kotlin/fr/saime/app/debug").joinToString("\n") { it.readText() }
        assertTrue("SaimeButton" in names)
        assertEquals(emptyList(), names.filterNot { Regex("""\b$it\(""").containsMatchIn(gallery) })
    }
}
