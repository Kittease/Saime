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
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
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
        // Devant la graine : fanée, la feuille en cœur lui retombe sur le front et doit rester entière.
        drawHeart(plant, pose, foliage)
        drawOutlined(SoilPath, MascotPalette.soil, MascotPalette.soilOutline)
        drawSparkles(pose.sparkle, idle)
        drawSleep(pose.sleep, idle)
    }
}

private class FoliageColors(vitality: Float) {
    val heart = lerp(MascotPalette.wiltedHeart, MascotPalette.heart, vitality)
    val heartLight = lerp(MascotPalette.wiltedHeartLight, MascotPalette.heartLight, vitality)
    val leaf = lerp(MascotPalette.wiltedLeaf, MascotPalette.leaf, vitality)
    val leafLight = lerp(MascotPalette.wiltedLeafLight, MascotPalette.leafLight, vitality)
    val outline = lerp(MascotPalette.wiltedOutline, MascotPalette.leafOutline, vitality)
}

// La plante

/** La plante d'un stade, courbée selon l'humeur et l'instant. */
private class Plant(val shape: PlantShape, pose: MascotPose, idle: MascotIdle, top: Float) {
    private val bend = pose.bend * shape.flexibility + 4f * pose.energy * idle.sway
    val stem = Stem(Offset(0f, top), shape.stemLength, bend * if (shape.woody) 0.16f else 0.75f)
    val tip = stem.at(1f)

    /** Tassement du feuillage quand il pend. */
    val slump = pose.droop / 500f
    val crown = shape.crown * (1 - slump)

    /** Inclinaison de la feuille en cœur par rapport au bout de la tige. */
    val heartTilt = bend - tip.angle
}

private fun DrawScope.drawPlant(plant: Plant, pose: MascotPose, colors: FoliageColors) {
    val shape = plant.shape
    val stem = plant.stem
    if (shape.woody) {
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
    if (shape.foliage.isNotEmpty()) {
        withTransform({
            translate(plant.tip.position.x, plant.tip.position.y)
            rotate(plant.tip.angle, Offset.Zero)
            scale(1 + plant.slump, 1 - plant.slump, Offset.Zero)
        }) { drawFoliage(shape, colors) }
    }
}

private fun DrawScope.drawFoliage(shape: PlantShape, colors: FoliageColors) {
    // Tous les contours d'abord : les remplissages recouvrent ceux de l'intérieur.
    shape.foliage.forEach { drawCircle(colors.outline, it.radius + OUTLINE / 2, Offset(it.x, it.y)) }
    shape.foliage.forEach { drawCircle(colors.leaf, it.radius - OUTLINE / 2, Offset(it.x, it.y)) }
    shape.foliage.forEach {
        drawCircle(colors.leafLight, it.radius * 0.42f, Offset(it.x - it.radius * 0.25f, it.y - it.radius * 0.3f))
    }
    shape.flowers.forEach { drawFlower(Offset(it.x, it.y), it.radius) }
}

private fun DrawScope.drawFlower(center: Offset, radius: Float) {
    val petals = List(5) { index ->
        val angle = index * 2 * PI.toFloat() / 5 - PI.toFloat() / 2
        center + Offset(cos(angle), sin(angle)) * (radius * 0.58f)
    }
    petals.forEach { drawCircle(MascotPalette.flowerOutline, radius * 0.5f + 0.6f, it) }
    petals.forEach { drawCircle(MascotPalette.flower, radius * 0.5f, it) }
    drawCircle(MascotPalette.sun, radius * 0.36f, center)
}

/** La feuille en cœur, tenue par sa pointe. */
private fun DrawScope.drawHeart(plant: Plant, pose: MascotPose, colors: FoliageColors) {
    val size = plant.shape.heartSize
    withTransform({
        translate(plant.tip.position.x, plant.tip.position.y)
        rotate(plant.tip.angle, Offset.Zero)
        translate(0f, -plant.crown)
        rotate(plant.heartTilt, Offset.Zero)
        scale(size * pose.heartWidth, size, Offset.Zero)
    }) {
        drawPath(HeartPath, colors.outline, style = roundStroke(OUTLINE * 2 / size))
        drawPath(HeartPath, colors.heart)
        drawOval(colors.heartLight, Offset(-0.42f, -0.88f), Size(0.22f, 0.2f))
        drawPath(HeartVeins, colors.outline, alpha = 0.55f, style = roundStroke(0.055f))
    }
}

/** Une feuille simple, de [origin] vers [angle] (0 à droite, sens horaire). */
private fun DrawScope.drawLeaf(origin: Offset, angle: Float, length: Float, colors: FoliageColors) {
    withTransform({
        translate(origin.x, origin.y)
        rotate(angle, Offset.Zero)
        scale(length, length, Offset.Zero)
    }) {
        drawPath(LeafPath, colors.outline, style = roundStroke(OUTLINE * 1.6f / length))
        drawPath(LeafPath, colors.leaf)
        drawLine(colors.outline, Offset(0.1f, 0f), Offset(0.68f, 0f), 0.06f, StrokeCap.Round, alpha = 0.55f)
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

private val Sparkles = listOf(Blob(-39f, -52f, 5.5f), Blob(38f, -60f, 6.5f), Blob(-36f, -14f, 4f), Blob(39f, -22f, 5f))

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
