package fr.saime.app.ui.recap

import android.content.Context
import android.os.Bundle
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoMap
import dagger.multibindings.StringKey
import fr.saime.app.debug.DebugAction
import fr.saime.app.ui.nav.AppLinks
import fr.saime.domain.engine.recap.WeeklyRecapEngine
import fr.saime.domain.time.Clock
import javax.inject.Inject

/** `RECAP` : ouvre le bilan de la semaine en cours, à l'heure de l'application. */
class OpenRecapAction @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val clock: Clock,
) : DebugAction {
    override suspend fun run(extras: Bundle): String {
        val monday = WeeklyRecapEngine.daysNeeded(clock.today()).start.plusWeeks(1)
        val link = AppLinks.recap(monday)
        context.startActivity(AppLinks.intent(context, link))
        return "$link demandé (l'application doit être à l'écran)"
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class RecapDebugModule {
    @Binds
    @IntoMap
    @StringKey("RECAP")
    abstract fun recap(impl: OpenRecapAction): DebugAction
}
