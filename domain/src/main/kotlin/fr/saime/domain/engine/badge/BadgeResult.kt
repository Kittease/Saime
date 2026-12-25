package fr.saime.domain.engine.badge

import fr.saime.domain.model.BadgeId
import fr.saime.domain.model.EarnedBadge
import java.util.Locale

data class BadgeResult(
    /** Tous les badges obtenus, à enregistrer dans l'état du joueur : ceux qu'il avait déjà, puis [new]. */
    val earned: List<EarnedBadge>,
    /** Ceux que l'état du joueur ne contenait pas encore, dans l'ordre de [BadgeId]. */
    val new: List<EarnedBadge>,
    /** Avancement de chaque badge non obtenu, dans l'ordre de [BadgeId]. */
    val progress: Map<BadgeId, BadgeProgress>,
)

/** Avancement vers un badge non obtenu ; [value] est toujours inférieur à [target]. */
data class BadgeProgress(val value: Int, val target: Int, val unit: String) {
    val ratio: Float get() = value.toFloat() / target

    /** « 4/7 jours », prêt à être affiché. */
    val label: String get() = "${grouped(value)}/${grouped(target)} $unit"

    private fun grouped(number: Int): String = String.format(Locale.ROOT, "%,d", number).replace(',', '\u00A0')
}
