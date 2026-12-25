package fr.saime.domain.engine.notif

import fr.saime.domain.model.Entry
import fr.saime.domain.model.EntrySource
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.NotificationKind.ANCHOR_READING
import fr.saime.domain.model.NotificationKind.BEHIND_WATER
import fr.saime.domain.model.NotificationKind.FAREWELL
import fr.saime.domain.model.NotificationKind.FRESH_START
import fr.saime.domain.model.NotificationKind.MORNING_BRIEF
import fr.saime.domain.model.NotificationKind.STREAK_SAVER
import fr.saime.domain.model.NotificationKind.WEEKLY_RECAP
import fr.saime.domain.model.NotificationKind.WIND_DOWN
import fr.saime.domain.model.PlayerState
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NotificationFollowUpTest {

    private fun at(time: String) = instant(WEDNESDAY, time)

    private fun gesture(goal: GoalId, at: Instant, source: EntrySource = EntrySource.MANUAL) =
        Entry(goal = goal, date = at.local().toLocalDate(), at = at, value = 1.0, source = source)

    @Test
    fun `un rappel reste tant que son objectif attend, puis disparaît`() {
        val sent = sent(BEHIND_WATER, at("15:00"))
        assertTrue(NotificationFollowUp.isRelevant(sent, input(at("16:00"), today = day(waterMl = 250))))
        assertFalse(NotificationFollowUp.isRelevant(sent, input(at("16:00"), today = day(waterMl = 2_000))))
    }

    @Test
    fun `une notification de la veille disparaît, sauf le bilan`() {
        val nextDay = WEDNESDAY.plusDays(1)
        val input = input(instant(nextDay, "00:10"))
        for (kind in listOf(MORNING_BRIEF, ANCHOR_READING, BEHIND_WATER, STREAK_SAVER, WIND_DOWN)) {
            assertFalse(NotificationFollowUp.isRelevant(sent(kind, at("21:00")), input), kind.name)
        }
        assertTrue(NotificationFollowUp.isRelevant(sent(WEEKLY_RECAP, at("19:00")), input))
    }

    @Test
    fun `un bilan que rien ne remplace disparaît après une semaine`() {
        val recap = sent(WEEKLY_RECAP, at("19:00"))
        assertTrue(NotificationFollowUp.isRelevant(recap, input(instant(WEDNESDAY.plusDays(6), "23:00"))))
        assertFalse(NotificationFollowUp.isRelevant(recap, input(instant(WEDNESDAY.plusDays(7), "00:10"))))
    }

    @Test
    fun `l'adieu et le nouveau départ disparaissent au retour de l'utilisateur`() {
        for (kind in listOf(FAREWELL, FRESH_START)) {
            val sent = sent(kind, at("09:00"))
            fun relevant(lastOpenedAt: Instant?) = NotificationFollowUp.isRelevant(
                sent,
                input(instant(WEDNESDAY.plusDays(2), "12:00"), player = PlayerState(lastOpenedAt = lastOpenedAt)),
            )
            assertTrue(relevant(null), kind.name)
            assertTrue(relevant(instant(WEDNESDAY.minusDays(8), "12:00")), kind.name)
            assertFalse(relevant(at("09:05")), kind.name)
        }
    }

    @Test
    fun `une notification a fait agir si le geste attendu suit dans les 2 heures`() {
        val sent = sent(BEHIND_WATER, at("15:00")).copy(id = 7)
        fun reactions(vararg entries: Entry) = NotificationFollowUp.newReactions(listOf(sent), entries.toList())

        assertEquals(
            mapOf(7L to at("15:20")),
            reactions(gesture(GoalId.WATER, at("16:00")), gesture(GoalId.WATER, at("15:20"))),
        )
        assertEquals(mapOf(7L to at("17:00")), reactions(gesture(GoalId.WATER, at("17:00"))))
        assertEquals(emptyMap(), reactions(gesture(GoalId.WATER, at("17:01"))))
        assertEquals(emptyMap(), reactions(gesture(GoalId.WATER, at("14:59"))))
        assertEquals(emptyMap(), reactions(gesture(GoalId.READING, at("15:20"))))
        assertEquals(emptyMap(), reactions(gesture(GoalId.WATER, at("15:20"), EntrySource.DEBUG)))
    }

    @Test
    fun `tout geste répond à la série en danger, et une réaction déjà notée le reste`() {
        val saver = sent(STREAK_SAVER, at("21:00")).copy(id = 1)
        val noted = sent(STREAK_SAVER, at("21:00"), actedAt = at("21:01")).copy(id = 2)
        assertEquals(
            mapOf(1L to at("21:30")),
            NotificationFollowUp.newReactions(listOf(saver, noted), listOf(gesture(GoalId.READING, at("21:30")))),
        )
    }
}
