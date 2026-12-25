package fr.saime.domain.engine.streak

import fr.saime.domain.model.DayOutcome
import fr.saime.domain.model.DayOutcome.FROZEN
import fr.saime.domain.model.DayOutcome.IN_PROGRESS
import fr.saime.domain.model.DayOutcome.MISSED
import fr.saime.domain.model.DayOutcome.PAUSED
import fr.saime.domain.model.DayOutcome.PERFECT
import fr.saime.domain.model.DayOutcome.REPAIRED
import fr.saime.domain.model.DayOutcome.VALIDATED
import fr.saime.domain.model.DaySummary
import fr.saime.domain.model.FreezeEvent
import fr.saime.domain.model.FreezeEventKind
import fr.saime.domain.model.FreezeEventKind.CHEST
import fr.saime.domain.model.FreezeEventKind.CONSUMED
import fr.saime.domain.model.FreezeEventKind.EARNED
import fr.saime.domain.model.FreezeEventKind.INITIAL
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalProgress
import fr.saime.domain.model.GoalStatus
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Les journées s'écrivent en nombre d'objectifs atteints sur 7 (seuil 5), [PAUSE] pour une journée en pause.
 * La première est [start].
 */
class StreakEngineTest {
    private val start = LocalDate.of(2026, 1, 1)

    private fun date(index: Int): LocalDate = start.plusDays(index.toLong())

    private fun day(
        index: Int,
        met: Int,
        closed: Boolean = true,
        threshold: Int = 5,
        active: Int = 7,
        statuses: Map<GoalId, GoalStatus>? = null,
    ): DaySummary {
        val paused = met == PAUSE
        val byGoal = statuses ?: GoalId.entries.take(active).mapIndexed { i, goal ->
            goal to if (i < met) GoalStatus.MET else GoalStatus.MISSED
        }.toMap()
        return DaySummary(
            date = date(index),
            goals = byGoal.map { (goal, status) -> GoalProgress(goal, status, 0.0, 1.0, 0f, halfDone = false) },
            metCount = byGoal.values.count { it == GoalStatus.MET || it == GoalStatus.ON_TRACK },
            activeCount = byGoal.size,
            threshold = threshold,
            closed = closed,
            paused = paused,
            outcome = IN_PROGRESS,
            xp = 0,
        )
    }

    private fun replay(past: List<Int>, today: Int = 0, freezeEvents: List<FreezeEvent> = emptyList()): StreakResult =
        StreakEngine.replay(
            closedDays = past.mapIndexed { index, met -> day(index, met) },
            today = day(past.size, today, closed = false),
            freezeEvents = freezeEvents,
        )

    private fun StreakResult.outcomes(): List<DayOutcome> = days.dropLast(1).map { it.outcome }

    private fun StreakResult.eventDates(kind: FreezeEventKind): List<LocalDate> =
        freezeEvents.filter { it.kind == kind }.map { it.date }

    private fun ok(count: Int): List<Int> = List(count) { 5 }

    // --- Série globale

    @Test
    fun `cinq journées validées font une série de 5`() {
        val result = replay(ok(5))

        assertEquals(5, result.current)
        assertEquals(5, result.best)
        assertEquals(List(5) { VALIDATED }, result.outcomes())
        assertEquals(listOf(1, 2, 3, 4, 5, 5), result.days.map { it.streak })
    }

    @Test
    fun `une journée ratée sans gel remet la série à 0 et garde le record`() {
        val result = replay(ok(5) + listOf(4, 4))

        assertEquals(0, result.current)
        assertEquals(5, result.best)
        assertEquals(listOf(FROZEN, MISSED), result.outcomes().takeLast(2))
    }

    @Test
    fun `la journée en cours non validée ne casse rien et met la série en danger`() {
        val result = replay(ok(5), today = 4)

        assertEquals(5, result.current)
        assertEquals(1, result.freezeStock)
        assertEquals(IN_PROGRESS, result.today.outcome)
        assertTrue(result.atRisk)
    }

    /** Clôturée, avec [met] objectifs atteints et un coucher pas encore connu. */
    private fun awaiting(index: Int, met: Int): DaySummary {
        val others = GoalId.entries - GoalId.BEDTIME
        val statuses = others.mapIndexed { i, goal -> goal to if (i < met) GoalStatus.MET else GoalStatus.MISSED }
        return day(index, met, statuses = statuses.toMap() + (GoalId.BEDTIME to GoalStatus.UNKNOWN))
    }

    @Test
    fun `une veille que son coucher peut valider suspend la série, sans la casser ni consommer de gel`() {
        val past = ok(6).mapIndexed { index, met -> day(index, met) } + awaiting(6, met = 4)

        for (today in listOf(0, 6)) {
            val result = StreakEngine.replay(past, day(7, today, closed = false))
            assertEquals(date(6), result.pendingDay)
            assertEquals(IN_PROGRESS, result.outcomes().last())
            assertEquals(6, result.current, "aujourd'hui à $today")
            assertEquals(6, result.best)
            assertEquals(1, result.freezeStock)
            assertEquals(emptyList(), result.eventDates(CONSUMED) + result.eventDates(EARNED))
        }
    }

    @Test
    fun `une veille que son coucher ne changera pas est jugée tout de suite`() {
        val before = ok(3).mapIndexed { index, met -> day(index, met) }
        fun outcome(met: Int) = StreakEngine.replay(before + awaiting(3, met), day(4, 0, closed = false)).let {
            assertNull(it.pendingDay)
            it.outcomes().last()
        }
        assertEquals(FROZEN, outcome(3))
        assertEquals(VALIDATED, outcome(5))
        assertEquals(VALIDATED, outcome(6))
    }

    @Test
    fun `la journée en cours validée avance la série et écarte le danger`() {
        val result = replay(ok(5), today = 5)

        assertEquals(6, result.current)
        assertEquals(6, result.best)
        assertEquals(IN_PROGRESS, result.today.outcome)
        assertFalse(result.atRisk)
    }

    @Test
    fun `une série à 0 n'est pas en danger`() {
        assertFalse(replay(emptyList()).atRisk)
        assertFalse(replay(listOf(0)).atRisk)
    }

    @Test
    fun `tous les objectifs actifs atteints font une journée parfaite`() {
        assertEquals(listOf(PERFECT, VALIDATED), replay(listOf(7, 6)).outcomes())
    }

    @Test
    fun `sans objectif actif la journée n'est pas validée`() {
        val result = StreakEngine.replay(listOf(day(0, 0, threshold = 0, active = 0)), day(1, 0, closed = false))

        assertEquals(listOf(MISSED), result.outcomes())
    }

    @Test
    fun `le premier jour il n'y a que le gel de départ`() {
        val result = replay(emptyList())

        assertEquals(0, result.current)
        assertEquals(1, result.freezeStock)
        assertEquals(listOf(FreezeEvent(start, INITIAL)), result.freezeEvents)
        assertEquals(listOf(start), result.days.map { it.date })
    }

    // --- Gels

    @Test
    fun `un gel est gagné à 7, 14 et 21 tant que le stock n'est pas plein`() {
        // Un gel consommé après chaque gain : il y a toujours de la place pour le suivant.
        val result = replay(ok(7) + 0 + ok(7) + 0 + ok(7))

        assertEquals(21, result.current)
        assertEquals(listOf(date(6), date(14), date(22)), result.eventDates(EARNED))
        assertEquals(listOf(date(7), date(15)), result.eventDates(CONSUMED))
        assertEquals(2, result.freezeStock)
    }

    @Test
    fun `le stock de gels ne dépasse jamais 2`() {
        assertEquals(1, replay(ok(6)).freezeStock)
        assertEquals(2, replay(ok(7)).freezeStock)

        val result = replay(ok(21))
        assertEquals(2, result.freezeStock)
        assertEquals(listOf(date(6)), result.eventDates(EARNED))
    }

    @Test
    fun `atteindre 7 aujourd'hui gagne le gel tout de suite`() {
        val result = replay(ok(6), today = 5)

        assertEquals(7, result.current)
        assertEquals(2, result.freezeStock)
        assertEquals(listOf(date(6)), result.eventDates(EARNED))
    }

    @Test
    fun `rester à 7 grâce à un gel ne regagne pas de gel`() {
        val result = replay(ok(7) + 0)

        assertEquals(7, result.current)
        assertEquals(1, result.freezeStock)
        assertEquals(listOf(date(6)), result.eventDates(EARNED))
    }

    @Test
    fun `une journée ratée avec un gel est gelée et la série conservée sans avancer`() {
        val result = replay(ok(3) + 4)

        assertEquals(FROZEN, result.outcomes().last())
        assertEquals(3, result.current)
        assertEquals(0, result.freezeStock)
        assertEquals(listOf(date(3)), result.eventDates(CONSUMED))
    }

    @Test
    fun `une journée ratée avec une série à 0 ne consomme pas de gel`() {
        val result = replay(listOf(0, 4))

        assertEquals(listOf(MISSED, MISSED), result.outcomes())
        assertEquals(1, result.freezeStock)
        assertEquals(emptyList(), result.eventDates(CONSUMED))
    }

    @Test
    fun `un gel de coffre s'ajoute au stock et couvre le jour de son ouverture`() {
        val chest = FreezeEvent(date(2), CHEST)

        assertEquals(2, replay(ok(2), freezeEvents = listOf(chest)).freezeStock)
        val covered = replay(ok(1) + listOf(0, 0), freezeEvents = listOf(chest))
        assertEquals(listOf(FROZEN, FROZEN), covered.outcomes().drop(1))
    }

    @Test
    fun `un gel de coffre ne sert pas avant son ouverture`() {
        val result = replay(ok(1) + listOf(0, 0), freezeEvents = listOf(FreezeEvent(date(3), CHEST)))

        assertEquals(listOf(FROZEN, MISSED), result.outcomes().drop(1))
        assertEquals(1, result.freezeStock)
    }

    @Test
    fun `un gel de coffre au-delà de 2 est perdu mais son mouvement est conservé`() {
        val chest = FreezeEvent(date(8), CHEST)
        val result = replay(ok(10), freezeEvents = listOf(chest))

        assertEquals(2, result.freezeStock)
        assertTrue(chest in result.freezeEvents)
    }

    // --- Réparation. Dans [broken], la journée 4 consomme le gel de départ et la 5 casse une série de 4.

    private val broken = ok(4) + listOf(0, 0)

    @Test
    fun `atteindre 6 sur 7 le lendemain d'une rupture rétablit la série`() {
        val result = replay(broken + 6)

        assertEquals(listOf(FROZEN, REPAIRED, VALIDATED), result.outcomes().takeLast(3))
        assertEquals(5, result.current)
        assertEquals(listOf(StreakRepair(date(6), restoredStreak = 4, repairedDates = listOf(date(5)))), result.repairs)
    }

    @Test
    fun `atteindre 6 sur 7 le surlendemain répare aussi la journée ratée entre les deux`() {
        val result = replay(broken + listOf(0, 6))

        assertEquals(listOf(REPAIRED, REPAIRED, VALIDATED), result.outcomes().takeLast(3))
        assertEquals(5, result.current)
        assertEquals(listOf(date(5), date(6)), result.repairs.single().repairedDates)
    }

    @Test
    fun `une journée validée entre la rupture et la réparation compte dans la série rétablie`() {
        val result = replay(broken + listOf(5, 6))

        assertEquals(listOf(REPAIRED, VALIDATED, VALIDATED), result.outcomes().takeLast(3))
        assertEquals(6, result.current)
        assertEquals(listOf(date(5)), result.repairs.single().repairedDates)
    }

    @Test
    fun `5 sur 7 ne répare pas`() {
        val result = replay(broken + listOf(5, 5))

        assertEquals(MISSED, result.outcomes()[5])
        assertEquals(2, result.current)
        assertEquals(emptyList(), result.repairs)
    }

    @Test
    fun `6 sur 7 le troisième jour arrive trop tard`() {
        val result = replay(broken + listOf(0, 0, 6))

        assertEquals(listOf(MISSED, MISSED, MISSED, VALIDATED), result.outcomes().takeLast(4))
        assertEquals(1, result.current)
        assertEquals(emptyList(), result.repairs)
    }

    @Test
    fun `la journée en cours répare dès qu'elle atteint 6 sur 7`() {
        val result = replay(broken, today = 6)

        assertEquals(REPAIRED, result.outcomes().last())
        assertEquals(5, result.current)
        assertEquals(date(6), result.repairs.single().date)
        assertNull(result.repairOffer)
    }

    @Test
    fun `une réparation est proposée aujourd'hui et demain, puis plus du tout`() {
        assertEquals(RepairOffer(4, goalsNeeded = 6, lastChance = false), replay(broken).repairOffer)
        assertEquals(RepairOffer(4, goalsNeeded = 6, lastChance = true), replay(broken + 0).repairOffer)
        assertNull(replay(broken + listOf(0, 0)).repairOffer)
        assertNull(replay(ok(4)).repairOffer)
    }

    @Test
    fun `quand le seuil demande déjà tous les objectifs, les atteindre tous répare`() {
        val past = listOf(5, 0, 0).mapIndexed { index, met -> day(index, met, active = 5) }
        val result = StreakEngine.replay(past, day(3, 5, closed = false, active = 5))

        assertEquals(REPAIRED, result.outcomes().last())
        assertEquals(2, result.current)
    }

    @Test
    fun `des journées en pause ne consomment pas le délai de réparation`() {
        val result = replay(broken + listOf(PAUSE, PAUSE, 0, 6))

        assertEquals(listOf(REPAIRED, PAUSED, PAUSED, REPAIRED, VALIDATED), result.outcomes().takeLast(5))
        assertEquals(5, result.current)
    }

    @Test
    fun `réparer ne consomme pas le gel de coffre ouvert après la rupture`() {
        val result = replay(broken + listOf(0, 6), freezeEvents = listOf(FreezeEvent(date(6), CHEST)))

        assertEquals(listOf(REPAIRED, REPAIRED, VALIDATED), result.outcomes().takeLast(3))
        assertEquals(1, result.freezeStock)
    }

    @Test
    fun `une série réparée qui atteint 7 gagne son gel`() {
        val result = replay(ok(6) + listOf(0, 0, 6))

        assertEquals(7, result.current)
        assertEquals(listOf(date(8)), result.eventDates(EARNED))
        assertEquals(1, result.freezeStock)
    }

    @Test
    fun `une seule réparation par période de 30 jours`() {
        // Réparation le jour 3, puis nouvelle rupture et 6 sur 7 à [gap] jours de la première réparation.
        fun secondRepairAfter(gap: Int): StreakResult {
            val first = listOf(5, 0, 0, 6)
            val misses = List(gap - 3) { 0 }
            return replay(first + misses + listOf(5, 0, 6))
        }

        val tooSoon = secondRepairAfter(29)
        assertEquals(listOf(date(3)), tooSoon.repairs.map { it.date })
        assertEquals(1, tooSoon.current)

        val allowed = secondRepairAfter(30)
        assertEquals(listOf(date(3), date(33)), allowed.repairs.map { it.date })
        assertEquals(2, allowed.current)
    }

    @Test
    fun `pas de proposition de réparation dans les 30 jours qui suivent la précédente`() {
        val result = replay(listOf(5, 0, 0, 6, 0))

        assertEquals(MISSED, result.outcomes().last())
        assertNull(result.repairOffer)
    }

    // --- Pause

    @Test
    fun `les journées en pause ne bougent pas la série`() {
        val result = replay(ok(3) + listOf(PAUSE, PAUSE) + ok(1))

        assertEquals(listOf(PAUSED, PAUSED), result.outcomes().subList(3, 5))
        assertEquals(4, result.current)
        assertEquals(1, result.freezeStock)
    }

    @Test
    fun `une journée en pause ne compte pas même si le seuil est atteint`() {
        val paused = day(1, 7).copy(paused = true)
        val result = StreakEngine.replay(listOf(day(0, 5), paused), day(2, 0, closed = false))

        assertEquals(PAUSED, result.outcomes().last())
        assertEquals(1, result.current)
    }

    @Test
    fun `une série n'est pas en danger pendant une pause`() {
        val result = replay(ok(3), today = PAUSE)

        assertEquals(3, result.current)
        assertFalse(result.atRisk)
    }

    // --- Retour gagnant

    @Test
    fun `retour gagnant le lendemain d'une journée ratée seulement`() {
        assertTrue(replay(broken).today.comeback)
        assertTrue(replay(listOf(0)).today.comeback)

        assertFalse(replay(emptyList()).today.comeback)
        assertFalse(replay(ok(2)).today.comeback)
        assertFalse(replay(ok(2) + 0).today.comeback, "veille gelée")
        assertFalse(replay(listOf(0, PAUSE)).today.comeback, "veille en pause")
        assertFalse(replay(listOf(0, 5)).today.comeback, "avant-veille ratée")
    }

    @Test
    fun `le retour gagnant est connu pour chaque journée passée`() {
        assertEquals(listOf(false, true, false, false), replay(listOf(0, 5, 5)).days.map { it.comeback })
    }

    @Test
    fun `réparer la veille n'enlève pas le retour gagnant`() {
        val result = replay(broken, today = 6)

        assertEquals(REPAIRED, result.outcomes().last())
        assertTrue(result.today.comeback)
    }

    // --- Rejeu

    @Test
    fun `valider après coup une journée passée rend son gel et recalcule la série`() {
        val before = replay(ok(3) + 4 + ok(2))
        assertEquals(5, before.current)
        assertEquals(0, before.freezeStock)

        val after = replay(ok(3) + 5 + ok(2), freezeEvents = before.freezeEvents)

        assertEquals(6, after.current)
        assertEquals(1, after.freezeStock)
        assertEquals(VALIDATED, after.outcomes()[3])
        assertEquals(emptyList(), after.eventDates(CONSUMED))
    }

    @Test
    fun `rejouer avec les mêmes entrées ou les gels déjà calculés donne le même résultat`() {
        val past = ok(7) + listOf(0, 0, 0, 6, PAUSE, 7, 0, 5)
        val first = replay(past, today = 3, freezeEvents = listOf(FreezeEvent(date(12), CHEST)))

        assertEquals(first, replay(past, today = 3, freezeEvents = listOf(FreezeEvent(date(12), CHEST))))
        assertEquals(first, replay(past, today = 3, freezeEvents = first.freezeEvents))
    }

    @Test
    fun `les résultats déjà enregistrés sont ignorés`() {
        val past = ok(3).mapIndexed { index, met -> day(index, met).copy(outcome = MISSED) }

        assertEquals(3, StreakEngine.replay(past, day(3, 0, closed = false)).current)
    }

    @Test
    fun `les journées qui ne précèdent pas aujourd'hui sont ignorées`() {
        val past = ok(5).mapIndexed { index, met -> day(index, met) }

        assertEquals(3, StreakEngine.replay(past, day(3, 0, closed = false)).current)
    }

    @Test
    fun `un historique en désordre est refusé`() {
        assertFailsWith<IllegalArgumentException> {
            StreakEngine.replay(listOf(day(1, 5), day(0, 5)), day(2, 0, closed = false))
        }
    }

    // --- Séries par objectif

    private fun waterHistory(vararg statuses: GoalStatus?): List<DaySummary> = statuses.mapIndexed { index, status ->
        day(index, 0, statuses = listOfNotNull(status?.let { GoalId.WATER to it }).toMap())
    }

    private fun water(past: List<DaySummary>, today: GoalStatus = GoalStatus.PENDING): GoalStreak {
        val current = day(past.size, 0, closed = false, statuses = mapOf(GoalId.WATER to today))
        return StreakEngine.replay(past, current).goals.getValue(GoalId.WATER)
    }

    @Test
    fun `la série d'un objectif retombe à 0 sans gel et garde son record et son taux`() {
        val met = GoalStatus.MET
        val missed = GoalStatus.MISSED

        assertEquals(GoalStreak(current = 0, best = 3, successRate = 0.75f), water(waterHistory(met, met, met, missed)))
        assertEquals(GoalStreak(current = 1, best = 2, successRate = 0.75f), water(waterHistory(met, met, missed, met)))
    }

    @Test
    fun `aujourd'hui avance la série d'un objectif atteint sans jamais la casser`() {
        val past = waterHistory(GoalStatus.MET, GoalStatus.MET)

        assertEquals(3, water(past, GoalStatus.MET).current)
        assertEquals(3, water(past, GoalStatus.ON_TRACK).best)
        assertEquals(2, water(past, GoalStatus.PENDING).current)
        assertEquals(2, water(past, GoalStatus.MISSED).current)
    }

    @Test
    fun `une journée gelée casse quand même la série de l'objectif raté`() {
        val result = replay(ok(3) + 4)

        assertEquals(FROZEN, result.outcomes().last())
        assertEquals(0, result.goals.getValue(GoalId.entries[4]).current)
        assertEquals(4, result.goals.getValue(GoalId.entries[3]).current)
    }

    @Test
    fun `une pause ou un objectif désactivé ne casse pas sa série et ne compte pas dans le taux`() {
        val past = waterHistory(GoalStatus.MET, GoalStatus.MISSED, null, GoalStatus.MET)
        val paused = past.mapIndexed { index, day -> if (index == 1) day.copy(paused = true) else day }

        assertEquals(GoalStreak(current = 2, best = 2, successRate = 1f), water(paused))
    }

    @Test
    fun `le taux ne regarde que les 30 jours avant aujourd'hui`() {
        val statuses = List(5) { GoalStatus.MISSED } + List(24) { GoalStatus.MET } + List(6) { GoalStatus.MISSED }

        assertEquals(0.8f, water(waterHistory(*statuses.toTypedArray())).successRate)
    }

    @Test
    fun `un objectif jamais suivi n'a pas de taux`() {
        assertEquals(GoalStreak(0, 0, null), replay(emptyList()).goals.getValue(GoalId.SPORT))
    }

    private companion object {
        const val PAUSE = -1
    }
}
