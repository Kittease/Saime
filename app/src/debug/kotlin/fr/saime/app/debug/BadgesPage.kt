package fr.saime.app.debug

import androidx.compose.runtime.Composable
import fr.saime.app.ui.components.BadgeMedal
import fr.saime.app.ui.journey.badges.BadgesSection
import fr.saime.app.ui.theme.Dimens
import fr.saime.domain.engine.badge.BadgeResult
import fr.saime.domain.model.BadgeId
import fr.saime.domain.model.EarnedBadge
import java.time.LocalDate

/** Les 18 badges obtenus, puis la médaille grise d'un badge à obtenir. */
@Composable
internal fun BadgesPage() {
    val earned = BadgeId.entries.mapIndexed { index, badge ->
        EarnedBadge(badge, LocalDate.of(2026, 12, 1).plusDays(index.toLong()))
    }
    BadgesSection(BadgeResult(earned, new = emptyList(), progress = emptyMap()))
    BadgeMedal(BadgeId.PHOENIX, Dimens.mascot, earned = false)
}
