package fr.saime.app.focus

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import fr.saime.domain.source.DayListener
import javax.inject.Provider

@Module
@InstallIn(SingletonComponent::class)
object FocusCenterModule {
    /**
     * Filet de sécurité : si le téléphone a perdu l'alarme (arrêt forcé, gel de l'application), le prochain
     * rafraîchissement enregistre la fin et repose le reste. `Provider` : le minuteur dépend de `RefreshDay`, qui
     * dépend de ses abonnés.
     */
    @Provides
    @IntoSet
    fun dayListener(center: Provider<FocusCenter>): DayListener = DayListener { _, _ -> center.get().sync() }
}
