package fr.saime.app.ui.nav

import fr.saime.app.ui.nav.PageTransition.ENTER
import fr.saime.app.ui.nav.PageTransition.RETURN
import fr.saime.app.ui.nav.PageTransition.SWITCH
import fr.saime.domain.model.GoalId
import java.time.LocalDate
import kotlin.test.assertEquals
import org.junit.Test

class PageTransitionTest {

    private val roots = listOf(Route.Today, Route.Journey, Route.Settings, Route.Onboarding)
    private val subPages = listOf(
        Route.Goal(GoalId.WATER),
        Route.Recap(LocalDate.of(2026, 12, 21)),
        Route.GoalsSettings,
        Route.SportSettings,
        Route.AppsSettings,
        Route.NotificationsSettings,
        Route.SourcesSettings,
        Route.DataSettings,
    )
    private val pages = roots + subPages

    private fun transition(from: Route, to: Route, back: Boolean, stacked: Boolean = true, reduced: Boolean = false) =
        pageTransition(from.level, to.level, back, stacked, reduced)

    private fun forEachPair(check: (Route, Route) -> Unit) =
        pages.forEach { from -> pages.filter { it != from }.forEach { to -> check(from, to) } }

    @Test
    fun `le retour est l'inverse de l'aller pour chaque paire`() = forEachPair { from, to ->
        val inverse = when (transition(from, to, back = false)) {
            ENTER -> RETURN
            RETURN -> ENTER
            SWITCH -> SWITCH
        }
        assertEquals(inverse, transition(to, from, back = true), "$from puis $to")
    }

    @Test
    fun `une page s'ouvre par la droite, depuis un onglet, l'accueil ou une autre page`() = subPages.forEach { page ->
        (pages - page).forEach { from -> assertEquals(ENTER, transition(from, page, back = false), "$from vers $page") }
    }

    @Test
    fun `les onglets ne glissent jamais`() = roots.forEach { from ->
        (roots - from).forEach { to ->
            assertEquals(SWITCH, transition(from, to, back = false), "$from vers $to")
            assertEquals(SWITCH, transition(from, to, back = true), "$from vers $to, en retour")
        }
    }

    @Test
    fun `retrouver la sous-page d'un autre onglet ne glisse pas`() = forEachPair { from, to ->
        assertEquals(SWITCH, transition(from, to, back = false, stacked = false), "$from vers $to")
    }

    @Test
    fun `rien ne glisse quand les animations sont reduites`() = forEachPair { from, to ->
        listOf(true, false).forEach { back ->
            assertEquals(SWITCH, transition(from, to, back, reduced = true), "$from vers $to")
        }
    }
}
