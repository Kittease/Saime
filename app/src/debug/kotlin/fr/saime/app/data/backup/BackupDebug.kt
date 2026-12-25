package fr.saime.app.data.backup

import android.content.Context
import android.os.Bundle
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoMap
import dagger.multibindings.StringKey
import fr.saime.app.debug.DebugAction
import fr.saime.app.debug.required
import fr.saime.domain.backup.BackupReading
import java.io.File
import java.io.IOException
import javax.inject.Inject

/** `EXPORT --es path avant.json` : comme dans les réglages, sans le sélecteur de fichiers. */
class ExportAction @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val backups: Backups,
) : DebugAction {
    override suspend fun run(extras: Bundle): String {
        val file = context.backupFile(extras)
        accessing(file) { backups.export { file.outputStream() } }
        return "Exporté dans $file (${file.length()} octets)"
    }
}

/** `IMPORT --es path avant.json` : remplace toutes les données, sans aperçu ni confirmation. */
class ImportAction @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val backups: Backups,
) : DebugAction {
    override suspend fun run(extras: Bundle): String {
        val file = context.backupFile(extras)
        when (val reading = accessing(file) { backups.read { file.inputStream() } }) {
            is BackupReading.Refused -> throw IllegalArgumentException("$file refusé : ${reading.reason}")
            is BackupReading.Readable -> {
                backups.restore(reading.backup)
                val data = reading.backup.data
                return "Importé depuis $file : ${data.days.size} journées, ${data.entries.size} entrées"
            }
        }
    }
}

/** Un chemin relatif part du dossier externe de l'application, le seul que lisent à la fois elle et `adb shell`. */
private fun Context.backupFile(extras: Bundle): File =
    File(extras.required("path")).let { if (it.isAbsolute) it else File(getExternalFilesDir(null), it.path) }

private suspend fun <T> accessing(file: File, block: suspend () -> T): T = try {
    block()
} catch (e: IOException) {
    throw IllegalArgumentException("fichier inaccessible « $file » (${e.message}), essaie un simple nom", e)
}

@Module
@InstallIn(SingletonComponent::class)
abstract class BackupDebugModule {
    @Binds
    @IntoMap
    @StringKey("EXPORT")
    abstract fun exportAction(impl: ExportAction): DebugAction

    @Binds
    @IntoMap
    @StringKey("IMPORT")
    abstract fun importAction(impl: ImportAction): DebugAction
}
