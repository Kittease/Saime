package fr.saime.app.ui.goal.water

import android.os.Bundle
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoMap
import dagger.multibindings.StringKey
import fr.saime.app.debug.DebugAction
import fr.saime.app.debug.required
import fr.saime.domain.repo.SettingsRepository
import javax.inject.Inject

/** `GLASS_SIZE --ei ml 500` : la taille du verre, comme si elle était changée dans les réglages. */
class GlassSizeAction @Inject constructor(private val settings: SettingsRepository) : DebugAction {
    override suspend fun run(extras: Bundle): String {
        val ml = requireNotNull(extras.required("ml").toIntOrNull()?.takeIf { it in SIZES }) {
            "taille illisible, attendu un nombre de millilitres dans $SIZES"
        }
        settings.update { it.copy(glassSizeMl = ml) }
        return "Un verre fait maintenant $ml mL"
    }

    private companion object {
        val SIZES = 50..2_000
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class WaterDebugModule {
    @Binds
    @IntoMap
    @StringKey("GLASS_SIZE")
    abstract fun glassSize(impl: GlassSizeAction): DebugAction
}
