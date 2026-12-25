package fr.saime.app.data.settings

import androidx.datastore.core.DataStore
import fr.saime.domain.model.Settings
import fr.saime.domain.repo.SettingsRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

class DataStoreSettingsRepository @Inject constructor(
    private val store: DataStore<Settings?>,
) : SettingsRepository {
    override val settings: Flow<Settings> = store.data.map { it ?: Settings() }.distinctUntilChanged()

    override suspend fun update(transform: (Settings) -> Settings): Settings =
        checkNotNull(store.updateData { transform(it ?: Settings()) })
}
