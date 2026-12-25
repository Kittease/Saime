package fr.saime.app.data.settings

import android.util.Log
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.Serializer
import fr.saime.domain.model.SaimeJson
import java.io.InputStream
import java.io.OutputStream
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Un objet par fichier, en JSON ; `null` tant que rien n'a été écrit.
 *
 * Tous les champs de [T] doivent avoir une valeur par défaut. Une valeur illisible (énumération inconnue
 * dans une liste, date invalide…) est retirée sans emporter le reste : l'élément disparaît de sa liste, le
 * champ reprend son défaut. Un fichier qui n'est pas un objet JSON est signalé corrompu, et c'est au
 * DataStore de le remplacer.
 */
class JsonFileSerializer<T : Any>(private val serializer: KSerializer<T>) : Serializer<T?> {
    override val defaultValue: T? = null

    override suspend fun readFrom(input: InputStream): T? {
        val json = try {
            SaimeJson.parseToJsonElement(input.readBytes().decodeToString())
        } catch (e: SerializationException) {
            throw CorruptionException("JSON illisible", e)
        }
        val readable = readablePart(json) { decodeOrNull(it) != null }
        if (readable != json) Log.w("SaimeData", "Lecture partielle de ${serializer.descriptor.serialName}")
        return readable?.let(::decodeOrNull) ?: throw CorruptionException("JSON d'une autre forme")
    }

    override suspend fun writeTo(t: T?, output: OutputStream) {
        if (t != null) output.write(SaimeJson.encodeToString(serializer, t).encodeToByteArray())
    }

    private fun decodeOrNull(json: JsonElement): T? = try {
        SaimeJson.decodeFromJsonElement(serializer, json)
    } catch (_: RuntimeException) {
        // Pas seulement SerializationException : une date invalide lève une DateTimeParseException.
        null
    }
}

/** [element] privé de ce que [isReadable] refuse, au plus profond possible ; `null` s'il n'en reste rien. */
private fun readablePart(element: JsonElement, isReadable: (JsonElement) -> Boolean): JsonElement? {
    if (isReadable(element)) return element
    val kept = when (element) {
        is JsonPrimitive -> return null
        is JsonArray -> JsonArray(
            element.mapNotNull { item -> readablePart(item) { isReadable(JsonArray(listOf(it))) } },
        )
        is JsonObject -> JsonObject(
            element.mapNotNull { (name, value) ->
                readablePart(value) { isReadable(JsonObject(mapOf(name to it))) }?.let { name to it }
            }.toMap(),
        )
    }
    return kept.takeIf(isReadable)
}
