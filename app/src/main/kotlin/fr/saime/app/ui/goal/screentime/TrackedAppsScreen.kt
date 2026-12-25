package fr.saime.app.ui.goal.screentime

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.saime.app.R
import fr.saime.app.ui.components.SaimeCard
import fr.saime.app.ui.components.SectionHeader
import fr.saime.app.ui.goal.common.duration
import fr.saime.app.ui.nav.AppNavigator
import fr.saime.app.ui.nav.PageScaffold
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing
import fr.saime.domain.model.TrackedApp
import kotlinx.coroutines.flow.drop

/** Choix des applications suivies et de leur limite. */
@Composable
fun TrackedAppsScreen(navigator: AppNavigator) {
    val viewModel = hiltViewModel<TrackedAppsViewModel>()
    val choices by viewModel.choices.collectAsStateWithLifecycle()
    PageScaffold(stringResource(R.string.settings_apps_title), onBack = navigator::back) { padding ->
        choices?.let {
            TrackedAppsContent(
                it,
                loadIcon = viewModel::icon,
                onTrack = viewModel::track,
                onUntrack = viewModel::untrack,
                modifier = Modifier
                    .padding(padding)
                    .consumeWindowInsets(padding)
                    .imePadding(),
            )
        }
    }
}

@Composable
internal fun TrackedAppsContent(
    choices: AppChoices,
    loadIcon: suspend (String) -> ImageBitmap?,
    onTrack: (TrackedApp) -> Unit,
    onUntrack: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val focus = LocalFocusManager.current
    val query = rememberTextFieldState()
    val list = rememberLazyListState()
    var editedPackage by rememberSaveable { mutableStateOf<String?>(null) }
    val edit = { packageName: String ->
        focus.clearFocus()
        editedPackage = packageName
    }
    // Sans cela, la liste resterait calée sur la ligne du haut et cacherait les résultats qui arrivent au-dessus.
    LaunchedEffect(query, list) {
        snapshotFlow { query.text.toString() }.drop(1).collect { list.requestScrollToItem(0) }
    }

    Column(modifier.fillMaxSize()) {
        // Hors de la liste : le champ reste sous les yeux pendant qu'on parcourt les résultats.
        SearchField(
            query,
            Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.lg)
                .padding(bottom = Spacing.sm),
        )
        LazyColumn(
            Modifier.fillMaxSize(),
            state = list,
            contentPadding = PaddingValues(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            appSections(choices, query.text.toString(), loadIcon, edit)
        }
    }

    editedPackage?.let(choices::find)?.let { app ->
        val tracked = choices.isTracked(app.packageName)
        LimitSheet(
            app = app,
            tracked = tracked,
            last = tracked && choices.tracked.size == 1,
            loadIcon = loadIcon,
            onSave = { limit ->
                editedPackage = null
                // La recherche a servi : la liste montre à nouveau toutes les applications suivies.
                query.clearText()
                // Celle qu'on vient d'ajouter rejoint les applications suivies, en haut.
                if (!tracked) list.requestScrollToItem(0)
                onTrack(app.copy(limitMinutes = limit))
            },
            onUntrack = {
                editedPackage = null
                onUntrack(app.packageName)
            },
            onDismiss = { editedPackage = null },
        )
    }
}

private fun LazyListScope.appSections(
    choices: AppChoices,
    query: String,
    loadIcon: suspend (String) -> ImageBitmap?,
    onEdit: (String) -> Unit,
) {
    val shown = choices.matching(query)
    if (choices.tracked.isEmpty() && query.isBlank()) {
        item(key = "none") { Hint(stringResource(R.string.tracked_apps_none)) }
    }
    if (shown.tracked.isNotEmpty()) {
        item(key = "tracked") { SectionHeader(stringResource(R.string.tracked_apps_tracked)) }
        items(shown.tracked, key = { it.packageName }) { app ->
            val limit = LocalResources.current.duration(app.limitMinutes)
            AppCard(
                app.packageName,
                app.label,
                details = listOfNotNull(
                    stringResource(R.string.tracked_apps_limit, limit),
                    app.packageName.takeIf { shown.isShared(app.label) },
                ),
                action = stringResource(R.string.tracked_apps_edit),
                loadIcon,
                onEdit,
            )
        }
    }
    val others = shown.others ?: return
    if (others.isNotEmpty()) {
        item(key = "others") { SectionHeader(stringResource(R.string.tracked_apps_others)) }
        items(others, key = { it.packageName }) { app ->
            AppCard(
                app.packageName,
                app.label,
                details = listOfNotNull(app.packageName.takeIf { shown.isShared(app.label) }),
                action = stringResource(R.string.tracked_apps_add),
                loadIcon,
                onEdit,
            )
        }
    } else if (shown.tracked.isEmpty()) {
        item(key = "no_match") { Hint(stringResource(R.string.tracked_apps_no_match)) }
    }
}

@Composable
private fun Hint(text: String) =
    Text(text, color = SaimeTheme.colors.textMuted, style = MaterialTheme.typography.bodyMedium)

@Composable
private fun AppCard(
    packageName: String,
    label: String,
    /** Sous le nom, une ligne chacun. */
    details: List<String>,
    /** Ce que fait l'appui, à droite du nom. */
    action: String,
    loadIcon: suspend (String) -> ImageBitmap?,
    onEdit: (String) -> Unit,
) {
    val colors = SaimeTheme.colors
    val type = MaterialTheme.typography
    SaimeCard(
        Modifier.fillMaxWidth(),
        onClick = { onEdit(packageName) },
        contentPadding = PaddingValues(Spacing.md),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppIcon(packageName, loadIcon)
            Column(Modifier.weight(1f)) {
                Text(
                    label,
                    color = colors.text,
                    style = type.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                details.forEach {
                    Text(
                        it,
                        color = colors.textMuted,
                        style = type.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Text(action, color = colors.textMuted, style = type.labelLarge)
        }
    }
}

@Composable
private fun SearchField(query: TextFieldState, modifier: Modifier) {
    val focus = LocalFocusManager.current
    OutlinedTextField(
        state = query,
        modifier = modifier,
        placeholder = { Text(stringResource(R.string.tracked_apps_search)) },
        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
        trailingIcon = if (query.text.isEmpty()) {
            null
        } else {
            {
                IconButton(onClick = query::clearText) {
                    Icon(Icons.Rounded.Close, stringResource(R.string.tracked_apps_search_clear))
                }
            }
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        onKeyboardAction = { focus.clearFocus() },
        lineLimits = TextFieldLineLimits.SingleLine,
        shape = MaterialTheme.shapes.medium,
        colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = SaimeTheme.colors.outline),
    )
}
