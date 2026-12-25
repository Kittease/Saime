package fr.saime.app.ui.celebration

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import fr.saime.app.R
import fr.saime.app.ui.components.ButtonStyle
import fr.saime.app.ui.components.ChipTone
import fr.saime.app.ui.components.SaimeButton
import fr.saime.app.ui.components.SaimeCard
import fr.saime.app.ui.components.SaimeChip
import fr.saime.app.ui.theme.Dimens
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing
import fr.saime.app.ui.theme.icon
import fr.saime.domain.engine.badge.definition
import fr.saime.domain.engine.streak.RepairOffer
import fr.saime.domain.engine.xp.XpEngine
import fr.saime.domain.model.BadgeId
import fr.saime.domain.model.Celebration
import fr.saime.domain.model.ChestReward
import fr.saime.domain.model.GoalId
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay

/** L'écran arrive parfois sous un doigt qui tapait encore : les premiers appuis ne le ferment pas. */
private const val GUARD_MILLIS = 450L
private const val CONFETTI = 90
private const val CONFETTI_ORIGIN = 0.42f

/** Une célébration en plein écran. */
@Composable
internal fun CelebrationScreen(
    scene: CelebrationScene.Full,
    onOpenChest: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val celebration = scene.celebration
    val facts = scene.facts
    val haptics = LocalHapticFeedback.current
    var armed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        // Une série perdue ne se fête pas, et un coffre vibre à l'ouverture.
        if (celebration !is Celebration.StreakLost && celebration !is Celebration.ChestAvailable) {
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        }
        delay(GUARD_MILLIS)
        armed = true
    }
    fun guarded(action: () -> Unit): () -> Unit = { if (armed) action() }

    val title = title(scene)
    Box(
        modifier
            .fillMaxSize()
            .background(SaimeTheme.colors.background)
            // Rien ne doit atteindre l'écran d'en dessous.
            .pointerInput(Unit) { detectTapGestures { } }
            .semantics { paneTitle = title },
    ) {
        if (celebration.isFestive && (celebration !is Celebration.ChestAvailable || scene.reward != null)) {
            Confetti(CONFETTI, CONFETTI_ORIGIN, Modifier.fillMaxSize())
        }
        Column(
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(Spacing.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Spacing.md, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CelebrationVisual(scene, onOpenChest = guarded(onOpenChest))
                dayLabel(celebration, facts.today)?.let { BodyText(it, muted = true) }
                Text(
                    text = title,
                    modifier = Modifier.semantics { heading() },
                    color = SaimeTheme.colors.text,
                    style = MaterialTheme.typography.headlineLarge,
                    textAlign = TextAlign.Center,
                )
                Details(scene)
            }
            Spacer(Modifier.height(Spacing.md))
            if (celebration is Celebration.ChestAvailable && scene.reward == null) {
                SaimeButton(
                    stringResource(R.string.celebration_chest_open),
                    guarded(onOpenChest),
                    Modifier.fillMaxWidth(),
                )
                SaimeButton(
                    stringResource(R.string.celebration_later),
                    guarded(onDismiss),
                    Modifier.fillMaxWidth(),
                    ButtonStyle.QUIET,
                )
            } else {
                SaimeButton(
                    stringResource(R.string.celebration_continue),
                    guarded(onDismiss),
                    Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

private val Celebration.isFestive: Boolean
    get() = this !is Celebration.StreakLost && this !is Celebration.FreezeUsed

@Composable
private fun title(scene: CelebrationScene.Full): String = when (val celebration = scene.celebration) {
    // Jamais en plein écran dans l'application : voir GoalsMetToast.
    is Celebration.GoalMet -> pluralStringResource(R.plurals.celebration_goals_met, 1, 1)
    is Celebration.DayValidated -> stringResource(R.string.celebration_day_validated)
    is Celebration.DayPerfect -> stringResource(R.string.celebration_day_perfect)
    is Celebration.ChestAvailable -> when (val reward = scene.reward) {
        null -> stringResource(R.string.celebration_chest)
        is ChestReward.Xp -> stringResource(R.string.celebration_chest_xp, reward.amount)
        ChestReward.Freeze -> stringResource(R.string.celebration_chest_freeze)
    }
    is Celebration.LevelUp -> stringResource(R.string.celebration_level, celebration.level)
    is Celebration.BadgeEarned -> celebration.badge.definition.name
    is Celebration.StreakMilestone ->
        pluralStringResource(R.plurals.celebration_milestone, celebration.streak, celebration.streak)
    is Celebration.FreezeEarned -> stringResource(R.string.celebration_freeze_earned)
    is Celebration.FreezeUsed -> pluralStringResource(R.plurals.celebration_freeze_used, scene.count, scene.count)
    is Celebration.StreakRepaired -> stringResource(R.string.celebration_repaired)
    is Celebration.StreakLost -> stringResource(R.string.celebration_lost)
}

/** « Hier », « Mardi 22 décembre » : seulement pour l'événement d'une journée passée. */
@Composable
private fun dayLabel(celebration: Celebration, today: LocalDate): String? {
    if (celebration is Celebration.BadgeEarned || celebration is Celebration.LevelUp || celebration is Celebration.ChestAvailable) {
        return null
    }
    return dayLabel(celebration.date, today)
}

@Composable
internal fun dayLabel(date: LocalDate, today: LocalDate): String? {
    if (date >= today) return null
    if (date == today.minusDays(1)) return stringResource(R.string.celebration_yesterday)
    val locale = LocalConfiguration.current.locales[0]
    return date.format(DateTimeFormatter.ofPattern("EEEE d MMMM", locale))
        .replaceFirstChar { it.titlecase(locale) }
}

@Composable
private fun ColumnScope.Details(scene: CelebrationScene.Full) {
    val facts = scene.facts
    when (val celebration = scene.celebration) {
        is Celebration.GoalMet -> Unit
        is Celebration.DayValidated ->
            BodyText(pluralStringResource(R.plurals.celebration_streak_now, celebration.streak, celebration.streak))
        is Celebration.DayPerfect -> {
            BodyText(stringResource(R.string.celebration_perfect_body))
            BodyText(
                stringResource(
                    when {
                        celebration.date < facts.today -> R.string.celebration_perfect_chest_ready
                        GoalId.SCREEN_TIME in facts.goals -> R.string.celebration_perfect_chest_screen_time
                        else -> R.string.celebration_perfect_chest_tomorrow
                    },
                ),
                muted = true,
            )
            scene.badge?.let { BadgeChip(it) }
        }
        is Celebration.ChestAvailable -> when (scene.reward) {
            null -> BodyText(chestOrigin(celebration.date, facts.today))
            is ChestReward.Xp -> Unit
            ChestReward.Freeze -> BodyText(stringResource(R.string.celebration_chest_freeze_body))
        }
        is Celebration.LevelUp -> {
            val stage = XpEngine.stageOf(celebration.level)
            val grown = stage != XpEngine.stageOf(celebration.level - 1)
            if (grown) BodyText(stringResource(stage.arrival))
            // Un coffre ou une réparation peut faire franchir plusieurs niveaux d'un coup.
            if (facts.level == celebration.level) {
                BodyText(
                    stringResource(R.string.celebration_level_next, facts.xpRemaining, facts.level + 1),
                    muted = true,
                )
            }
        }
        is Celebration.BadgeEarned -> {
            BodyText(stringResource(R.string.celebration_badge_body))
            BodyText(celebration.badge.definition.earnedDescription, muted = true)
        }
        is Celebration.StreakMilestone -> scene.badge?.let { BadgeChip(it) }
        is Celebration.FreezeEarned -> {
            BodyText(stringResource(R.string.celebration_freeze_earned_body))
            FreezeStock(facts.freezeStock)
        }
        is Celebration.FreezeUsed -> {
            BodyText(pluralStringResource(R.plurals.celebration_freeze_used_body, celebration.streak, celebration.streak))
            FreezeStock(facts.freezeStock)
        }
        is Celebration.StreakRepaired -> {
            BodyText(pluralStringResource(R.plurals.celebration_repaired_body, celebration.streak, celebration.streak))
            scene.badge?.let { BadgeChip(it) }
        }
        is Celebration.StreakLost -> StreakLostDetails(celebration, facts)
    }
}

@Composable
private fun chestOrigin(earnedOn: LocalDate, today: LocalDate): String = when {
    earnedOn >= today -> stringResource(R.string.celebration_chest_body)
    earnedOn == today.minusDays(1) -> stringResource(R.string.celebration_chest_body_yesterday)
    else -> {
        val format = DateTimeFormatter.ofPattern("d MMMM", LocalConfiguration.current.locales[0])
        stringResource(R.string.today_chest_earned, format.format(earnedOn))
    }
}

/** Ce qui reste (le record), puis ce qui peut être fait aujourd'hui. Aucun reproche. */
@Composable
private fun StreakLostDetails(celebration: Celebration.StreakLost, facts: CelebrationFacts) {
    BodyText(pluralStringResource(R.plurals.celebration_lost_body, celebration.lostStreak, celebration.lostStreak))
    SaimeChip(
        pluralStringResource(R.plurals.celebration_lost_best, facts.bestStreak, facts.bestStreak),
        tone = ChipTone.SUN,
    )
    facts.repairOffer?.let { offer ->
        OfferCard(R.drawable.ic_flame_outer, SaimeTheme.colors.coral, R.string.celebration_repair, repairText(offer))
    }
    if (facts.comeback) {
        OfferCard(
            R.drawable.ic_celebration_bolt,
            SaimeTheme.colors.sun,
            R.string.celebration_comeback,
            stringResource(R.string.celebration_comeback_body),
        )
    }
}

@Composable
private fun repairText(offer: RepairOffer): String = pluralStringResource(
    if (offer.lastChance) R.plurals.celebration_repair_today else R.plurals.celebration_repair_two_days,
    offer.goalsNeeded,
    offer.goalsNeeded,
    offer.lostStreak,
)

@Composable
private fun OfferCard(icon: Int, tint: Color, title: Int, text: String) {
    SaimeCard(Modifier.fillMaxWidth()) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(icon), contentDescription = null, Modifier.size(Dimens.iconLarge), tint = tint)
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(title),
                    color = SaimeTheme.colors.text,
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(text, color = SaimeTheme.colors.textMuted, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun BodyText(text: String, muted: Boolean = false) {
    val colors = SaimeTheme.colors
    Text(
        text = text,
        color = if (muted) colors.textMuted else colors.text,
        style = MaterialTheme.typography.bodyLarge,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun BadgeChip(badge: BadgeId) = SaimeChip(
    stringResource(R.string.celebration_badge_chip, badge.definition.name),
    tone = ChipTone.SUN,
    icon = painterResource(badge.icon),
)

@Composable
private fun FreezeStock(stock: Int) = SaimeChip(
    pluralStringResource(R.plurals.celebration_freeze_stock, stock, stock),
    icon = painterResource(R.drawable.ic_freeze),
)
