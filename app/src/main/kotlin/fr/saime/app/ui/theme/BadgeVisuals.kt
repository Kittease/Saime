package fr.saime.app.ui.theme

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import fr.saime.app.R
import fr.saime.domain.model.BadgeId
import fr.saime.domain.model.GoalId

/** Symbole d'un badge, différent pour chacun. */
@get:DrawableRes
val BadgeId.icon: Int
    get() = when (this) {
        BadgeId.STREAK_3 -> R.drawable.ic_badge_sprout
        BadgeId.STREAK_7 -> R.drawable.ic_flame_outer
        BadgeId.STREAK_14 -> R.drawable.ic_badge_two_flames
        BadgeId.STREAK_30 -> R.drawable.ic_badge_calendar
        BadgeId.STREAK_50 -> R.drawable.ic_badge_flower
        BadgeId.STREAK_100 -> R.drawable.ic_badge_tree
        BadgeId.STREAK_365 -> R.drawable.ic_badge_cake
        BadgeId.PERFECT_DAY -> R.drawable.ic_celebration_star
        BadgeId.GOLDEN_WEEK -> R.drawable.ic_badge_crown
        BadgeId.PHOENIX -> R.drawable.ic_badge_phoenix
        BadgeId.WELL_HYDRATED -> GoalId.WATER.visuals.icon
        BadgeId.WALKER -> GoalId.STEPS.visuals.icon
        BadgeId.READER -> GoalId.READING.visuals.icon
        BadgeId.BOOKWORM -> R.drawable.ic_badge_books
        BadgeId.EARLY_BIRD -> GoalId.BEDTIME.visuals.icon
        BadgeId.MARMOT -> GoalId.SLEEP_DURATION.visuals.icon
        BadgeId.DETOX -> GoalId.SCREEN_TIME.visuals.icon
        BadgeId.ATHLETE -> GoalId.SPORT.visuals.icon
    }

/** Couleur d'un badge obtenu : celle de son objectif s'il en a un. Comme elle, jamais pour du texte. */
val BadgeId.color: Color
    @Composable get() = when (this) {
        BadgeId.STREAK_3, BadgeId.STREAK_100 -> SaimeTheme.colors.sprout
        BadgeId.STREAK_7, BadgeId.STREAK_14, BadgeId.STREAK_30, BadgeId.PERFECT_DAY, BadgeId.GOLDEN_WEEK,
        -> SaimeTheme.colors.sun
        BadgeId.STREAK_50, BadgeId.STREAK_365, BadgeId.PHOENIX -> SaimeTheme.colors.coral
        BadgeId.WELL_HYDRATED -> GoalId.WATER.visuals.color
        BadgeId.WALKER -> GoalId.STEPS.visuals.color
        BadgeId.READER, BadgeId.BOOKWORM -> GoalId.READING.visuals.color
        BadgeId.EARLY_BIRD -> GoalId.BEDTIME.visuals.color
        BadgeId.MARMOT -> GoalId.SLEEP_DURATION.visuals.color
        BadgeId.DETOX -> GoalId.SCREEN_TIME.visuals.color
        BadgeId.ATHLETE -> GoalId.SPORT.visuals.color
    }
