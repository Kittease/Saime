package fr.saime.app.widget.today

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalProgress
import fr.saime.domain.model.GoalStatus
import kotlin.test.assertEquals
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@OptIn(ExperimentalGlanceRemoteViewsApi::class)
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "fr")
class MeasureTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun View.all(): List<View> =
        listOf(this) + if (this is ViewGroup) (0 until childCount).flatMap { getChildAt(it).all() } else emptyList()

    /** Le texte de la mesure, puis ce qu'en dit TalkBack. */
    private suspend fun read(goal: GoalId, status: GoalStatus, value: Double, target: Double): Pair<String, String> {
        val progress = GoalProgress(goal, status, value, target, ratio = 0f, halfDone = false)
        val views = GlanceRemoteViews().compose(context, DpSize(80.dp, 40.dp)) {
            Measure(progress, accessLost = false, textSize = 11, icon = 12.dp, GlanceModifier)
        }.remoteViews.apply(context, FrameLayout(context)).all()
        return views.filterIsInstance<TextView>().single().text.toString() to
            views.firstNotNullOf { it.contentDescription }.toString()
    }

    @Test
    fun `le coucher de ce soir montre l'heure visee, pas une mesure`() = runTest {
        assertEquals(
            "23\u00A0h\u00A000" to "Coucher\u00A0: visé ce soir",
            read(GoalId.BEDTIME, GoalStatus.PENDING, 0.0, 660.0),
        )
        assertEquals(
            "5\u00A0h\u00A035" to "Sommeil\u00A0: Nuit trop courte",
            read(GoalId.SLEEP_DURATION, GoalStatus.MISSED, 335.0, 450.0),
        )
    }
}
