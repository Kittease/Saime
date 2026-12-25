package fr.saime.app.ui.mascot

import fr.saime.domain.model.PlantStage

/** Une feuille le long de la tige. */
internal class SideLeaf(
    /** Place sur la tige, de 0 (pied) à 1 (bout). */
    val at: Float,
    /** -1 à gauche, 1 à droite. */
    val side: Int,
    val length: Float,
)

/** Un fruit en cœur : sa place dans un feuillage d'une unité de côté, la pointe à l'origine, et son inclinaison. */
internal class Fruit(val x: Float, val y: Float, val tilt: Float)

/** Le cœur que porte la plante. Il grandit avec elle : une feuille, puis une fleur, puis tout le feuillage. */
internal sealed interface PlantHeart {
    class Leaf(val size: Float) : PlantHeart

    class Flower(val size: Float) : PlantHeart

    /** Le feuillage d'un arbuste ou d'un arbre. [branches] : le tronc s'y divise, comme les nervures d'une feuille. */
    class Crown(
        val width: Float,
        val height: Float,
        val branches: Boolean = false,
        val fruits: List<Fruit> = emptyList(),
    ) : PlantHeart
}

/** Ce qui pousse au-dessus de la graine, dans le repère de 100 × 100 de la mascotte. */
internal class PlantShape(
    val stemLength: Float,
    val stemWidth: Float,
    val heart: PlantHeart,
    val sideLeaves: List<SideLeaf> = emptyList(),
    /** Part de la courbure que suit la plante : un petit plant courbé à fond cacherait le visage. */
    val flexibility: Float = 1f,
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

private val Seed =
    PlantShape(stemLength = 3f, stemWidth = 2.4f, heart = PlantHeart.Leaf(16f), flexibility = 0.72f)

private val Sprout =
    PlantShape(stemLength = 9f, stemWidth = 2.8f, heart = PlantHeart.Leaf(20f), flexibility = 0.8f)

private val Shoot = PlantShape(
    stemLength = 17f,
    stemWidth = 3f,
    heart = PlantHeart.Leaf(24f),
    sideLeaves = listOf(SideLeaf(at = 0.45f, side = -1, length = 13f)),
)

private val Seedling = PlantShape(
    stemLength = 23f,
    stemWidth = 3.4f,
    heart = PlantHeart.Flower(27f),
    sideLeaves = listOf(
        SideLeaf(at = 0.2f, side = 1, length = 16f),
        SideLeaf(at = 0.36f, side = -1, length = 17f),
        SideLeaf(at = 0.58f, side = 1, length = 12f),
    ),
)

private val Shrub = PlantShape(
    stemLength = 4f,
    stemWidth = 5f,
    heart = PlantHeart.Crown(width = 43f, height = 35f),
    sideLeaves = listOf(
        SideLeaf(at = 0.5f, side = 1, length = 14f),
        SideLeaf(at = 0.5f, side = -1, length = 14f),
    ),
)

private val YoungTree = PlantShape(
    stemLength = 13f,
    stemWidth = 6.5f,
    heart = PlantHeart.Crown(width = 46f, height = 39f, branches = true),
)

private val BloomingTree = PlantShape(
    stemLength = 10.5f,
    stemWidth = 9.5f,
    heart = PlantHeart.Crown(
        width = 58f,
        height = 40.5f,
        branches = true,
        fruits = listOf(
            Fruit(-0.27f, -0.72f, tilt = -8f),
            Fruit(0.02f, -0.57f, tilt = 3f),
            Fruit(0.3f, -0.74f, tilt = 8f),
            Fruit(-0.27f, -0.39f, tilt = 6f),
            Fruit(0.26f, -0.38f, tilt = -6f),
        ),
    ),
)
