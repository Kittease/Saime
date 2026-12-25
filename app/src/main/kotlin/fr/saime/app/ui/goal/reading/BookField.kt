package fr.saime.app.ui.goal.reading

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import fr.saime.app.R
import fr.saime.app.ui.components.SavedTextField

private const val MAX_TITLE_LENGTH = 100

/** Le livre en cours. */
@Composable
internal fun BookField(
    savedBook: String,
    title: TextFieldState,
    onSave: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    SavedTextField(
        saved = savedBook,
        state = title,
        onSave = onSave,
        label = stringResource(R.string.reading_book_label),
        placeholder = stringResource(R.string.reading_book_placeholder),
        clearDescription = stringResource(R.string.reading_book_clear),
        maxLength = MAX_TITLE_LENGTH,
        modifier = modifier,
    )
}
