package com.example.treegrower

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import org.example.treegrowthsimulation.math.Vector2
import org.example.treegrowthsimulation.tree.Tree
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// The sun is kept as a position on the scene, from 0 to 1 across and down.
const val SUN_MIN_U = 0.10f
const val SUN_MAX_U = 0.90f
const val SUN_MAX_V = 0.66f
const val DEFAULT_SUN_U = 0.5f
const val DEFAULT_SUN_V = 0.25f

/** How far down the scene the tree's root sits, from 0 (top) to 1 (bottom). */
const val ROOT_V = 0.89f

private const val GROUND_TOP_V = 0.82f

/** The engine's world: the tree grows from (400, 700) and is at most about 600 units tall. */
private const val ROOT_WORLD_X = 400f
private const val ROOT_WORLD_Y = 700f
private const val TREE_WORLD_HEIGHT = 600f

/** How many world units fit across the screen. A wide tree is about 400 across. */
private const val VISIBLE_WORLD_WIDTH = 640f

private val TWO_PI = (2 * PI).toFloat()

/** Where things sit on a scene of a given size, in pixels. */
class SceneGeometry(
    val width: Float,
    val height: Float,
    topReserved: Float,
    sunRadius: Float
) {
    val rootX = width / 2f
    val rootY = height * ROOT_V
    val groundTop = height * GROUND_TOP_V

    // The world is scaled to fill the screen width, unless the screen is too short for the tree
    val scale = max(
        0.01f,
        min(width / VISIBLE_WORLD_WIDTH, (rootY - topReserved) * 0.95f / TREE_WORLD_HEIGHT)
    )
    val offsetX = rootX - ROOT_WORLD_X * scale
    val offsetY = rootY - ROOT_WORLD_Y * scale

    /** The highest the sun can go: below the title bar. */
    val sunMinV = min((topReserved + sunRadius) / max(height, 1f), SUN_MAX_V - 0.05f)

    fun sunCenter(u: Float, v: Float) = Offset(
        u.coerceIn(SUN_MIN_U, SUN_MAX_U) * width,
        v.coerceIn(sunMinV, SUN_MAX_V) * height
    )

    /** 1 with the sun high (midday), 0 with it low (sunset). */
    fun dayFraction(v: Float): Float =
        ((SUN_MAX_V - v.coerceIn(sunMinV, SUN_MAX_V)) / (SUN_MAX_V - sunMinV)).coerceIn(0f, 1f)
}

/** Hue in degrees, saturation and value from 0 to 1, like JavaFX's Color.hsb. */
fun hsvColor(hue: Double, saturation: Double, value: Double, alpha: Float = 1f): Color {

    val wrapped = ((hue % 360) + 360) % 360

    return Color.hsv(
        wrapped.toFloat(),
        saturation.coerceIn(0.0, 1.0).toFloat(),
        value.coerceIn(0.0, 1.0).toFloat(),
        alpha
    )
}

// Colours at sunset (day = 0) and at midday (day = 1); everything in between is mixed
private val SkyTopDusk = Color(0xFF262B66)
private val SkyTopDay = Color(0xFF2F80D8)
private val SkyMidDusk = Color(0xFFB85A86)
private val SkyMidDay = Color(0xFF7DBCEB)
private val SkyHorizonDusk = Color(0xFFFFB070)
private val SkyHorizonDay = Color(0xFFCBE8F7)

private val FarHillDusk = Color(0xFF6A5F86)
private val FarHillDay = Color(0xFFA8D3B5)

private val GroundTopDusk = Color(0xFF3A5A48)
private val GroundTopDay = Color(0xFF6DB46F)
private val GroundBottomDusk = Color(0xFF263B30)
private val GroundBottomDay = Color(0xFF3F8A47)

private val CloudDusk = Color(0xFFFFD0BC)
private val CloudDay = Color.White

/** The colour at the bottom of the ground, which the control panel's corners show through. */
fun groundBottomColor(day: Float): Color = lerp(GroundBottomDusk, GroundBottomDay, day)

private class Cloud(val start: Float, val y: Float, val size: Float, val laps: Int)

private val CLOUDS = listOf(
    Cloud(0.05f, 0.17f, 0.34f, 1),
    Cloud(0.42f, 0.30f, 0.24f, 2),
    Cloud(0.70f, 0.12f, 0.28f, 1),
    Cloud(0.90f, 0.36f, 0.20f, 2)
)

/**
 * Sky, sun glow, clouds, hills, ground and the tree's shadow. Everything behind the tree.
 * [day] is 1 at midday and 0 at sunset; [drift] runs from 0 to 1 and moves the clouds.
 */
fun DrawScope.drawBackdrop(
    geo: SceneGeometry,
    day: Float,
    sun: Offset,
    light: Vector2,
    drift: Float,
    trunkThickness: Double
) {

    val top = lerp(SkyTopDusk, SkyTopDay, day)
    val mid = lerp(SkyMidDusk, SkyMidDay, day)
    val horizon = lerp(SkyHorizonDusk, SkyHorizonDay, day)

    drawRect(
        brush = Brush.verticalGradient(
            0f to top, 0.55f to mid, 1f to horizon,
            startY = 0f, endY = geo.groundTop
        ),
        size = Size(geo.width, geo.groundTop + 2f)
    )

    // A soft glow around the sun
    val glowRadius = geo.width * 0.55f
    val glow = lerp(Color(0xFFFF8A4C), Color(0xFFFFFBE6), day)

    drawCircle(
        brush = Brush.radialGradient(
            listOf(glow.copy(alpha = 0.5f), Color.Transparent),
            center = sun,
            radius = glowRadius
        ),
        radius = glowRadius,
        center = sun
    )

    val cloudColor = lerp(CloudDusk, CloudDay, day).copy(alpha = 0.85f)

    for (cloud in CLOUDS) {
        val width = geo.width * cloud.size
        val span = geo.width + width * 2f
        val x = ((cloud.start + drift * cloud.laps) % 1f) * span - width
        drawCloud(x, cloud.y * geo.groundTop, width, cloudColor)
    }

    val groundTopColor = lerp(GroundTopDusk, GroundTopDay, day)

    drawHill(geo, geo.groundTop - 0.045f * geo.height, 0.035f * geo.height, geo.width * 0.9f, 0.5f,
        lerp(FarHillDusk, FarHillDay, day))
    drawHill(geo, geo.groundTop + 0.004f * geo.height, 0.018f * geo.height, geo.width * 0.6f, 2.0f,
        groundTopColor)

    // The ground starts below the deepest valley of the near hill, so the two blend together
    val groundStart = geo.groundTop + 0.022f * geo.height

    drawRect(
        brush = Brush.verticalGradient(
            listOf(groundTopColor, groundBottomColor(day)),
            startY = groundStart,
            endY = geo.height
        ),
        topLeft = Offset(0f, groundStart),
        size = Size(geo.width, geo.height - groundStart)
    )

    // The tree's shadow falls away from the light
    val trunk = trunkThickness.toFloat() * geo.scale

    drawOval(
        color = Color.Black.copy(alpha = 0.22f),
        topLeft = Offset(
            geo.rootX - trunk * 1.6f - light.x.toFloat() * trunk * 1.5f,
            geo.rootY - trunk * 0.1f
        ),
        size = Size(trunk * 3.2f, trunk * 0.7f)
    )
}

private fun DrawScope.drawCloud(centerX: Float, centerY: Float, width: Float, color: Color) {

    val height = width * 0.28f

    drawRoundRect(
        color = color,
        topLeft = Offset(centerX - width / 2, centerY - height / 2),
        size = Size(width, height),
        cornerRadius = CornerRadius(height / 2, height / 2)
    )
    drawCircle(color, radius = height * 0.75f, center = Offset(centerX - width * 0.12f, centerY - height * 0.35f))
    drawCircle(color, radius = height * 0.95f, center = Offset(centerX + width * 0.12f, centerY - height * 0.5f))
}

/** A rolling silhouette made of two sine waves, filled down to the bottom of the scene. */
private fun DrawScope.drawHill(
    geo: SceneGeometry,
    baseY: Float,
    amplitude: Float,
    wavelength: Float,
    phase: Float,
    color: Color
) {

    val path = Path()
    val step = 10.dp.toPx()

    path.moveTo(0f, geo.height)

    var x = 0f

    while (x <= geo.width + step) {
        val angle = x / wavelength * TWO_PI + phase
        val y = baseY - amplitude * (0.6f * sin(angle) + 0.4f * sin(angle * 2.3f + 1.7f))
        path.lineTo(x, y)
        x += step
    }

    path.lineTo(geo.width, geo.height)
    path.close()

    drawPath(path, color)
}

/** Grass in front of the tree's base, so the trunk looks planted in the ground. */
fun DrawScope.drawForeground(geo: SceneGeometry, day: Float) {

    val grass = lerp(Color(0xFF2B4A38), Color(0xFF2F8240), day)
    val blade = 1.8f.dp.toPx()

    // Each tuft is five blades fanned out, the middle ones tallest
    val leans = floatArrayOf(-0.75f, -0.38f, 0f, 0.40f, 0.80f)
    val heights = floatArrayOf(0.55f, 0.85f, 1f, 0.80f, 0.50f)

    for (i in 0 until 15) {

        // Fixed numbers, so the grass looks the same every time
        val jitter = ((i * 7919) % 13) / 13f
        val x = geo.rootX + (i - 7) * 16.dp.toPx() + (jitter - 0.5f) * 10.dp.toPx()
        val y = geo.rootY + 5.dp.toPx() + jitter * 12.dp.toPx()
        val height = (9f + 8f * ((i * 31) % 7) / 7f).dp.toPx()

        for (b in leans.indices) {
            val length = height * heights[b]
            drawLine(
                color = grass,
                start = Offset(x, y),
                end = Offset(x + sin(leans[b]) * length, y - cos(leans[b]) * length),
                strokeWidth = blade,
                cap = StrokeCap.Round
            )
        }
    }
}

/** The sun disc. A pulse ring (0 to 1) can be added to show that it can be dragged. */
fun DrawScope.drawSunDisc(center: Offset, day: Float, pulse: Float?) {

    val radius = 20.dp.toPx()
    val core = lerp(Color(0xFFFF8F4D), Color(0xFFFFE066), day)

    if (pulse != null) {
        drawCircle(
            color = Color.White.copy(alpha = 0.5f * (1f - pulse)),
            radius = radius * (1.2f + 1.3f * pulse),
            center = center,
            style = Stroke(width = 2.dp.toPx())
        )
    }

    drawCircle(Color.White.copy(alpha = 0.30f), radius = radius * 1.5f, center = center)
    drawCircle(core, radius = radius, center = center)
    drawCircle(
        color = Color.White.copy(alpha = 0.85f),
        radius = radius,
        center = center,
        style = Stroke(width = 2.dp.toPx())
    )
}

/** The tree gets darker as the sun sets: full brightness at midday, 62% at sunset. */
fun treeBrightness(day: Float): Double = 0.62 + 0.38 * day

/** The tree itself, with the engine's world scaled and moved onto the screen. */
fun DrawScope.drawTreeLayer(
    geo: SceneGeometry,
    tree: Tree,
    light: Vector2,
    day: Float,
    drawer: TreeDrawer,
    skin: LeafSkin = LeafSkin.NATURAL,
    buds: Boolean = false,
    girth: Double = 1.0
) {

    withTransform({
        translate(geo.offsetX, geo.offsetY)
        scale(geo.scale, geo.scale, pivot = Offset.Zero)
    }) {
        drawer.draw(this, tree, light, treeBrightness(day), skin, buds, girth)
    }
}

/** The whole picture in one go, for saving. On screen the layers are drawn separately. */
fun DrawScope.drawScene(
    geo: SceneGeometry,
    day: Float,
    sunU: Float,
    sunV: Float,
    light: Vector2,
    drift: Float,
    tree: Tree,
    drawer: TreeDrawer
) {

    val sun = geo.sunCenter(sunU, sunV)

    drawBackdrop(geo, day, sun, light, drift, tree.species.initialThickness)
    drawTreeLayer(geo, tree, light, day, drawer)
    drawForeground(geo, day)
    drawSunDisc(sun, day, null)
}
