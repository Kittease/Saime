package fr.saime.app.data.db

import android.app.Application
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.saime.domain.backup.SampleBackup
import fr.saime.domain.model.SaimeJson
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Les bases des versions livrées s'ouvrent dans la version actuelle, données intactes. */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class MigrationTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val file = context.getDatabasePath(SaimeDatabase.FILE_NAME)

    /** Le schéma tel que Room l'a exporté pour cette version. */
    private fun schema(version: Int): JsonObject =
        SaimeJson.parseToJsonElement(File("schemas/${SaimeDatabase::class.java.name}/$version.json").readText())
            .jsonObject.getValue("database").jsonObject

    private fun JsonObject.tables() = getValue("entities").jsonArray.map { it.jsonObject.text("tableName") }

    private fun JsonObject.text(name: String) = getValue(name).jsonPrimitive.content

    /** Crée la base comme l'a fait la version livrée, index et empreinte du schéma compris. */
    private fun createDatabase(version: Int, fill: (SQLiteDatabase) -> Unit) {
        val schema = schema(version)
        file.parentFile!!.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(file, null).use { database ->
            for (entity in schema.getValue("entities").jsonArray.map { it.jsonObject }) {
                val indices = entity["indices"]?.jsonArray.orEmpty().map { it.jsonObject }
                for (sql in listOf(entity.text("createSql")) + indices.map { it.text("createSql") }) {
                    database.execSQL(sql.replace("\${TABLE_NAME}", entity.text("tableName")))
                }
            }
            schema.getValue("setupQueries").jsonArray.forEach { database.execSQL(it.jsonPrimitive.content) }
            database.version = version
            fill(database)
        }
    }

    /** Toutes les lignes de chaque table, colonne par colonne. */
    private fun rows(tables: List<String>): Map<String, List<Map<String, String?>>> =
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { database ->
            tables.associateWith { table ->
                database.rawQuery("SELECT * FROM $table ORDER BY rowid", null).use { cursor ->
                    buildList {
                        while (cursor.moveToNext()) {
                            add(cursor.columnNames.withIndex().associate { (i, name) -> name to cursor.getString(i) })
                        }
                    }
                }
            }
        }

    /** Deux lignes dans chaque table, chaque colonne remplie selon son type. */
    private fun fillEveryTable(database: SQLiteDatabase, schema: JsonObject) {
        for (entity in schema.getValue("entities").jsonArray.map { it.jsonObject }) {
            val fields = entity.getValue("fields").jsonArray.map { it.jsonObject }
            for (row in 1..2) {
                val values = fields.mapIndexed { index, field ->
                    when (field.text("affinity")) {
                        "INTEGER" -> (row * 1_000 + index).toLong()
                        "REAL" -> row + 0.25
                        else -> "$row-${field.text("columnName")}"
                    }
                }
                val marks = fields.joinToString { "?" }
                val columns = fields.joinToString { "`${it.text("columnName")}`" }
                database.execSQL("INSERT INTO ${entity.text("tableName")} ($columns) VALUES ($marks)", values.toTypedArray<Any>())
            }
        }
    }

    @Test
    fun `une base 1 remplie s'ouvre en 2, chaque ligne de chaque table intacte`() = runTest {
        val old = schema(1)
        createDatabase(1) { fillEveryTable(it, old) }
        val before = rows(old.tables())
        assertEquals(7, before.size)
        assertTrue(before.values.all { it.size == 2 })

        // Room vérifie en ouvrant que le schéma obtenu est exactement celui attendu.
        val database = SaimeDatabase.open(context)
        assertEquals(2, database.openHelper.writableDatabase.version)
        assertEquals(emptyList(), database.focusSessionDao().getRange(SampleBackup.TODAY, SampleBackup.TODAY))
        database.focusSessionDao().putAll(SampleBackup.data.focusSessions.map { it.toEntity() })
        database.close()

        assertEquals(before, rows(old.tables()))
        assertEquals(2, rows(listOf("focus_sessions")).getValue("focus_sessions").size)
    }

    @Test
    fun `une entrée écrite en version 1 se relit après la migration`() = runTest {
        val entry = SampleBackup.data.entries[2]
        createDatabase(1) { database ->
            val row = entry.toEntity()
            val convert = Converters()
            database.execSQL(
                "INSERT INTO entries (id, goal, date, at, value, source, `key`, meta) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                arrayOf<Any?>(
                    row.id, row.goal.name, convert.fromLocalDate(row.date), convert.fromInstant(row.at), row.value,
                    row.source.name, row.key, convert.fromMap(row.meta),
                ),
            )
        }

        val database = SaimeDatabase.open(context)
        assertEquals(listOf(entry), RoomEntryRepository(database.entryDao()).getDay(entry.date))
        database.close()
    }
}
