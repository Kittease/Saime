package fr.saime.app.widget

import android.os.Bundle
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoMap
import dagger.multibindings.StringKey
import fr.saime.app.debug.DebugAction
import fr.saime.app.debug.required
import javax.inject.Inject

/** `PIN_WIDGET --es which water` : le lanceur demande où poser le widget. L'application doit être ouverte. */
class PinWidgetAction @Inject constructor(private val widgets: SaimeWidgets) : DebugAction {
    override suspend fun run(extras: Bundle): String {
        val name = extras.required("which")
        check(widgets.requestPin(name)) { "le lanceur a refusé la demande" }
        return "Demande d'épinglage envoyée pour « $name »"
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class WidgetDebugModule {
    @Binds
    @IntoMap
    @StringKey("PIN_WIDGET")
    abstract fun pinWidget(impl: PinWidgetAction): DebugAction
}
