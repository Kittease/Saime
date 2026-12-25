package fr.saime.app.data.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.records.metadata.DataOrigin
import dagger.hilt.android.qualifiers.ApplicationContext
import fr.saime.domain.source.SourceResult
import javax.inject.Inject
import javax.inject.Qualifier
import kotlinx.coroutines.CancellationException

enum class HealthAvailability { AVAILABLE, UPDATE_REQUIRED, UNAVAILABLE }

/** Où en est l'accès à Health Connect. Il peut changer à tout moment : à relire plutôt qu'à garder. */
data class HealthAccess(
    val availability: HealthAvailability,
    val granted: Set<HealthReadPermission>,
) {
    val missing: Set<HealthReadPermission> get() = HealthReadPermission.entries.toSet() - granted
}

/** Applications dont Saime retient les mesures. Le build de debug y ajoute ses propres mesures de test. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class WatchOrigin

/** Ce qui dépend du téléphone, à remplacer dans un test. */
interface HealthPlatform {
    fun availability(): HealthAvailability

    /** À n'appeler que si Health Connect est disponible. */
    fun client(): HealthConnectClient
}

/**
 * Le socle commun aux sources Health Connect (pas, sommeil, exercices) : `isAvailable` répond [canRead], et `refresh`
 * lit dans [read] en filtrant sur [watchOrigins].
 */
class HealthConnect @Inject constructor(
    private val platform: HealthPlatform,
    @WatchOrigin origins: Set<@JvmSuppressWildcards String>,
) {
    /**
     * Les mesures de la montre, écrites par Mi Fitness. Sans ce filtre, les pas comptés par le téléphone
     * lui-même s'ajouteraient.
     */
    val watchOrigins: Set<DataOrigin> = origins.mapTo(mutableSetOf(), ::DataOrigin)

    val client: HealthConnectClient get() = platform.client()

    suspend fun access(): HealthAccess {
        val availability = platform.availability()
        val granted = if (availability == HealthAvailability.AVAILABLE) {
            HealthReadPermission.from(client.permissionController.getGrantedPermissions())
        } else {
            emptySet()
        }
        return HealthAccess(availability, granted)
    }

    suspend fun canRead(permission: HealthReadPermission): Boolean = permission in access().granted

    /**
     * Lit Health Connect sans jamais lever. [block] renvoie le nombre d'entrées trouvées. Une autorisation retirée
     * entre-temps, ou une lecture application fermée sans [HealthReadPermission.BACKGROUND], donne
     * [SourceResult.Unavailable].
     */
    suspend fun read(block: suspend (HealthConnectClient) -> Int): SourceResult = try {
        SourceResult.Success(block(client))
    } catch (e: CancellationException) {
        throw e
    } catch (_: SecurityException) {
        SourceResult.Unavailable
    } catch (e: Exception) {
        SourceResult.Failure("Health Connect : ${e.message ?: e}", e)
    }
}

class AndroidHealthPlatform @Inject constructor(
    @ApplicationContext private val context: Context,
) : HealthPlatform {
    override fun availability(): HealthAvailability = when (HealthConnectClient.getSdkStatus(context)) {
        HealthConnectClient.SDK_AVAILABLE -> HealthAvailability.AVAILABLE
        HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> HealthAvailability.UPDATE_REQUIRED
        else -> HealthAvailability.UNAVAILABLE
    }

    override fun client(): HealthConnectClient = HealthConnectClient.getOrCreate(context)
}
