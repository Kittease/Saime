@file:UseSerializers(InstantSerializer::class)

package fr.saime.app.data.settings

import fr.saime.domain.model.ChosenPlan
import fr.saime.domain.model.DayClosure
import fr.saime.domain.model.InstantSerializer
import java.time.Instant
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers

/** La partie de `PlayerState` qui n'est pas dans Room. Tout nouveau champ a une valeur par défaut. */
@Serializable
data class PlayerCounters(
    val sportPosition: Int = 0,
    val sportCyclesCompleted: Int = 0,
    val lastOpenedAt: Instant? = null,
    val lastClosure: DayClosure? = null,
    val weeklyPlans: List<ChosenPlan> = emptyList(),
)
