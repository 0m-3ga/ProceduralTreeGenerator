package com.example.treegrower

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import org.example.treegrowthsimulation.math.Vector2
import org.example.treegrowthsimulation.tree.Branch
import org.example.treegrowthsimulation.tree.LeafShape
import org.example.treegrowthsimulation.tree.Tree
import org.example.treegrowthsimulation.tree.TreeSpecies
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sin

/** How many straight pieces each side of a leaf outline is made of. */
private const val LEAF_STEPS = 16

/** Branches thinner than this, in world units, are drawn as one flat shape without texture. */
private const val TEXTURED_BARK_WIDTH = 3.5

/** How far a segment's shapes run past its end to hide the seam to the next one. */
private const val SEGMENT_OVERLAP = 0.8

/** Leaves shorter than this, in world units, get no side veins. */
private const val VEIN_MIN_LENGTH = 7.0

/**
 * A fixed light from the upper left, mixed in with the sun. Without it a vertical
 * trunk under an overhead sun would have no lit side and look flat.
 */
private val AMBIENT_LIGHT = Vector2(-0.6, -0.8)

/** How much of the shading light comes from the sun; the rest is AMBIENT_LIGHT. */
private const val SUN_SHARE = 0.65

/**
 * Draws a tree on a Compose canvas. This follows the desktop TreeRenderer step by step,
 * so a tree looks the same on both. Everything is in the engine's world units; the caller
 * scales the canvas to fit the screen.
 */
class TreeDrawer {

    private val path = Path()
    private val outlines = HashMap<LeafShape, DoubleArray>()

    // The current leaf's outline, already moved to its place on the tree
    private val leafXs = DoubleArray(2 * LEAF_STEPS + 1)
    private val leafYs = DoubleArray(2 * LEAF_STEPS + 1)

    // Turns a point in the current leaf's own coordinates into tree coordinates
    private var leafX = 0.0
    private var leafY = 0.0
    private var leafCos = 1.0
    private var leafSin = 0.0

    // Every colour is multiplied by this, to darken the tree toward evening
    private var brightness = 1.0

    // Which leaf colours to use, and how thick the wood is drawn (young trees are slimmer)
    private var skin = LeafSkin.NATURAL
    private var girth = 1.0

    /**
     * The light direction decides which side of each branch and leaf is drawn lighter.
     * [brightness] darkens the whole tree: 1 is the normal colours, less is darker.
     * [skin] picks the leaf colours, [girth] scales the thickness of every branch, and
     * [buds] draws a pair of small young leaves at each growing tip.
     */
    fun draw(
        scope: DrawScope,
        tree: Tree,
        lightDirection: Vector2,
        brightness: Double = 1.0,
        skin: LeafSkin = LeafSkin.NATURAL,
        buds: Boolean = false,
        girth: Double = 1.0
    ) {

        this.brightness = brightness
        this.skin = skin
        this.girth = girth

        val shadingLight = lightDirection.multiply(SUN_SHARE)
            .add(AMBIENT_LIGHT.multiply(1 - SUN_SHARE))

        with(scope) {
            drawBranches(tree, shadingLight)
            drawLeaves(tree, shadingLight)

            if (buds) {
                drawBuds(tree)
            }
        }
    }

    private fun DrawScope.drawBranches(tree: Tree, light: Vector2) {

        val species = tree.species

        for (branch in tree.branches) {
            drawBranch(species, branch, light)
        }
    }

    /**
     * Each segment is a trapezoid that narrows to the thickness of the next segment, so the
     * taper is smooth. Thick segments also get a shadow side, a lit side and a few ridges.
     */
    private fun DrawScope.drawBranch(species: TreeSpecies, branch: Branch, light: Vector2) {

        val a = branch.start
        val b = branch.end
        val direction = branch.direction

        val w0 = branch.thickness * girth
        val w1 = branch.endThickness * girth

        // Each strip runs a little past the end so no seam shows where segments meet
        val endX = b.x + direction.x * SEGMENT_OVERLAP
        val endY = b.y + direction.y * SEGMENT_OVERLAP

        // Unit vector across the branch (to the left of its direction)
        val nx = -direction.y
        val ny = direction.x

        // 0 on the trunk, close to 1 on the thinnest twigs
        val twig = 1 - min(1.0, branch.thickness / species.initialThickness)

        val hue = species.barkHue + 10 * twig
        val saturation = species.barkSaturation * (1 - 0.15 * twig)

        // Thick old wood varies very little from segment to segment; twigs vary more
        val value = species.barkBrightness * (1 + 0.5 * twig) +
            0.10 * (branch.barkTone - 0.5) * (0.15 + 0.85 * twig)

        fillBand(a, endX, endY, nx, ny, w0, w1, -1.0, 1.0, hsv(hue, saturation, value))

        // A round joint at the end hides the gap on the outside of a bend
        if (w1 > 1) {
            drawCircle(
                color = hsv(hue, saturation, value),
                radius = (w1 / 2).toFloat(),
                center = Offset(b.x.toFloat(), b.y.toFloat())
            )
        }

        if (w0 < TEXTURED_BARK_WIDTH) {
            return
        }

        // How much the left side faces the light: 1 = fully, -1 = the right side does.
        // It changes smoothly, so the shading never jumps from one segment to the next.
        val facing = (2.5 * (nx * light.x + ny * light.y)).coerceIn(-1.0, 1.0)
        val lit = if (facing >= 0) 1.0 else -1.0
        val strength = abs(facing)

        // Two steps on each side stand in for a gradient across the branch
        fillBand(a, endX, endY, nx, ny, w0, w1, -lit * 0.40, -lit * 0.75,
            hsv(hue, saturation * (1 + 0.05 * strength), value * (1 - 0.18 * strength)))
        fillBand(a, endX, endY, nx, ny, w0, w1, -lit * 0.75, -lit,
            hsv(hue, saturation * (1 + 0.10 * strength), value * (1 - 0.34 * strength)))

        fillBand(a, endX, endY, nx, ny, w0, w1, lit * 0.25, lit * 0.65,
            hsv(hue, saturation * (1 - 0.05 * strength), value * (1 + 0.15 * strength)))
        fillBand(a, endX, endY, nx, ny, w0, w1, lit * 0.65, lit * 0.92,
            hsv(hue, saturation * (1 - 0.10 * strength), value * (1 + 0.30 * strength)))

        drawRidges(branch, a, direction, nx, ny, w0, w1, hsv(hue, saturation, value * 0.45, 0.65f))
    }

    /** Short dark lines along the branch, a different set for every branch. */
    private fun DrawScope.drawRidges(
        branch: Branch, a: Vector2, direction: Vector2,
        nx: Double, ny: Double, w0: Double, w1: Double, color: Color
    ) {

        val tone = branch.barkTone
        val length = branch.length
        val count = min(5, 2 + (w0 / 9).toInt())

        for (k in 0 until count) {

            // Where across the branch the ridge sits, and which part of the segment it covers
            val across = jitter(tone, 3 * k) * 1.5 - 0.75
            val from = jitter(tone, 3 * k + 1) * 0.4
            val to = min(1.0, from + 0.35 + jitter(tone, 3 * k + 2) * 0.5)

            val widthFrom = w0 + (w1 - w0) * from
            val widthTo = w0 + (w1 - w0) * to

            drawLine(
                color = color,
                start = Offset(
                    (a.x + direction.x * length * from + nx * across * widthFrom / 2).toFloat(),
                    (a.y + direction.y * length * from + ny * across * widthFrom / 2).toFloat()
                ),
                end = Offset(
                    (a.x + direction.x * length * to + nx * across * widthTo / 2).toFloat(),
                    (a.y + direction.y * length * to + ny * across * widthTo / 2).toFloat()
                ),
                strokeWidth = (0.6 + 0.5 * jitter(tone, 3 * k + 20)).toFloat(),
                cap = StrokeCap.Round
            )
        }
    }

    /**
     * Fills the strip of a segment between two positions across it, where -1 is its
     * right edge, 0 the middle and 1 its left edge.
     */
    private fun DrawScope.fillBand(
        a: Vector2, endX: Double, endY: Double, nx: Double, ny: Double,
        w0: Double, w1: Double, from: Double, to: Double, color: Color
    ) {

        path.reset()
        path.moveTo((a.x + nx * from * w0 / 2).toFloat(), (a.y + ny * from * w0 / 2).toFloat())
        path.lineTo((a.x + nx * to * w0 / 2).toFloat(), (a.y + ny * to * w0 / 2).toFloat())
        path.lineTo((endX + nx * to * w1 / 2).toFloat(), (endY + ny * to * w1 / 2).toFloat())
        path.lineTo((endX + nx * from * w1 / 2).toFloat(), (endY + ny * from * w1 / 2).toFloat())
        path.close()

        drawPath(path, color)
    }

    /**
     * Each leaf is placed with its base at its position on the tree and its tip pointing
     * along its angle. Its outline comes from LeafShape, which the desktop app shares.
     */
    private fun DrawScope.drawLeaves(tree: Tree, light: Vector2) {

        val species = tree.species
        val shape = species.leafShape
        val outline = outlines.getOrPut(shape) { shape.outline(LEAF_STEPS) }
        val pointCount = 2 * LEAF_STEPS + 1

        for (leaf in tree.leaves) {

            val length = leaf.size

            if (length < 0.5) {
                continue
            }

            val shade = leaf.shade

            // Shade picks anything from a dark to a medium green; lighter leaves are a bit yellower
            val hue = skin.hue(species.leafHue, shade)
            val saturation = skin.saturation(shade)
            val value = skin.value(shade)

            val radians = Math.toRadians(leaf.angle)
            leafCos = cos(radians)
            leafSin = sin(radians)
            leafX = leaf.position.x
            leafY = leaf.position.y

            // After rotating, the leaf's +y side points along (-sin, cos)
            val positiveSideLit = -sin(radians) * light.x + cos(radians) * light.y >= 0

            for (i in 0 until pointCount) {
                val x = outline[2 * i] * length
                val y = outline[2 * i + 1] * length
                leafXs[i] = toTreeX(x, y)
                leafYs[i] = toTreeY(x, y)
            }

            fillLeafPoints(0, pointCount - 1, hsv(hue, saturation, value))

            // The half facing the light is lighter. Points 0..n are the positive-y half;
            // the tip (point n) and the points after it are the other half.
            val lighter = hsv(hue, saturation * 0.95, value * 1.25)

            if (positiveSideLit) {
                fillLeafPoints(0, LEAF_STEPS, lighter)
            } else {
                fillLeafPoints(LEAF_STEPS, 2 * LEAF_STEPS, lighter)
            }

            if (shape != LeafShape.NEEDLE) {
                drawVeins(shape, length, hsv(hue, saturation, value * 0.65, 0.8f))
            }
        }
    }

    /**
     * Young shoots: a pair of small leaves at each growing tip, so a young tree is not just
     * bare sticks. A finished tree has no growing tips, so they disappear on their own.
     */
    private fun DrawScope.drawBuds(tree: Tree) {

        val species = tree.species
        val shape = species.leafShape
        val outline = outlines.getOrPut(shape) { shape.outline(LEAF_STEPS) }
        val pointCount = 2 * LEAF_STEPS + 1
        val length = species.leafSize * 1.15
        val fill = hsv(species.leafHue + 6, 0.60, 0.72)

        for (tip in tree.growingTips) {

            val direction = tip.direction
            val base = Math.toDegrees(atan2(direction.y, direction.x))

            leafX = tip.end.x
            leafY = tip.end.y

            for (side in doubleArrayOf(-42.0, 42.0)) {

                val radians = Math.toRadians(base + side)
                leafCos = cos(radians)
                leafSin = sin(radians)

                for (i in 0 until pointCount) {
                    val x = outline[2 * i] * length
                    val y = outline[2 * i + 1] * length
                    leafXs[i] = toTreeX(x, y)
                    leafYs[i] = toTreeY(x, y)
                }

                fillLeafPoints(0, pointCount - 1, fill)
            }
        }
    }

    private fun toTreeX(x: Double, y: Double) = leafX + x * leafCos - y * leafSin

    private fun toTreeY(x: Double, y: Double) = leafY + x * leafSin + y * leafCos

    /** Fills the leaf outline's points from index [from] to [to], joined in a loop. */
    private fun DrawScope.fillLeafPoints(from: Int, to: Int, color: Color) {

        path.reset()
        path.moveTo(leafXs[from].toFloat(), leafYs[from].toFloat())

        for (i in from + 1..to) {
            path.lineTo(leafXs[i].toFloat(), leafYs[i].toFloat())
        }

        path.close()

        drawPath(path, color)
    }

    /** The midrib and the side veins, drawn as one path so each leaf needs a single stroke. */
    private fun DrawScope.drawVeins(shape: LeafShape, length: Double, color: Color) {

        path.reset()
        path.moveTo(toTreeX(0.0, 0.0).toFloat(), toTreeY(0.0, 0.0).toFloat())
        path.lineTo(toTreeX(length * 0.92, 0.0).toFloat(), toTreeY(length * 0.92, 0.0).toFloat())

        if (length >= VEIN_MIN_LENGTH) {

            for (pair in 0 until shape.veinPairs) {

                val from = 0.18 + 0.20 * pair
                val to = from + 0.20
                val edge = shape.halfWidth(to) * 0.8 * length

                path.moveTo(toTreeX(from * length, 0.0).toFloat(), toTreeY(from * length, 0.0).toFloat())
                path.lineTo(toTreeX(to * length, edge).toFloat(), toTreeY(to * length, edge).toFloat())
                path.moveTo(toTreeX(from * length, 0.0).toFloat(), toTreeY(from * length, 0.0).toFloat())
                path.lineTo(toTreeX(to * length, -edge).toFloat(), toTreeY(to * length, -edge).toFloat())
            }
        }

        drawPath(path, color, style = Stroke(width = 0.5f))
    }

    /** Hue in degrees, saturation and value from 0 to 1, like JavaFX's Color.hsb. */
    private fun hsv(hue: Double, saturation: Double, value: Double, alpha: Float = 1f): Color {

        val wrapped = ((hue % 360) + 360) % 360

        return Color.hsv(
            wrapped.toFloat(),
            saturation.coerceIn(0.0, 1.0).toFloat(),
            (value * brightness).coerceIn(0.0, 1.0).toFloat(),
            alpha
        )
    }

    /**
     * A repeatable pseudo-random number between 0 and 1 for a branch's bark tone and an
     * index. It only turns the tone the engine chose into more values, so the same
     * seed always gives the same bark.
     */
    private fun jitter(tone: Double, index: Int): Double {
        val x = sin((tone + 1) * 12.9898 * (index + 1) + index * 78.233) * 43758.5453
        return x - floor(x)
    }
}
