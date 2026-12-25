package fr.saime.app.ui.recap

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import fr.saime.app.R
import fr.saime.app.ui.nav.AppNavigator
import fr.saime.app.ui.nav.ProvisionalScreen
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Bilan de la semaine qui commence le lundi [weekStart]. Provisoire : contenu fourni par SAIME-34. */
@Composable
fun RecapScreen(weekStart: LocalDate, navigator: AppNavigator) {
    val date = weekStart.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG))
    ProvisionalScreen(stringResource(R.string.nav_recap_title, date), onBack = navigator::back)
}
