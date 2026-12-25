package fr.saime.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Test d'exemple de l'amorçage : prouve que JUnit, kotlin.test, les coroutines et le plugin de
 * sérialisation sont branchés. À supprimer dès que le module a de vrais tests.
 */
class DomainSetupTest {

    @Serializable
    private data class Sample(val name: String, val count: Int = 0)

    @Test
    fun `la serialisation JSON fait un aller-retour`() {
        val json = Json.encodeToString(Sample.serializer(), Sample("eau", 3))

        assertEquals("""{"name":"eau","count":3}""", json)
        assertEquals(Sample("eau", 3), Json.decodeFromString(Sample.serializer(), json))
    }

    @Test
    fun `les coroutines se testent avec runTest`() = runTest {
        assertEquals(listOf(1, 2, 3), flowOf(1, 2, 3).toList())
    }
}
