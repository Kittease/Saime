package fr.saime.domain.backup

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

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
        assertEquals(newer, decodeWith("\"version\": 1", "\"version\": 2"))
        assertEquals(newer, BackupFormat.decode("""{"format":"saime","version":2,"content":[]}"""))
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
        for (part in listOf("settings", "player", "entries", "days", "seenCelebrations", "suggestions", "notifications")) {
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
}
