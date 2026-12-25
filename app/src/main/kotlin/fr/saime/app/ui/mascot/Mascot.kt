package fr.saime.app.ui.mascot

import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import fr.saime.app.R
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.domain.model.MascotMood
import fr.saime.domain.model.PlantStage

/**
 * La mascotte : elle respire, se balance et passe en douceur d'une humeur à l'autre. Animations réduites : elle est
 * immobile et change d'humeur d'un coup.
 *
 * [modifier] doit lui donner une taille ; elle occupe le plus grand carré possible, posée en bas.
 */
@Composable
fun Mascot(stage: PlantStage, mood: MascotMood, modifier: Modifier = Modifier) {
    val description = stringResource(mood.description)
    val pose by animatedPose(mood)
    val idle by animatedIdle()
    Canvas(
        modifier.semantics {
            contentDescription = description
            role = Role.Image
        },
    ) {
        // Lus ici seulement : une image de l'animation redessine sans recomposer.
        drawMascot(stage, pose, MascotIdle(idle))
    }
}

/** Ce que l'on voit de la mascotte, pour les lecteurs d'écran ; sert aussi aux widgets. */
@get:StringRes
val MascotMood.description: Int
    get() = when (this) {
        MascotMood.ASLEEP -> R.string.mascot_asleep
        MascotMood.NEUTRAL -> R.string.mascot_neutral
        MascotMood.HAPPY -> R.string.mascot_happy
        MascotMood.RADIANT -> R.string.mascot_radiant
        MascotMood.WILTING -> R.string.mascot_wilting
    }

/** Part de la pose affichée, même au milieu d'une transition, vers celle de [mood]. */
@Composable
internal fun animatedPose(mood: MascotMood): State<MascotPose> {
    val motion = SaimeTheme.motion
    if (motion.reduced) return rememberUpdatedState(mood.pose)
    val shown = remember { mutableStateOf(mood.pose) }
    LaunchedEffect(mood) {
        val from = shown.value
        val to = mood.pose
        if (from == to) return@LaunchedEffect
        Animatable(0f).animateTo(1f, motion.progress()) { shown.value = lerp(from, to, value) }
        shown.value = to
    }
    return shown
}

/** Avancée dans la boucle de l'animation de repos ; toujours 0 si les animations sont réduites. */
@Composable
internal fun animatedIdle(): State<Float> {
    if (SaimeTheme.motion.reduced) return rememberUpdatedState(0f)
    return rememberInfiniteTransition(label = "mascot").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(MascotIdle.LOOP_MILLIS, easing = LinearEasing)),
        label = "idle",
    )
}
