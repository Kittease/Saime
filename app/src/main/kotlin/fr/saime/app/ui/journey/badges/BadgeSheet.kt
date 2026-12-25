package fr.saime.app.ui.journey.badges

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import fr.saime.app.R
import fr.saime.app.ui.components.BadgeMedal
import fr.saime.app.ui.components.ProgressBar
import fr.saime.app.ui.journey.dayAndMonth
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing
import fr.saime.app.ui.theme.color
import fr.saime.domain.engine.badge.BadgeProgress
import fr.saime.domain.engine.badge.definition
import fr.saime.domain.model.BadgeId
import java.time.LocalDate

private val MedalSize = 128.dp

/** Fiche d'un badge : son nom, sa condition, puis sa date s'il est obtenu ([earnedOn]), sinon son avancement. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BadgeSheet(badge: BadgeId, earnedOn: LocalDate?, progress: BadgeProgress?, onDismiss: () -> Unit) {
    val colors = SaimeTheme.colors
    val definition = badge.definition
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.surface,
        contentColor = colors.text,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = Spacing.xl, end = Spacing.xl, bottom = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BadgeMedal(badge, MedalSize, earned = earnedOn != null)
            Text(
                text = definition.name,
                modifier = Modifier.semantics { heading() },
                color = colors.text,
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
            )
            Text(
                text = if (earnedOn != null) definition.earnedDescription else definition.description,
                color = colors.text,
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
            )
            if (earnedOn != null) {
                Caption(stringResource(R.string.badges_earned_on, earnedOn.dayAndMonth(), earnedOn.year))
            } else if (progress != null) {
                ProgressBar(progress.ratio, badge.color)
                Caption(progress.label)
            }
        }
    }
}

@Composable
private fun Caption(text: String) =
    Text(text, color = SaimeTheme.colors.textMuted, style = MaterialTheme.typography.titleSmall)
