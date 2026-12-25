package fr.saime.domain.engine.focus

import fr.saime.domain.model.FocusSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FocusNumberTest {
    private val bounds = mapOf(
        FocusNumber.FOCUS_MINUTES to 5..90,
        FocusNumber.SHORT_BREAK_MINUTES to 1..30,
        FocusNumber.LONG_BREAK_MINUTES to 5..60,
        FocusNumber.FOCUSES_PER_CYCLE to 2..8,
    )

    @Test
    fun `chaque réglage va cran par cran d'une borne à l'autre, sans la dépasser`() {
        for (number in FocusNumber.entries) {
            val range = bounds.getValue(number)
            var settings = number.set(FocusSettings(), -1_000)
            assertEquals(range.first, number.valueIn(settings), "$number")
            assertNull(number.below(settings), "$number")

            while (true) settings = number.set(settings, number.above(settings) ?: break)
            assertEquals(range.last, number.valueIn(settings), "$number")
            assertEquals(settings, number.set(settings, 1_000), "$number")
        }
    }

    @Test
    fun `un cran de plus puis de moins revient au même réglage, sans toucher aux autres`() {
        val initial = FocusSettings()
        for (number in FocusNumber.entries) {
            val more = number.set(initial, number.above(initial)!!)
            for (other in FocusNumber.entries - number) assertEquals(other.valueIn(initial), other.valueIn(more))
            assertEquals(initial, number.set(more, number.below(more)!!), "$number")
        }
    }

    @Test
    fun `les réglages par défaut sont entre les bornes, une valeur absurde y est ramenée`() {
        assertEquals(FocusSettings(), FocusSettings().bounded())
        assertEquals(
            FocusSettings(focusMinutes = 90, shortBreakMinutes = 1, longBreakMinutes = 5, focusesPerCycle = 8),
            FocusSettings(focusMinutes = 600, shortBreakMinutes = 0, longBreakMinutes = -1, focusesPerCycle = 99).bounded(),
        )
    }
}
