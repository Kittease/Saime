package fr.saime.domain.engine.mascot

import fr.saime.domain.engine.streak.StreakEngine
import fr.saime.domain.engine.streak.StreakResult
import fr.saime.domain.model.Chest
import fr.saime.domain.model.DayOutcome
import fr.saime.domain.model.DaySummary
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalProgress
import fr.saime.domain.model.GoalStatus
import fr.saime.domain.model.GoalStatus.MET
import fr.saime.domain.model.GoalStatus.MISSED
import fr.saime.domain.model.GoalStatus.ON_TRACK
import fr.saime.domain.model.GoalStatus.PENDING
import fr.saime.domain.model.GoalStatus.UNKNOWN
import fr.saime.domain.model.MascotMood
import fr.saime.domain.model.NotificationSettings
import fr.saime.domain.model.PlantStage
import fr.saime.domain.model.Settings
import java.time.LocalDate
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

class MascotEngineTest {
    private val date = LocalDate.of(2026, 12, 25)

    private fun at(hour: Int, minute: Int = 0): LocalTime = LocalTime.of(hour, minute)

    private fun goal(
        id: GoalId,
        status: GoalStatus,
        ratio: Float = 0f,
        target: Double = 1.0,
        value: Double = if (status == MET) target else 0.0,
    ) = GoalProgress(id, status, value, target, ratio, halfDone = false)

    private fun day(
        goals: List<GoalProgress>,
        date: LocalDate = this.date,
        threshold: Int = 5,
        paused: Boolean = false,
        closed: Boolean = false,
    ) = DaySummary(
        date = date,
        goals = goals,
        metCount = goals.count { it.status == MET || it.status == ON_TRACK },
        activeCount = goals.size,
        threshold = threshold,
        closed = closed,
        paused = paused,
        outcome = DayOutcome.IN_PROGRESS,
        xp = 0,
    )

    /** Aujourd'hui : [met] objectifs atteints, puis [missed] ratés, les autres en attente. */
    private fun today(met: Int, missed: Int = 0, threshold: Int = 5, paused: Boolean = false) = day(
        ORDER.mapIndexed { i, id ->
            goal(id, if (i < met) MET else if (i < met + missed) MISSED else if (id in NIGHT) UNKNOWN else PENDING)
        },
        threshold = threshold,
        paused = paused,
    )

    /** La série après des journées passées à [history] objectifs atteints sur 7, la dernière étant hier. */
    private fun streak(today: DaySummary, vararg history: Int): StreakResult {
        val past = history.mapIndexed { i, met ->
            day(
                GoalId.entries.mapIndexed { g, id -> goal(id, if (g < met) MET else MISSED) },
                date = date.minusDays((history.size - i).toLong()),
                closed = true,
            )
        }
        return StreakEngine.replay(past, today)
    }

    private fun state(
        today: DaySummary,
        time: LocalTime,
        vararg history: Int,
        settings: Settings = Settings(),
        chests: List<Chest> = emptyList(),
        level: Int = 1,
    ) = MascotEngine.state(today, streak(today, *history), time, level, settings, chests)

    private fun MascotState.assert(mood: MascotMood, situation: MascotSituation) =
        assertEquals(mood to situation, this.mood to this.situation)

    // --- Humeur ---

    @Test
    fun `heures de silence, elle dort, même journée validée ou série en danger`() {
        for (time in listOf(at(22, 30), at(23, 59), at(0), at(7, 29))) {
            for (met in listOf(0, 3, 5, 7)) {
                state(today(met), time, 5, 5).assert(MascotMood.ASLEEP, MascotSituation.NIGHT)
            }
        }
        assertNotEquals(MascotMood.ASLEEP, state(today(0), at(22, 29)).mood)
        assertNotEquals(MascotMood.ASLEEP, state(today(0), at(7, 30)).mood)
    }

    @Test
    fun `un silence qui commence après minuit ne couvre pas la soirée`() {
        val settings = Settings(notifications = NotificationSettings(quietStart = at(0, 30)))
        assertNotEquals(MascotMood.ASLEEP, state(today(0), at(23), settings = settings).mood)
        assertNotEquals(MascotMood.ASLEEP, state(today(0), at(0, 29), settings = settings).mood)
        assertEquals(MascotMood.ASLEEP, state(today(0), at(0, 30), settings = settings).mood)
        assertNotEquals(MascotMood.ASLEEP, state(today(0), at(7, 30), settings = settings).mood)
    }

    @Test
    fun `aucun objectif à 10 h, elle est neutre`() {
        state(today(0), at(10)).assert(MascotMood.NEUTRAL, MascotSituation.MORNING)
        state(today(0), at(10), 5, 5).assert(MascotMood.NEUTRAL, MascotSituation.MORNING)
    }

    @Test
    fun `contente à partir de la moitié du seuil`() {
        assertEquals(MascotMood.NEUTRAL, state(today(2), at(14)).mood)
        assertEquals(MascotMood.HAPPY, state(today(3), at(14)).mood)
        assertEquals(MascotMood.NEUTRAL, state(today(1, threshold = 4), at(14)).mood)
        assertEquals(MascotMood.HAPPY, state(today(2, threshold = 4), at(14)).mood)
    }

    @Test
    fun `radieuse dès que la journée est validée, même le soir`() {
        state(today(5), at(14), 5).assert(MascotMood.RADIANT, MascotSituation.VALIDATED)
        state(today(6), at(19), 5).assert(MascotMood.RADIANT, MascotSituation.VALIDATED)
        state(today(7), at(19), 5).assert(MascotMood.RADIANT, MascotSituation.PERFECT)
    }

    @Test
    fun `fanée après 18 h quand la série est en danger`() {
        assertEquals(MascotMood.HAPPY, state(today(4), at(17, 59), 5).mood)
        state(today(4), at(18), 5).assert(MascotMood.WILTING, MascotSituation.STREAK_IN_DANGER)
        state(today(0), at(19), 5).assert(MascotMood.WILTING, MascotSituation.STREAK_IN_DANGER)
    }

    @Test
    fun `le soir sans série à perdre, ou en pause, elle ne fane pas`() {
        state(today(0), at(19)).assert(MascotMood.NEUTRAL, MascotSituation.SLOW_START)
        assertEquals(MascotMood.NEUTRAL, state(today(0, paused = true), at(19), 5).mood)
    }

    @Test
    fun `lendemain d'une série perdue, fanée jusqu'au premier objectif atteint`() {
        // Premier raté couvert par le gel de départ, le second casse la série.
        val broken = intArrayOf(5, 0, 0)
        for (time in listOf(at(8), at(14), at(20))) {
            state(today(0), time, *broken).assert(MascotMood.WILTING, MascotSituation.AFTER_BREAK)
        }
        state(today(1), at(14), *broken).assert(MascotMood.NEUTRAL, MascotSituation.COMEBACK)
        assertEquals(MascotMood.HAPPY, state(today(3), at(14), *broken).mood)
        assertEquals(MascotMood.RADIANT, state(today(5), at(14), *broken).mood)
    }

    @Test
    fun `le temps d'écran sous sa limite et le jour de repos ne consolent pas d'une série perdue`() {
        val free = listOf(
            goal(GoalId.SCREEN_TIME, ON_TRACK),
            goal(GoalId.SPORT, MET, target = 0.0),
            goal(GoalId.WATER, PENDING),
            goal(GoalId.READING, PENDING),
        )
        assertEquals(MascotMood.WILTING, state(day(free, threshold = 4), at(10), 5, 0, 0).mood)

        val bonusSession = free.map { if (it.goal == GoalId.SPORT) it.copy(value = 1.0) else it }
        assertEquals(MascotMood.HAPPY, state(day(bonusSession, threshold = 4), at(10), 5, 0, 0).mood)
    }

    @Test
    fun `sans série perdue la veille, elle ne fane pas le matin`() {
        // Gel consommé hier.
        state(today(0), at(10), 5, 0).assert(MascotMood.NEUTRAL, MascotSituation.MORNING)
        // Journée ratée, mais la série était déjà à zéro : retour gagnant sans deuil.
        state(today(0), at(10), 0, 0).assert(MascotMood.NEUTRAL, MascotSituation.COMEBACK)
        state(today(0), at(10), 5, 0, 0, 0).assert(MascotMood.NEUTRAL, MascotSituation.COMEBACK)
        // En pause, rien à regretter.
        assertEquals(MascotMood.NEUTRAL, state(today(0, paused = true), at(10), 5, 0, 0).mood)
    }

    @Test
    fun `sans objectif actif, elle reste neutre`() {
        val empty = day(emptyList(), threshold = 0)
        assertEquals(MascotMood.NEUTRAL, state(empty, at(10)).mood)
        assertEquals(MascotMood.NEUTRAL, state(empty, at(15)).mood)
    }

    @Test
    fun `le stade suit le niveau`() {
        assertEquals(PlantStage.SEED, state(today(0), at(10), level = 1).stage)
        assertEquals(PlantStage.SHOOT, state(today(0), at(10), level = 6).stage)
        assertEquals(PlantStage.BLOOMING_TREE, state(today(0), at(10), level = 25).stage)
    }

    // --- Situation ---

    @Test
    fun `la journée avance du matin à presque validée`() {
        state(today(3), at(8)).assert(MascotMood.HAPPY, MascotSituation.MORNING)
        assertEquals(MascotSituation.MORNING, state(today(0), at(10, 59)).situation)
        assertEquals(MascotSituation.SLOW_START, state(today(2), at(11)).situation)
        assertEquals(MascotSituation.MIDWAY, state(today(3), at(11)).situation)
        assertEquals(MascotSituation.ALMOST_VALIDATED, state(today(4), at(8)).situation)
        assertEquals(MascotSituation.ALMOST_VALIDATED, state(today(4), at(16)).situation)
    }

    @Test
    fun `coffre à ouvrir, s'il est disponible et pas encore ouvert`() {
        fun situation(chest: Chest, met: Int = 1, time: LocalTime = at(9)) =
            state(today(met), time, 7, chests = listOf(chest)).situation

        val yesterday = date.minusDays(1)
        assertEquals(MascotSituation.CHEST_TO_OPEN, situation(Chest(yesterday)))
        assertEquals(MascotSituation.MORNING, situation(Chest(yesterday, openedOn = date)))
        assertEquals(MascotSituation.MORNING, situation(Chest(date)))
        // Ce qui presse ou se fête passe avant.
        assertEquals(MascotSituation.STREAK_IN_DANGER, situation(Chest(yesterday), time = at(19)))
        assertEquals(MascotSituation.VALIDATED, situation(Chest(yesterday), met = 5))
    }

    @Test
    fun `en pause, elle ne parle que de la pause, quels que soient l'heure, les objectifs et la série`() {
        val chest = Chest(date.minusDays(1))
        for (time in listOf(at(8), at(14), at(19))) {
            for (met in 0..7) for (history in listOf(intArrayOf(), intArrayOf(5, 5), intArrayOf(5, 0, 0))) {
                val state = state(today(met, paused = true), time, *history, chests = listOf(chest))
                state.assert(if (met >= 3) MascotMood.HAPPY else MascotMood.NEUTRAL, MascotSituation.PAUSED)
            }
        }
        state(today(3, missed = 4, paused = true), at(14)).assert(MascotMood.HAPPY, MascotSituation.PAUSED)
        state(today(5, paused = true), at(23)).assert(MascotMood.ASLEEP, MascotSituation.NIGHT)
    }

    @Test
    fun `les répliques de pause ne réclament aucun objectif`() {
        val lines = MascotLines.catalog.getValue(MascotSituation.PAUSED)
        assertEquals(emptyList(), lines.filter { line -> listOf("{idea}", "{remaining}", "{met}").any { it in line } })
    }

    @Test
    fun `journée hors d'atteinte, elle ne réclame plus d'objectifs`() {
        assertEquals(MascotSituation.MIDWAY, state(today(3, missed = 2), at(14)).situation)
        assertEquals(MascotSituation.OUT_OF_REACH, state(today(3, missed = 3), at(14)).situation)
        state(today(4, missed = 3), at(19), 5).assert(MascotMood.WILTING, MascotSituation.OUT_OF_REACH)
    }

    @Test
    fun `une nuit trop courte est perdue, le seuil peut devenir hors d'atteinte`() {
        val goals = listOf(
            goal(GoalId.SCREEN_TIME, MISSED),
            goal(GoalId.BEDTIME, MISSED),
            goal(GoalId.SLEEP_DURATION, MISSED, ratio = 0.9f),
        ) + listOf(GoalId.STEPS, GoalId.READING, GoalId.SPORT, GoalId.WATER).map { goal(it, PENDING) }
        assertEquals(MascotSituation.OUT_OF_REACH, state(day(goals), at(14)).situation)
        assertEquals(MascotSituation.SLOW_START, state(day(goals, threshold = 4), at(14)).situation)
    }

    // --- Valeurs citées ---

    private fun MascotState.fill(template: String): String? = values.render(template)?.replace('\u00A0', ' ')

    @Test
    fun `les valeurs citées décrivent la journée`() {
        val state = state(today(3), at(19, 20), 5, 5, 5, 5, 5, 5, settings = Settings(firstName = "Camille"))
        assertEquals(
            "Bonjour, Camille. 6 jours, puis 7 jours. 3 objectifs sur 5, il manque 2 objectifs.",
            state.fill("Bonjour{name}. {streak}, puis {next}. {met} sur {threshold}, il manque {remaining}."),
        )
        assertEquals("Vendredi, 19 h, plus de 4 h, 4 objectifs", state.fill("{day}, {hour}, plus de {left}, {perfect}"))
    }

    @Test
    fun `elle propose l'objectif le plus avancé, à égalité le plus vite fait, jamais une nuit passée`() {
        fun idea(vararg goals: GoalProgress): String? =
            state(day(goals.toList(), threshold = goals.count { it.status != MISSED }), at(14)).fill("{idea}")

        val screen = goal(GoalId.SCREEN_TIME, UNKNOWN)
        val water = goal(GoalId.WATER, PENDING)
        val steps = goal(GoalId.STEPS, PENDING, ratio = 0.8f)
        assertEquals("Un verre d'eau", idea(screen, goal(GoalId.READING, PENDING), water))
        assertEquals("Quelques pas", idea(screen, steps, water))
        assertEquals("Un verre d'eau", idea(screen, goal(GoalId.SLEEP_DURATION, MISSED, ratio = 0.9f), water))
        assertEquals("La séance du jour", idea(screen, goal(GoalId.SLEEP_DURATION, UNKNOWN), goal(GoalId.SPORT, PENDING)))
        assertEquals("Une synchro de la montre", idea(screen, goal(GoalId.SLEEP_DURATION, UNKNOWN)))
        assertNull(idea(screen))
        // Le coucher du soir ne se propose pas en plein après-midi.
        assertNull(idea(screen, goal(GoalId.BEDTIME, PENDING)))
    }

    @Test
    fun `le soir, le coucher est la dernière idée à proposer`() {
        fun idea(vararg goals: GoalProgress) = state(day(goals.toList(), threshold = goals.size), at(20)).fill("{idea}")
        val bedtime = goal(GoalId.BEDTIME, PENDING)
        assertEquals("Un coucher à l'heure", idea(goal(GoalId.STEPS, MET), bedtime))
        assertEquals("Un chapitre", idea(goal(GoalId.READING, PENDING), bedtime))
    }

    @Test
    fun `le plus avancé ne se cite qu'une fois commencé`() {
        val reading = goal(GoalId.READING, PENDING)
        assertNull(state(day(listOf(reading)), at(14)).fill("{closest}"))
        val steps = goal(GoalId.STEPS, PENDING, ratio = 0.3f)
        assertEquals("Les pas", state(day(listOf(reading, steps)), at(14)).fill("{closest}"))
    }

    @Test
    fun `un objectif réussi ne se cite que s'il a été gagné aujourd'hui`() {
        val free = listOf(goal(GoalId.SCREEN_TIME, ON_TRACK), goal(GoalId.SPORT, MET, target = 0.0), goal(GoalId.BEDTIME, MET))
        assertNull(state(day(free), at(14)).fill("{done}"))
        assertEquals("L'eau", state(day(free + goal(GoalId.WATER, MET)), at(14)).fill("{done}"))
    }

    @Test
    fun `les pas s'arrondissent en dessous, et se taisent sous 1 000`() {
        fun steps(value: Double) = state(day(listOf(goal(GoalId.STEPS, PENDING, value = value))), at(14)).fill("{steps}")
        assertNull(steps(999.0))
        assertEquals("1 000 pas", steps(1_000.0))
        assertEquals("12 000 pas", steps(12_990.0))
    }

    @Test
    fun `une journée parfaite devenue impossible ne se propose pas`() {
        assertEquals("2 objectifs", state(today(5), at(14)).fill("{perfect}"))
        assertNull(state(today(5, missed = 1), at(14)).fill("{perfect}"))
        assertNull(state(today(7), at(14)).fill("{perfect}"))
    }

    @Test
    fun `le gel et la réparation ne se citent que s'ils existent`() {
        assertEquals("1 gel", state(today(1), at(19), 5).fill("{freezes}"))
        assertNull(state(today(1), at(19)).fill("{freezes}"))
        assertNull(state(today(1), at(19), 5).fill("{repair}"))
        val broken = state(today(1), at(14), 5, 5, 0, 0)
        assertEquals("6 objectifs pour 2 jours", broken.fill("{repair} pour {lost}"))
        assertNull(broken.fill("{freezes}"))
    }

    @Test
    fun `certaines répliques sont réservées à un moment`() {
        fun moments(time: LocalTime, date: LocalDate = this.date) = state(today(0).copy(date = date), time).let { state ->
            listOf("{early}", "{evening}", "{weekend}").filter { state.fill(it) != null }
        }
        assertEquals(emptyList(), moments(at(3, 59)))
        assertEquals(listOf("{early}"), moments(at(4)))
        assertEquals(listOf("{early}"), moments(at(10, 59)))
        assertEquals(emptyList(), moments(at(11)))
        assertEquals(listOf("{evening}"), moments(at(18)))
        assertEquals(listOf("{weekend}"), moments(at(14), LocalDate.of(2026, 12, 26)))
    }

    @Test
    fun `la nuit, elle ne réclame rien pendant une pause`() {
        assertEquals("2 objectifs", state(today(3), at(23)).fill("{remaining}"))
        assertNull(state(today(3, paused = true), at(23)).fill("{remaining}"))
        assertNull(state(today(5, paused = true), at(23)).fill("{validated}"))
    }

    private companion object {
        val NIGHT = setOf(GoalId.SLEEP_DURATION, GoalId.BEDTIME)
        val ORDER = listOf(
            GoalId.WATER,
            GoalId.READING,
            GoalId.STEPS,
            GoalId.SPORT,
            GoalId.SCREEN_TIME,
            GoalId.SLEEP_DURATION,
            GoalId.BEDTIME,
        )
    }
}
