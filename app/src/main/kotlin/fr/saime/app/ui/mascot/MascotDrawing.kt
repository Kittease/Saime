package fr.saime.app.ui.mascot

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.util.lerp
import fr.saime.domain.model.PlantStage
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/** Côté du repère dans lequel la mascotte est dessinée, quelle que soit sa taille à l'écran. */
private const val FRAME = 100f
private const val GROUND = 93f
private const val SEED_WIDTH = 42f
private const val SEED_HEIGHT = 36f
private const val OUTLINE = 1.7f

/** Dessine la mascotte dans le plus grand carré possible, posée en bas et centrée. */
internal fun DrawScope.drawMascot(stage: PlantStage, pose: MascotPose, idle: MascotIdle = MascotIdle.Rest) {
    val unit = size.minDimension / FRAME
    withTransform({
        translate((size.width - FRAME * unit) / 2, size.height - FRAME * unit)
        scale(unit, unit, Offset.Zero)
        translate(FRAME / 2, GROUND)
    }) {
        // À partir d'ici : une unité vaut un centième du côté, l'origine est au pied de la graine.
        val stretch = pose.stretch + 0.022f * pose.energy * idle.breath
        val foliage = FoliageColors(pose.vitality)
        drawArms(pose, idle, stretch, foliage)
        val plant = Plant(stage.shape, pose, idle, top = -SEED_HEIGHT * stretch + 1.5f)
        drawPlant(plant, pose, foliage)
        scale(scaleX = 1 / stretch, scaleY = stretch, pivot = Offset.Zero) {
            drawOutlined(SeedPath, MascotPalette.seed, MascotPalette.seedOutline)
            drawOval(MascotPalette.seedLight, Offset(-13f, -29f), Size(9f, 6f), alpha = 0.8f)
            drawFace(pose, idle)
        }
        // Devant la graine : fané, le cœur lui retombe sur le front et doit rester entier.
        drawHeart(plant, pose, foliage)
        drawOutlined(SoilPath, MascotPalette.soil, MascotPalette.soilOutline)
        drawShed(plant.shape.heart, pose, idle, foliage)
        drawSparkles(pose.sparkle, idle)
        drawSleep(pose.sleep, idle)
    }
}

private class FoliageColors(vitality: Float) {
    val heart = lerp(MascotPalette.wiltedHeart, MascotPalette.heart, vitality)
    val heartLight = lerp(MascotPalette.wiltedHeartLight, MascotPalette.heartLight, vitality)
    val leaf = lerp(MascotPalette.wiltedLeaf, MascotPalette.leaf, vitality)
    val leafLight = lerp(MascotPalette.wiltedLeafLight, MascotPalette.leafLight, vitality)
    val leafShade = lerp(MascotPalette.wiltedLeafShade, MascotPalette.leafShade, vitality)
    val outline = lerp(MascotPalette.wiltedOutline, MascotPalette.leafOutline, vitality)

    val flower = lerp(MascotPalette.wiltedFlower, MascotPalette.flower, vitality)
    val flowerLight = lerp(MascotPalette.wiltedFlowerLight, MascotPalette.flowerLight, vitality)
    val flowerShade = lerp(MascotPalette.wiltedFlowerShade, MascotPalette.flowerShade, vitality)
    val flowerOutline = lerp(MascotPalette.wiltedFlowerOutline, MascotPalette.flowerOutline, vitality)
    val pollen = lerp(MascotPalette.wiltedPollen, MascotPalette.sun, vitality)
    val pollenOutline = lerp(MascotPalette.wiltedPollenOutline, MascotPalette.sunOutline, vitality)

    val fruit = lerp(MascotPalette.wiltedFruit, MascotPalette.fruit, vitality)
    val fruitLight = lerp(MascotPalette.wiltedFruitLight, MascotPalette.fruitLight, vitality)
    val fruitOutline = lerp(MascotPalette.wiltedFruitOutline, MascotPalette.fruitOutline, vitality)
}

// La plante

/** La plante d'un stade, courbée selon l'humeur et l'instant. */
private class Plant(val shape: PlantShape, pose: MascotPose, idle: MascotIdle, top: Float) {
    /** Tronc de bois : il se courbe peu, et le feuillage le suit d'un bloc. */
    val woody = shape.heart is PlantHeart.Crown
    private val bend = pose.bend * shape.flexibility + 4f * pose.energy * idle.sway
    val stem = Stem(Offset(0f, top), shape.stemLength, bend * if (woody) 0.24f else 0.75f)
    val tip = stem.at(1f)

    /** Inclinaison du cœur par rapport au bout de la tige : une feuille ou une fleur retombe plus que sa tige. */
    val heartTilt = if (woody) 0f else bend - tip.angle
}

private fun DrawScope.drawPlant(plant: Plant, pose: MascotPose, colors: FoliageColors) {
    val shape = plant.shape
    val stem = plant.stem
    if (plant.woody) {
        drawPath(stem.path, MascotPalette.seedOutline, style = roundStroke(shape.stemWidth + OUTLINE * 2))
        drawPath(stem.path, MascotPalette.seed, style = roundStroke(shape.stemWidth))
    } else {
        drawPath(stem.path, colors.outline, style = roundStroke(shape.stemWidth + OUTLINE))
        drawPath(stem.path, colors.leaf, style = roundStroke(shape.stemWidth - OUTLINE / 2))
    }
    shape.sideLeaves.forEach { leaf ->
        val joint = stem.at(leaf.at)
        val lift = 32f - pose.droop
        val angle = if (leaf.side > 0) -lift else 180f + lift
        // Une feuille qui pend le fait vers le sol : elle ne suit qu'en partie la courbure de la tige.
        drawLeaf(joint.position, angle + joint.angle * 0.4f, leaf.length, colors)
    }
}

/** Le cœur de la plante, tenu par sa pointe : une feuille, une fleur ou tout le feuillage. */
private fun DrawScope.drawHeart(plant: Plant, pose: MascotPose, colors: FoliageColors) {
    withTransform({
        translate(plant.tip.position.x, plant.tip.position.y)
        rotate(plant.tip.angle, Offset.Zero)
        rotate(plant.heartTilt, Offset.Zero)
    }) {
        when (val heart = plant.shape.heart) {
            is PlantHeart.Leaf -> drawHeartLeaf(heart.size, pose, colors)
            is PlantHeart.Flower -> drawHeartFlower(heart.size, pose, colors)
            is PlantHeart.Crown -> drawCrown(heart, plant.shape.stemWidth, pose, colors)
        }
    }
}

private fun DrawScope.drawHeartLeaf(size: Float, pose: MascotPose, colors: FoliageColors) {
    scale(size * pose.heartWidth, size, Offset.Zero) {
        drawPath(HeartPath, colors.outline, style = roundStroke(OUTLINE * 2 / size))
        drawPath(HeartPath, colors.heart)
        drawOval(colors.heartLight, Offset(-0.42f, -0.88f), Size(0.22f, 0.2f))
        drawPath(HeartVeins, colors.outline, alpha = 0.55f, style = roundStroke(0.055f))
    }
}

/** Une fleur dont les cinq pétales dessinent un cœur. Elle se referme pour dormir. */
private fun DrawScope.drawHeartFlower(size: Float, pose: MascotPose, colors: FoliageColors) {
    val opening = if (pose.heartWidth < 1f) 2 * pose.heartWidth - 1f else pose.heartWidth
    val outline = roundStroke(OUTLINE * 2 / size)
    fun DrawScope.drawPetal(petal: Path, fill: Color) {
        drawPath(petal, colors.flowerOutline, style = outline)
        drawPath(petal, fill)
    }
    scale(size * opening, size, Offset.Zero) {
        drawPath(SepalPath, colors.outline, style = outline)
        drawPath(SepalPath, colors.leaf)
        SidePetals.forEach { drawPetal(it, colors.flowerShade) }
        drawPetal(LowerPetal, colors.flower)
        UpperPetals.forEach { drawPetal(it, colors.flower) }
        drawOval(colors.flowerLight, Offset(-0.45f, -0.91f), Size(0.22f, 0.17f))
        drawCircle(colors.pollenOutline, 0.17f, FlowerCenter)
        drawCircle(colors.pollen, 0.115f, FlowerCenter)
    }
}

/** Le feuillage en cœur, taillé net et éclairé en haut à gauche comme la graine. */
private fun DrawScope.drawCrown(crown: PlantHeart.Crown, trunk: Float, pose: MascotPose, colors: FoliageColors) {
    val width = crown.width * pose.heartWidth
    val sag = ((pose.droop - 8f) / 60f).coerceIn(0f, 1f)
    val edge = crownPath(width, crown.height, sag)

    /** Place d'un détail : il suit l'affaissement du bord, plus marqué à droite. */
    fun at(x: Float, y: Float) =
        Offset(x * (1 + 0.15f * sag) * width, y * (1 - sag * (0.2f + 0.25f * x)) * crown.height)

    drawPath(edge, colors.outline, style = roundStroke(OUTLINE * 2))
    drawPath(edge, colors.leafShade)
    clipPath(edge) {
        translate(-2.6f, -2.8f) { drawPath(edge, colors.leaf) }
        // Sans quoi l'ombre marquerait aussi l'encoche du cœur.
        drawCircle(colors.leaf, crown.width * 0.17f, at(-0.04f, -0.84f))
    }
    if (crown.fruits.isEmpty()) {
        CrownLights.forEach { light ->
            val center = at(light.x, light.y)
            val radii = Size(light.radius, light.radius * 0.72f) * crown.width
            rotate(-18f, center) {
                drawOval(colors.leafLight, center - Offset(radii.width, radii.height), radii * 2f)
            }
        }
        // Les branches prennent la place des touffes du bas.
        Tufts.take(if (crown.branches) 3 else Tufts.size).forEach { (x, y) ->
            val center = at(x, y)
            translate(center.x, center.y) { drawPath(TuftPath, colors.outline, 0.5f, roundStroke(1.1f)) }
        }
    } else {
        // Les fruits cacheraient des reflets ronds : la lumière suit le bord.
        drawCurve(at(-0.44f, -0.62f), at(-0.44f, -0.9f), at(-0.28f, -0.94f), colors.leafLight, 2f)
        drawCurve(at(0.12f, -0.88f), at(0.17f, -0.95f), at(0.27f, -0.95f), colors.leafLight, 2f)
    }
    if (crown.branches) {
        drawBranches(trunk / 2, fork = at(0f, -0.16f), ends = listOf(at(0f, -0.46f), at(-0.17f, -0.34f), at(0.17f, -0.34f)))
    }
    // Fanés, les fruits se ratatinent ; radieuse, elle les a plus gros.
    val fruitSize = 9.5f + pose.vitality + 1.2f * pose.sparkle
    crown.fruits.forEach { drawFruit(at(it.x, it.y), it.tilt, fruitSize, colors) }
}

/** Le tronc, de demi-largeur [half], s'effile jusqu'à [fork] puis se divise. */
private fun DrawScope.drawBranches(half: Float, fork: Offset, ends: List<Offset>) {
    val sides = Path().apply {
        moveTo(-half, 0f)
        quadraticTo(-half * 0.35f, -1f, fork.x - 1f, fork.y)
        lineTo(fork.x + 1f, fork.y)
        quadraticTo(half * 0.35f, -1f, half, 0f)
    }
    drawPath(sides, MascotPalette.seedOutline, style = roundStroke(OUTLINE * 2))
    ends.forEach { drawLine(MascotPalette.seedOutline, fork, it, 2f + OUTLINE * 2, StrokeCap.Round) }
    // Le remplissage descend dans le tronc pour qu'aucun trait ne les sépare.
    sides.lineTo(half, 2.4f)
    sides.lineTo(-half, 2.4f)
    sides.close()
    drawPath(sides, MascotPalette.seed)
    ends.forEach { drawLine(MascotPalette.seed, fork, it, 2f, StrokeCap.Round) }
}

private fun DrawScope.drawCurve(from: Offset, control: Offset, to: Offset, color: Color, width: Float) {
    val curve = Path().apply {
        moveTo(from.x, from.y)
        quadraticTo(control.x, control.y, to.x, to.y)
    }
    drawPath(curve, color, style = roundStroke(width))
}

/** Un fruit en cœur autour de [center], la pointe en bas. */
private fun DrawScope.drawFruit(
    center: Offset,
    tilt: Float,
    size: Float,
    colors: FoliageColors,
    alpha: Float = 1f,
) {
    withTransform({
        translate(center.x, center.y)
        rotate(tilt, Offset.Zero)
        translate(0f, size * 0.55f)
        scale(size, size, Offset.Zero)
    }) {
        drawPath(FruitStalk, colors.outline, alpha, roundStroke(0.13f))
        drawPath(HeartPath, colors.fruitOutline, alpha, roundStroke(2.4f / size))
        drawPath(HeartPath, colors.fruit, alpha)
        drawOval(colors.fruitLight, Offset(-0.42f, -0.88f), Size(0.24f, 0.22f), alpha)
    }
}

/** Une feuille simple, de [origin] vers [angle] (0 à droite, sens horaire). */
private fun DrawScope.drawLeaf(
    origin: Offset,
    angle: Float,
    length: Float,
    colors: FoliageColors,
    alpha: Float = 1f,
) {
    withTransform({
        translate(origin.x, origin.y)
        rotate(angle, Offset.Zero)
        scale(length, length, Offset.Zero)
    }) {
        drawPath(LeafPath, colors.outline, alpha, roundStroke(OUTLINE * 1.6f / length))
        drawPath(LeafPath, colors.leaf, alpha)
        drawLine(colors.outline, Offset(0.1f, 0f), Offset(0.68f, 0f), 0.06f, StrokeCap.Round, alpha = 0.55f * alpha)
    }
}

private fun DrawScope.drawArms(pose: MascotPose, idle: MascotIdle, stretch: Float, colors: FoliageColors) {
    val shoulderX = SEED_WIDTH / 2 / stretch - 2f
    val shoulderY = -SEED_HEIGHT * 0.42f * stretch
    val lift = pose.arms + 7f * pose.energy * idle.breath
    drawLeaf(Offset(shoulderX, shoulderY), -lift, 15f, colors)
    drawLeaf(Offset(-shoulderX, shoulderY), 180f + lift, 15f, colors)
}

// Le visage

private const val EYE_X = 8.5f
private const val EYE_Y = -18f
private const val EYE_RADIUS = 3.3f
private const val FACE_STROKE = 1.7f

/** Ouverture sous laquelle l'œil n'est plus un rond mais un trait courbe. */
private const val EYE_CLOSED = 0.3f

private fun DrawScope.drawFace(pose: MascotPose, idle: MascotIdle) {
    for (side in intArrayOf(-1, 1)) {
        drawOval(
            MascotPalette.blush,
            topLeft = Offset(side * 14f - 3.4f, -14.6f),
            size = Size(6.8f, 4.4f),
            alpha = 0.7f * pose.blush,
        )
        drawEye(side, pose, open = pose.eyeOpen * idle.blink)
        if (pose.worry > 0f) {
            drawLine(
                MascotPalette.ink,
                start = Offset(side * (EYE_X + 3.6f), EYE_Y - 4.6f),
                end = Offset(side * (EYE_X - 2.2f), EYE_Y - 4.6f - 2.8f * pose.worry),
                strokeWidth = FACE_STROKE,
                cap = StrokeCap.Round,
                alpha = pose.worry,
            )
        }
    }
    drawMouth(pose)
    drawTear(pose.tear, idle)
}

private fun DrawScope.drawEye(side: Int, pose: MascotPose, open: Float) {
    val center = Offset(side * EYE_X, EYE_Y)
    if (open > EYE_CLOSED) {
        val radii = Size(EYE_RADIUS, EYE_RADIUS * 1.15f * open)
        drawOval(MascotPalette.ink, center - Offset(radii.width, radii.height), radii * 2f)
        drawCircle(MascotPalette.shine, 1.15f * open, center + Offset(-1f, -1.3f * open))
    } else {
        val arc = pose.eyeArc * (1 - open / EYE_CLOSED) * 5f
        val lid = Path().apply {
            moveTo(center.x - EYE_RADIUS, center.y + arc / 4)
            quadraticTo(center.x, center.y - arc * 3 / 4, center.x + EYE_RADIUS, center.y + arc / 4)
        }
        drawPath(lid, MascotPalette.ink, style = roundStroke(FACE_STROKE + 0.3f))
    }
}

private fun DrawScope.drawMouth(pose: MascotPose) {
    val half = 3.6f + 2f * pose.mouthOpen
    val corner = -11.2f - pose.smile
    val upper = corner + 4f * pose.smile * (1 - 0.7f * pose.mouthOpen)
    val lower = upper + 11f * pose.mouthOpen
    val mouth = Path().apply {
        moveTo(-half, corner)
        quadraticTo(0f, upper, half, corner)
        quadraticTo(0f, lower, -half, corner)
        close()
    }
    drawPath(mouth, MascotPalette.ink, style = Fill)
    if (pose.mouthOpen > 0.2f) {
        clipPath(mouth) {
            drawOval(
                MascotPalette.blush,
                topLeft = Offset(-3.2f, corner + 4.6f * pose.mouthOpen - 1.2f),
                size = Size(6.4f, 5f),
            )
        }
    }
    drawPath(mouth, MascotPalette.ink, style = roundStroke(FACE_STROKE))
}

private fun DrawScope.drawTear(part: Float, idle: MascotIdle) {
    if (part <= 0f) return
    val fall = idle.fall
    withTransform({ translate(EYE_X + 4.6f, EYE_Y + 3f + 6f * fall) }) {
        val alpha = part * (1 - fall * fall * fall)
        drawPath(TearPath, MascotPalette.tearOutline, alpha, roundStroke(1.4f))
        drawPath(TearPath, MascotPalette.tear, alpha)
    }
}

// Autour d'elle

/** Ce qu'elle perd en fanant, un pétale, une feuille ou un fruit : un au sol, un autre qui tombe. */
private fun DrawScope.drawShed(heart: PlantHeart, pose: MascotPose, idle: MascotIdle, colors: FoliageColors) {
    val part = 1 - pose.vitality
    if (part <= 0f || heart is PlantHeart.Leaf) return

    fun drawOne(position: Offset, angle: Float, alpha: Float) {
        when {
            heart is PlantHeart.Flower -> withTransform({
                translate(position.x, position.y)
                rotate(angle, Offset.Zero)
                scale(9f, 9f, Offset.Zero)
            }) {
                drawPath(PetalPath, colors.flowerOutline, alpha, roundStroke(OUTLINE * 2 / 9f))
                drawPath(PetalPath, colors.flower, alpha)
            }
            heart is PlantHeart.Crown && heart.fruits.isNotEmpty() -> drawFruit(position, angle, 8.5f, colors, alpha)
            else -> drawLeaf(position, angle, 9f, colors, alpha)
        }
    }
    drawOne(Offset(-21f, -1f), -20f, part)
    val fall = idle.shedding
    val swing = sin(4 * PI.toFloat() * (fall - 0.45f))
    // Apparaît et s'efface en chemin : la boucle se referme sans saut.
    val alpha = part * (sin(PI.toFloat() * fall) * 2f).coerceIn(0f, 1f)
    drawOne(Offset(-34f + 2.5f * swing, -47f + 40f * fall), 60f + 22f * swing, alpha)
}

private class Spot(val x: Float, val y: Float, val radius: Float)

private val Sparkles = listOf(Spot(-39f, -52f, 5.5f), Spot(38f, -60f, 6.5f), Spot(-36f, -14f, 4f), Spot(39f, -22f, 5f))

private fun DrawScope.drawSparkles(part: Float, idle: MascotIdle) {
    if (part <= 0f) return
    Sparkles.forEachIndexed { index, star ->
        val radius = star.radius * part * (0.85f + 0.15f * idle.twinkle(index))
        withTransform({
            translate(star.x, star.y)
            scale(radius, radius, Offset.Zero)
        }) {
            drawPath(StarPath, MascotPalette.sunOutline, part, roundStroke(1.6f / radius))
            drawPath(StarPath, MascotPalette.sun, part)
        }
    }
}

private fun DrawScope.drawSleep(part: Float, idle: MascotIdle) {
    if (part <= 0f) return
    repeat(3) { index ->
        val drift = idle.drift(index)
        val side = 4f + 5f * drift
        withTransform({
            translate(-36f - 7f * drift, -30f - 30f * drift)
            scale(side, side, Offset.Zero)
        }) {
            // Chaque « z » apparaît près de la tête, grossit en montant et s'efface.
            val alpha = part * sqrt(sin(PI.toFloat() * drift).coerceIn(0f, 1f))
            drawPath(SleepPath, MascotPalette.sleep, alpha, roundStroke(1.9f / side))
        }
    }
}

// Formes

/** Une tige partant de [base] vers le haut et courbée de [bend] degrés, en arc de cercle. */
private class Stem(private val base: Offset, private val length: Float, private val bend: Float) {

    class Joint(val position: Offset, val angle: Float)

    fun at(part: Float): Joint {
        val angle = bend * part
        val radians = angle.toRadians()
        val reach = length * part
        val offset = if (abs(radians) < 1e-3f) {
            Offset(0f, -reach)
        } else {
            Offset(reach * (1 - cos(radians)) / radians, -reach * sin(radians) / radians)
        }
        return Joint(base + offset, angle)
    }

    val path: Path = Path().apply {
        val radians = bend.toRadians()
        val tip = at(1f).position
        val control = if (abs(radians) < 1e-3f) length / 2 else length / radians * tan(radians / 2)
        moveTo(base.x, base.y)
        quadraticTo(base.x, base.y - control, tip.x, tip.y)
    }
}

private fun Float.toRadians() = this * PI.toFloat() / 180f

private fun roundStroke(width: Float) = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round)

private fun DrawScope.drawOutlined(path: Path, fill: Color, outline: Color) {
    drawPath(path, outline, style = roundStroke(OUTLINE * 2))
    drawPath(path, fill)
}

/** Cœur d'une unité de haut, la pointe à l'origine. */
private val HeartPath = Path().apply {
    moveTo(0f, 0f)
    cubicTo(-0.15f, -0.18f, -0.56f, -0.42f, -0.56f, -0.7f)
    cubicTo(-0.56f, -0.9f, -0.42f, -1f, -0.28f, -1f)
    cubicTo(-0.14f, -1f, -0.04f, -0.92f, 0f, -0.8f)
    cubicTo(0.04f, -0.92f, 0.14f, -1f, 0.28f, -1f)
    cubicTo(0.42f, -1f, 0.56f, -0.9f, 0.56f, -0.7f)
    cubicTo(0.56f, -0.42f, 0.15f, -0.18f, 0f, 0f)
    close()
}

private val HeartVeins = Path().apply {
    moveTo(0f, -0.06f)
    lineTo(0f, -0.6f)
    moveTo(0f, -0.26f)
    lineTo(0.2f, -0.46f)
    moveTo(0f, -0.26f)
    lineTo(-0.2f, -0.46f)
}

/** Bord du feuillage en cœur, plus dodu que la feuille : un départ, puis six courbes de trois points. Dressé… */
private val CrownUpright = floatArrayOf(
    0f, 0f,
    -0.1f, -0.1f, -0.5f, -0.32f, -0.5f, -0.66f,
    -0.5f, -0.87f, -0.39f, -1f, -0.26f, -1f,
    -0.13f, -1f, -0.04f, -0.93f, 0f, -0.8f,
    0.04f, -0.93f, 0.13f, -1f, 0.26f, -1f,
    0.39f, -1f, 0.5f, -0.87f, 0.5f, -0.66f,
    0.5f, -0.32f, 0.1f, -0.1f, 0f, 0f,
)

/** … et affaissé vers la droite, avec les mêmes points dans le même ordre. */
private val CrownSagging = floatArrayOf(
    0f, 0f,
    -0.1f, -0.09f, -0.52f, -0.2f, -0.56f, -0.48f,
    -0.58f, -0.69f, -0.46f, -0.85f, -0.3f, -0.85f,
    -0.16f, -0.85f, -0.03f, -0.75f, 0.01f, -0.58f,
    0.08f, -0.74f, 0.19f, -0.81f, 0.33f, -0.79f,
    0.5f, -0.76f, 0.62f, -0.6f, 0.6f, -0.39f,
    0.57f, -0.15f, 0.15f, -0.09f, 0f, 0f,
)

private fun crownPath(width: Float, height: Float, sag: Float) = Path().apply {
    fun x(point: Int) = lerp(CrownUpright[point * 2], CrownSagging[point * 2], sag) * width
    fun y(point: Int) = lerp(CrownUpright[point * 2 + 1], CrownSagging[point * 2 + 1], sag) * height
    moveTo(x(0), y(0))
    for (point in 1 until CrownUpright.size / 2 step 3) {
        cubicTo(x(point), y(point), x(point + 1), y(point + 1), x(point + 2), y(point + 2))
    }
    close()
}

/** Reflets et touffes du feuillage, dans un cœur d'une unité de côté. */
private val CrownLights = listOf(Spot(-0.27f, -0.78f, 0.13f), Spot(0.2f, -0.82f, 0.1f))
private val Tufts = listOf(
    Offset(-0.32f, -0.5f),
    Offset(-0.04f, -0.6f),
    Offset(0.28f, -0.56f),
    Offset(-0.14f, -0.36f),
    Offset(0.14f, -0.36f),
    Offset(0f, -0.17f),
)

private val TuftPath = Path().apply {
    moveTo(-2.6f, -0.6f)
    quadraticTo(-1.4f, 1.6f, 0f, -0.2f)
    quadraticTo(1.4f, 1.6f, 2.6f, -0.6f)
}

private val FruitStalk = Path().apply {
    moveTo(0f, -0.8f)
    quadraticTo(0.02f, -1f, 0.12f, -1.12f)
}

// La fleur en cœur, d'une unité de haut comme la feuille

private val FlowerCenter = Offset(0f, -0.52f)

private val UpperPetals = listOf(-1f, 1f).map { side ->
    Path().apply {
        moveTo(0f, -0.5f)
        cubicTo(0f, -0.62f, side * 0.01f, -0.72f, side * 0.02f, -0.8f)
        cubicTo(side * 0.06f, -0.93f, side * 0.16f, -1f, side * 0.29f, -1f)
        cubicTo(side * 0.46f, -1f, side * 0.59f, -0.88f, side * 0.57f, -0.7f)
        cubicTo(side * 0.55f, -0.52f, side * 0.3f, -0.44f, 0f, -0.5f)
        close()
    }
}

private val SidePetals = listOf(-1f, 1f).map { side ->
    Path().apply {
        moveTo(0f, -0.5f)
        cubicTo(side * 0.3f, -0.62f, side * 0.56f, -0.62f, side * 0.49f, -0.43f)
        cubicTo(side * 0.43f, -0.29f, side * 0.27f, -0.17f, side * 0.12f, -0.17f)
        cubicTo(0f, -0.2f, 0f, -0.3f, 0f, -0.5f)
        close()
    }
}

private val LowerPetal = Path().apply {
    moveTo(0f, -0.5f)
    cubicTo(-0.25f, -0.36f, -0.24f, -0.2f, 0f, 0f)
    cubicTo(0.24f, -0.2f, 0.25f, -0.36f, 0f, -0.5f)
    close()
}

private val SepalPath = Path().apply {
    moveTo(-0.2f, -0.2f)
    quadraticTo(-0.17f, 0.04f, 0f, 0.05f)
    quadraticTo(0.17f, 0.04f, 0.2f, -0.2f)
    quadraticTo(0.1f, -0.14f, 0f, -0.02f)
    quadraticTo(-0.1f, -0.14f, -0.2f, -0.2f)
    close()
}

/** Pétale tombé, d'une unité de long. */
private val PetalPath = Path().apply {
    moveTo(0f, 0f)
    cubicTo(0.1f, -0.5f, 0.8f, -0.6f, 1f, -0.1f)
    cubicTo(1.1f, 0.4f, 0.3f, 0.5f, 0f, 0f)
    close()
}

/** Feuille d'une unité de long, vers la droite. */
private val LeafPath = Path().apply {
    moveTo(0f, 0f)
    quadraticTo(0.45f, -0.55f, 1f, 0f)
    quadraticTo(0.45f, 0.55f, 0f, 0f)
    close()
}

private val SeedPath = Path().apply {
    val half = SEED_WIDTH / 2
    moveTo(0f, -SEED_HEIGHT)
    cubicTo(7f, -SEED_HEIGHT, half, -SEED_HEIGHT * 0.72f, half, -SEED_HEIGHT * 0.38f)
    cubicTo(half, -SEED_HEIGHT * 0.08f, half * 0.6f, 0f, 0f, 0f)
    cubicTo(-half * 0.6f, 0f, -half, -SEED_HEIGHT * 0.08f, -half, -SEED_HEIGHT * 0.38f)
    cubicTo(-half, -SEED_HEIGHT * 0.72f, -7f, -SEED_HEIGHT, 0f, -SEED_HEIGHT)
    close()
}

/** Petit tas de terre devant la graine. */
private val SoilPath = Path().apply {
    moveTo(-27f, 4f)
    cubicTo(-25f, -2f, -16f, -3.5f, -10f, -2f)
    cubicTo(-4f, -0.5f, 4f, -0.5f, 10f, -2f)
    cubicTo(16f, -3.5f, 25f, -2f, 27f, 4f)
    close()
}

private val TearPath = Path().apply {
    moveTo(0f, -2.6f)
    cubicTo(0.6f, -1.2f, 1.9f, -0.2f, 1.9f, 1.1f)
    cubicTo(1.9f, 2.3f, 1f, 3f, 0f, 3f)
    cubicTo(-1f, 3f, -1.9f, 2.3f, -1.9f, 1.1f)
    cubicTo(-1.9f, -0.2f, -0.6f, -1.2f, 0f, -2.6f)
    close()
}

/** Étoile à quatre branches, d'une unité de rayon. */
private val StarPath = Path().apply {
    moveTo(0f, -1f)
    quadraticTo(0.16f, -0.16f, 1f, 0f)
    quadraticTo(0.16f, 0.16f, 0f, 1f)
    quadraticTo(-0.16f, 0.16f, -1f, 0f)
    quadraticTo(-0.16f, -0.16f, 0f, -1f)
    close()
}

private val SleepPath = Path().apply {
    moveTo(-0.5f, -0.5f)
    lineTo(0.5f, -0.5f)
    lineTo(-0.5f, 0.5f)
    lineTo(0.5f, 0.5f)
}
