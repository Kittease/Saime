package fr.saime.app.notif

import fr.saime.domain.time.Clock
import fr.saime.domain.time.SystemClock
import java.time.Duration
import java.time.Instant

/**
 * L'instant du téléphone qui correspond à [at] dans l'application. Le système ignore le décalage de l'horloge de
 * debug : tout ce qu'on lui confie (alarme, heure affichée) passe par ici.
 */
internal fun Clock.toSystemTime(at: Instant): Instant = SystemClock.now() + Duration.between(now(), at)
