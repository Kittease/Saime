package fr.saime.domain.engine.celebration

import fr.saime.domain.model.BadgeId
import fr.saime.domain.model.Celebration
import fr.saime.domain.model.GoalId
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class CelebrationEngineTest {
    private val today = LocalDate.of(2026, 12, 25)
    private val yesterday = today.minusDays(1)

    private fun shown(vararg pending: Celebration): List<Any> =
        CelebrationEngine.steps(pending.toList()).map { step ->
            when (step) {
                is CelebrationStep.Goals -> step.goals
                is CelebrationStep.Full -> step.celebration
            }
        }

    @Test
    fun `rien en attente, rien à montrer`() = assertEquals(emptyList(), CelebrationEngine.steps(emptyList()))

    @Test
    fun `la journée validée est suivie du gel gagné, puis du palier avec son badge`() {
        val validated = Celebration.DayValidated(today, streak = 7)
        val milestone = Celebration.StreakMilestone(today, streak = 7)
        val freeze = Celebration.FreezeEarned(today)
        val badge = Celebration.BadgeEarned(today, BadgeId.STREAK_7)
        val level = Celebration.LevelUp(today, level = 4)
        val goal = Celebration.GoalMet(today, GoalId.WATER)

        assertEquals(
            listOf(
                CelebrationStep.Goals(today, listOf(GoalId.WATER), setOf(goal.key)),
                CelebrationStep.Full(validated),
                CelebrationStep.Full(freeze),
                CelebrationStep.Full(milestone, BadgeId.STREAK_7, keys = setOf(milestone.key, badge.key)),
                CelebrationStep.Full(level),
            ),
            CelebrationEngine.steps(listOf(level, badge, freeze, milestone, validated, goal)),
        )
    }

    @Test
    fun `les nouvelles de la veille passent avant les victoires du jour`() {
        val lost = Celebration.StreakLost(yesterday, lostStreak = 12)
        val chest = Celebration.ChestAvailable(yesterday)
        val sleep = Celebration.GoalMet(today, GoalId.SLEEP_DURATION)
        assertEquals(listOf(lost, listOf(GoalId.SLEEP_DURATION)), shown(sleep, lost))
        assertEquals(listOf(chest, listOf(GoalId.SLEEP_DURATION)), shown(sleep, chest))
    }

    @Test
    fun `une série réparée s'annonce avant la journée qui l'avance`() {
        val repaired = Celebration.StreakRepaired(today, streak = 5)
        val validated = Celebration.DayValidated(today, streak = 6)
        assertEquals(listOf<Any>(repaired, validated), shown(validated, repaired))
    }

    @Test
    fun `un objectif gagné à minuit se fête au nom de la veille`() {
        val screenTime = Celebration.GoalMet(yesterday, GoalId.SCREEN_TIME)
        assertEquals(yesterday, (CelebrationEngine.steps(listOf(screenTime)).single() as CelebrationStep.Goals).date)
    }

    @Test
    fun `les objectifs atteints se fêtent ensemble, une fois chacun`() {
        val goals = listOf(
            Celebration.GoalMet(today, GoalId.WATER),
            Celebration.GoalMet(today, GoalId.READING),
        )
        assertEquals(
            listOf<CelebrationStep>(
                CelebrationStep.Goals(today, listOf(GoalId.WATER, GoalId.READING), goals.map { it.key }.toSet()),
            ),
            CelebrationEngine.steps(goals),
        )
    }

    @Test
    fun `la nuit reçue fête le coucher d'hier avec hier, et le sommeil avec aujourd'hui`() {
        val bedtime = Celebration.GoalMet(yesterday, GoalId.BEDTIME)
        val validated = Celebration.DayValidated(yesterday, 7)
        val sleep = Celebration.GoalMet(today, GoalId.SLEEP_DURATION)
        assertEquals(
            listOf(
                CelebrationStep.Goals(yesterday, listOf(GoalId.BEDTIME), setOf(bedtime.key)),
                CelebrationStep.Full(validated),
                CelebrationStep.Goals(today, listOf(GoalId.SLEEP_DURATION), setOf(sleep.key)),
            ),
            CelebrationEngine.steps(listOf(sleep, validated, bedtime)),
        )
    }

    @Test
    fun `après une absence, les objectifs d'avant tiennent en une seule annonce`() {
        val goals = listOf(
            Celebration.GoalMet(yesterday.minusDays(1), GoalId.WATER),
            Celebration.GoalMet(yesterday, GoalId.WATER),
            Celebration.GoalMet(yesterday, GoalId.BEDTIME),
            Celebration.GoalMet(today, GoalId.STEPS),
        )
        val steps = CelebrationEngine.steps(goals).map { it as CelebrationStep.Goals }
        assertEquals(listOf(yesterday, today), steps.map { it.date })
        assertEquals(listOf(listOf(GoalId.WATER, GoalId.BEDTIME), listOf(GoalId.STEPS)), steps.map { it.goals })
    }

    @Test
    fun `après une absence seul le dernier événement d'un type se montre, et tous sont vus`() {
        val older = Celebration.FreezeUsed(yesterday.minusDays(1), streak = 9)
        val latest = Celebration.FreezeUsed(yesterday, streak = 9)
        assertEquals(
            listOf<CelebrationStep>(CelebrationStep.Full(latest, count = 2, keys = setOf(older.key, latest.key))),
            CelebrationEngine.steps(listOf(latest, older)),
        )
        val levels = listOf(Celebration.LevelUp(today, 5), Celebration.LevelUp(today, 4))
        assertEquals(listOf<Any>(levels.first()), shown(*levels.toTypedArray()))
    }

    @Test
    fun `chaque coffre et chaque badge a son écran`() {
        val chests = listOf(yesterday.minusDays(1), yesterday).map(Celebration::ChestAvailable)
        val badges = listOf(BadgeId.READER, BadgeId.WALKER).map { Celebration.BadgeEarned(today, it) }
        assertEquals(chests + badges, shown(*(badges + chests).toTypedArray()))
    }

    @Test
    fun `un badge n'est absorbé que par l'événement qui le donne`() {
        val perfect = Celebration.DayPerfect(today)
        val perfectBadge = Celebration.BadgeEarned(today, BadgeId.PERFECT_DAY)
        val week = Celebration.BadgeEarned(today, BadgeId.STREAK_7)
        val milestone = Celebration.StreakMilestone(today, streak = 14)
        assertEquals(listOf(milestone, perfect, week), shown(week, perfectBadge, perfect, milestone))
        // La journée parfaite déjà fêtée, son badge se montre seul.
        assertEquals(listOf<Any>(perfectBadge), shown(perfectBadge))
    }

    @Test
    fun `aucune célébration en attente n'est oubliée`() {
        val pending = listOf(
            Celebration.GoalMet(today, GoalId.STEPS),
            Celebration.DayValidated(today, 3),
            Celebration.DayValidated(yesterday, 2),
            Celebration.DayPerfect(today),
            Celebration.ChestAvailable(yesterday),
            Celebration.LevelUp(today, 2),
            Celebration.StreakMilestone(today, 3),
            Celebration.FreezeEarned(today),
            Celebration.FreezeUsed(yesterday, 2),
            Celebration.StreakRepaired(today, 2),
            Celebration.StreakLost(yesterday, 2),
        ) + BadgeId.entries.map { Celebration.BadgeEarned(today, it) }
        val keys = CelebrationEngine.steps(pending).flatMap { it.keys }
        assertEquals(pending.map { it.key }.sorted(), keys.sorted())
    }
}
