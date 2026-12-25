package fr.saime.app.data.db

import android.content.Context
import android.content.pm.ApplicationInfo
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

/**
 * Toute modification d'une table impose d'augmenter [Database.version] : c'est ce qui déclenche la recréation
 * de la base en debug, et une migration ensuite. Le schéma exporté est dans `app/schemas`.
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
    ],
    version = 1,
)
@TypeConverters(Converters::class)
abstract class SaimeDatabase : RoomDatabase() {
    abstract fun entryDao(): EntryDao
    abstract fun dayDao(): DayDao
    abstract fun playerDao(): PlayerDao
    abstract fun suggestionDao(): SuggestionDao
    abstract fun notificationLogDao(): NotificationLogDao
    abstract fun backupDao(): BackupDao

    companion object {
        const val FILE_NAME = "saime.db"

        fun open(context: Context): SaimeDatabase {
            val builder = Room.databaseBuilder(context, SaimeDatabase::class.java, FILE_NAME)
            val debuggable = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
            // Pas de migrations avant la première version livrée : en debug, un autre schéma repart de zéro.
            if (debuggable) builder.fallbackToDestructiveMigration(dropAllTables = true)
            return builder.build()
        }
    }
}
