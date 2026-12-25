package fr.saime.app.data.backup

import fr.saime.app.BuildConfig
import fr.saime.app.sync.DaySync
import fr.saime.domain.backup.Backup
import fr.saime.domain.backup.BackupFormat
import fr.saime.domain.backup.BackupReading
import fr.saime.domain.backup.BackupRefusal
import fr.saime.domain.time.Clock
import fr.saime.domain.usecase.RefreshDay
import fr.saime.domain.usecase.UserGesture
import java.io.InputStream
import java.io.OutputStream
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/** Export et import de toutes les données, vers et depuis un fichier choisi par l'utilisateur. */
class Backups @Inject constructor(
    private val clock: Clock,
    private val store: BackupStore,
    private val refreshDay: RefreshDay,
    private val gesture: UserGesture,
    private val sync: DaySync,
) {
    /** Nom proposé pour le fichier. */
    fun fileName(): String = "saime-${clock.today()}.json"

    /** Écrit toutes les données ; [open] n'est appelé qu'une fois le contenu prêt. */
    suspend fun export(open: () -> OutputStream) {
        val data = refreshDay.withoutRefresh { store.read() }
        val backup = Backup(exportedAt = clock.now(), appVersion = BuildConfig.VERSION_NAME, data = data)
        withContext(Dispatchers.IO) {
            val bytes = BackupFormat.encode(backup).encodeToByteArray()
            open().use { it.write(bytes) }
        }
    }

    /** Lit un fichier sans rien modifier. */
    suspend fun read(open: () -> InputStream): BackupReading = withContext(Dispatchers.IO) {
        val bytes = open().use { it.readNBytes(MAX_BYTES + 1) }
        if (bytes.size > MAX_BYTES) {
            BackupReading.Refused(BackupRefusal.UNREADABLE)
        } else {
            BackupFormat.decode(bytes.decodeToString())
        }
    }

    /**
     * Remplace toutes les données par celles de [backup], puis rafraîchit la journée. Lève une exception si l'écriture
     * échoue : les données d'avant sont alors intactes. Va au bout même si l'appelant est annulé.
     */
    suspend fun restore(backup: Backup) = withContext(NonCancellable) {
        refreshDay.withoutRefresh { store.replace(backup.data) }
        // Après l'import, qui rapporte la dernière interaction d'alors : les rappels croiraient à une absence.
        gesture.noteInteraction()
        sync.run("import")
        Unit
    }

    private companion object {
        /** Bien plus que des années d'usage : protège la mémoire d'un gros fichier choisi par erreur. */
        const val MAX_BYTES = 64 * 1024 * 1024
    }
}
