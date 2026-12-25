package fr.saime.app.ui.components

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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.lifecycle.compose.LifecycleResumeEffect
import fr.saime.app.ui.theme.SaimeTheme

/**
 * Champ d'une ligne sans bouton d'enregistrement : le texte est gardé à la validation du clavier, quand le champ perd
 * le focus et quand l'écran se ferme ou passe en arrière-plan.
 *
 * @param saved texte enregistré, que [state] reprend hors saisie.
 */
@Composable
internal fun SavedTextField(
    saved: String,
    state: TextFieldState,
    onSave: (String) -> Unit,
    label: String,
    placeholder: String,
    clearDescription: String,
    maxLength: Int,
    modifier: Modifier = Modifier,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.Sentences,
) {
    val focus = LocalFocusManager.current
    val save by rememberUpdatedState { onSave(state.text.toString()) }
    var focused by remember { mutableStateOf(false) }

    // Après l'enregistrement, le champ montre le texte tel qu'il est gardé, sans ses espaces superflus.
    LaunchedEffect(saved) {
        if (!focused && state.text.toString() != saved) state.setTextAndPlaceCursorAtEnd(saved)
    }
    LifecycleResumeEffect(Unit) { onPauseOrDispose { save() } }

    // De lui-même, le champ ne garde que sa ligne de texte au-dessus du clavier : son bord serait coupé.
    val wholeField = remember { BringIntoViewRequester() }
    val keyboardHeight = WindowInsets.ime.getBottom(LocalDensity.current)
    LaunchedEffect(focused, keyboardHeight) {
        if (focused && keyboardHeight > 0) wholeField.bringIntoView()
    }

    OutlinedTextField(
        state = state,
        modifier = modifier
            .bringIntoViewRequester(wholeField)
            .onFocusChanged {
                if (focused && !it.isFocused) save()
                focused = it.isFocused
            },
        label = { Text(label) },
        placeholder = { Text(placeholder) },
        trailingIcon = if (state.text.isEmpty()) {
            null
        } else {
            {
                IconButton(
                    onClick = {
                        state.clearText()
                        // Sans le focus, rien d'autre n'enregistrerait l'effacement avant de quitter l'écran.
                        if (!focused) save()
                    },
                ) {
                    Icon(Icons.Rounded.Close, clearDescription)
                }
            }
        },
        inputTransformation = InputTransformation.maxLength(maxLength),
        keyboardOptions = KeyboardOptions(
            capitalization = capitalization,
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
