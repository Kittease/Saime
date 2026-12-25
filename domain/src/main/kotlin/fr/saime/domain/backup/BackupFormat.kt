package fr.saime.domain.backup

import fr.saime.domain.model.SaimeJson
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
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
     * champ dont la perte compte, champ renommé. Les versions précédentes doivent rester lisibles, grâce à [upgraded].
     *
     * - 1 : versions 0.1.0 et 0.2.0 de l'application.
     * - 2 : réglages du minuteur et journal des focus ; date du rejeu des couchers et ce qui le compense (`RULE_CHANGE`).
     */
    const val VERSION = 2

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
            else -> json.decodeFromJsonElement(Backup.serializer(), root.upgraded(from = version))
                .takeIf { it.data.isConsistent }
                ?.let(BackupReading::Readable)
                ?: unreadable
        }
    } catch (_: RuntimeException) {
        // Pas seulement SerializationException : une date invalide lève une DateTimeParseException.
        unreadable
    }

    /** Un fichier d'une version précédente, avec ce qui lui manque pour se lire comme un fichier d'aujourd'hui. */
    private fun JsonObject.upgraded(from: Int): JsonObject {
        val data = this["data"]
        if (from >= 2 || data !is JsonObject) return this
        // Les réglages du minuteur n'ont besoin de rien : un champ absent des réglages prend sa valeur par défaut.
        val withFocus = JsonObject(mapOf("focusSessions" to JsonArray(emptyList())) + data)
        return JsonObject(this + mapOf("version" to JsonPrimitive(VERSION), "data" to withFocus))
    }

    private val unreadable get() = BackupReading.Refused(BackupRefusal.UNREADABLE)

    /**
     * La série ne se rejoue que sur des journées en ordre et sans double ; de deux focus de même départ, le journal n'en
     * garderait qu'un.
     */
    private val AppData.isConsistent
        get() = days.zipWithNext().all { (a, b) -> a.date < b.date } &&
            focusSessions.distinctBy { it.startedAt }.size == focusSessions.size
}
