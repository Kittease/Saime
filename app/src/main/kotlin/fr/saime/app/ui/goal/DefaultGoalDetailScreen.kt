package fr.saime.app.ui.goal

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import fr.saime.app.ui.nav.AppNavigator
import fr.saime.app.ui.nav.ProvisionalScreen
import fr.saime.app.ui.theme.visuals
import fr.saime.domain.model.GoalId

/** Détail provisoire des objectifs qui n'ont pas encore leur écran (SAIME-26 à SAIME-31). */
internal object DefaultGoalDetailScreen : GoalDetailScreen {
    @Composable
    override fun Content(goal: GoalId, navigator: AppNavigator) {
        ProvisionalScreen(stringResource(goal.visuals.label), onBack = navigator::back)
    }
}
