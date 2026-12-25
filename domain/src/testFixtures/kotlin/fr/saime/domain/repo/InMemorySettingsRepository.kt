package fr.saime.domain.repo

import fr.saime.domain.model.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.updateAndGet

class InMemorySettingsRepository(initial: Settings = Settings()) : SettingsRepository {
    private val current = MutableStateFlow(initial)

    override val settings: StateFlow<Settings> = current.asStateFlow()

    override suspend fun update(transform: (Settings) -> Settings): Settings = current.updateAndGet(transform)
}
