package fr.saime.app.data.db

import android.app.Application
import androidx.datastore.core.DataStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.turbine.test
import fr.saime.app.data.settings.PlayerCounters
import fr.saime.app.data.settings.jsonDataStore
import fr.saime.domain.model.BadgeId
import fr.saime.domain.model.Celebration
import fr.saime.domain.model.Chest
import fr.saime.domain.model.ChestReward
import fr.saime.domain.model.ChosenPlan
import fr.saime.domain.model.DayClosure
import fr.saime.domain.model.EarnedBadge
import fr.saime.domain.model.FreezeEvent
import fr.saime.domain.model.FreezeEventKind
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.PlayerState
import fr.saime.domain.model.Settings
import fr.saime.domain.model.SportCheckpoint
import fr.saime.domain.model.XpBonus
import fr.saime.domain.model.XpBonusReason
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class RoomPlayerRepositoryTest {
    @get:Rule
    val room = DatabaseRule()

    @get:Rule
    val folder = TemporaryFolder()

    private val counters by lazy {
        jsonDataStore(folder.root.resolve("player.json"), PlayerCounters.serializer(), ::PlayerCounters)
    }
    private val repository by lazy { RoomPlayerRepository(room.database, counters) }

    private val day = LocalDate.of(2026, 12, 25)
    private val water = Celebration.GoalMet(day, GoalId.WATER)
    private val validated = Celebration.DayValidated(day, streak = 3)

    /** Les listes ne sont pas triées par date : leur ordre doit être conservé. */
    private val full = PlayerState(
        sportPosition = 2,
        sportCyclesCompleted = 4,
        freezeEvents = listOf(
            FreezeEvent(day, FreezeEventKind.CONSUMED),
            FreezeEvent(day.minusDays(9), FreezeEventKind.INITIAL),
            FreezeEvent(day.minusDays(2), FreezeEventKind.RULE_CHANGE),
        ),
        xpBonuses = listOf(XpBonus(day, 20, XpBonusReason.SEED_PLANTED), XpBonus(day, 20, XpBonusReason.CHEST), XpBonus(day, 70, XpBonusReason.RULE_CHANGE)),
        badges = listOf(EarnedBadge(BadgeId.WALKER, day), EarnedBadge(BadgeId.STREAK_3, day.minusDays(1))),
        chests = listOf(
            Chest(day.minusDays(3), openedOn = day, reward = ChestReward.Xp(25)),
            Chest(day.minusDays(2), openedOn = day, reward = ChestReward.Freeze),
            Chest(day),
        ),
        lastOpenedAt = Instant.parse("2026-12-25T11:00:00.123456789Z"),
        lastClosure = DayClosure(
            date = day.minusDays(1),
            settings = Settings(validationThreshold = 4),
            sportBefore = SportCheckpoint(position = 1, cyclesCompleted = 4),
            sportAfter = SportCheckpoint(position = 2, cyclesCompleted = 4),
        ),
        weeklyPlans = listOf(ChosenPlan(LocalDate.of(2026, 12, 14), "water_2")),
        bedtimeShiftedOn = LocalDate.of(2026, 12, 20),
    )

    @Test
    fun `l'état se relit à l'identique, dans l'ordre des listes`() = runTest {
        assertEquals(PlayerState(), repository.get())

        assertEquals(full, repository.update { full })

        assertEquals(full, repository.get())
        assertEquals(full, repository.state.first())
        // Une autre instance ne dépend d'aucun état gardé en mémoire.
        assertEquals(full, RoomPlayerRepository(room.database, counters).get())
    }

    @Test
    fun `une liste raccourcie remplace la précédente`() = runTest {
        repository.update { full }
        val next = full.copy(freezeEvents = full.freezeEvents.drop(1), badges = emptyList())
        repository.update { next }

        assertEquals(next, repository.get())
    }

    @Test
    fun `des mises à jour simultanées ne se perdent ni dans Room ni dans DataStore`() = runTest {
        withContext(Dispatchers.Default) {
            repeat(50) {
                launch {
                    repository.update {
                        it.copy(
                            sportPosition = it.sportPosition + 1,
                            xpBonuses = it.xpBonuses + XpBonus(day, it.sportPosition, XpBonusReason.CHEST),
                        )
                    }
                }
            }
        }

        val state = repository.get()
        assertEquals(50, state.sportPosition)
        assertEquals((0 until 50).toList(), state.xpBonuses.map { it.amount })
    }

    @Test
    fun `le flux ne montre jamais une moitié de mise à jour`() = runTest {
        repository.state.test {
            assertEquals(PlayerState(), awaitItem())
            var last = PlayerState()
            repeat(20) {
                repository.update {
                    it.copy(sportPosition = it.sportPosition + 1, badges = it.badges + full.badges[0])
                }
            }
            while (last.sportPosition < 20) {
                last = awaitItem()
                assertEquals(last.sportPosition, last.badges.size)
            }
            expectNoEvents()
        }
    }

    @Test
    fun `si DataStore échoue, la partie Room est annulée`() = runTest {
        val broken = object : DataStore<PlayerCounters?> by counters {
            override suspend fun updateData(transform: suspend (t: PlayerCounters?) -> PlayerCounters?) =
                throw IOException("disque plein")
        }

        assertFailsWith<IOException> { RoomPlayerRepository(room.database, broken).update { full } }

        assertEquals(PlayerState(), repository.get())
    }

    @Test
    fun `une célébration n'est mise en file qu'une fois, même après avoir été vue`() = runTest {
        assertEquals(listOf(water), repository.enqueueCelebrations(listOf(water, water)))
        assertEquals(listOf(validated), repository.enqueueCelebrations(listOf(water, validated)))
        assertEquals(listOf(water, validated), repository.get().pendingCelebrations)

        repository.markCelebrationSeen(water.key)

        assertEquals(emptyList(), repository.enqueueCelebrations(listOf(water)))
        assertEquals(listOf(validated), repository.get().pendingCelebrations)
    }

    @Test
    fun `chaque type de célébration se relit à l'identique`() = runTest {
        val all = listOf(
            water,
            validated,
            Celebration.DayPerfect(day),
            Celebration.ChestAvailable(day),
            Celebration.LevelUp(day, 4),
            Celebration.BadgeEarned(day, BadgeId.PHOENIX),
            Celebration.StreakMilestone(day, 7),
            Celebration.FreezeEarned(day),
            Celebration.FreezeUsed(day, 8),
            Celebration.StreakRepaired(day, 9),
            Celebration.StreakLost(day, 10),
        )
        repository.enqueueCelebrations(all)

        assertEquals(all, repository.get().pendingCelebrations)
    }

    @Test
    fun `update ne touche pas à la file des célébrations`() = runTest {
        repository.enqueueCelebrations(listOf(water))

        val updated = repository.update { PlayerState(sportPosition = 2) }

        assertEquals(PlayerState(sportPosition = 2, pendingCelebrations = listOf(water)), updated)
        assertEquals(updated, repository.get())
    }

    @Test
    fun `un badge inconnu est ignoré sans empêcher de lire le reste`() = runTest {
        repository.update { full }
        room.database.openHelper.writableDatabase
            .execSQL("UPDATE player_events SET payload = replace(payload, 'WALKER', 'DISPARU') WHERE type = 'BADGE'")

        assertEquals(full.copy(badges = full.badges.drop(1)), repository.get())
    }
}
