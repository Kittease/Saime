package fr.saime.domain.model

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json

/**
 * Format JSON commun à la persistance et à l'export.
 *
 * Un champ inconnu est ignoré, un champ manquant prend sa valeur par défaut, une valeur d'énumération
 * inconnue aussi quand elle est portée directement par un champ (pas à l'intérieur d'une liste). Les
 * valeurs par défaut sont écrites, pour qu'un futur changement de défaut ne modifie pas un réglage existant.
 */
val SaimeJson: Json = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
    encodeDefaults = true
}

/** Sérialise un type `java.time` sous sa forme texte ISO-8601. */
abstract class IsoSerializer<T : Any>(name: String, private val parse: (String) -> T) : KSerializer<T> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("fr.saime.domain.$name", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: T) = encoder.encodeString(value.toString())

    override fun deserialize(decoder: Decoder): T = parse(decoder.decodeString())
}

object InstantSerializer : IsoSerializer<Instant>("Instant", Instant::parse)

object LocalDateSerializer : IsoSerializer<LocalDate>("LocalDate", LocalDate::parse)

object LocalTimeSerializer : IsoSerializer<LocalTime>("LocalTime", LocalTime::parse)
