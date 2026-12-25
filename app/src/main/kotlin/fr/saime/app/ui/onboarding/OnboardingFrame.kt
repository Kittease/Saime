package fr.saime.app.ui.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import fr.saime.app.R
import fr.saime.app.ui.components.ButtonStyle
import fr.saime.app.ui.components.ProgressBar
import fr.saime.app.ui.components.SaimeButton
import fr.saime.app.ui.mascot.Mascot
import fr.saime.app.ui.mascot.MascotBubble
import fr.saime.app.ui.theme.Dimens
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing
import fr.saime.domain.model.MascotMood
import fr.saime.domain.model.OnboardingStep
import fr.saime.domain.model.PlantStage

/** La progression, avec le retour à l'étape précédente s'il y en a une. */
@Composable
internal fun OnboardingFrame(step: OnboardingStep, onBack: (() -> Unit)?, content: @Composable () -> Unit) {
    val total = OnboardingStep.entries.size
    val progress = stringResource(R.string.onboarding_progress, step.number, total)
    Column(
        Modifier
            .fillMaxSize()
            // Clavier compris : le bouton reste visible au-dessus.
            .safeDrawingPadding(),
    ) {
        Row(
            Modifier
                .heightIn(min = Dimens.buttonHeight)
                .padding(end = Spacing.lg),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) {
                IconButton(onBack) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        stringResource(R.string.nav_back),
                        tint = SaimeTheme.colors.text,
                    )
                }
            } else {
                Spacer(Modifier.width(Spacing.lg))
            }
            ProgressBar(
                step.number.toFloat() / total,
                SaimeTheme.colors.sprout,
                Modifier.semantics { contentDescription = progress },
            )
        }
        content()
    }
}

/** Le bouton d'une étape, en bas de page. */
internal class StepAction(val label: String, val style: ButtonStyle = ButtonStyle.PRIMARY, val onClick: () -> Unit)

/**
 * Une étape : son titre, ce qu'en dit la mascotte, son contenu qui défile, et ses boutons toujours visibles.
 */
@Composable
internal fun StepPage(
    title: String,
    line: String,
    actions: List<StepAction>,
    mood: MascotMood = MascotMood.HAPPY,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.lg, vertical = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Text(
                title,
                Modifier.semantics { heading() },
                color = SaimeTheme.colors.text,
                style = MaterialTheme.typography.headlineMedium,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Mascot(PlantStage.SEED, mood, Modifier.size(Dimens.mascot))
                MascotBubble(line, Modifier.weight(1f, fill = false))
            }
            content()
        }
        Column(
            Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            actions.forEach { SaimeButton(it.label, it.onClick, Modifier.fillMaxWidth(), it.style) }
        }
    }
}
