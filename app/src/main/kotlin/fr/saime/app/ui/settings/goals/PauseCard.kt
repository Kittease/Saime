package fr.saime.app.ui.settings.goals

import android.content.res.Resources
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import fr.saime.app.R
import fr.saime.app.ui.components.ButtonStyle
import fr.saime.app.ui.components.SaimeButton
import fr.saime.app.ui.components.SaimeCard
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing
import fr.saime.domain.engine.settings.GoalsEdit
import fr.saime.domain.engine.settings.pauseOn
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** Mode pause, avec une date de fin facultative (conception §3.1). */
@Composable
internal fun PauseCard(state: GoalsSettingsState, onEdit: (GoalsEdit) -> Unit, modifier: Modifier = Modifier) {
    val pause = state.settings.pauseOn(state.today)
    var choosingEnd by rememberSaveable { mutableStateOf(false) }
    SaimeCard(modifier) {
        SwitchRow(
            title = stringResource(R.string.goals_settings_pause),
            checked = pause != null,
            onChange = { onEdit(if (it) GoalsEdit.Pause() else GoalsEdit.Resume) },
        )
        Explanation(stringResource(R.string.goals_settings_pause_explanation))
        if (pause != null) {
            EditRow(
                label = stringResource(R.string.goals_settings_pause_last_day),
                value = pause.until?.let { LocalResources.current.pauseEnd(it) }
                    ?: stringResource(R.string.goals_settings_pause_no_end),
                onEdit = { choosingEnd = true },
            )
            if (pause.until != null) {
                SaimeButton(
                    stringResource(R.string.goals_settings_pause_clear_end),
                    onClick = { onEdit(GoalsEdit.Pause(until = null)) },
                    style = ButtonStyle.QUIET,
                )
            }
        }
    }
    if (choosingEnd && pause != null) {
        PauseEndDialog(
            today = state.today,
            initial = pause.until,
            onChoose = {
                choosingEnd = false
                onEdit(GoalsEdit.Pause(until = it))
            },
            onDismiss = { choosingEnd = false },
        )
    }
}

/** « 3 janvier ». */
internal fun Resources.pauseEnd(until: LocalDate): String =
    until.format(DateTimeFormatter.ofPattern("d MMMM", configuration.locales[0]))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PauseEndDialog(today: LocalDate, initial: LocalDate?, onChoose: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    val picker = rememberDatePickerState(
        initialSelectedDateMillis = initial?.utcMillis,
        initialDisplayedMonthMillis = (initial ?: today).utcMillis,
        yearRange = today.year..today.year + 1,
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis >= today.utcMillis
        },
    )
    val colors = DatePickerDefaults.colors(containerColor = SaimeTheme.colors.surface)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            SaimeButton(
                stringResource(R.string.goals_settings_pause_choose),
                onClick = { picker.selectedDateMillis?.let { onChoose(it.utcDate) } },
                modifier = Modifier.padding(end = Spacing.sm, bottom = Spacing.sm),
                enabled = picker.selectedDateMillis != null,
            )
        },
        dismissButton = {
            SaimeButton(stringResource(R.string.goals_settings_cancel), onDismiss, style = ButtonStyle.QUIET)
        },
        colors = colors,
    ) {
        DatePicker(
            picker,
            // Sans titre, la date choisie serait rognée en haut ; elle se voit déjà dans la grille.
            title = null,
            headline = null,
            showModeToggle = false,
            colors = colors,
        )
    }
}

/** Le calendrier de Material compte en jours UTC, quel que soit le fuseau du téléphone. */
private val LocalDate.utcMillis: Long get() = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
private val Long.utcDate: LocalDate get() = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()
