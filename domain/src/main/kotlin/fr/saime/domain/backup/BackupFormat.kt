package fr.saime.domain.backup

import fr.saime.domain.model.SaimeJson
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

/** Le résultat de la lecture d'un fichier choisi par l'utilisateur. */
sealed interface BackupReading {
    data class Readable(val backup: Backup) : BackupReading
    data class Refused(val reason: BackupRefusal) : BackupReading
}

enum class BackupRefusal {
    /** Pas un export de Saime, ou un fichier abîmé. */
    UNREADABLE,

    /** Écrit par une version plus récente de l'application. */
    NEWER_VERSION,
}

/**
 * Le format du fichier d'export. La lecture est stricte, contrairement à celle du stockage : une valeur inconnue fait
 * refuser le fichier entier, car l'import remplace toutes les données et ne doit rien perdre en silence.
 */
object BackupFormat {
    const val NAME = "saime"

    /**
     * À augmenter dès qu'une application plus ancienne lirait mal le fichier : nouvelle valeur d'énumération, nouveau
     * champ dont la perte compte, champ renommé. Les versions précédentes doivent rester lisibles.
     */
    const val VERSION = 1

    private val json = Json(SaimeJson) {
        coerceInputValues = false
        prettyPrint = true
    }

    fun encode(backup: Backup): String = json.encodeToString(backup)

    fun decode(text: String): BackupReading = try {
        val root = json.parseToJsonElement(text) as? JsonObject
        val version = (root?.get("version") as? JsonPrimitive)?.intOrNull
        when {
            root == null || (root["format"] as? JsonPrimitive)?.content != NAME -> unreadable
            version == null || version < 1 -> unreadable
            version > VERSION -> BackupReading.Refused(BackupRefusal.NEWER_VERSION)
            else -> json.decodeFromJsonElement(Backup.serializer(), root)
                .takeIf { it.data.isConsistent }
                ?.let(BackupReading::Readable)
                ?: unreadable
        }
    } catch (_: RuntimeException) {
        // Pas seulement SerializationException : une date invalide lève une DateTimeParseException.
        unreadable
    }

    private val unreadable get() = BackupReading.Refused(BackupRefusal.UNREADABLE)

    /** La série ne se rejoue que sur des journées en ordre et sans double. */
    private val AppData.isConsistent get() = days.zipWithNext().all { (a, b) -> a.date < b.date }
}
