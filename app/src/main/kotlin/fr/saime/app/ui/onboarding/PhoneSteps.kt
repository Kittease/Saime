package fr.saime.app.ui.onboarding

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import fr.saime.app.R
import fr.saime.app.ui.components.ButtonStyle
import fr.saime.app.ui.components.ChipTone
import fr.saime.app.ui.components.SaimeButton
import fr.saime.app.ui.components.SaimeCard
import fr.saime.app.ui.components.SaimeChip
import fr.saime.app.ui.settings.goals.Explanation
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing
import fr.saime.app.ui.theme.visuals
import fr.saime.domain.engine.checkup.CheckIssue
import fr.saime.domain.engine.checkup.CheckItem
import fr.saime.domain.engine.checkup.Checkup
import fr.saime.domain.engine.checkup.unfedGoals
import fr.saime.domain.engine.day.activeGoals
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.Settings

/** Où en est un accès, tel qu'il vient d'être lu. */
private enum class AccessState(@param:StringRes val label: Int, val tone: ChipTone) {
    GRANTED(R.string.onboarding_access_granted, ChipTone.SPROUT),
    PARTIAL(R.string.onboarding_access_partial, ChipTone.SUN),
    MISSING(R.string.onboarding_access_missing, ChipTone.CORAL),

    /** Saime ne peut pas le lire : elle ne prétend pas que c'est fait. */
    UNREADABLE(R.string.onboarding_access_unreadable, ChipTone.NEUTRAL),
}

private fun Checkup.accessTo(items: Collection<CheckItem>): AccessState =
    when (items.count { this[it].issue in NO_ACCESS }) {
        0 -> AccessState.GRANTED
        items.size -> AccessState.MISSING
        else -> AccessState.PARTIAL
    }

private val NO_ACCESS = setOf(CheckIssue.ACCESS_MISSING, CheckIssue.HEALTH_CONNECT_UNAVAILABLE)

private val HEALTH_GOALS = setOf(GoalId.STEPS, GoalId.SLEEP_DURATION, GoalId.BEDTIME, GoalId.SPORT)

/** Rien ne s'affiche tant que le téléphone n'a pas été lu : un accès donné ne doit pas passer pour manquant. */
@Composable
internal fun PermissionsStep(
    settings: Settings,
    checkup: Checkup?,
    onGrant: (AccessGrant) -> Unit,
    onNext: () -> Unit,
) {
    val asked = buildList {
        add(CheckItem.NOTIFICATIONS)
        if (settings.activeGoals.any { it in HEALTH_GOALS }) addAll(CheckItem.HEALTH)
        if (GoalId.SCREEN_TIME in settings.activeGoals) add(CheckItem.USAGE_STATS)
    }
    val complete = checkup?.accessTo(asked) == AccessState.GRANTED
    StepPage(
        title = stringResource(R.string.onboarding_permissions_title),
        line = stringResource(
            if (complete) R.string.onboarding_permissions_line_done else R.string.onboarding_permissions_line,
        ),
        actions = listOf(nextAction(complete, R.string.onboarding_permissions_skip, onNext)),
    ) {
        if (checkup == null) return@StepPage
        AccessCard(
            title = R.string.sources_notifications_title,
            why = R.string.onboarding_notifications_why,
            state = checkup.accessTo(listOf(CheckItem.NOTIFICATIONS)),
            action = R.string.sources_action_allow,
            onAction = { onGrant(AccessGrant.NOTIFICATIONS) },
        )
        if (CheckItem.STEPS in asked) {
            AccessCard(
                title = R.string.sources_section_health,
                why = R.string.onboarding_health_why,
                state = checkup.accessTo(CheckItem.HEALTH),
                action = R.string.sources_action_allow,
                onAction = { onGrant(AccessGrant.HEALTH) },
                unfed = checkup.unfedGoals(CheckItem.HEALTH, settings),
            )
        }
        if (CheckItem.USAGE_STATS in asked) {
            AccessCard(
                title = R.string.sources_usage_title,
                why = R.string.onboarding_usage_why,
                state = checkup.accessTo(listOf(CheckItem.USAGE_STATS)),
                action = R.string.sources_action_settings,
                onAction = { onGrant(AccessGrant.USAGE) },
                unfed = checkup.unfedGoals(listOf(CheckItem.USAGE_STATS), settings),
            )
        }
        // Accordées d'office par Android : il n'y a rien à demander.
        AccessCard(
            title = R.string.sources_alarms_title,
            why = R.string.onboarding_alarms_why,
            state = checkup.accessTo(listOf(CheckItem.EXACT_ALARMS)),
        )
    }
}

@Composable
internal fun BackgroundStep(checkup: Checkup?, onGrant: (AccessGrant) -> Unit, onNext: () -> Unit) = StepPage(
    title = stringResource(R.string.onboarding_background_title),
    line = stringResource(R.string.onboarding_background_line),
    actions = listOf(StepAction(stringResource(R.string.onboarding_continue), onClick = onNext)),
) {
    if (checkup == null) return@StepPage
    // La batterie d'abord : sans ce réglage, HyperOS gèle Saime à l'ouverture d'une autre application.
    AccessCard(
        title = R.string.sources_battery_title,
        why = R.string.onboarding_battery_why,
        state = checkup.accessTo(listOf(CheckItem.BATTERY)),
        action = R.string.sources_action_settings,
        onAction = { onGrant(AccessGrant.BATTERY) },
    )
    AccessCard(
        title = R.string.sources_autostart_title,
        why = R.string.onboarding_autostart_why,
        state = AccessState.UNREADABLE,
        action = R.string.sources_action_settings,
        onAction = { onGrant(AccessGrant.AUTOSTART) },
    )
}

@Composable
internal fun WatchStep(checkup: Checkup?, onGrant: (AccessGrant) -> Unit, onNext: () -> Unit) {
    val issue = checkup?.get(CheckItem.MI_FITNESS)?.issue
    val linked = checkup != null && issue == null
    StepPage(
        title = stringResource(R.string.sources_section_watch),
        line = stringResource(R.string.onboarding_watch_line),
        actions = listOf(nextAction(linked, R.string.onboarding_later, onNext)),
    ) {
        if (checkup == null) return@StepPage
        SaimeCard(Modifier.fillMaxWidth()) {
            CardTitle(
                stringResource(R.string.sources_mi_fitness_title),
                if (linked) R.string.onboarding_watch_linked else R.string.onboarding_watch_not_linked,
                if (linked) ChipTone.SPROUT else ChipTone.CORAL,
            )
            Body(
                stringResource(
                    when {
                        linked -> R.string.onboarding_watch_linked_text
                        issue == CheckIssue.NOT_INSTALLED -> R.string.sources_mi_fitness_not_installed
                        else -> R.string.onboarding_watch_not_linked_text
                    },
                ),
            )
            if (!linked) NumberedSteps(stringArrayResource(R.array.sources_guide_connect_steps))
            if (issue != CheckIssue.NOT_INSTALLED) {
                SaimeButton(
                    stringResource(R.string.sources_action_mi_fitness),
                    onClick = { onGrant(AccessGrant.MI_FITNESS) },
                    modifier = Modifier.fillMaxWidth(),
                    style = if (linked) ButtonStyle.SECONDARY else ButtonStyle.PRIMARY,
                )
            }
            SaimeButton(
                stringResource(R.string.sources_action_guide),
                onClick = { onGrant(AccessGrant.MI_FITNESS_GUIDE) },
                modifier = Modifier.fillMaxWidth(),
                style = ButtonStyle.QUIET,
            )
        }
    }
}

@Composable
internal fun WidgetStep(placed: Boolean, onRequest: () -> Unit, onNext: () -> Unit) {
    var requested by rememberSaveable { mutableStateOf(false) }
    StepPage(
        title = stringResource(R.string.onboarding_widget_title),
        line = stringResource(if (placed) R.string.onboarding_widget_line_done else R.string.onboarding_widget_line),
        actions = listOf(nextAction(placed, R.string.onboarding_later, onNext)),
    ) {
        SaimeCard(Modifier.fillMaxWidth()) {
            CardTitle(
                stringResource(R.string.onboarding_widget_card),
                if (placed) R.string.onboarding_widget_placed else R.string.onboarding_widget_missing,
                if (placed) ChipTone.SPROUT else ChipTone.NEUTRAL,
            )
            Body(stringResource(R.string.onboarding_widget_why))
            if (!placed) {
                SaimeButton(
                    stringResource(R.string.onboarding_widget_add),
                    onClick = {
                        requested = true
                        onRequest()
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        if (!placed) {
            // Toujours affiché : HyperOS peut ignorer la demande sans le dire à l'application.
            SaimeCard(Modifier.fillMaxWidth()) {
                Text(
                    stringResource(
                        if (requested) R.string.onboarding_widget_nothing else R.string.onboarding_widget_by_hand,
                    ),
                    color = SaimeTheme.colors.text,
                    style = MaterialTheme.typography.titleMedium,
                )
                NumberedSteps(stringArrayResource(R.array.onboarding_widget_steps))
            }
        }
    }
}

/** « Continuer » une fois tout fait ; avant, un bouton en retrait qui dit que l'on passe. */
@Composable
private fun nextAction(done: Boolean, @StringRes skip: Int, onNext: () -> Unit): StepAction =
    if (done) {
        StepAction(stringResource(R.string.onboarding_continue), onClick = onNext)
    } else {
        StepAction(stringResource(skip), ButtonStyle.SECONDARY, onNext)
    }

/** @param unfed objectifs qui resteront vides sans cet accès. */
@Composable
private fun AccessCard(
    @StringRes title: Int,
    @StringRes why: Int,
    state: AccessState,
    @StringRes action: Int? = null,
    onAction: () -> Unit = {},
    unfed: List<GoalId> = emptyList(),
) = SaimeCard(Modifier.fillMaxWidth()) {
    CardTitle(stringResource(title), state.label, state.tone)
    Body(stringResource(why))
    if (unfed.isNotEmpty()) {
        val resources = LocalResources.current
        val names = unfed.joinToString { resources.getString(it.visuals.label) }
        Explanation(stringResource(R.string.onboarding_unfed, names))
    }
    if (action != null && state != AccessState.GRANTED) {
        SaimeButton(
            stringResource(action),
            onClick = onAction,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun CardTitle(title: String, @StringRes state: Int, tone: ChipTone) = Row(
    Modifier
        .fillMaxWidth()
        .semantics(mergeDescendants = true) {},
    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    verticalAlignment = Alignment.CenterVertically,
) {
    Text(
        title,
        Modifier.weight(1f),
        color = SaimeTheme.colors.text,
        style = MaterialTheme.typography.titleMedium,
    )
    SaimeChip(stringResource(state), tone = tone)
}

@Composable
private fun Body(text: String) =
    Text(text, color = SaimeTheme.colors.text, style = MaterialTheme.typography.bodyMedium)

@Composable
private fun NumberedSteps(steps: Array<String>) = steps.forEachIndexed { index, step ->
    Row(
        Modifier.semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Text("${index + 1}.", color = SaimeTheme.colors.text, style = MaterialTheme.typography.titleSmall)
        Body(step)
    }
}
