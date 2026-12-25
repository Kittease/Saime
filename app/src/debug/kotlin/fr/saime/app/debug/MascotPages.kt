package fr.saime.app.debug

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import fr.saime.app.ui.components.SaimeChip
import fr.saime.app.ui.components.SectionHeader
import fr.saime.app.ui.mascot.Mascot
import fr.saime.app.ui.mascot.MascotBitmapRenderer
import fr.saime.app.ui.mascot.MascotBubble
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing
import fr.saime.domain.model.MascotMood
import fr.saime.domain.model.PlantStage

private val PlantStage.title: String
    get() = when (this) {
        PlantStage.SEED -> "Graine"
        PlantStage.SPROUT -> "Germe"
        PlantStage.SHOOT -> "Pousse"
        PlantStage.SEEDLING -> "Plantule"
        PlantStage.SHRUB -> "Arbuste"
        PlantStage.YOUNG_TREE -> "Jeune arbre"
        PlantStage.BLOOMING_TREE -> "Arbre en fleurs"
    }

private val MascotMood.title: String
    get() = when (this) {
        MascotMood.ASLEEP -> "Endormie"
        MascotMood.NEUTRAL -> "Neutre"
        MascotMood.HAPPY -> "Contente"
        MascotMood.RADIANT -> "Radieuse"
        MascotMood.WILTING -> "Fanée"
    }

private val MascotMood.sample: String
    get() = when (this) {
        MascotMood.ASLEEP -> "Chut. Je pousse en dormant."
        MascotMood.NEUTRAL -> "On démarre en douceur ? Par exemple avec un verre d'eau."
        MascotMood.HAPPY -> "Joli rythme. Mes voisines de rebord de fenêtre sont jalouses."
        MascotMood.RADIANT -> "Validé !"
        MascotMood.WILTING ->
            "Je pique un peu du nez, et notre série de 1 000 jours aussi. Encore 2 objectifs et je me redresse, promis."
    }

/** Les 7 stades en lignes, les 5 humeurs en colonnes, sur un seul écran. */
@Composable
internal fun MascotGridPage() {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Row {
            MascotMood.entries.forEach { mood ->
                Text(
                    mood.title,
                    modifier = Modifier.weight(1f),
                    color = SaimeTheme.colors.textMuted,
                    style = MaterialTheme.typography.labelMedium,
                    textAlign = TextAlign.Center,
                )
            }
        }
        PlantStage.entries.forEach { stage ->
            Text(stage.title, color = SaimeTheme.colors.text, style = MaterialTheme.typography.labelMedium)
            Row {
                MascotMood.entries.forEach { mood -> Mascot(stage, mood, Modifier.weight(1f).aspectRatio(1f)) }
            }
        }
    }
}

/** Une grande mascotte avec sa bulle, dont on change le stade et l'humeur, puis ses images pour les widgets. */
@Composable
internal fun MascotPage() {
    var stage by remember { mutableStateOf(PlantStage.SHOOT) }
    var mood by remember { mutableStateOf(MascotMood.HAPPY) }
    Row(
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Mascot(stage, mood, Modifier.size(160.dp))
        MascotBubble(mood.sample, Modifier.weight(1f, fill = false))
    }
    SectionHeader("Humeur")
    Choices(MascotMood.entries, mood, { it.title }) { mood = it }
    SectionHeader("Stade")
    Choices(PlantStage.entries, stage, { it.title }) { stage = it }
    SectionHeader("Images pour widgets et notifications")
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalAlignment = Alignment.Bottom,
    ) {
        listOf(24.dp, 48.dp, 72.dp, 96.dp).forEach { MascotImage(stage, mood, it) }
    }
}

@Composable
private fun <T> Choices(values: List<T>, selected: T, title: (T) -> String, onSelect: (T) -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        values.forEach { SaimeChip(title(it), selected = it == selected, onClick = { onSelect(it) }) }
    }
}

@Composable
private fun MascotImage(stage: PlantStage, mood: MascotMood, size: Dp) {
    val sizePx = with(LocalDensity.current) { size.roundToPx() }
    val image = remember(stage, mood, sizePx) { MascotBitmapRenderer.render(stage, mood, sizePx).asImageBitmap() }
    Image(image, contentDescription = null, Modifier.size(size))
}
