package fr.saime.app.data.health

import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import fr.saime.domain.source.AutoSource

/** Le sommeil et les exercices ont leur propre module. */
@Module
@InstallIn(SingletonComponent::class)
abstract class HealthModule {
    @Binds
    abstract fun platform(impl: AndroidHealthPlatform): HealthPlatform

    @Binds
    @IntoSet
    abstract fun steps(impl: StepsSource): AutoSource

    companion object {
        const val MI_FITNESS = "com.xiaomi.wearable"

        @Provides
        @IntoSet
        @WatchOrigin
        fun miFitness(): String = MI_FITNESS
    }
}
