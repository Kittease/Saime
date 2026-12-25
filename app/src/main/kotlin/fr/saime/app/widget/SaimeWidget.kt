package fr.saime.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.provideContent
import fr.saime.app.sync.DaySync
import fr.saime.app.sync.TodayStateHolder
import fr.saime.domain.model.Settings
import fr.saime.domain.repo.SettingsRepository
import fr.saime.domain.time.Clock
import fr.saime.domain.usecase.RefreshResult
import javax.inject.Inject

/**
 * Un widget de Saime : il montre l'état du jour et le suit tant qu'il est affiché.
 *
 * Pour en ajouter un : une classe qui en hérite, son récepteur (`@AndroidEntryPoint`, déclaré dans le manifeste) et
 * `@Binds @IntoSet` vers [SaimeWidget]. Mises à jour et épinglage suivent. L'image du sélecteur est `previewImage`, dans
 * la description du widget : HyperOS ignore les aperçus que Glance sait générer.
 */
abstract class SaimeWidget(private val source: WidgetSource) : GlanceAppWidget() {
    /** Nom court, celui de `PIN_WIDGET --es which water`. */
    abstract val name: String

    abstract val receiver: Class<out GlanceAppWidgetReceiver>

    /** @param day `null` si la journée n'a pas pu être calculée. */
    @Composable
    protected abstract fun Content(day: RefreshResult?, settings: Settings)

    final override suspend fun provideGlance(context: Context, id: GlanceId) {
        source.ensureToday()
        val initialSettings = source.settings.get()
        provideContent {
            val day by source.today.state.collectAsState()
            val settings by source.settings.settings.collectAsState(initialSettings)
            Content(day, settings)
        }
    }
}

/** Ce que lisent tous les widgets. */
class WidgetSource @Inject constructor(
    internal val today: TodayStateHolder,
    internal val settings: SettingsRepository,
    private val clock: Clock,
    private val sync: DaySync,
) {
    /** Le lanceur peut réveiller un processus neuf, ou qui n'a rien recalculé depuis hier. */
    internal suspend fun ensureToday() {
        if (today.state.value?.today?.date != clock.today()) sync.run("widget")
    }
}
