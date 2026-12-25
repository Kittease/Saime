package fr.saime.app.ui.health

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import fr.saime.app.R
import fr.saime.app.ui.components.SaimeCard
import fr.saime.app.ui.nav.PageScaffold
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing

/**
 * Explique à quoi servent les données de santé. Health Connect l'ouvre depuis sa demande d'autorisation, et refuse
 * d'accorder quoi que ce soit à une application qui ne la déclare pas.
 */
class HealthRationaleActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SaimeTheme { HealthRationaleScreen(onBack = ::finish) }
        }
    }
}

@Composable
private fun HealthRationaleScreen(onBack: () -> Unit) {
    PageScaffold(stringResource(R.string.health_rationale_title), onBack = onBack) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.lg),
        ) {
            Text(stringResource(R.string.health_rationale_intro), style = MaterialTheme.typography.bodyLarge)
            Reason(R.string.health_rationale_steps_title, R.string.health_rationale_steps)
            Reason(R.string.health_rationale_sleep_title, R.string.health_rationale_sleep)
            Reason(R.string.health_rationale_exercise_title, R.string.health_rationale_exercise)
            Reason(R.string.health_rationale_background_title, R.string.health_rationale_background)
            Text(stringResource(R.string.health_rationale_privacy), style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun Reason(title: Int, text: Int) = SaimeCard(Modifier.fillMaxWidth()) {
    Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
    Text(stringResource(text), style = MaterialTheme.typography.bodyMedium)
}
