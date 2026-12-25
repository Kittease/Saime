package fr.saime.app.ui.settings.sources

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import fr.saime.app.R
import fr.saime.app.ui.components.SaimeButton
import fr.saime.app.ui.components.SectionHeader
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing

/**
 * Relier Mi Fitness à Santé Connect, et quoi faire quand des mesures manquent : l'essentiel de `docs/mi-fitness.md`.
 *
 * @param onOpenMiFitness `null` si Mi Fitness n'est pas installé.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MiFitnessGuideSheet(onOpenMiFitness: (() -> Unit)?, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SaimeTheme.colors.surface,
        contentColor = SaimeTheme.colors.text,
    ) {
        MiFitnessGuide(onOpenMiFitness)
    }
}

@Composable
internal fun MiFitnessGuide(onOpenMiFitness: (() -> Unit)?) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(start = Spacing.xl, end = Spacing.xl, bottom = Spacing.xl),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        SectionHeader(stringResource(R.string.sources_guide_title))
        Text(stringResource(R.string.sources_guide_intro), style = MaterialTheme.typography.bodyLarge)
        Steps(
            stringResource(R.string.sources_guide_connect_title),
            stringArrayResource(R.array.sources_guide_connect_steps),
        )
        Text(
            stringResource(R.string.sources_guide_note),
            color = SaimeTheme.colors.textMuted,
            style = MaterialTheme.typography.bodyMedium,
        )
        Steps(
            stringResource(R.string.sources_guide_missing_title),
            stringArrayResource(R.array.sources_guide_missing_steps),
        )
        if (onOpenMiFitness != null) {
            SaimeButton(
                stringResource(R.string.sources_action_mi_fitness),
                onClick = onOpenMiFitness,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun Steps(title: String, steps: Array<String>) {
    Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
    steps.forEachIndexed { index, step ->
        Row(
            modifier = Modifier.semantics(mergeDescendants = true) {},
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Text("${index + 1}.", style = MaterialTheme.typography.titleSmall)
            Text(step, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
