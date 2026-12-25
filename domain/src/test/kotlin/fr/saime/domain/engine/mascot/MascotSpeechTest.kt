package fr.saime.domain.engine.mascot

import fr.saime.domain.engine.mascot.MascotLinesTest.Companion.COMPLETE
import fr.saime.domain.engine.mascot.MascotLinesTest.Companion.MARKERS
import fr.saime.domain.model.MascotMood
import fr.saime.domain.model.PlantStage
import fr.saime.domain.model.SaimeJson
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame

class MascotSpeechTest {
    private fun state(situation: MascotSituation, met: Int = 3, values: LineValues = COMPLETE) =
        MascotState(MascotMood.HAPPY, PlantStage.SPROUT, situation, met, values)

    private fun without(vararg markers: String) =
        LineValues(MARKERS.associateWith { marker -> if (marker in markers) null else COMPLETE.render("{$marker}") })

    /** [count] demandes de suite, chacune partant de ce qu'a retenu la précédente. */
    private fun ask(count: Int, state: MascotState, from: SpokenLines = SpokenLines()): List<Speech> =
        generateSequence(MascotSpeech.next(state, from)) { MascotSpeech.next(state, it.spoken) }.take(count).toList()

    private val List<Speech>.ids get() = map { it.shown.line.id }

    @Test
    fun `toutes les répliques d'une situation passent avant qu'une ne revienne, jamais deux fois de suite`() {
        for (situation in MascotSituation.entries) {
            val size = MascotLines.catalog.getValue(situation).size
            val ids = ask(size * 20, state(situation)).ids
            ids.chunked(size).forEach { round -> assertEquals(size, round.toSet().size, "$situation") }
            ids.zipWithNext().forEach { (last, next) -> assertNotEquals(last, next, "$situation") }
        }
    }

    @Test
    fun `l'ordre est mélangé et change d'un tour à l'autre`() {
        for (situation in MascotSituation.entries) {
            val catalog = MascotLines.ids(situation)
            val (first, second) = ask(catalog.size * 2, state(situation)).ids.chunked(catalog.size)
            assertNotEquals(catalog, first)
            assertNotEquals(first, second)
        }
    }

    @Test
    fun `le même passé donne la même réplique`() {
        val state = state(MascotSituation.MORNING)
        val past = ask(5, state).last().spoken
        assertEquals(MascotSpeech.next(state, past), MascotSpeech.next(state, past))
    }

    @Test
    fun `chaque situation reprend son tour où elle l'avait laissé`() {
        val morning = state(MascotSituation.MORNING)
        val before = ask(6, morning)
        val between = ask(4, state(MascotSituation.VALIDATED), before.last().spoken)
        val after = ask(MascotLines.ids(MascotSituation.MORNING).size - 6, morning, between.last().spoken)
        assertEquals(MascotLines.ids(MascotSituation.MORNING).toSet(), (before + after).ids.toSet())
        assertEquals(MascotSituation.VALIDATED, between.first().shown.situation)
    }

    @Test
    fun `une réplique impossible maintenant est passée, puis dite dans le même tour quand elle le devient`() {
        val situation = MascotSituation.MIDWAY
        val poor = state(situation, values = without("steps", "done", "weekend"))
        val sayable = MascotLines.of(situation, poor.values).size
        val first = ask(sayable, poor)
        assertEquals(sayable, first.ids.toSet().size)
        val rest = ask(MascotLines.ids(situation).size - sayable, state(situation), first.last().spoken)
        assertEquals(MascotLines.ids(situation).toSet(), (first + rest).ids.toSet())
    }

    @Test
    fun `quand tout ce qui est possible a été dit, un nouveau tour commence`() {
        val poor = state(MascotSituation.MIDWAY, values = without("steps", "done", "weekend"))
        val sayable = MascotLines.of(poor.situation, poor.values).size
        val speeches = ask(sayable + 1, poor)
        assertNotEquals(speeches[sayable - 1].shown.line.id, speeches[sayable].shown.line.id)
        assertEquals(1, speeches.last().spoken.turns.getValue(poor.situation).round)
    }

    @Test
    fun `tant qu'aucun objectif ne bouge, le texte à l'écran ne change pas`() {
        val shown = MascotSpeech.next(state(MascotSituation.MIDWAY), SpokenLines()).shown
        val later = state(MascotSituation.MIDWAY, values = without("idea", "closest", "steps", "remaining", "hour"))
        assertSame(shown, MascotSpeech.update(shown, later))
    }

    @Test
    fun `un objectif gagné met à jour les chiffres de la même réplique`() {
        val before = state(MascotSituation.SLOW_START, met = 1)
        val shown = ask(MascotLines.ids(before.situation).size, before)
            .map { it.shown }.first { "6\u00A0objectifs sur" in it.line.text.replace(' ', '\u00A0').replace("\u00A0sur", " sur") }
        val values = LineValues(MARKERS.associateWith { if (it == "met") "2 objectifs" else COMPLETE.render("{$it}") })
        val updated = assertNotNull(MascotSpeech.update(shown, state(before.situation, met = 2, values = values)))
        assertEquals(shown.line.id, updated.line.id)
        assertEquals("2 objectifs sur 7 pour l'instant.", updated.line.text)
    }

    @Test
    fun `une autre situation, ou une valeur disparue, demande une autre réplique`() {
        val state = state(MascotSituation.MIDWAY, met = 3)
        val shown = ask(MascotLines.ids(state.situation).size, state).map { it.shown }
        assertNull(MascotSpeech.update(shown.first(), state(MascotSituation.VALIDATED, met = 5)))
        val idea = shown.first { "une synchro" in it.line.text }
        assertNull(MascotSpeech.update(idea, state(MascotSituation.MIDWAY, met = 4, values = without("idea"))))
    }

    @Test
    fun `ce qui est retenu survit à l'enregistrement, et une version sans ces données démarre à neuf`() {
        val spoken = ask(3, state(MascotSituation.NIGHT)).last().spoken
        val json = SaimeJson.encodeToString(SpokenLines.serializer(), spoken)
        assertEquals(spoken, SaimeJson.decodeFromString(SpokenLines.serializer(), json))
        assertEquals(SpokenLines(), SaimeJson.decodeFromString(SpokenLines.serializer(), "{}"))
        val catalogChanged = SpokenLines(mapOf(MascotSituation.NIGHT to LineTurn(said = listOf("night_999"))))
        assertNotNull(MascotSpeech.next(state(MascotSituation.NIGHT), catalogChanged))
    }
}
