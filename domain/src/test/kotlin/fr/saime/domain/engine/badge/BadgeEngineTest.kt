package fr.saime.domain.engine.badge

import fr.saime.domain.model.BadgeId
import fr.saime.domain.model.DayOutcome
import fr.saime.domain.model.DaySummary
import fr.saime.domain.model.EarnedBadge
import fr.saime.domain.model.Entry
import fr.saime.domain.model.EntrySource
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalProgress
import fr.saime.domain.model.GoalStatus
import fr.saime.domain.model.GoalStatus.MET
import fr.saime.domain.model.GoalStatus.MISSED
import fr.saime.domain.model.GoalStatus.ON_TRACK
import fr.saime.domain.model.GoalStatus.PENDING
import fr.saime.domain.model.PlayerState
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BadgeEngineTest {
    /** Un lundi. */
    private val start = LocalDate.of(2026, 1, 5)

    private fun date(index: Int): LocalDate = start.plusDays(index.toLong())

    /** Une journée sans sa date : [status] et [value] de chaque objectif suivi. */
    private data class Day(
        val status: Map<GoalId, GoalStatus>,
        val value: Map<GoalId, Double> = emptyMap(),
        val paused: Boolean = false,
    )

    /** Seuls ces objectifs sont atteints ; les autres sont ratés. */
    private fun only(vararg met: GoalId) = Day(GoalId.entries.associateWith { if (it in met) MET else MISSED })

    private val missed = only()
    private val validated = only(*GoalId.entries.take(5).toTypedArray())
    private val sixMet = only(*GoalId.entries.take(6).toTypedArray())
    private val perfect = only(*GoalId.entries.toTypedArray())

    /** Journée en cours où rien n'est encore fait. */
    private val pending = Day(GoalId.entries.associateWith { PENDING })

    private fun Day.with(goal: GoalId, newStatus: GoalStatus) = copy(status = status + (goal to newStatus))
    private fun Day.with(goal: GoalId, newValue: Int) = copy(value = value + (goal to newValue.toDouble()))

    private fun Day.on(date: LocalDate, closed: Boolean) = DaySummary(
        date = date,
        goals = status.map { (goal, s) -> GoalProgress(goal, s, value[goal] ?: 0.0, 1.0, 0f, halfDone = false) },
        metCount = status.values.count { it == MET || it == ON_TRACK },
        activeCount = status.size,
        threshold = minOf(5, status.size),
        closed = closed,
        paused = paused,
        outcome = DayOutcome.IN_PROGRESS,
        xp = 0,
    )

    /** [past] commence le jour [from] ; [today] suit la dernière. */
    private fun evaluate(
        past: List<Day> = emptyList(),
        today: Day = pending,
        entries: List<Entry> = emptyList(),
        player: PlayerState = PlayerState(),
        from: LocalDate = start,
    ): BadgeResult = BadgeEngine.evaluate(
        closedDays = past.mapIndexed { index, day -> day.on(from.plusDays(index.toLong()), closed = true) },
        today = today.on(from.plusDays(past.size.toLong()), closed = false),
        entries = entries,
        player = player,
    )

    private fun reading(index: Int, chapters: Int = 1) = Entry(
        goal = GoalId.READING,
        date = date(index),
        at = date(index).atTime(21, 0).toInstant(ZoneOffset.UTC),
        value = chapters.toDouble(),
        source = EntrySource.MANUAL,
    )

    private fun times(count: Int, day: Day): List<Day> = List(count) { day }

    private fun assertEarned(badge: BadgeId, on: LocalDate, result: BadgeResult) {
        assertEquals(EarnedBadge(badge, on), result.new.find { it.badge == badge })
        assertTrue(result.earned.any { it.badge == badge })
        assertFalse(badge in result.progress)
    }

    private fun assertNotEarned(badge: BadgeId, label: String, result: BadgeResult) {
        assertFalse(result.earned.any { it.badge == badge }, "$badge ne devrait pas être obtenu")
        assertEquals(label, result.progress.getValue(badge).label)
    }

    // --- Un test par badge

    private fun checkStreak(badge: BadgeId, days: Int) {
        assertNotEarned(badge, "${days - 1}/$days jours", evaluate(times(days - 1, validated)))
        assertEarned(badge, on = date(days - 1), evaluate(times(days, validated)))
    }

    @Test
    fun `Première pousse, série de 3`() = checkStreak(BadgeId.STREAK_3, 3)

    @Test
    fun `Une semaine, série de 7`() = checkStreak(BadgeId.STREAK_7, 7)

    @Test
    fun `Deux semaines, série de 14`() = checkStreak(BadgeId.STREAK_14, 14)

    @Test
    fun `Un mois, série de 30`() = checkStreak(BadgeId.STREAK_30, 30)

    @Test
    fun `Cinquante jours, série de 50`() = checkStreak(BadgeId.STREAK_50, 50)

    @Test
    fun `Cent jours, série de 100`() = checkStreak(BadgeId.STREAK_100, 100)

    @Test
    fun `Un an, série de 365`() = checkStreak(BadgeId.STREAK_365, 365)

    @Test
    fun `Journée parfaite, tous les objectifs le même jour`() {
        assertNotEarned(BadgeId.PERFECT_DAY, "0/1 journée", evaluate(listOf(sixMet)))
        assertEarned(BadgeId.PERFECT_DAY, on = date(1), evaluate(listOf(sixMet, perfect, sixMet)))
    }

    @Test
    fun `Semaine en or, sept journées validées du lundi au dimanche`() {
        assertNotEarned(BadgeId.GOLDEN_WEEK, "6/7 jours", evaluate(times(6, validated)))
        assertEarned(BadgeId.GOLDEN_WEEK, on = date(6), evaluate(times(7, validated)))
    }

    @Test
    fun `Phénix, série de 3 reconstruite après une rupture`() {
        // Le gel de départ couvre la première journée ratée, la seconde casse la série.
        val broken = listOf(validated, missed, missed)
        assertNotEarned(BadgeId.PHOENIX, "2/3 jours", evaluate(broken + times(2, validated)))
        assertEarned(BadgeId.PHOENIX, on = date(5), evaluate(broken + times(3, validated)))
    }

    @Test
    fun `Phénix, série réparée`() {
        val broken = listOf(validated, missed, missed)
        assertNotEarned(BadgeId.PHOENIX, "1/3 jours", evaluate(broken + validated))
        assertEarned(BadgeId.PHOENIX, on = date(3), evaluate(broken + sixMet))
    }

    @Test
    fun `Bien hydraté, 7 jours d'affilée`() {
        val water = only(GoalId.WATER)
        assertNotEarned(BadgeId.WELL_HYDRATED, "6/7 jours", evaluate(times(6, water)))
        assertEarned(BadgeId.WELL_HYDRATED, on = date(6), evaluate(times(7, water)))
    }

    @Test
    fun `Marcheur, 70 000 pas sur 7 jours glissants`() {
        val walk = missed.with(GoalId.STEPS, 10_000)
        val almost = times(6, walk) + missed.with(GoalId.STEPS, 9_999)
        assertNotEarned(
            BadgeId.WALKER,
            "69\u00A0999/70\u00A0000 pas",
            evaluate(almost.dropLast(1), today = almost.last()),
        )
        assertEarned(BadgeId.WALKER, on = date(7), evaluate(listOf(missed) + times(7, walk)))
    }

    @Test
    fun `Lecteur, 10 chapitres au total`() {
        val almost = listOf(reading(0, 4), reading(1, 5))
        assertNotEarned(BadgeId.READER, "9/10 chapitres", evaluate(times(4, missed), entries = almost))
        assertEarned(BadgeId.READER, on = date(3), evaluate(times(4, missed), entries = almost + reading(3)))
    }

    @Test
    fun `Rat de bibliothèque, 50 chapitres au total`() {
        val almost = List(49) { reading(it) }
        assertNotEarned(BadgeId.BOOKWORM, "49/50 chapitres", evaluate(times(50, missed), entries = almost))
        assertEarned(BadgeId.BOOKWORM, on = date(49), evaluate(times(50, missed), entries = almost + reading(49)))
    }

    @Test
    fun `Couche-tôt, 5 couchers à l'heure même séparés`() {
        val spaced = times(4, only(GoalId.BEDTIME)).flatMap { listOf(it, missed) }
        assertNotEarned(BadgeId.EARLY_BIRD, "4/5 couchers", evaluate(spaced))
        assertEarned(BadgeId.EARLY_BIRD, on = date(8), evaluate(spaced + only(GoalId.BEDTIME)))
    }

    @Test
    fun `Marmotte, 7 nuits d'au moins 7 h 30 même séparées`() {
        val long = missed.with(GoalId.SLEEP_DURATION, 450)
        val short = missed.with(GoalId.SLEEP_DURATION, 449)
        val spaced = times(6, long).flatMap { listOf(it, short) }
        assertNotEarned(BadgeId.MARMOT, "6/7 nuits", evaluate(spaced))
        assertEarned(BadgeId.MARMOT, on = date(12), evaluate(spaced + long))
    }

    @Test
    fun `Détox, temps d'écran respecté 7 jours d'affilée`() {
        val screen = only(GoalId.SCREEN_TIME)
        assertNotEarned(BadgeId.DETOX, "6/7 jours", evaluate(times(6, screen)))
        assertEarned(BadgeId.DETOX, on = date(6), evaluate(times(7, screen)))
    }

    @Test
    fun `Athlète, 10 cycles de sport terminés`() {
        assertNotEarned(BadgeId.ATHLETE, "9/10 cycles", evaluate(player = PlayerState(sportCyclesCompleted = 9)))
        assertEarned(BadgeId.ATHLETE, on = date(0), evaluate(player = PlayerState(sportCyclesCompleted = 10)))
    }

    // --- Obtenu une fois pour toutes

    @Test
    fun `un badge obtenu le reste, avec sa date, même si l'historique change ensuite`() {
        val before = evaluate(times(7, perfect))
        assertTrue(before.new.size > 1)

        val after = evaluate(times(7, missed), player = PlayerState(badges = before.earned))

        assertEquals(before.earned, after.earned)
        assertEquals(emptyList(), after.new)
        assertTrue(before.earned.none { it.badge in after.progress })
    }

    @Test
    fun `un second appel ne signale plus les mêmes badges comme nouveaux`() {
        val first = evaluate(times(7, validated))
        val second = evaluate(times(7, validated), player = PlayerState(badges = first.earned))

        assertTrue(first.new.isNotEmpty())
        assertEquals(emptyList(), second.new)
        assertEquals(first.earned, second.earned)
    }

    @Test
    fun `un nouveau badge s'ajoute à ceux déjà obtenus`() {
        val owned = EarnedBadge(BadgeId.ATHLETE, start.minusDays(30))
        val result = evaluate(times(3, validated), player = PlayerState(badges = listOf(owned)))

        assertEquals(listOf(EarnedBadge(BadgeId.STREAK_3, date(2))), result.new)
        assertEquals(listOf(owned) + result.new, result.earned)
    }

    @Test
    fun `chaque badge est soit obtenu, soit en progression sous sa cible`() {
        for (result in listOf(evaluate(), evaluate(times(7, validated)), evaluate(times(20, perfect)))) {
            assertEquals(BadgeId.entries.toSet(), result.earned.map { it.badge }.toSet() + result.progress.keys)
            assertEquals(BadgeId.entries.size, result.earned.size + result.progress.size)
            assertTrue(result.progress.values.all { it.value < it.target })
        }
    }

    @Test
    fun `au premier jour, aucun badge et toutes les progressions à zéro`() {
        val result = evaluate()
        assertEquals(emptyList(), result.earned)
        assertEquals(setOf(0), result.progress.values.map { it.value }.toSet())
    }

    // --- Progression

    @Test
    fun `Bien hydraté affiche 4 sur 7 après quatre jours d'affilée`() {
        val progress = evaluate(times(4, only(GoalId.WATER))).progress.getValue(BadgeId.WELL_HYDRATED)
        assertEquals(BadgeProgress(4, 7, "jours"), progress)
        assertEquals("4/7 jours", progress.label)
        assertEquals(4f / 7, progress.ratio)
    }

    @Test
    fun `un jour raté remet à zéro une progression d'affilée`() {
        val water = only(GoalId.WATER)
        assertNotEarned(BadgeId.WELL_HYDRATED, "2/7 jours", evaluate(times(6, water) + missed + times(2, water)))
    }

    @Test
    fun `une pause ou un objectif désactivé ne casse pas une progression d'affilée`() {
        val water = only(GoalId.WATER)
        val paused = missed.copy(paused = true)
        val disabled = Day(missed.status - GoalId.WATER)
        val past = times(3, water) + paused + disabled + times(3, water)
        assertNotEarned(BadgeId.WELL_HYDRATED, "6/7 jours", evaluate(past))
        assertEarned(BadgeId.WELL_HYDRATED, on = date(8), evaluate(past + water))
    }

    @Test
    fun `le compte des pas oublie les jours sortis de la fenêtre`() {
        val walk = missed.with(GoalId.STEPS, 10_000)
        assertNotEarned(BadgeId.WALKER, "60\u00A0000/70\u00A0000 pas", evaluate(times(6, walk)))
        assertNotEarned(BadgeId.WALKER, "50\u00A0000/70\u00A0000 pas", evaluate(times(6, walk) + missed))
    }

    // --- Semaine en or

    @Test
    fun `sept journées validées à cheval sur deux semaines ne font pas une semaine en or`() {
        val result = evaluate(times(7, validated), from = date(2))
        assertNotEarned(BadgeId.GOLDEN_WEEK, "2/7 jours", result)
        assertEarned(BadgeId.STREAK_7, on = date(8), result)
    }

    @Test
    fun `une journée gelée ou en pause fait perdre la semaine en or`() {
        val paused = validated.copy(paused = true)
        for (hole in listOf(missed, paused)) {
            val week = times(2, validated) + hole + times(4, validated)
            assertNotEarned(BadgeId.GOLDEN_WEEK, "0/7 jours", evaluate(week.dropLast(1)))
            assertNotEarned(BadgeId.GOLDEN_WEEK, "0/7 jours", evaluate(week))
        }
    }

    @Test
    fun `une semaine perdue reste à zéro même si la journée en cours est validée`() {
        val past = listOf(validated, missed, validated)
        assertNotEarned(BadgeId.GOLDEN_WEEK, "0/7 jours", evaluate(past, today = pending.withMet(5)))
    }

    // --- Phénix

    @Test
    fun `une première série de 3 après des journées ratées n'est pas une renaissance`() {
        val result = evaluate(times(2, missed) + times(3, validated))
        assertNotEarned(BadgeId.PHOENIX, "0/3 jours", result)
        assertEarned(BadgeId.STREAK_3, on = date(4), result)
    }

    // --- Journée en cours

    @Test
    fun `la journée en cours donne le badge dès que la condition est remplie`() {
        assertEarned(BadgeId.STREAK_3, on = date(2), evaluate(times(2, validated), today = pending.withMet(5)))
        val water = only(GoalId.WATER)
        assertEarned(BadgeId.WELL_HYDRATED, on = date(6), evaluate(times(6, water), today = water))
    }

    @Test
    fun `un temps d'écran en bonne voie ne donne aucun badge avant la clôture`() {
        val onTrack = perfect.with(GoalId.SCREEN_TIME, ON_TRACK)
        val past = times(6, only(GoalId.SCREEN_TIME))
        assertNotEarned(BadgeId.DETOX, "6/7 jours", evaluate(past, today = onTrack))
        assertNotEarned(BadgeId.PERFECT_DAY, "0/1 journée", evaluate(past, today = onTrack))
        assertEarned(BadgeId.DETOX, on = date(6), evaluate(past + perfect))
        assertEarned(BadgeId.PERFECT_DAY, on = date(6), evaluate(past + perfect))
    }

    @Test
    fun `une journée validée seulement grâce au temps d'écran ne compte dans la série qu'à la clôture`() {
        val fourAndScreen = pending.withMet(4).with(GoalId.SCREEN_TIME, ON_TRACK)
        assertNotEarned(BadgeId.STREAK_3, "2/3 jours", evaluate(times(2, validated), today = fourAndScreen))
        val fiveAndScreen = pending.withMet(5).with(GoalId.SCREEN_TIME, ON_TRACK)
        assertEarned(BadgeId.STREAK_3, on = date(2), evaluate(times(2, validated), today = fiveAndScreen))
    }

    @Test
    fun `une réparation due au temps d'écran en bonne voie ne donne pas Phénix`() {
        val broken = listOf(validated, missed, missed)
        val fiveAndScreen = pending.withMet(5).with(GoalId.SCREEN_TIME, ON_TRACK)
        assertNotEarned(BadgeId.PHOENIX, "1/3 jours", evaluate(broken, today = fiveAndScreen))
        assertEarned(BadgeId.PHOENIX, on = date(3), evaluate(broken, today = pending.withMet(6)))
    }

    /** [count] objectifs atteints, hors temps d'écran. */
    private fun Day.withMet(count: Int): Day =
        (GoalId.entries - GoalId.SCREEN_TIME).take(count).fold(this) { day, goal -> day.with(goal, MET) }
}
