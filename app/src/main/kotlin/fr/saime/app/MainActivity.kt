package fr.saime.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import dagger.hilt.android.AndroidEntryPoint
import fr.saime.app.notif.NotificationResponses
import fr.saime.app.ui.goal.GoalDetailRegistry
import fr.saime.app.ui.nav.AppLinks
import fr.saime.app.ui.nav.AppViewModel
import fr.saime.app.ui.nav.SaimeApp
import fr.saime.app.ui.theme.SaimeTheme
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var goalDetails: GoalDetailRegistry

    @Inject
    lateinit var notificationResponses: NotificationResponses

    private val viewModel: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        // Le logo reste affiché pendant la lecture des réglages, plutôt qu'un écran vide.
        installSplashScreen().setKeepOnScreenCondition { viewModel.onboardingDone.value == null }
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // L'intention d'origine revient à chaque recréation et depuis les applications récentes : le lien
        // qu'elle porte a déjà été suivi.
        val fromHistory = intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        if (savedInstanceState == null && !fromHistory) followLink(intent)
        setContent {
            SaimeTheme { SaimeApp(viewModel, goalDetails) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        followLink(intent)
    }

    private fun followLink(intent: Intent) {
        intent.data?.let(AppLinks::parse)?.let(viewModel::requestLink)
        notificationResponses.noteOpening(intent)
    }
}
