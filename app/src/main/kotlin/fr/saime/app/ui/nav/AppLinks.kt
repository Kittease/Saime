package fr.saime.app.ui.nav

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.net.toUri
import fr.saime.app.MainActivity
import fr.saime.domain.model.GoalId
import java.time.LocalDate
import java.time.format.DateTimeParseException

/**
 * Liens internes `saime://…`, pour ouvrir un écran depuis une notification ou un widget :
 * `saime://today`, `saime://goal/WATER`, `saime://recap/2026-12-21`, `saime://focus`.
 */
object AppLinks {
    private const val SCHEME = "saime"
    private const val TODAY = "today"
    private const val GOAL = "goal"
    private const val RECAP = "recap"
    private const val FOCUS = "focus"

    fun today(): Uri = "$SCHEME://$TODAY".toUri()

    fun goal(goal: GoalId): Uri = "$SCHEME://$GOAL/${goal.name}".toUri()

    fun recap(weekStart: LocalDate): Uri = "$SCHEME://$RECAP/$weekStart".toUri()

    fun focus(): Uri = "$SCHEME://$FOCUS".toUri()

    /** Intention qui ouvre [link], en réutilisant l'application si elle est déjà ouverte. */
    fun intent(context: Context, link: Uri): Intent =
        Intent(Intent.ACTION_VIEW, link, context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)

    /** Destination de [link], ou `null` s'il n'est pas un lien valide de l'application. */
    fun parse(link: Uri): Route? {
        if (link.scheme != SCHEME) return null
        val argument = link.pathSegments.singleOrNull()
        return when (link.host) {
            TODAY -> Route.Today.takeIf { link.pathSegments.isEmpty() }
            FOCUS -> Route.Focus.takeIf { link.pathSegments.isEmpty() }
            GOAL -> GoalId.entries.firstOrNull { it.name == argument }?.let(Route::Goal)
            RECAP -> argument?.toDateOrNull()?.let { Route.Recap(it) }
            else -> null
        }
    }

    private fun String.toDateOrNull(): LocalDate? = try {
        LocalDate.parse(this)
    } catch (_: DateTimeParseException) {
        null
    }
}
