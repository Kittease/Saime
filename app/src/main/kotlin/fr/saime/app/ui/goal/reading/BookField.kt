package fr.saime.app.ui.goal.reading

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.maxLength
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.lifecycle.compose.LifecycleResumeEffect
import fr.saime.app.R
import fr.saime.app.ui.theme.SaimeTheme

private const val MAX_TITLE_LENGTH = 100

/**
 * Le livre en cours. Pas de bouton d'enregistrement : le titre est gardé à la validation du clavier, quand le champ
 * perd le focus et quand l'écran se ferme ou passe en arrière-plan.
 */
@Composable
internal fun BookField(
    savedBook: String,
    title: TextFieldState,
    onSave: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val focus = LocalFocusManager.current
    val save by rememberUpdatedState { onSave(title.text.toString()) }
    var focused by remember { mutableStateOf(false) }

    // Après l'enregistrement, le champ montre le titre tel qu'il est gardé, sans ses espaces superflus.
    LaunchedEffect(savedBook) {
        if (!focused && title.text.toString() != savedBook) title.setTextAndPlaceCursorAtEnd(savedBook)
    }
    LifecycleResumeEffect(Unit) { onPauseOrDispose { save() } }

    // De lui-même, le champ ne garde que sa ligne de texte au-dessus du clavier : son bord serait coupé.
    val wholeField = remember { BringIntoViewRequester() }
    val keyboardHeight = WindowInsets.ime.getBottom(LocalDensity.current)
    LaunchedEffect(focused, keyboardHeight) {
        if (focused && keyboardHeight > 0) wholeField.bringIntoView()
    }

    OutlinedTextField(
        state = title,
        modifier = modifier
            .bringIntoViewRequester(wholeField)
            .onFocusChanged {
                if (focused && !it.isFocused) save()
                focused = it.isFocused
            },
        label = { Text(stringResource(R.string.reading_book_label)) },
        placeholder = { Text(stringResource(R.string.reading_book_placeholder)) },
        trailingIcon = if (title.text.isEmpty()) {
            null
        } else {
            {
                IconButton(
                    onClick = {
                        title.clearText()
                        // Sans le focus, rien d'autre n'enregistrerait l'effacement avant de quitter l'écran.
                        if (!focused) save()
                    },
                ) {
                    Icon(Icons.Rounded.Close, stringResource(R.string.reading_book_clear))
                }
            }
        },
        inputTransformation = InputTransformation.maxLength(MAX_TITLE_LENGTH),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            imeAction = ImeAction.Done,
        ),
        // Perdre le focus enregistre et referme le clavier.
        onKeyboardAction = { focus.clearFocus() },
        lineLimits = TextFieldLineLimits.SingleLine,
        shape = MaterialTheme.shapes.medium,
        colors = OutlinedTextFieldDefaults.colors(
            unfocusedBorderColor = SaimeTheme.colors.outline,
            focusedLabelColor = SaimeTheme.colors.text,
        ),
    )
}
