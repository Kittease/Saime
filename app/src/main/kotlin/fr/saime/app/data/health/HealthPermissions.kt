package fr.saime.app.data.health

import android.content.Context
import android.content.Intent
import androidx.activity.result.contract.ActivityResultContract
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord

/** Ce que Saime demande à Health Connect. Chaque autorisation est aussi déclarée dans le manifeste. */
enum class HealthReadPermission(val androidName: String) {
    STEPS(HealthPermission.getReadPermission(StepsRecord::class)),
    SLEEP(HealthPermission.getReadPermission(SleepSessionRecord::class)),
    EXERCISE(HealthPermission.getReadPermission(ExerciseSessionRecord::class)),

    /** Lire les trois autres application fermée : widgets, alarmes, travail périodique. */
    BACKGROUND(HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND),
    ;

    internal companion object {
        fun from(androidNames: Set<String>): Set<HealthReadPermission> =
            entries.filterTo(mutableSetOf()) { it.androidName in androidNames }
    }
}

/**
 * Ouvre la demande d'autorisation de Health Connect et renvoie celles qui sont accordées parmi les demandées :
 *
 * ```
 * val request = rememberLauncherForActivityResult(RequestHealthPermissions()) { granted -> … }
 * SaimeButton("Autoriser", onClick = { request.launch(HealthReadPermission.entries.toSet()) })
 * ```
 *
 * Après deux refus, le système répond sans rien afficher : proposer alors [healthConnectSettings].
 */
class RequestHealthPermissions : ActivityResultContract<Set<HealthReadPermission>, Set<HealthReadPermission>>() {
    private val delegate = PermissionController.createRequestPermissionResultContract()

    override fun createIntent(context: Context, input: Set<HealthReadPermission>): Intent =
        delegate.createIntent(context, input.androidNames())

    override fun parseResult(resultCode: Int, intent: Intent?): Set<HealthReadPermission> =
        HealthReadPermission.from(delegate.parseResult(resultCode, intent))

    override fun getSynchronousResult(
        context: Context,
        input: Set<HealthReadPermission>,
    ): SynchronousResult<Set<HealthReadPermission>>? =
        delegate.getSynchronousResult(context, input.androidNames())
            ?.let { SynchronousResult(HealthReadPermission.from(it.value)) }

    private fun Set<HealthReadPermission>.androidNames() = mapTo(mutableSetOf()) { it.androidName }
}

/**
 * L'accueil de Santé Connect, où Saime figure sous « Vos applis de santé ». L'écran propre à une
 * application est réservé au système : l'ouvrir lève une [SecurityException].
 */
fun healthConnectSettings(): Intent = Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS)
