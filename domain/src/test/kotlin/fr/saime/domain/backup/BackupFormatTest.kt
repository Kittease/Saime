package fr.saime.domain.backup

import fr.saime.domain.model.FocusSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

class BackupFormatTest {
    private val text = BackupFormat.encode(SampleBackup.backup)

    private val unreadable = BackupReading.Refused(BackupRefusal.UNREADABLE)

    /** Le fichier modifié ; échoue si [old] n'y est pas, pour qu'un test ne passe pas sans rien vérifier. */
    private fun decodeWith(old: String, new: String): BackupReading {
        val changed = text.replaceFirst(old, new)
        assertNotEquals(text, changed)
        return BackupFormat.decode(changed)
    }

    @Test
    fun `un export se relit à l'identique, plans de la semaine compris`() {
        assertEquals(BackupReading.Readable(SampleBackup.backup), BackupFormat.decode(text))
        assertEquals(1, SampleBackup.data.player.weeklyPlans.size)
    }

    @Test
    fun `un fichier tronqué est refusé, où qu'il soit coupé`() {
        for (length in 0 until text.length step 97) {
            assertEquals(unreadable, BackupFormat.decode(text.take(length)), "coupé à $length")
        }
        assertEquals(unreadable, BackupFormat.decode(text.dropLast(1)))
    }

    @Test
    fun `un fichier d'une version future est refusé, même si son contenu a changé de forme`() {
        val newer = BackupReading.Refused(BackupRefusal.NEWER_VERSION)
        assertEquals(newer, decodeWith("\"version\": 2", "\"version\": 3"))
        assertEquals(newer, BackupFormat.decode("""{"format":"saime","version":3,"content":[]}"""))
    }

    @Test
    fun `une valeur inconnue fait refuser le fichier, dans une liste comme dans un champ simple`() {
        assertEquals(unreadable, decodeWith("\"WALKER\"", "\"SWIMMER\""))
        assertEquals(unreadable, decodeWith("\"STANDARD\"", "\"EXTREME\""))
        assertEquals(unreadable, decodeWith("\"chest_available\"", "\"party\""))
        assertEquals(unreadable, decodeWith("2026-12-24", "2026-13-24"))
    }

    @Test
    fun `une partie manquante fait refuser le fichier, au lieu de l'importer vide`() {
        val parts = listOf(
            "settings", "player", "entries", "days", "seenCelebrations", "suggestions", "notifications", "focusSessions",
        )
        for (part in parts) {
            // Renommée, elle devient un champ inconnu, et la vraie manque.
            assertEquals(unreadable, decodeWith("\n        \"$part\": ", "\n        \"x$part\": "), part)
        }
    }

    @Test
    fun `un autre fichier est refusé`() {
        val others = listOf("", "bonjour", "[]", "null", "{}", """{"version":1}""", """{"format":"autre","version":1}""")
        for (other in others + """{"format":"saime","version":0}""" + """{"format":{},"version":[]}""") {
            assertEquals(unreadable, BackupFormat.decode(other), other)
        }
    }

    @Test
    fun `des journées en désordre ou en double sont refusées`() {
        val days = SampleBackup.data.days
        for (wrong in listOf(days.reversed(), days + days.last())) {
            val backup = SampleBackup.backup.copy(data = SampleBackup.data.copy(days = wrong))
            assertEquals(unreadable, BackupFormat.decode(BackupFormat.encode(backup)))
        }
    }

    @Test
    fun `deux focus de même départ sont refusés`() {
        val sessions = SampleBackup.data.focusSessions
        val backup = SampleBackup.backup.copy(data = SampleBackup.data.copy(focusSessions = sessions + sessions.first()))
        assertEquals(unreadable, BackupFormat.decode(BackupFormat.encode(backup)))
    }

    @Test
    fun `un export des versions publiées se lit, avec les réglages du minuteur par défaut et un journal vide`() {
        for (version in ReleasedExports.versions) {
            val text = ReleasedExports.read(version)
            val backup = assertIs<BackupReading.Readable>(BackupFormat.decode(text), version).backup

            assertEquals(version, backup.appVersion)
            assertEquals(31, backup.data.days.size)
            assertEquals(FocusSettings(), backup.data.settings.focus)
            assertEquals(emptyList(), backup.data.focusSessions)
            assertEquals(BackupReading.Readable(backup), BackupFormat.decode(BackupFormat.encode(backup)))
            assertNothingLost(Json.parseToJsonElement(text), Json.parseToJsonElement(BackupFormat.encode(backup)), version)
        }
    }

    /** Tout ce qui est dans [old] est dans [new], qui peut avoir des champs de plus. */
    private fun assertNothingLost(old: JsonElement, new: JsonElement, path: String) {
        when (old) {
            is JsonObject -> for ((name, value) in old) {
                if (path in ReleasedExports.versions && name == "version") continue
                assertNothingLost(value, assertNotNull(assertIs<JsonObject>(new)[name], "$path.$name"), "$path.$name")
            }
            is JsonArray -> {
                assertEquals(old.size, assertIs<JsonArray>(new).size, path)
                old.forEachIndexed { index, value -> assertNothingLost(value, new[index], "$path[$index]") }
            }
            is JsonPrimitive -> assertEquals(old, new, path)
        }
    }
}
