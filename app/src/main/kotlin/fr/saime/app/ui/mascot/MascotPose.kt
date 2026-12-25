package fr.saime.app.ui.mascot

import androidx.compose.runtime.Immutable
import androidx.compose.ui.util.lerp
import fr.saime.domain.model.MascotMood
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * Visage et posture, réduits à des nombres pour passer d'une humeur à l'autre sans à-coup. Les angles sont en
 * degrés ; les parts vont de 0 (absent) à 1.
 */
@Immutable
internal data class MascotPose(
    /** Hauteur de la graine : au-dessus de 1 elle s'étire, au-dessous elle s'affaisse. */
    val stretch: Float,
    /** De combien la tige se courbe et le cœur retombe, vers la droite. */
    val bend: Float,
    /** Largeur du cœur : moins de 1 quand la feuille ou la fleur se replie. */
    val heartWidth: Float,
    /** De combien les autres feuilles pendent sous leur position de repos, et le feuillage s'affaisse. */
    val droop: Float,
    /** Les deux petites feuilles qui servent de bras : 0 à l'horizontale, positif vers le haut. */
    val arms: Float,
    val eyeOpen: Float,
    /** Forme de l'œil fermé : 1 rieur (arc vers le haut), -1 endormi (arc vers le bas). */
    val eyeArc: Float,
    /** Sourcils inquiets. */
    val worry: Float,
    /** Courbe de la bouche : 1 sourire, -1 moue. */
    val smile: Float,
    val mouthOpen: Float,
    val blush: Float,
    /** Couleurs de la plante : 1 bien vives, 0 fanées. */
    val vitality: Float,
    /** Ampleur de la respiration et du balancement. */
    val energy: Float,
    val sleep: Float = 0f,
    val sparkle: Float = 0f,
    val tear: Float = 0f,
)

internal fun lerp(from: MascotPose, to: MascotPose, fraction: Float): MascotPose {
    fun mix(value: MascotPose.() -> Float) = lerp(from.value(), to.value(), fraction)

    /** Le ressort dépasse un peu sa cible : une part, elle, reste entre 0 et 1. */
    fun part(value: MascotPose.() -> Float) = mix(value).coerceIn(0f, 1f)
    return MascotPose(
        stretch = mix { stretch },
        bend = mix { bend },
        heartWidth = mix { heartWidth },
        droop = mix { droop },
        arms = mix { arms },
        eyeOpen = part { eyeOpen },
        eyeArc = mix { eyeArc },
        worry = part { worry },
        smile = mix { smile },
        mouthOpen = part { mouthOpen },
        blush = part { blush },
        vitality = part { vitality },
        energy = mix { energy },
        sleep = part { sleep },
        sparkle = part { sparkle },
        tear = part { tear },
    )
}

internal val MascotMood.pose: MascotPose
    get() = when (this) {
        MascotMood.ASLEEP -> MascotPose(
            stretch = 0.9f, bend = 52f, heartWidth = 0.88f, droop = 42f, arms = -62f,
            eyeOpen = 0f, eyeArc = -1f, worry = 0f, smile = 0.35f, mouthOpen = 0f,
            blush = 0.45f, vitality = 1f, energy = 1.3f, sleep = 1f,
        )
        MascotMood.NEUTRAL -> MascotPose(
            stretch = 1f, bend = 10f, heartWidth = 1f, droop = 8f, arms = -38f,
            eyeOpen = 1f, eyeArc = -0.3f, worry = 0f, smile = 0.3f, mouthOpen = 0f,
            blush = 0.25f, vitality = 1f, energy = 0.8f,
        )
        MascotMood.HAPPY -> MascotPose(
            stretch = 1.03f, bend = -8f, heartWidth = 1.04f, droop = -6f, arms = 14f,
            eyeOpen = 1f, eyeArc = 0.6f, worry = 0f, smile = 0.8f, mouthOpen = 0.55f,
            blush = 0.65f, vitality = 1f, energy = 1f,
        )
        MascotMood.RADIANT -> MascotPose(
            stretch = 1.08f, bend = 0f, heartWidth = 1.12f, droop = -16f, arms = 44f,
            eyeOpen = 0f, eyeArc = 1f, worry = 0f, smile = 1f, mouthOpen = 1f,
            blush = 0.9f, vitality = 1f, energy = 1.5f, sparkle = 1f,
        )
        MascotMood.WILTING -> MascotPose(
            stretch = 0.93f, bend = 112f, heartWidth = 0.92f, droop = 68f, arms = -78f,
            eyeOpen = 0.85f, eyeArc = -0.4f, worry = 1f, smile = -0.8f, mouthOpen = 0f,
            blush = 0f, vitality = 0f, energy = 0.6f, tear = 1f,
        )
    }

/**
 * Animation de repos à un instant de sa boucle. Chaque mouvement y fait un nombre entier de tours : la boucle
 * se referme sans saut, et son début est la pose immobile.
 */
@JvmInline
internal value class MascotIdle(
    /** Avancée dans la boucle, de 0 à 1. */
    private val loop: Float,
) {
    /** Respiration, de -1 à 1. */
    val breath: Float get() = wave(turns = 4)

    /** Balancement, de -1 à 1. */
    val sway: Float get() = wave(turns = 3)

    /** Part de l'œil laissée ouverte par le clignement. */
    val blink: Float
        get() = BLINKS.minOf { at -> (abs(loop - at) / BLINK_HALF_WIDTH).coerceAtMost(1f) }

    /** Scintillement de l'étincelle [index], de -1 à 1. */
    fun twinkle(index: Int): Float = wave(turns = 5, offset = index * 0.27f)

    /** Trajet du « z » [index], de 0 à 1. */
    fun drift(index: Int): Float = (loop * 3 + (index + 1) / 3f) % 1f

    /** Trajet de la larme, de 0 à 1. */
    val fall: Float get() = (loop * 4) % 1f

    /** Chute de ce que perd la plante fanée, de 0 à 1. Immobile, elle est en l'air, à mi-chemin. */
    val shedding: Float get() = (loop * 2 + 0.45f) % 1f

    private fun wave(turns: Int, offset: Float = 0f): Float = sin((loop * turns + offset) * 2 * PI.toFloat())

    companion object {
        const val LOOP_MILLIS = 12_000

        /** Aucun mouvement : animations réduites et images fixes. */
        val Rest = MascotIdle(0f)

        private val BLINKS = listOf(0.2f, 0.52f, 0.55f, 0.86f)
        private const val BLINK_HALF_WIDTH = 0.008f
    }
}
