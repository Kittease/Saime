package fr.saime.app.data.db

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

/**
 * Toute modification d'une table impose d'augmenter [Database.version] et de fournir la migration depuis la version
 * précédente. Les schémas exportés sont dans `app/schemas` : celui d'une version livrée ne change plus.
 *
 * - 1 : versions 0.1.0 et 0.2.0 de l'application.
 * - 2 : table `focus_sessions`. Room écrit lui-même cette migration à partir des deux schémas.
 */
@Database(
    entities = [
        EntryEntity::class,
        DaySummaryEntity::class,
        DayGoalResultEntity::class,
        PlayerEventEntity::class,
        CelebrationEntity::class,
        SuggestionEntity::class,
        NotificationLogEntity::class,
        FocusSessionEntity::class,
    ],
    version = 2,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
@TypeConverters(Converters::class)
abstract class SaimeDatabase : RoomDatabase() {
    abstract fun entryDao(): EntryDao
    abstract fun dayDao(): DayDao
    abstract fun playerDao(): PlayerDao
    abstract fun suggestionDao(): SuggestionDao
    abstract fun notificationLogDao(): NotificationLogDao
    abstract fun focusSessionDao(): FocusSessionDao
    abstract fun backupDao(): BackupDao

    companion object {
        const val FILE_NAME = "saime.db"

        /** Sans migration vers le schéma attendu, l'ouverture échoue : elle n'efface jamais les données. */
        fun open(context: Context): SaimeDatabase =
            Room.databaseBuilder(context, SaimeDatabase::class.java, FILE_NAME).build()
    }
}
