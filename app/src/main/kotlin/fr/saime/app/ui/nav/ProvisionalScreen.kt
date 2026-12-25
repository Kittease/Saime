package fr.saime.app.ui.nav

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import fr.saime.app.R
import fr.saime.app.ui.theme.SaimeTheme

/** Contenu d'attente d'un écran pas encore réalisé. À supprimer avec le dernier écran provisoire. */
@Composable
internal fun ProvisionalScreen(title: String, onBack: (() -> Unit)? = null) {
    PageScaffold(title, onBack = onBack) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.nav_provisional),
                color = SaimeTheme.colors.textMuted,
                style = MaterialTheme.typography.bodyLarge,
            )
        }
    }
}
