package fr.saime.domain.source

import fr.saime.domain.model.DaySummary
import fr.saime.domain.model.PlayerState

/** Appelé après chaque rafraîchissement. S'enregistre par multibinding Hilt (`@IntoSet`). */
fun interface DayListener {
    suspend fun onDayRefreshed(today: DaySummary, player: PlayerState)
}
