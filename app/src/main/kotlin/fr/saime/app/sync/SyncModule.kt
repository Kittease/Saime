package fr.saime.app.sync

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.Multibinds
import fr.saime.domain.repo.DayRepository
import fr.saime.domain.repo.EntryRepository
import fr.saime.domain.repo.PlayerRepository
import fr.saime.domain.repo.SettingsRepository
import fr.saime.domain.repo.SuggestionRepository
import fr.saime.domain.source.AutoSource
import fr.saime.domain.source.DayListener
import fr.saime.domain.time.Clock
import fr.saime.domain.usecase.NightActions
import fr.saime.domain.usecase.ReadingActions
import fr.saime.domain.usecase.RefreshDay
import fr.saime.domain.usecase.RewardActions
import fr.saime.domain.usecase.SportActions
import fr.saime.domain.usecase.UserGesture
import fr.saime.domain.usecase.WaterActions
import javax.inject.Singleton

/**
 * Le rafraîchissement et les actions de l'utilisateur. Les moteurs sont des `object` sans état : rien à fournir.
 *
 * Une source ou un abonné s'ajoute avec `@Binds @IntoSet` dans le module de sa fonctionnalité, sans toucher à
 * celui-ci.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class SyncModule {
    @Multibinds
    abstract fun autoSources(): Set<AutoSource>

    @Multibinds
    abstract fun dayListeners(): Set<DayListener>

    companion object {
        /** Une seule instance : c'est elle qui met les rafraîchissements simultanés à la suite. */
        @Provides
        @Singleton
        fun refreshDay(
            clock: Clock,
            settings: SettingsRepository,
            entries: EntryRepository,
            days: DayRepository,
            player: PlayerRepository,
            sources: Set<@JvmSuppressWildcards AutoSource>,
            listeners: Set<@JvmSuppressWildcards DayListener>,
        ): RefreshDay = RefreshDay(clock, settings, entries, days, player, sources, listeners)

        @Provides
        fun userGesture(clock: Clock, player: PlayerRepository, refreshDay: RefreshDay): UserGesture =
            UserGesture(clock, player, refreshDay)

        @Provides
        fun waterActions(
            clock: Clock,
            settings: SettingsRepository,
            entries: EntryRepository,
            gesture: UserGesture,
        ): WaterActions = WaterActions(clock, settings, entries, gesture)

        @Provides
        fun readingActions(
            clock: Clock,
            settings: SettingsRepository,
            entries: EntryRepository,
            gesture: UserGesture,
        ): ReadingActions = ReadingActions(clock, settings, entries, gesture)

        @Provides
        fun sportActions(
            clock: Clock,
            settings: SettingsRepository,
            entries: EntryRepository,
            days: DayRepository,
            player: PlayerRepository,
            suggestions: SuggestionRepository,
            refreshDay: RefreshDay,
            gesture: UserGesture,
        ): SportActions = SportActions(clock, settings, entries, days, player, suggestions, refreshDay, gesture)

        @Provides
        fun nightActions(clock: Clock, entries: EntryRepository, gesture: UserGesture): NightActions =
            NightActions(clock, entries, gesture)

        @Provides
        fun rewardActions(
            clock: Clock,
            player: PlayerRepository,
            refreshDay: RefreshDay,
            gesture: UserGesture,
        ): RewardActions = RewardActions(clock, player, refreshDay, gesture)
    }
}
