package fr.saime.app.data.health

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import fr.saime.domain.source.AutoSource

@Module
@InstallIn(SingletonComponent::class)
abstract class ExerciseModule {
    @Binds
    @IntoSet
    abstract fun exercise(impl: ExerciseSource): AutoSource
}
