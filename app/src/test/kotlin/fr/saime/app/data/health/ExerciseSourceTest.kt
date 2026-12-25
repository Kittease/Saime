package fr.saime.app.data.health

import android.content.Context
import androidx.health.connect.client.records.ExerciseSessionRecord as Exercise
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dagger.hilt.android.testing.HiltTestApplication
import fr.saime.app.data.health.FakeHealthConnect.Companion.instant
import fr.saime.domain.model.SportStepType
import fr.saime.domain.model.Suggestion
import fr.saime.domain.model.SuggestionStatus
import fr.saime.domain.repo.InMemorySuggestionRepository
import fr.saime.domain.source.SourceResult
import fr.saime.domain.time.FixedClock
import java.lang.reflect.Modifier
import java.time.LocalDate
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(application = HiltTestApplication::class)
class ExerciseSourceTest {
    private val health = FakeHealthConnect()
    private val suggestions = InMemorySuggestionRepository()
    private val context = ApplicationProvider.getApplicationContext<Context>()

    private val today = LocalDate.of(2026, 12, 25)
    private val yesterday = today.minusDays(1)

    private fun sourceOn(date: LocalDate) =
        ExerciseSource(context, health.connect, suggestions, FixedClock(instant("${date}T20:00")))

    private val source = sourceOn(today)

    private suspend fun refresh() = source.refresh(listOf(yesterday, today))

    private suspend fun pending() = suggestions.observePending(LocalDate.EPOCH).first()

    @Test
    fun `une séance de la montre est proposée, sans être validée`() = runTest {
        health.addExercise("run", Exercise.EXERCISE_TYPE_RUNNING, "2026-12-25T18:00", "2026-12-25T18:32")

        assertEquals(SourceResult.Success(1), refresh())

        assertEquals(
            listOf(Suggestion("run", today, instant("2026-12-25T18:00"), 32, SportStepType.CARDIO, "course")),
            pending(),
        )
    }

    @Test
    fun `chaque type d'exercice de Health Connect est classé et nommé`() {
        val strength = setOf(
            Exercise.EXERCISE_TYPE_CALISTHENICS,
            Exercise.EXERCISE_TYPE_GYMNASTICS,
            Exercise.EXERCISE_TYPE_PILATES,
            Exercise.EXERCISE_TYPE_ROCK_CLIMBING,
            Exercise.EXERCISE_TYPE_STRENGTH_TRAINING,
            Exercise.EXERCISE_TYPE_STRETCHING,
            Exercise.EXERCISE_TYPE_WEIGHTLIFTING,
            Exercise.EXERCISE_TYPE_YOGA,
        )
        val special = setOf(Exercise.EXERCISE_TYPE_OTHER_WORKOUT, Exercise.EXERCISE_TYPE_GUIDED_BREATHING)
        val named = allTypes() - special
        assertTrue(named.size > 50, "constantes introuvables : $named")

        val kinds = named.associateWith { checkNotNull(exerciseKind(it)) { "type $it non géré" } }

        assertEquals(strength, kinds.filterValues { it.type == SportStepType.STRENGTH }.keys)
        assertEquals(named - strength, kinds.filterValues { it.type == SportStepType.CARDIO }.keys)
        val labels = kinds.map { (type, kind) -> context.getString(checkNotNull(kind.label) { "type $type sans nom" }) }
        assertEquals(labels.distinct(), labels)
    }

    @Test
    fun `les activités courantes ont le bon type et le bon nom`() {
        val expected = mapOf(
            Exercise.EXERCISE_TYPE_WALKING to (SportStepType.CARDIO to "marche"),
            Exercise.EXERCISE_TYPE_BIKING to (SportStepType.CARDIO to "vélo"),
            Exercise.EXERCISE_TYPE_SWIMMING_POOL to (SportStepType.CARDIO to "natation"),
            Exercise.EXERCISE_TYPE_ROWING_MACHINE to (SportStepType.CARDIO to "rameur"),
            Exercise.EXERCISE_TYPE_ELLIPTICAL to (SportStepType.CARDIO to "elliptique"),
            Exercise.EXERCISE_TYPE_HIKING to (SportStepType.CARDIO to "randonnée"),
            Exercise.EXERCISE_TYPE_WEIGHTLIFTING to (SportStepType.STRENGTH to "musculation"),
            Exercise.EXERCISE_TYPE_STRENGTH_TRAINING to (SportStepType.STRENGTH to "renforcement"),
            Exercise.EXERCISE_TYPE_YOGA to (SportStepType.STRENGTH to "yoga"),
            Exercise.EXERCISE_TYPE_PILATES to (SportStepType.STRENGTH to "pilates"),
        )

        assertEquals(
            expected,
            expected.mapValues { (type, _) ->
                val kind = checkNotNull(exerciseKind(type))
                kind.type to context.getString(checkNotNull(kind.label))
            },
        )
    }

    @Test
    fun `un exercice sans type précis est proposé en renforcement, sans nom`() = runTest {
        health.addExercise("gym", Exercise.EXERCISE_TYPE_OTHER_WORKOUT, "2026-12-25T18:00", "2026-12-25T18:45")

        refresh()

        val suggestion = pending().single()
        assertEquals(SportStepType.STRENGTH, suggestion.type)
        assertNull(suggestion.activity)
    }

    @Test
    fun `la respiration guidée n'est pas du sport`() = runTest {
        health.addExercise("zen", Exercise.EXERCISE_TYPE_GUIDED_BREATHING, "2026-12-25T18:00", "2026-12-25T18:45")

        assertEquals(SourceResult.Success(0), refresh())
        assertEquals(emptyList(), pending())
    }

    @Test
    fun `une séance de 8 min est ignorée`() = runTest {
        health.addExercise("short", Exercise.EXERCISE_TYPE_RUNNING, "2026-12-25T18:00", "2026-12-25T18:08")

        assertEquals(SourceResult.Success(0), refresh())
        assertEquals(emptyList(), pending())
    }

    @Test
    fun `la même séance relue trois fois ne crée qu'une suggestion`() = runTest {
        health.addExercise("run", Exercise.EXERCISE_TYPE_RUNNING, "2026-12-25T18:00", "2026-12-25T18:32")

        repeat(3) { assertEquals(SourceResult.Success(1), refresh()) }

        assertEquals(listOf("run"), pending().map { it.id })
    }

    @Test
    fun `une suggestion acceptée ou écartée ne revient pas`() = runTest {
        health.addExercise("run", Exercise.EXERCISE_TYPE_RUNNING, "2026-12-25T08:00", "2026-12-25T08:32")
        health.addExercise("yoga", Exercise.EXERCISE_TYPE_YOGA, "2026-12-25T18:00", "2026-12-25T18:32")
        refresh()
        suggestions.resolve("run", SuggestionStatus.ACCEPTED)
        suggestions.resolve("yoga", SuggestionStatus.DISMISSED)

        refresh()

        assertEquals(emptyList(), pending())
        assertEquals(SuggestionStatus.ACCEPTED, suggestions.get("run")?.status)
        assertEquals(SuggestionStatus.DISMISSED, suggestions.get("yoga")?.status)
    }

    @Test
    fun `une séance d'hier non traitée est encore proposée aujourd'hui, pour hier`() = runTest {
        health.addExercise("run", Exercise.EXERCISE_TYPE_RUNNING, "2026-12-24T18:00", "2026-12-24T18:32")
        sourceOn(yesterday).refresh(listOf(yesterday.minusDays(1), yesterday))

        refresh()

        assertEquals(listOf("run" to yesterday), pending().map { it.id to it.date })
    }

    @Test
    fun `une séance d'hier reçue aujourd'hui compte pour hier`() = runTest {
        health.addExercise("run", Exercise.EXERCISE_TYPE_RUNNING, "2026-12-24T18:00", "2026-12-24T18:32")

        refresh()

        assertEquals(listOf("run" to yesterday), pending().map { it.id to it.date })
    }

    @Test
    fun `après une absence, les journées en lecture seule ne sont pas proposées`() = runTest {
        health.addExercise("old", Exercise.EXERCISE_TYPE_RUNNING, "2026-12-22T18:00", "2026-12-22T18:32")

        assertEquals(SourceResult.Success(0), source.refresh((3L downTo 0L).map(today::minusDays)))
        assertEquals(emptyList(), pending())
    }

    @Test
    fun `une séance écrite par une autre application est ignorée`() = runTest {
        health.addExercise("x", Exercise.EXERCISE_TYPE_RUNNING, "2026-12-25T18:00", "2026-12-25T18:32", app = "com.autre")

        assertEquals(SourceResult.Success(0), refresh())
        assertEquals(emptyList(), pending())
    }

    @Test
    fun `sans autorisation, la source est indisponible et ne propose rien`() = runTest {
        health.addExercise("run", Exercise.EXERCISE_TYPE_RUNNING, "2026-12-25T18:00", "2026-12-25T18:32")
        assertTrue(source.isAvailable())

        health.granted -= HealthReadPermission.EXERCISE
        health.failure = SecurityException("READ_EXERCISE")

        assertFalse(source.isAvailable())
        assertEquals(SourceResult.Unavailable, refresh())
        assertEquals(emptyList(), pending())
    }

    @Test
    fun `un échec de lecture est signalé`() = runTest {
        health.failure = IllegalStateException("quota dépassé")

        assertContains(assertIs<SourceResult.Failure>(refresh()).message, "quota dépassé")
    }

    @Test
    fun `aucun jour modifiable demandé, aucune lecture`() = runTest {
        assertEquals(SourceResult.Success(0), source.refresh(listOf(today.minusDays(2))))
        assertEquals(0, health.reads)
    }

    /** Toutes les constantes de la bibliothèque : un type ajouté par une mise à jour fait échouer le test. */
    private fun allTypes(): Set<Int> = Exercise::class.java.fields
        .filter { Modifier.isStatic(it.modifiers) && it.type == Int::class.java && it.name.startsWith("EXERCISE_TYPE_") }
        .map { it.getInt(null) }
        .toSet()
}
