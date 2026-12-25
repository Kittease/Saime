package fr.saime.app.debug

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import fr.saime.app.ui.celebration.CelebrationFacts
import fr.saime.app.ui.celebration.CelebrationScene
import fr.saime.app.ui.celebration.CelebrationScreen
import fr.saime.app.ui.components.SaimeChip
import fr.saime.app.ui.theme.Spacing
import fr.saime.domain.engine.streak.RepairOffer
import fr.saime.domain.model.BadgeId
import fr.saime.domain.model.Celebration
import fr.saime.domain.model.ChestReward
import fr.saime.domain.model.GoalId
import java.time.LocalDate

private val Today = LocalDate.of(2026, 12, 25)
private val Yesterday = Today.minusDays(1)
private val Facts = CelebrationFacts(
    today = Today,
    level = 7,
    xpRemaining = 420,
    bestStreak = 17,
    freezeStock = 1,
    goals = GoalId.entries,
    repairOffer = RepairOffer(lostStreak = 12, goalsNeeded = 6, lastChance = false),
    comeback = true,
)

private val samples = listOf(
    "Validée" to Celebration.DayValidated(Today, 7),
    "Parfaite" to Celebration.DayPerfect(Today),
    "Coffre" to Celebration.ChestAvailable(Yesterday),
    "Niveau" to Celebration.LevelUp(Today, 7),
    "Badge" to Celebration.BadgeEarned(Today, BadgeId.READER),
    "Palier" to Celebration.StreakMilestone(Today, 30),
    "Gel gagné" to Celebration.FreezeEarned(Today),
    "Gel utilisé" to Celebration.FreezeUsed(Yesterday, 12),
    "Réparée" to Celebration.StreakRepaired(Today, 12),
    "Perdue" to Celebration.StreakLost(Yesterday, 12),
)

/** Chaque célébration en plein écran, à rejouer par sa puce. */
@Composable
internal fun CelebrationPage() {
    var selected by remember { mutableIntStateOf(0) }
    var plays by remember { mutableIntStateOf(0) }
    var reward by remember { mutableStateOf<ChestReward?>(null) }
    fun play(index: Int) {
        selected = index
        reward = null
        plays++
    }
    Column {
        Row(
            Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = Spacing.lg),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            samples.forEachIndexed { index, (name, _) ->
                SaimeChip(name, selected = index == selected, onClick = { play(index) })
            }
        }
        key(plays) {
            val celebration = samples[selected].second
            val badge = BadgeId.STREAK_30.takeIf { celebration is Celebration.StreakMilestone }
            CelebrationScreen(
                CelebrationScene.Full(plays, celebration, badge, count = 1, Facts, reward),
                onOpenChest = { reward = ChestReward.Xp(23) },
                onDismiss = { play((selected + 1) % samples.size) },
            )
        }
    }
}
