package fr.saime.app.data.usage

import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import fr.saime.domain.repo.EntryRepository
import fr.saime.domain.repo.SettingsRepository
import fr.saime.domain.source.AutoSource
import fr.saime.domain.time.SystemClock
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class UsageModule {
    @Binds
    @IntoSet
    abstract fun autoSource(impl: UsageSource): AutoSource

    @Binds
    abstract fun eventLog(impl: AndroidUsageEventLog): UsageEventLog

    companion object {
        // SystemClock et non l'horloge injectée : les événements portent l'heure du téléphone.
        @Provides
        fun usageSource(
            access: UsageAccess,
            log: UsageEventLog,
            settings: SettingsRepository,
            entries: EntryRepository,
        ): UsageSource = UsageSource(access, log, settings, entries, SystemClock)

        /** Une seule instance : elle retient ce qu'elle a déjà lu. */
        @Provides
        @Singleton
        fun foregroundAppProbe(access: UsageAccess, log: UsageEventLog): ForegroundAppProbe =
            ForegroundAppProbe(access, log, SystemClock)
    }
}
