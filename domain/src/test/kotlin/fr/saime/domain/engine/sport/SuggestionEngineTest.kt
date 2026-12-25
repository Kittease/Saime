package fr.saime.domain.engine.sport

import fr.saime.domain.model.SportStepType
import fr.saime.domain.model.Suggestion
import fr.saime.domain.time.FixedClock
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals

class SuggestionEngineTest {
    private val today = LocalDate.of(2026, 12, 25)
    private val yesterday = today.minusDays(1)
    private val days = listOf(yesterday, today)

    private fun session(start: String, duration: Duration, id: String = start): WatchSession {
        val from = LocalDateTime.parse(start).atZone(FixedClock.PARIS).toInstant()
        return WatchSession(id, from, from + duration, FixedClock.PARIS, SportStepType.CARDIO, "course")
    }

    @Test
    fun `une séance devient une suggestion en attente`() {
        val session = session("2026-12-25T18:00", Duration.ofMinutes(32), id = "run")

        assertEquals(
            listOf(Suggestion("run", today, session.start, 32, SportStepType.CARDIO, "course")),
            SuggestionEngine.suggest(listOf(session), days),
        )
    }

    @Test
    fun `moins de dix minutes ne se propose pas`() {
        val sessions = listOf(
            session("2026-12-25T08:00", Duration.ofMinutes(8)),
            session("2026-12-25T09:00", Duration.ofMinutes(10).minusSeconds(1)),
            session("2026-12-25T10:00", Duration.ofMinutes(10)),
        )

        assertEquals(listOf("2026-12-25T10:00"), SuggestionEngine.suggest(sessions, days).map { it.id })
    }

    @Test
    fun `une séance compte pour le jour où elle a commencé`() {
        val sessions = listOf(
            session("2026-12-25T00:05", Duration.ofMinutes(20)),
            session("2026-12-24T23:50", Duration.ofMinutes(40)),
        )

        assertEquals(listOf(yesterday, today), SuggestionEngine.suggest(sessions, days).map { it.date })
    }

    @Test
    fun `une séance d'un jour non demandé est écartée`() {
        val sessions = listOf(session("2026-12-23T18:00", Duration.ofMinutes(40)))

        assertEquals(emptyList(), SuggestionEngine.suggest(sessions, days))
    }

    @Test
    fun `seuls hier et aujourd'hui restent ouverts`() {
        val asked = (0L..4L).map { today.plusDays(1).minusDays(it) }

        assertEquals(setOf(yesterday, today), SuggestionEngine.openDays(asked, today).toSet())
    }
}
