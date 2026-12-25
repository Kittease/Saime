package fr.saime.app.ui.goal.common

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.stringResource
import fr.saime.app.R
import fr.saime.app.ui.components.ChipTone
import fr.saime.app.ui.components.SaimeChip
import fr.saime.domain.engine.day.nightTooShort
import fr.saime.domain.model.GoalProgress

/** L'état d'un objectif raté. Une nuit trop courte se dit sans croix ni rouge : au réveil, on n'y peut plus rien. */
@Composable
internal fun MissedChip(progress: GoalProgress) {
    val gentle = progress.nightTooShort
    SaimeChip(
        stringResource(progress.missedLabel),
        tone = if (gentle) ChipTone.NEUTRAL else ChipTone.CORAL,
        icon = if (gentle) null else rememberVectorPainter(Icons.Rounded.Close),
    )
}

@get:StringRes
internal val GoalProgress.missedLabel: Int
    get() = if (nightTooShort) R.string.goal_status_short_night else R.string.goal_status_missed
