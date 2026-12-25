package fr.saime.app.debug

import android.util.Log
import fr.saime.app.data.db.SaimeDatabase
import fr.saime.domain.model.PlayerState
import fr.saime.domain.model.Settings
import fr.saime.domain.repo.PlayerRepository
import fr.saime.domain.repo.SettingsRepository
import fr.saime.domain.usecase.RefreshDay
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Remet la base, les réglages et l'état du joueur comme à l'installation. */
class StorageEraser @Inject constructor(
    private val database: SaimeDatabase,
    private val settings: SettingsRepository,
    private val player: PlayerRepository,
    private val refreshDay: RefreshDay,
) {
    suspend fun erase() {
        // Un rafraîchissement en cours (application tout juste ouverte) réécrirait d'anciennes données après
        // l'effacement. En demander un fait attendre la fin du sien.
        try {
            refreshDay()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(DebugActions.TAG, "État illisible, effacé quand même", e)
        }
        withContext(Dispatchers.IO) { database.clearAllTables() }
        player.update { PlayerState() }
        settings.update { Settings() }
    }
}
