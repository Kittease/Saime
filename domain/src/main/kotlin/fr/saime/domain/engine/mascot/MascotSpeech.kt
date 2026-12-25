package fr.saime.domain.engine.mascot

import kotlin.random.Random
import kotlinx.serialization.Serializable

/** Une réplique prête à afficher. */
data class MascotLine(
    /** Identifiant de la réplique dans le catalogue, quelles que soient les valeurs qu'elle cite. */
    val id: String,
    val text: String,
)

/** Une réplique à l'écran, et ce qu'elle décrit. */
data class ShownLine(val line: MascotLine, val situation: MascotSituation, val metCount: Int)

/**
 * Où en est la mascotte dans son catalogue, à garder d'une ouverture à l'autre. Tout nouveau champ a une valeur par
 * défaut.
 */
@Serializable
data class SpokenLines(val turns: Map<MascotSituation, LineTurn> = emptyMap())

/** Un tour du catalogue d'une situation : aucune réplique n'y revient. */
@Serializable
data class LineTurn(
    /** Change l'ordre à chaque tour. */
    val round: Int = 0,
    /** [MascotLine.id] déjà dits pendant ce tour, le dernier à la fin. */
    val said: List<String> = emptyList(),
)

/** Ce que dit la mascotte, et ce qu'il faut retenir pour la fois suivante. */
data class Speech(val shown: ShownLine, val spoken: SpokenLines)

/** Le choix des répliques (conception §5). */
object MascotSpeech {

    /**
     * Une nouvelle réplique, à demander à chaque retour sur l'accueil. Dans une situation donnée, toutes passent avant
     * qu'une ne revienne, dans un ordre mélangé, et jamais deux fois la même de suite.
     */
    fun next(state: MascotState, spoken: SpokenLines): Speech {
        val situation = state.situation
        val turn = spoken.turns[situation] ?: LineTurn()
        val sayable = MascotLines.of(situation, state.values)
        val fresh = sayable.filter { it.id !in turn.said }
        val (line, newTurn) = if (fresh.isNotEmpty()) {
            val line = fresh.firstIn(situation, turn.round)
            line to turn.copy(said = turn.said + line.id)
        } else {
            val round = turn.round + 1
            val line = sayable.filter { it.id != turn.said.last() }.ifEmpty { sayable }.firstIn(situation, round)
            line to LineTurn(round, listOf(line.id))
        }
        return Speech(
            shown = ShownLine(line, situation, state.metCount),
            spoken = spoken.copy(turns = spoken.turns + (situation to newTurn)),
        )
    }

    /**
     * La réplique à l'écran après une mise à jour de la journée : la même au mot près tant qu'aucun objectif n'est
     * gagné ou perdu, puis la même avec les nouveaux chiffres. `null` si elle n'a plus de sens : il en faut une autre.
     */
    fun update(shown: ShownLine, state: MascotState): ShownLine? = when {
        shown.situation != state.situation -> null
        shown.metCount == state.metCount -> shown
        else -> MascotLines.of(state.situation, state.values)
            .find { it.id == shown.line.id }
            ?.let { ShownLine(it, state.situation, state.metCount) }
    }

    /** L'ordre du tour porte sur tout le catalogue : il ne dépend pas des répliques proposables à cet instant. */
    private fun List<MascotLine>.firstIn(situation: MascotSituation, round: Int): MascotLine {
        val order = MascotLines.ids(situation).shuffled(Random(31 * round + situation.ordinal))
        return minBy { order.indexOf(it.id) }
    }
}
