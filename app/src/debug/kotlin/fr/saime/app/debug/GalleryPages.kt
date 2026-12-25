package fr.saime.app.debug

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import fr.saime.app.ui.components.ButtonStyle
import fr.saime.app.ui.components.ChipTone
import fr.saime.app.ui.components.DayGauge
import fr.saime.app.ui.components.GoalIcon
import fr.saime.app.ui.components.ProgressBar
import fr.saime.app.ui.components.ProgressRing
import fr.saime.app.ui.components.SaimeButton
import fr.saime.app.ui.components.SaimeCard
import fr.saime.app.ui.components.SaimeChip
import fr.saime.app.ui.components.SectionHeader
import fr.saime.app.ui.components.StreakBadge
import fr.saime.app.ui.components.XpBar
import fr.saime.app.ui.theme.Dimens
import fr.saime.app.ui.theme.PillShape
import fr.saime.app.ui.theme.RingSize
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing
import fr.saime.app.ui.theme.visuals
import fr.saime.domain.model.GoalId

class GalleryPage(
    val title: String,
    /** La page est un écran complet, qui défile lui-même. */
    val fullScreen: Boolean = false,
    val content: @Composable () -> Unit,
)

/** Pages de la galerie. Pour en ajouter une : une ligne ici, son contenu dans son propre fichier. */
val galleryPages = listOf(
    GalleryPage("Couleurs") { ColorsPage() },
    GalleryPage("Textes") { TextsPage() },
    GalleryPage("Objectifs") { GoalsPage() },
    GalleryPage("Boutons") { ButtonsPage() },
    GalleryPage("Cartes") { CardsPage() },
    GalleryPage("Progression") { ProgressPage() },
    GalleryPage("Puces") { ChipsPage() },
    GalleryPage("Mascotte") { MascotPage() },
    GalleryPage("Humeurs") { MascotGridPage() },
    GalleryPage("Badges") { BadgesPage() },
    GalleryPage("Détail", fullScreen = true) { GoalDetailPage() },
    GalleryPage("Célébrations", fullScreen = true) { CelebrationPage() },
)

@Composable
private fun Caption(text: String) =
    Text(text, color = SaimeTheme.colors.textMuted, style = MaterialTheme.typography.bodySmall)

@Composable
private fun ColorsPage() {
    val colors = SaimeTheme.colors
    listOf(
        "Fond" to colors.background,
        "Surface" to colors.surface,
        "Texte" to colors.text,
        "Texte secondaire" to colors.textMuted,
        "Vert pousse" to colors.sprout,
        "Vert profond" to colors.sproutDeep,
        "Corail" to colors.coral,
        "Soleil" to colors.sun,
        "Contour doux" to colors.outline,
        "Texte sur couleur vive" to colors.onAccent,
    ).forEach { (name, color) -> Swatch(name, color) }
}

@Composable
private fun Swatch(name: String, color: Color) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(Dimens.iconLarge)
                .background(color, PillShape)
                .border(Dimens.border, SaimeTheme.colors.outline, PillShape),
        )
        Text(name, color = SaimeTheme.colors.text, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun TextsPage() {
    val type = MaterialTheme.typography
    listOf(
        "displayLarge 128" to type.displayLarge,
        "displayMedium 42" to type.displayMedium,
        "displaySmall 10 000" to type.displaySmall,
        "headlineLarge" to type.headlineLarge,
        "headlineMedium" to type.headlineMedium,
        "headlineSmall" to type.headlineSmall,
        "titleLarge" to type.titleLarge,
        "titleMedium" to type.titleMedium,
        "titleSmall" to type.titleSmall,
        "bodyLarge" to type.bodyLarge,
        "bodyMedium" to type.bodyMedium,
        "bodySmall" to type.bodySmall,
        "labelLarge" to type.labelLarge,
        "labelMedium" to type.labelMedium,
        "labelSmall" to type.labelSmall,
    ).forEach { (name, style) -> Text(name, color = SaimeTheme.colors.text, style = style) }
    SaimeCard(Modifier.fillMaxWidth()) {
        Text(
            "C'est Saime. Il me manque 2 verres pour finir la journée : où en es-tu à 21 h 15 ?",
            color = SaimeTheme.colors.text,
            style = type.bodyLarge,
        )
        Caption("Dernière donnée reçue à 18 h 42, déjà 6 200 pas.")
    }
}

@Composable
private fun GoalsPage() {
    GoalId.entries.forEachIndexed { index, goal ->
        SaimeCard(Modifier.fillMaxWidth()) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GoalIcon(goal)
                Text(
                    stringResource(goal.visuals.label),
                    modifier = Modifier.weight(1f),
                    color = SaimeTheme.colors.text,
                    style = MaterialTheme.typography.titleMedium,
                )
                GoalRing(goal, progress = (index + 1) / GoalId.entries.size.toFloat())
            }
        }
    }
}

@Composable
private fun GoalRing(goal: GoalId, progress: Float) {
    ProgressRing(progress, goal.visuals.color) {
        Icon(
            painterResource(goal.visuals.icon),
            contentDescription = null,
            Modifier.size(Dimens.icon),
            tint = goal.visuals.color,
        )
    }
}

@Composable
private fun ButtonsPage() {
    var taps by remember { mutableIntStateOf(0) }
    val add = rememberVectorPainter(Icons.Rounded.Add)
    listOf(
        "Principal" to ButtonStyle.PRIMARY,
        "Secondaire" to ButtonStyle.SECONDARY,
        "Discret" to ButtonStyle.QUIET,
    ).forEach { (name, style) ->
        SectionHeader(name)
        SaimeButton("Je m'engage", { taps++ }, Modifier.fillMaxWidth(), style)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            SaimeButton("25 cL", { taps++ }, style = style, icon = add)
            SaimeButton("Désactivé", { taps++ }, style = style, enabled = false)
        }
    }
    Caption("Appuis : $taps")
}

@Composable
private fun CardsPage() {
    var taps by remember { mutableIntStateOf(0) }
    SectionHeader("Aujourd'hui") { SaimeChip("3/7", tone = ChipTone.SPROUT) }
    SaimeCard(Modifier.fillMaxWidth()) {
        Text("Carte simple", color = SaimeTheme.colors.text, style = MaterialTheme.typography.titleMedium)
        Caption("Un contour doux, sans tranche : elle ne s'appuie pas.")
    }
    SaimeCard(Modifier.fillMaxWidth(), onClick = { taps++ }) {
        Text("Carte cliquable", color = SaimeTheme.colors.text, style = MaterialTheme.typography.titleMedium)
        Caption("La tranche s'écrase à l'appui. Appuis : $taps")
    }
    SectionHeader("Titre de section assez long pour passer sur deux lignes")
}

@Composable
private fun ProgressPage() {
    val colors = SaimeTheme.colors
    var step by remember { mutableIntStateOf(3) }
    SectionHeader("Anneaux")
    Row(
        horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ProgressRing(step / 7f, GoalId.WATER.visuals.color, size = RingSize.LARGE) {
            Text("$step/7", color = colors.text, style = MaterialTheme.typography.displaySmall)
        }
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                ProgressRing(0f, colors.sprout, size = RingSize.SMALL)
                ProgressRing(0.02f, colors.sprout, size = RingSize.SMALL)
                ProgressRing(1f, colors.sprout, size = RingSize.SMALL)
            }
            GoalRing(GoalId.READING, progress = step / 7f)
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
        SaimeButton("Moins", { step = (step - 1).coerceAtLeast(0) }, style = ButtonStyle.SECONDARY)
        SaimeButton("Plus", { step = (step + 1).coerceAtMost(7) })
    }
    SectionHeader("Jauge de journée")
    DayGauge(metCount = step, threshold = 5, activeCount = 7)
    Caption("Vide, validée, parfaite, puis seuil égal au nombre d'objectifs")
    DayGauge(metCount = 0, threshold = 5, activeCount = 7)
    DayGauge(metCount = 5, threshold = 5, activeCount = 7)
    DayGauge(metCount = 7, threshold = 5, activeCount = 7)
    DayGauge(metCount = 2, threshold = 3, activeCount = 3)
    SectionHeader("XP et barres")
    XpBar(level = 4, xpInLevel = step * 100, xpForNextLevel = 800)
    XpBar(level = 25, xpInLevel = 0, xpForNextLevel = 12_500)
    ProgressBar(progress = step / 7f, color = colors.coral)
}

@Composable
private fun ChipsPage() {
    val check = rememberVectorPainter(Icons.Rounded.Check)
    val close = rememberVectorPainter(Icons.Rounded.Close)
    var today by remember { mutableStateOf(true) }
    SectionHeader("États")
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        SaimeChip("En attente")
        SaimeChip("Atteint", tone = ChipTone.SPROUT, icon = check)
        SaimeChip("Raté", tone = ChipTone.CORAL, icon = close)
        SaimeChip("+20 XP", tone = ChipTone.SUN)
        ChipTone.entries.forEach { SaimeChip(it.name, tone = it, selected = true) }
    }
    SectionHeader("Choix")
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        SaimeChip("Aujourd'hui", selected = today, onClick = { today = true })
        SaimeChip("Hier", selected = !today, onClick = { today = false })
    }
    SectionHeader("Série")
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        StreakBadge(days = 12, lit = true)
        StreakBadge(days = 12, lit = false)
        StreakBadge(days = 0, lit = false)
        StreakBadge(days = 365, lit = true)
    }
}
