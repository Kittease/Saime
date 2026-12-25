package fr.saime.app.ui.goal.reading

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.saime.app.R
import fr.saime.app.ui.components.ButtonStyle
import fr.saime.app.ui.components.SaimeButton
import fr.saime.app.ui.components.SaimeCard
import fr.saime.app.ui.goal.common.GoalDetailScaffold
import fr.saime.app.ui.goal.common.goalValue
import fr.saime.app.ui.nav.AppNavigator
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing
import fr.saime.app.ui.theme.visuals
import fr.saime.domain.engine.day.ReadingDay
import fr.saime.domain.model.GoalId
import java.time.LocalDate

/** Détail de la lecture : les chapitres du jour, le total et le livre en cours. */
@Composable
fun ReadingScreen(navigator: AppNavigator) {
    val viewModel = hiltViewModel<ReadingViewModel>()
    GoalDetailScaffold(
        GoalId.READING,
        onBack = navigator::back,
        // La page se réduit au-dessus du clavier, pour que le champ du livre reste visible.
        modifier = Modifier.imePadding(),
        load = { state ->
            val date = state.date
            val today = state.history.today.date
            val days = remember(viewModel, date, today) { viewModel.day(date, today) }
            val day by days.collectAsStateWithLifecycle(initialValue = null)
            val book by viewModel.book.collectAsStateWithLifecycle(initialValue = null)
            day?.let { read -> book?.let { read to it } }
        },
        input = { state, (day, book) -> ReadingSection(viewModel, state.date, day, book) },
    )
}

@Composable
private fun ReadingSection(viewModel: ReadingViewModel, date: LocalDate, day: ReadingDay, savedBook: String) {
    val title = rememberTextFieldState(savedBook)
    ReadingInput(
        day = day,
        savedBook = savedBook,
        title = title,
        onAdd = { viewModel.addChapter(date, title.text.toString()) },
        onRemove = { viewModel.removeLastChapter(date) },
        onSaveBook = viewModel::saveBook,
    )
}

@Composable
internal fun ReadingInput(
    day: ReadingDay,
    savedBook: String,
    title: TextFieldState,
    onAdd: () -> Unit,
    onRemove: () -> Unit,
    onSaveBook: (String) -> Unit,
) {
    val focus = LocalFocusManager.current
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        ChapterCount(day)
        SaimeButton(
            text = stringResource(R.string.reading_add),
            onClick = {
                onAdd()
                focus.clearFocus()
            },
            modifier = Modifier.fillMaxWidth(),
            icon = painterResource(GoalId.READING.visuals.icon),
        )
        SaimeButton(
            text = stringResource(R.string.reading_remove),
            onClick = onRemove,
            modifier = Modifier.fillMaxWidth(),
            style = ButtonStyle.QUIET,
            enabled = day.canRemove,
        )
        BookField(savedBook, title, onSaveBook, Modifier.fillMaxWidth())
    }
}

@Composable
private fun ChapterCount(day: ReadingDay) {
    val colors = SaimeTheme.colors
    SaimeCard(Modifier.fillMaxWidth()) {
        Text(
            LocalResources.current.goalValue(GoalId.READING, day.chapters.toDouble()),
            Modifier.align(Alignment.CenterHorizontally),
            color = colors.text,
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            pluralStringResource(R.plurals.reading_total, day.total, day.total),
            Modifier.align(Alignment.CenterHorizontally),
            color = colors.textMuted,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}
