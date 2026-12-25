package fr.saime.app.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.glance.appwidget.GlanceAppWidgetManager
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** Tous les widgets de l'application, et ce que le lanceur en connaît. */
class SaimeWidgets @Inject constructor(
    @ApplicationContext private val context: Context,
    private val widgets: Set<@JvmSuppressWildcards SaimeWidget>,
) {
    private val system = AppWidgetManager.getInstance(context)
    private val glance = GlanceAppWidgetManager(context)

    val names: List<String> get() = widgets.map { it.name }.sorted()

    /** Vrai si au moins un widget est posé sur un écran d'accueil. */
    fun anyPlaced(): Boolean = widgets.any { it.placedIds().isNotEmpty() }

    /** Redessine tous les widgets posés. */
    suspend fun updateAll() = widgets.forEach { widget ->
        widget.placedIds().forEach { widget.update(context, glance.getGlanceIdBy(it)) }
    }

    /**
     * Demande au lanceur d'ajouter le widget [name] ; l'utilisateur confirme. L'application doit être à l'écran.
     *
     * @return faux si le lanceur ne sait pas le faire. Vrai ne dit pas que le widget est posé : voir [anyPlaced].
     */
    suspend fun requestPin(name: String): Boolean {
        val widget = requireNotNull(widgets.find { it.name == name }) { "widget inconnu « $name », au choix : $names" }
        return glance.requestPinGlanceAppWidget(widget.receiver)
    }

    private fun SaimeWidget.placedIds(): IntArray = system.getAppWidgetIds(ComponentName(context, receiver))
}
