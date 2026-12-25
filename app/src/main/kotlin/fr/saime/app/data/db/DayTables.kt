package fr.saime.app.data.db

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import fr.saime.domain.model.DayOutcome
import fr.saime.domain.model.DaySummary
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalProgress
import fr.saime.domain.model.GoalStatus
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "day_summaries")
data class DaySummaryEntity(
    @PrimaryKey val date: LocalDate,
    val metCount: Int,
    val activeCount: Int,
    val threshold: Int,
    val closed: Boolean,
    val paused: Boolean,
    val outcome: DayOutcome,
    val xp: Int,
)

@Entity(tableName = "day_goal_results", primaryKeys = ["date", "goal"])
data class DayGoalResultEntity(
    val date: LocalDate,
    val goal: GoalId,
    /** Rang dans [DaySummary.goals]. */
    val position: Int,
    val status: GoalStatus,
    val value: Double,
    val target: Double,
    val ratio: Float,
    val halfDone: Boolean,
    val detail: Map<String, String>,
)

data class DayWithGoals(
    @Embedded val summary: DaySummaryEntity,
    @Relation(parentColumn = "date", entityColumn = "date") val goals: List<DayGoalResultEntity>,
)

fun DaySummary.toEntity() =
    DaySummaryEntity(date, metCount, activeCount, threshold, closed, paused, outcome, xp)

fun DaySummary.goalEntities() = goals.mapIndexed { position, progress ->
    with(progress) {
        DayGoalResultEntity(date, goal, position, status, value, target, ratio, halfDone, detail)
    }
}

fun DayWithGoals.toModel() = DaySummary(
    date = summary.date,
    goals = goals.sortedBy { it.position }.map {
        GoalProgress(it.goal, it.status, it.value, it.target, it.ratio, it.halfDone, it.detail)
    },
    metCount = summary.metCount,
    activeCount = summary.activeCount,
    threshold = summary.threshold,
    closed = summary.closed,
    paused = summary.paused,
    outcome = summary.outcome,
    xp = summary.xp,
)

@Dao
interface DayDao {
    @Transaction
    @Query("SELECT * FROM day_summaries WHERE date BETWEEN :from AND :to ORDER BY date")
    fun observeRange(from: LocalDate, to: LocalDate): Flow<List<DayWithGoals>>

    @Transaction
    @Query("SELECT * FROM day_summaries WHERE date BETWEEN :from AND :to ORDER BY date")
    suspend fun getRange(from: LocalDate, to: LocalDate): List<DayWithGoals>

    @Query("SELECT MAX(date) FROM day_summaries WHERE closed = 1")
    suspend fun lastClosedDate(): LocalDate?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSummary(summary: DaySummaryEntity)

    @Insert
    suspend fun insertGoals(goals: List<DayGoalResultEntity>)

    @Query("DELETE FROM day_goal_results WHERE date = :date")
    suspend fun deleteGoals(date: LocalDate)

    @Transaction
    suspend fun save(days: List<DaySummary>) = days.forEach { day ->
        insertSummary(day.toEntity())
        deleteGoals(day.date)
        insertGoals(day.goalEntities())
    }
}
