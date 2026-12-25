package fr.saime.domain.time

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Seule porte d'entrée vers l'heure : aucun autre code n'appelle `Instant.now()` ou équivalent. */
interface Clock {
    fun now(): Instant
    fun zone(): ZoneId
    fun today(): LocalDate = now().atZone(zone()).toLocalDate()
}

/** L'heure du téléphone. Le fuseau est relu à chaque appel : il peut changer en voyage. */
object SystemClock : Clock {
    override fun now(): Instant = Instant.now()
    override fun zone(): ZoneId = ZoneId.systemDefault()
}
