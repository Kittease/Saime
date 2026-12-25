package fr.saime.app.ui.celebration

import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.Multibinds
import fr.saime.domain.engine.celebration.CelebrationStep
import kotlinx.coroutines.flow.Flow

/** Célébrations à montrer sans passer par la file. La version livrée n'en a pas : c'est la prise des outils de debug. */
fun interface CelebrationFeed {
    fun steps(): Flow<CelebrationStep>
}

@Module
@InstallIn(SingletonComponent::class)
abstract class CelebrationModule {
    @Multibinds
    abstract fun feeds(): Set<CelebrationFeed>
}
