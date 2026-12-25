package fr.saime.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

/**
 * La version 1 est celle livrée. Toute modification d'une table impose d'augmenter [Database.version] et de fournir
 * la migration depuis la version précédente. Le schéma exporté est dans `app/schemas`.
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

        /** Sans migration vers le schéma attendu, l'ouverture échoue : elle n'efface jamais les données. */
        fun open(context: Context): SaimeDatabase =
            Room.databaseBuilder(context, SaimeDatabase::class.java, FILE_NAME).build()
    }
}
