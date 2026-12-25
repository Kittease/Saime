package fr.saime.domain.repo

import fr.saime.domain.model.Settings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

interface SettingsRepository {
    /** Émet la valeur courante, puis chaque changement. */
    val settings: Flow<Settings>

    suspend fun get(): Settings = settings.first()

    /** Mise à jour atomique ; renvoie la nouvelle valeur. [transform] peut être rejouée : pas d'effet de bord. */
    suspend fun update(transform: (Settings) -> Settings): Settings
}
