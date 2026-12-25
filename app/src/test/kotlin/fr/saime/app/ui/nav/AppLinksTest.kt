package fr.saime.app.ui.nav

import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.saime.app.MainActivity
import fr.saime.domain.model.GoalId
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppLinksTest {

    private val monday = LocalDate.of(2026, 12, 21)

    @Test
    fun `les liens s'ecrivent sous la forme documentee`() {
        assertEquals("saime://today", AppLinks.today().toString())
        assertEquals("saime://goal/WATER", AppLinks.goal(GoalId.WATER).toString())
        assertEquals("saime://recap/2026-12-21", AppLinks.recap(monday).toString())
        assertEquals("saime://focus", AppLinks.focus().toString())
    }

    @Test
    fun `chaque lien ecrit se relit`() {
        assertEquals(Route.Today, AppLinks.parse(AppLinks.today()))
        assertEquals(Route.Recap(monday), AppLinks.parse(AppLinks.recap(monday)))
        assertEquals(Route.Focus, AppLinks.parse(AppLinks.focus()))
        GoalId.entries.forEach { assertEquals(Route.Goal(it), AppLinks.parse(AppLinks.goal(it))) }
    }

    @Test
    fun `un lien inconnu ou mal forme est ignore`() {
        listOf(
            "https://goal/WATER",
            "saime://goal",
            "saime://goal/FOO",
            "saime://goal/WATER/extra",
            "saime://recap/lundi",
            "saime://today/extra",
            "saime://focus/extra",
            "saime://autre",
            "saime:goal",
        ).forEach { assertNull(AppLinks.parse(it.toUri()), it) }
    }

    @Test
    fun `l'intention vise l'activite principale et porte le lien`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val intent = AppLinks.intent(context, AppLinks.goal(GoalId.WATER))
        assertEquals(MainActivity::class.java.name, intent.component?.className)
        assertEquals(AppLinks.goal(GoalId.WATER), intent.data)
        assertEquals(Intent.ACTION_VIEW, intent.action)
    }
}
