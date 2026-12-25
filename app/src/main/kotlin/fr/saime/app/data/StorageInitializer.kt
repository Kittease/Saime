package fr.saime.app.data

import android.util.Log
import androidx.datastore.core.DataStore
import fr.saime.app.data.db.SaimeDatabase
import fr.saime.domain.model.Settings
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Prépare le stockage dès le lancement, en tâche de fond : ouvre la base, pour que le premier écran n'attende
 * pas, et enregistre les réglages par défaut au premier lancement, pour qu'un futur changement de défaut ne
 * modifie pas une installation existante.
 */
class StorageInitializer @Inject constructor(
    private val database: SaimeDatabase,
    private val settings: DataStore<Settings?>,
) {
    fun start(): Job = CoroutineScope(Dispatchers.IO).launch {
        try {
            database.openHelper.writableDatabase
            settings.updateData { it ?: Settings() }
        } catch (e: Exception) {
            // Simple préparation : si le stockage est vraiment inutilisable, le premier accès le dira.
            Log.e("SaimeData", "Préparation du stockage impossible", e)
        }
    }
}
