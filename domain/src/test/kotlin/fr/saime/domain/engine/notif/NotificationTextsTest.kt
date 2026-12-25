package fr.saime.domain.engine.notif

import fr.saime.domain.model.Chest
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.NotificationKind
import fr.saime.domain.model.NotificationKind.BEHIND_WATER
import fr.saime.domain.model.NotificationKind.MORNING_BRIEF
import fr.saime.domain.model.NotificationKind.STREAK_SAVER
import fr.saime.domain.model.NotificationKind.WEEKLY_RECAP
import fr.saime.domain.model.PlayerState
import java.time.Duration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class NotificationTextsTest {
    private val evening = instant(WEDNESDAY, "21:15")
    private val named = READY.copy(firstName = "Alex", currentBook = "Dune")

    private fun variant(id: String) = NotificationTexts.all.single { it.id == id }

    @Test
    fun `au moins 8 variantes par type, aux identifiants uniques`() {
        val byKind = NotificationTexts.all.groupBy { it.kind }
        NotificationKind.entries.forEach { assertTrue(byKind.getValue(it).size >= 8, "$it") }
        assertEquals(NotificationTexts.all.size, NotificationTexts.all.distinctBy { it.id }.size)
        assertEquals(NotificationTexts.all.size, NotificationTexts.all.distinctBy { it.title + it.body }.size)
    }

    @Test
    fun `au moins 8 variantes utilisables sans prénom ni livre en cours`() {
        val planner = input(evening, streak = STREAK_OF_12)
        NotificationKind.entries.forEach {
            assertTrue(NotificationComposer(planner).candidates(it).size >= 8, "$it")
        }
    }

    @Test
    fun `le ton qui rappelle la série n'apparaît que dans STREAK_SAVER, et jamais sans série`() {
        val stakes = NotificationTexts.all.filter { it.tone == NotificationTone.STAKES }
        assertTrue(stakes.isNotEmpty())
        stakes.forEach {
            assertEquals(STREAK_SAVER, it.kind)
            assertTrue("streak" in it.placeholders)
        }
    }

    @Test
    fun `le ton qui rappelle la série pèse plus quand elle est longue`() {
        fun stakesShare(streak: Int): Double {
            val composer = NotificationComposer(input(evening, streak = StreakStatus(streak, atRisk = true, freezesInStock = 0)))
            val texts = composer.candidates(STREAK_SAVER)
            return texts.filter { it.tone == NotificationTone.STAKES }.sumOf(composer::weight) / texts.sumOf(composer::weight)
        }
        assertTrue(stakesShare(2) < stakesShare(10))
        assertTrue(stakesShare(10) < stakesShare(30))
    }

    @Test
    fun `tous les textes se remplissent, restent courts et ne laissent aucun marqueur`() {
        val lost = day(sleepMinutes = 300, bedtimeMinutes = 800, screenMinutes = 40)
        val states = listOf(
            input(evening, named, streak = STREAK_OF_12),
            input(evening, named, today = lost, streak = STREAK_OF_12.copy(freezesInStock = 2)),
            input(evening, named, today = day(chapters = 1, sessions = 1, bedtimeMinutes = null), streak = STREAK_OF_12),
        )
        val rendered = states.flatMap { state ->
            NotificationTexts.all.filter { it in NotificationComposer(state).candidates(it.kind) }
                .map { it.id to assertNotNull(NotificationPlanner.compose(it.kind, state, it.id)) }
        }
        assertEquals(NotificationTexts.all.map { it.id }.toSet(), rendered.map { it.first }.toSet())
        rendered.forEach { (id, notification) ->
            assertEquals(id, notification.variant)
            assertFalse('{' in notification.title + notification.text, notification.text)
            assertTrue(notification.title.length in 1..45, notification.title)
            assertTrue(notification.text.length in 1..170, notification.text)
            assertTrue(notification.actions.size <= 3)
        }
    }

    @Test
    fun `brief - nuit, séance, série et coffre, seulement ce qui est connu`() {
        val chest = PlayerState(lastOpenedAt = evening, chests = listOf(Chest(earnedOn = WEDNESDAY.minusDays(1))))
        val morning = instant(WEDNESDAY, "08:15")
        fun brief(planner: PlannerInput) = NotificationPlanner.compose(MORNING_BRIEF, planner, "morning_brief.greeting")?.text
        assertEquals(
            "Nuit de 8\u00A0h. Séance du jour\u00A0: cardio. Série de 12 jours. Un coffre à ouvrir.",
            brief(input(morning, streak = STREAK_OF_12, player = chest)),
        )
        val noSport = READY.copy(enabledGoals = READY.enabledGoals - GoalId.SPORT)
        assertEquals(
            "Il faut 5 objectifs pour valider la journée.",
            brief(input(morning, noSport, today = day(settings = noSport, sleepMinutes = null))),
        )
    }

    @Test
    fun `quantités écrites à la française`() {
        val planner = input(evening, today = day(waterMl = 750, steps = 3_200))
        val water = NotificationPlanner.compose(BEHIND_WATER, planner, "behind_water.glasses_left")
        assertEquals("Encore 5 verres d'eau", water?.title)
        assertEquals("Tu en es à 75\u00A0cL sur 2\u00A0L.", water?.text)
        val steps = NotificationPlanner.compose(NotificationKind.BEHIND_STEPS, planner, "behind_steps.behind")?.text
        assertEquals("Tu en es à 3\u202F200 pas. Il manque 6\u202F800 pas.", steps)
    }

    @Test
    fun `une variante utilisée hier est moins probable, et remonte avec le temps`() {
        val text = variant("weekly_recap.week")
        fun weightAfter(days: Long): Double {
            val log = listOf(sent(WEEKLY_RECAP, evening - Duration.ofDays(days), text.id))
            return NotificationComposer(input(evening, log = log)).weight(text)
        }
        val never = NotificationComposer(input(evening)).weight(text)
        assertTrue(weightAfter(1) < weightAfter(15))
        assertTrue(weightAfter(15) < weightAfter(60))
        assertTrue(weightAfter(60) < never)
        // Demi-vie : la pénalité vaut 1/2 au bout de 15 jours. L'envoi sans action ramène l'efficacité de 1/2 à 1/3.
        assertEquals(0.5, weightAfter(15) / never / (2.0 / 3), absoluteTolerance = 1e-9)
    }

    @Test
    fun `une variante utilisée hier sort bien moins souvent`() {
        val yesterdays = "weekly_recap.week"
        val draws = (0L until 2_000).map { offset ->
            val now = evening + Duration.ofDays(offset)
            val log = listOf(sent(WEEKLY_RECAP, now - Duration.ofDays(1), yesterdays))
            assertNotNull(NotificationPlanner.compose(WEEKLY_RECAP, input(now, log = log))).variant
        }.groupingBy { it }.eachCount()
        assertEquals(8, draws.size + if (yesterdays in draws) 0 else 1)
        val others = draws - yesterdays
        assertTrue((draws[yesterdays] ?: 0) * 4 < others.values.min(), "$draws")
    }

    @Test
    fun `une variante qui a fait agir dans les 2 heures monte`() {
        val text = variant("behind_water.kitchen")
        val at = evening - Duration.ofDays(30)
        fun weight(actedAfter: Duration?) = NotificationComposer(
            input(evening, log = listOf(sent(BEHIND_WATER, at, text.id, actedAt = actedAfter?.let { at + it }))),
        ).weight(text)
        assertTrue(weight(Duration.ofMinutes(20)) > weight(null))
        assertEquals(weight(null), weight(Duration.ofHours(3)))
    }

    @Test
    fun `une variante imposée qui ne convient plus est remplacée`() {
        val validated = input(evening, today = day(waterMl = 1_750), streak = STREAK_OF_12)
        val kept = NotificationPlanner.compose(STREAK_SAVER, validated, "streak_saver.stakes_streak")
        assertEquals("streak_saver.stakes_streak", kept?.variant)
        val replaced = NotificationPlanner.compose(STREAK_SAVER, validated, "streak_saver.freeze_protects")
        assertFalse(assertNotNull(replaced).variant.contains("freeze"))
    }
}
