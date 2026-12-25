package fr.saime.app.time

import dagger.BindsOptionalOf
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import fr.saime.domain.time.Clock
import fr.saime.domain.time.SystemClock
import java.util.Optional
import javax.inject.Qualifier

/**
 * Qualifie une horloge qui remplace celle du téléphone dans toute l'application. Le source set `debug` la
 * fournit avec `@Binds @ClockOverride`, sans modifier ce fichier ; un build release n'en a pas.
 */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ClockOverride

@Module
@InstallIn(SingletonComponent::class)
abstract class ClockModule {
    @BindsOptionalOf
    @ClockOverride
    abstract fun clockOverride(): Clock

    companion object {
        @Provides
        fun clock(@ClockOverride override: Optional<Clock>): Clock = override.orElse(SystemClock)
    }
}
