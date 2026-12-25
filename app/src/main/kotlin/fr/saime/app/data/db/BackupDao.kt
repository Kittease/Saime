package fr.saime.app.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction

/** Ce que l'export et l'import demandent en plus des dépôts : lire ce qu'ils ne montrent pas, et tout effacer. */
@Dao
interface BackupDao {
    @Query("SELECT * FROM suggestions ORDER BY startedAt, id")
    suspend fun getSuggestions(): List<SuggestionEntity>

    @Query("SELECT * FROM celebrations WHERE seen = 1 ORDER BY id")
    suspend fun getSeenCelebrations(): List<CelebrationEntity>

    @Query("DELETE FROM entries")
    suspend fun deleteEntries()

    @Query("DELETE FROM day_summaries")
    suspend fun deleteDaySummaries()

    @Query("DELETE FROM day_goal_results")
    suspend fun deleteDayGoalResults()

    @Query("DELETE FROM player_events")
    suspend fun deletePlayerEvents()

    @Query("DELETE FROM celebrations")
    suspend fun deleteCelebrations()

    @Query("DELETE FROM suggestions")
    suspend fun deleteSuggestions()

    @Query("DELETE FROM notification_log")
    suspend fun deleteNotificationLog()

    @Query("DELETE FROM focus_sessions")
    suspend fun deleteFocusSessions()

    /** Toutes les tables. `clearAllTables` ne convient pas : il refuse d'être appelé dans une transaction. */
    @Transaction
    suspend fun deleteAll() {
        deleteEntries()
        deleteDaySummaries()
        deleteDayGoalResults()
        deletePlayerEvents()
        deleteCelebrations()
        deleteSuggestions()
        deleteNotificationLog()
        deleteFocusSessions()
    }
}
