package fr.saime.app.ui.mascot

import fr.saime.domain.model.PlantStage

/** Un rond de feuillage ou une fleur, placé par rapport au bout de la tige (y vers le bas). */
internal class Blob(val x: Float, val y: Float, val radius: Float)

/** Une feuille le long de la tige. */
internal class SideLeaf(
    /** Place sur la tige, de 0 (pied) à 1 (bout). */
    val at: Float,
    /** -1 à gauche, 1 à droite. */
    val side: Int,
    val length: Float,
)

/** Ce qui pousse au-dessus de la graine, dans le repère de 100 × 100 de la mascotte. */
internal class PlantShape(
    val stemLength: Float,
    val stemWidth: Float,
    val heartSize: Float,
    val sideLeaves: List<SideLeaf> = emptyList(),
    val foliage: List<Blob> = emptyList(),
    val flowers: List<Blob> = emptyList(),
    /** Hauteur, au-dessus du bout de la tige, d'où part la feuille en cœur. */
    val crown: Float = 0f,
    /** Part de la courbure que suit la plante : un petit plant courbé à fond cacherait le visage. */
    val flexibility: Float = 1f,
    /** Tronc de bois : il se courbe peu, c'est surtout la feuille en cœur qui retombe. */
    val woody: Boolean = false,
)

internal val PlantStage.shape: PlantShape
    get() = when (this) {
        PlantStage.SEED -> Seed
        PlantStage.SPROUT -> Sprout
        PlantStage.SHOOT -> Shoot
        PlantStage.SEEDLING -> Seedling
        PlantStage.SHRUB -> Shrub
        PlantStage.YOUNG_TREE -> YoungTree
        PlantStage.BLOOMING_TREE -> BloomingTree
    }

private val Seed = PlantShape(stemLength = 3f, stemWidth = 2.4f, heartSize = 16f, flexibility = 0.72f)

private val Sprout = PlantShape(stemLength = 9f, stemWidth = 2.8f, heartSize = 20f, flexibility = 0.8f)

private val Shoot = PlantShape(
    stemLength = 17f,
    stemWidth = 3f,
    heartSize = 24f,
    sideLeaves = listOf(SideLeaf(at = 0.45f, side = -1, length = 13f)),
)

private val Seedling = PlantShape(
    stemLength = 26f,
    stemWidth = 3.4f,
    heartSize = 25f,
    sideLeaves = listOf(
        SideLeaf(at = 0.25f, side = 1, length = 16f),
        SideLeaf(at = 0.4f, side = -1, length = 17f),
        SideLeaf(at = 0.68f, side = 1, length = 13f),
        SideLeaf(at = 0.82f, side = -1, length = 12f),
    ),
)

private val Shrub = PlantShape(
    stemLength = 2f,
    stemWidth = 5f,
    heartSize = 24f,
    foliage = listOf(
        Blob(-16f, 4f, 8f),
        Blob(16f, 4f, 8f),
        Blob(-9f, -5f, 9.5f),
        Blob(9f, -5f, 9.5f),
        Blob(0f, -8f, 10f),
    ),
    crown = 15f,
    woody = true,
)

private val YoungTree = PlantShape(
    stemLength = 13f,
    stemWidth = 7f,
    heartSize = 20f,
    foliage = listOf(
        Blob(-11f, -5f, 8f),
        Blob(11f, -5f, 8f),
        Blob(0f, -6f, 9f),
        Blob(-6f, -13f, 8.5f),
        Blob(6f, -13f, 8.5f),
    ),
    crown = 18f,
    woody = true,
)

private val BloomingTree = PlantShape(
    stemLength = 11f,
    stemWidth = 8.5f,
    heartSize = 21f,
    foliage = listOf(
        Blob(-21f, -4f, 9f),
        Blob(21f, -4f, 9f),
        Blob(-11f, -7f, 11f),
        Blob(11f, -7f, 11f),
        Blob(-11f, -15f, 9f),
        Blob(11f, -15f, 9f),
        Blob(0f, -13f, 11f),
    ),
    flowers = listOf(
        Blob(-22f, -5f, 3.6f),
        Blob(-13f, -16f, 3.8f),
        Blob(-7f, -4f, 3.4f),
        Blob(7f, -9f, 3.6f),
        Blob(15f, -17f, 3.4f),
        Blob(21f, -3f, 3.8f),
    ),
    crown = 20f,
    woody = true,
)
