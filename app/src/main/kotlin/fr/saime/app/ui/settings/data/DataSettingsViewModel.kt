package fr.saime.app.ui.settings.data

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import fr.saime.app.data.backup.Backups
import fr.saime.domain.backup.Backup
import fr.saime.domain.backup.BackupPreview
import fr.saime.domain.backup.BackupReading
import fr.saime.domain.backup.BackupRefusal
import fr.saime.domain.time.Clock
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DataSettingsState(
    /** Un export, une lecture ou un import est en cours. */
    val busy: Boolean = false,
    /** Le fichier choisi, tant que son import n'est ni confirmé ni annulé. */
    val preview: BackupPreview? = null,
    /** Résultat de la dernière demande. */
    val outcome: DataOutcome? = null,
)

enum class DataOutcome { EXPORTED, EXPORT_FAILED, IMPORTED, IMPORT_FAILED, UNREADABLE, NEWER_VERSION }

@HiltViewModel
class DataSettingsViewModel @Inject constructor(
    @ApplicationContext context: Context,
    private val backups: Backups,
    private val clock: Clock,
) : ViewModel() {
    private val files = context.contentResolver

    private val _state = MutableStateFlow(DataSettingsState())
    val state: StateFlow<DataSettingsState> = _state.asStateFlow()

    private var chosen: Backup? = null

    fun fileName(): String = backups.fileName()

    fun export(file: Uri) = run(onFailure = DataOutcome.EXPORT_FAILED) {
        // « t » : un fichier existant plus long garderait sinon sa fin.
        backups.export { checkNotNull(files.openOutputStream(file, "wt")) { "fichier inaccessible" } }
        DataSettingsState(outcome = DataOutcome.EXPORTED)
    }

    /** Lit le fichier et montre ce qu'il contient, sans rien modifier. */
    fun open(file: Uri) = run(onFailure = DataOutcome.UNREADABLE) {
        when (val reading = backups.read { checkNotNull(files.openInputStream(file)) { "fichier inaccessible" } }) {
            is BackupReading.Readable -> {
                chosen = reading.backup
                DataSettingsState(preview = BackupPreview.of(reading.backup, clock.today(), clock.zone()))
            }
            is BackupReading.Refused -> DataSettingsState(
                outcome = when (reading.reason) {
                    BackupRefusal.UNREADABLE -> DataOutcome.UNREADABLE
                    BackupRefusal.NEWER_VERSION -> DataOutcome.NEWER_VERSION
                },
            )
        }
    }

    fun cancelImport() {
        chosen = null
        _state.update { it.copy(preview = null) }
    }

    fun confirmImport() {
        val backup = chosen ?: return
        chosen = null
        run(onFailure = DataOutcome.IMPORT_FAILED) {
            backups.restore(backup)
            DataSettingsState(outcome = DataOutcome.IMPORTED)
        }
    }

    /** Une demande à la fois ; [action] renvoie l'état à montrer ensuite. */
    private fun run(onFailure: DataOutcome, action: suspend () -> DataSettingsState) {
        if (_state.value.busy) return
        _state.value = DataSettingsState(busy = true)
        viewModelScope.launch {
            _state.value = try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("SaimeData", "$onFailure", e)
                DataSettingsState(outcome = onFailure)
            }
        }
    }
}
