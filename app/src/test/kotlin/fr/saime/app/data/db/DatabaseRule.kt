package fr.saime.app.data.db

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import org.junit.rules.ExternalResource

/** Une base neuve en mémoire pour chaque test. */
class DatabaseRule : ExternalResource() {
    lateinit var database: SaimeDatabase
        private set

    override fun before() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, SaimeDatabase::class.java).build()
    }

    override fun after() = database.close()
}
