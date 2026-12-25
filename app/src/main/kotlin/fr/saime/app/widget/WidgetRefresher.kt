package fr.saime.app.widget

import fr.saime.domain.model.DaySummary
import fr.saime.domain.model.PlayerState
import fr.saime.domain.source.DayListener
import javax.inject.Inject
import javax.inject.Provider

/** Après chaque rafraîchissement : redessine les widgets posés et prépare leur passage au lendemain. */
class WidgetRefresher @Inject constructor(
    // Les widgets lisent l'état de RefreshDay, qui prévient cet abonné : le Provider rompt la boucle.
    private val widgets: Provider<SaimeWidgets>,
    private val midnight: MidnightAlarm,
) : DayListener {
    override suspend fun onDayRefreshed(today: DaySummary, player: PlayerState) {
        val widgets = widgets.get()
        if (!widgets.anyPlaced()) return
        midnight.schedule(today.date.plusDays(1))
        widgets.updateAll()
    }
}
