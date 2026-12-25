package fr.saime.app.ui.celebration

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import fr.saime.app.R
import fr.saime.app.ui.components.GoalIcon
import fr.saime.app.ui.mascot.Mascot
import fr.saime.app.ui.theme.PillShape
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.soft
import fr.saime.app.ui.theme.visuals
import fr.saime.domain.engine.xp.XpEngine
import fr.saime.domain.model.BadgeId
import fr.saime.domain.model.Celebration
import fr.saime.domain.model.ChestReward
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.MascotMood
import fr.saime.domain.model.PlantStage
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay

private val VisualSize = 240.dp
private val FlameSize = 220.dp
private val DiscSize = 180.dp
private val DiscIconSize = 96.dp
private val MascotSize = 170.dp
private val GoalOrbit = 98.dp

/** Le temps de lire l'état d'avant : la flamme à n, la plante au stade précédent. */
private const val BEFORE_MILLIS = 700L
private const val ORBIT_STEP_MILLIS = 90L
private const val ARRIVAL_SCALE = 0.5f
private const val PULSE_SCALE = 1.25f

/** Le dessin de la célébration, au-dessus de son titre. */
@Composable
internal fun CelebrationVisual(scene: CelebrationScene.Full, onOpenChest: () -> Unit) {
    val facts = scene.facts
    val stage = XpEngine.stageOf(facts.level)
    Box(Modifier.size(VisualSize), contentAlignment = Alignment.Center) {
        when (val celebration = scene.celebration) {
            is Celebration.GoalMet -> GoalIcon(celebration.goal)
            is Celebration.DayValidated -> StreakFlame(from = celebration.streak - 1, to = celebration.streak)
            is Celebration.DayPerfect -> PerfectMascot(stage, facts.goals)
            is Celebration.ChestAvailable -> TreasureChest(scene.reward != null, onOpenChest) {
                when (scene.reward) {
                    is ChestReward.Xp -> Icon(
                        painterResource(R.drawable.ic_celebration_bolt),
                        contentDescription = null,
                        Modifier.fillMaxSize(),
                        tint = SaimeTheme.colors.sun,
                    )
                    ChestReward.Freeze -> Icon(
                        painterResource(R.drawable.ic_freeze),
                        contentDescription = null,
                        Modifier.fillMaxSize(),
                        tint = CelebrationPalette.Ice,
                    )
                    null -> Unit
                }
            }
            is Celebration.LevelUp -> GrowingMascot(celebration.level)
            is Celebration.BadgeEarned -> Medal(celebration.badge)
            is Celebration.StreakMilestone -> StreakFlame(from = celebration.streak, to = celebration.streak)
            is Celebration.FreezeEarned -> Disc(CelebrationPalette.Ice.soft()) {
                Icon(
                    painterResource(R.drawable.ic_freeze),
                    contentDescription = null,
                    Modifier.size(DiscIconSize),
                    tint = CelebrationPalette.Ice,
                )
            }
            is Celebration.FreezeUsed -> FrozenFlame(celebration.streak)
            // De la flamme éteinte à la série retrouvée.
            is Celebration.StreakRepaired -> StreakFlame(from = 0, to = celebration.streak)
            is Celebration.StreakLost ->
                Mascot(stage, MascotMood.NEUTRAL, Modifier.size(MascotSize).arrival())
        }
    }
}

/** Arrive en grandissant, une fois. */
@Composable
private fun Modifier.arrival(delayMillis: Long = 0): Modifier {
    val motion = SaimeTheme.motion
    val progress = remember { Animatable(if (motion.reduced) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (motion.reduced) return@LaunchedEffect
        delay(delayMillis)
        progress.animateTo(1f, motion.release())
    }
    return graphicsLayer {
        val scale = ARRIVAL_SCALE + (1f - ARRIVAL_SCALE) * progress.value
        scaleX = scale
        scaleY = scale
        alpha = progress.value.coerceIn(0f, 1f)
    }
}

private fun Modifier.scaledBy(scale: Animatable<Float, AnimationVector1D>): Modifier = graphicsLayer {
    scaleX = scale.value
    scaleY = scale.value
}

/**
 * Faux tant que l'état d'avant est montré. Le passage donne une impulsion à [pulse] et une vibration. Animations
 * réduites, ou [animate] faux : l'état final tout de suite.
 */
@Composable
private fun rememberTurned(animate: Boolean, pulse: Animatable<Float, AnimationVector1D>): Boolean {
    val motion = SaimeTheme.motion
    val haptics = LocalHapticFeedback.current
    var turned by remember { mutableStateOf(motion.reduced || !animate) }
    LaunchedEffect(Unit) {
        if (turned) return@LaunchedEffect
        delay(BEFORE_MILLIS)
        turned = true
        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        pulse.snapTo(PULSE_SCALE)
        pulse.animateTo(1f, motion.release())
    }
    return turned
}

/** La flamme et son nombre de jours, qui passe de [from] à [to]. Éteinte à zéro. */
@Composable
private fun StreakFlame(from: Int, to: Int) {
    val pulse = remember { Animatable(1f) }
    val days = if (rememberTurned(from != to, pulse)) to else from
    val reduced = SaimeTheme.motion.reduced
    val description = pluralStringResource(R.plurals.streak_badge_description, to, to)
    Box(
        Modifier
            .arrival()
            .scaledBy(pulse)
            .clearAndSetSemantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Flame(lit = days > 0)
        AnimatedContent(
            targetState = days,
            // Au centre du cœur de la flamme, plus bas que celui du dessin.
            modifier = Modifier.offset(y = FlameSize * FLAME_HEART),
            transitionSpec = {
                if (reduced) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    slideInVertically { it } + fadeIn() togetherWith slideOutVertically { -it } + fadeOut()
                }
            },
            label = "days",
        ) { shown ->
            Text(
                shown.toString(),
                color = if (shown > 0) SaimeTheme.colors.onAccent else SaimeTheme.colors.text,
                style = MaterialTheme.typography.displayLarge,
            )
        }
    }
}

private const val FLAME_HEART = 0.13f

@Composable
private fun Flame(lit: Boolean, modifier: Modifier = Modifier) {
    val colors = SaimeTheme.colors
    Box(modifier.size(FlameSize)) {
        Icon(
            painterResource(R.drawable.ic_flame_outer),
            contentDescription = null,
            Modifier.fillMaxSize(),
            tint = if (lit) colors.coral else colors.textMuted,
        )
        Icon(
            painterResource(R.drawable.ic_celebration_flame_heart),
            contentDescription = null,
            Modifier.fillMaxSize(),
            tint = if (lit) colors.sun else colors.outline,
        )
    }
}

/** La flamme à l'abri dans un cristal de glace. */
@Composable
private fun FrozenFlame(streak: Int) {
    val description = pluralStringResource(R.plurals.streak_badge_description, streak, streak)
    Disc(CelebrationPalette.Ice.soft(), Modifier.clearAndSetSemantics { contentDescription = description }) {
        Box(Modifier.graphicsLayer { scaleX = FROZEN_SCALE; scaleY = FROZEN_SCALE }) { Flame(lit = true) }
        Icon(
            painterResource(R.drawable.ic_freeze),
            contentDescription = null,
            Modifier
                .align(Alignment.BottomEnd)
                .size(DiscIconSize / 2)
                .background(SaimeTheme.colors.background, PillShape),
            tint = CelebrationPalette.Ice,
        )
    }
}

private const val FROZEN_SCALE = 0.62f

@Composable
private fun Disc(color: Color, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) = Box(
    modifier
        .arrival()
        .size(DiscSize)
        .background(color, PillShape),
    contentAlignment = Alignment.Center,
    content = content,
)

/** Médaille d'un badge. */
@Composable
private fun Medal(badge: BadgeId) = Disc(SaimeTheme.colors.sun.soft()) {
    Box(
        Modifier
            .size(DiscSize * MEDAL_CORE)
            .background(SaimeTheme.colors.sun, PillShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painterResource(badge.icon),
            contentDescription = null,
            Modifier.size(DiscIconSize * MEDAL_CORE),
            tint = SaimeTheme.colors.onAccent,
        )
    }
}

private const val MEDAL_CORE = 0.78f

/** La mascotte radieuse, entourée de tous les objectifs atteints. */
@Composable
private fun PerfectMascot(stage: PlantStage, goals: List<GoalId>) {
    Mascot(stage, MascotMood.RADIANT, Modifier.size(MascotSize * PERFECT_MASCOT).arrival())
    goals.forEachIndexed { index, goal ->
        val angle = 2 * PI * index / goals.size - PI / 2
        GoalIcon(
            goal,
            Modifier
                .offset(x = GoalOrbit * cos(angle).toFloat(), y = GoalOrbit * sin(angle).toFloat())
                .arrival(delayMillis = ORBIT_STEP_MILLIS * (index + 1)),
        )
    }
}

private const val PERFECT_MASCOT = 0.72f

/** La plante au stade d'avant, puis à celui du nouveau niveau. */
@Composable
private fun GrowingMascot(level: Int) {
    val pulse = remember { Animatable(1f) }
    val after = XpEngine.stageOf(level)
    val turned = rememberTurned(animate = true, pulse)
    Mascot(
        stage = if (turned) after else XpEngine.stageOf(level - 1),
        mood = MascotMood.RADIANT,
        modifier = Modifier
            .size(VisualSize)
            .arrival()
            .graphicsLayer {
                scaleX = pulse.value
                scaleY = pulse.value
            },
    )
}

/** Part d'ouverture du coffre, de 0 à 1. */
@Composable
internal fun animatedOpening(open: Boolean): Float {
    val motion = SaimeTheme.motion
    val value by animateFloatAsState(if (open) 1f else 0f, motion.release(), label = "chest")
    return value
}

/** Symbole d'un badge. */
@get:DrawableRes
internal val BadgeId.icon: Int
    get() = when (this) {
        BadgeId.STREAK_3, BadgeId.STREAK_7, BadgeId.STREAK_14, BadgeId.STREAK_30, BadgeId.STREAK_50,
        BadgeId.STREAK_100, BadgeId.STREAK_365, BadgeId.PHOENIX,
        -> R.drawable.ic_flame_outer
        BadgeId.PERFECT_DAY, BadgeId.GOLDEN_WEEK -> R.drawable.ic_celebration_star
        BadgeId.WELL_HYDRATED -> GoalId.WATER.visuals.icon
        BadgeId.WALKER -> GoalId.STEPS.visuals.icon
        BadgeId.READER, BadgeId.BOOKWORM -> GoalId.READING.visuals.icon
        BadgeId.EARLY_BIRD -> GoalId.BEDTIME.visuals.icon
        BadgeId.MARMOT -> GoalId.SLEEP_DURATION.visuals.icon
        BadgeId.DETOX -> GoalId.SCREEN_TIME.visuals.icon
        BadgeId.ATHLETE -> GoalId.SPORT.visuals.icon
    }

/** Ce que la plante devient en atteignant ce stade. */
@get:StringRes
internal val PlantStage.arrival: Int
    get() = when (this) {
        PlantStage.SEED -> R.string.celebration_stage_seed
        PlantStage.SPROUT -> R.string.celebration_stage_sprout
        PlantStage.SHOOT -> R.string.celebration_stage_shoot
        PlantStage.SEEDLING -> R.string.celebration_stage_seedling
        PlantStage.SHRUB -> R.string.celebration_stage_shrub
        PlantStage.YOUNG_TREE -> R.string.celebration_stage_young_tree
        PlantStage.BLOOMING_TREE -> R.string.celebration_stage_blooming_tree
    }
