package com.example.treegrower

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.example.treegrowthsimulation.math.Vector2
import org.example.treegrowthsimulation.simulation.GrowthEngine
import org.example.treegrowthsimulation.tree.Tree
import org.example.treegrowthsimulation.tree.TreeSpecies

/** The engine works in a world that is 800 units wide; the screen is scaled to fit it. */
private const val WORLD_WIDTH = 800f

/** Where the tree grows from, in world units. The same place as in the desktop app. */
private val ROOT = Vector2(400.0, 700.0)

/** Straight above the root, which gives the default light direction. */
private const val DEFAULT_SUN_X = 400f
private const val DEFAULT_SUN_Y = 60f

/** The sun stays inside these limits, in world units, so it never sits on the tree. */
private const val SUN_MIN_X = 30f
private const val SUN_MAX_X = 770f
private const val SUN_MIN_HEIGHT_ABOVE_ROOT = 100f

/** Time between growth steps, the same as the desktop app. */
private const val GROWTH_STEP_MS = 60L

/**
 * Converts between screen pixels and the engine's world units. The world is as wide as
 * the screen, and the root sits near the bottom so there is room above for the sun.
 */
private class Stage(width: Float, height: Float) {

    val scale = width / WORLD_WIDTH
    val offsetY = height * 0.88f - ROOT.y.toFloat() * scale

    fun toWorldX(screenX: Float) = screenX / scale
    fun toWorldY(screenY: Float) = (screenY - offsetY) / scale
    fun toScreenX(worldX: Float) = worldX * scale
    fun toScreenY(worldY: Float) = worldY * scale + offsetY
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TreeScreen(modifier: Modifier = Modifier) {

    var speciesName by rememberSaveable { mutableStateOf(TreeSpecies.OAK.name) }
    var seed by rememberSaveable { mutableStateOf(GrowthEngine.newSeed()) }
    var sunX by rememberSaveable { mutableStateOf(DEFAULT_SUN_X) }
    var sunY by rememberSaveable { mutableStateOf(DEFAULT_SUN_Y) }

    val species = TreeSpecies.valueOf(speciesName)

    var tree by remember { mutableStateOf<Tree?>(null) }
    var light by remember { mutableStateOf<Vector2>(GrowthEngine.DEFAULT_LIGHT_DIRECTION) }

    // The tree is changed in place as it grows, so this counter tells the canvas to redraw
    var frame by remember { mutableIntStateOf(0) }

    // New seed or species: watch the tree grow. Dragging the sun: show the finished tree at once.
    var animateNext by remember { mutableStateOf(true) }

    val drawer = remember { TreeDrawer() }

    // Starts again whenever the species, the seed or the sun changes. The same seed with
    // a different sun gives the same branches, bent toward the light.
    LaunchedEffect(species, seed, sunX, sunY) {

        val newLight = GrowthEngine.directionToLight(ROOT, Vector2(sunX.toDouble(), sunY.toDouble()))
        val engine = GrowthEngine(seed, newLight)
        val grown = Tree(species, ROOT)

        light = newLight
        tree = grown
        frame++

        if (animateNext) {
            while (engine.update(grown)) {
                frame++
                delay(GROWTH_STEP_MS)
            }
        } else {
            engine.growFully(grown)
        }

        frame++
    }

    Column(modifier = modifier.fillMaxSize()) {

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TreeSpecies.values().forEach { option ->
                FilterChip(
                    selected = option == species,
                    onClick = {
                        speciesName = option.name
                        animateNext = true
                    },
                    label = { Text(displayName(option)) }
                )
            }
        }

        Canvas(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds()
                .pointerInput(Unit) {

                    val grabRadius = 40.dp.toPx()
                    val topMargin = 28.dp.toPx()
                    var grabbing = false

                    detectDragGestures(
                        onDragStart = { start ->
                            val stage = Stage(size.width.toFloat(), size.height.toFloat())
                            val dx = start.x - stage.toScreenX(sunX)
                            val dy = start.y - stage.toScreenY(sunY)
                            grabbing = dx * dx + dy * dy <= grabRadius * grabRadius
                        },
                        onDragEnd = { grabbing = false },
                        onDragCancel = { grabbing = false },
                        onDrag = { change, _ ->
                            if (grabbing) {
                                change.consume()

                                val stage = Stage(size.width.toFloat(), size.height.toFloat())
                                val maxY = ROOT.y.toFloat() - SUN_MIN_HEIGHT_ABOVE_ROOT
                                val minY = minOf(stage.toWorldY(topMargin), maxY - 1f)

                                sunX = stage.toWorldX(change.position.x).coerceIn(SUN_MIN_X, SUN_MAX_X)
                                sunY = stage.toWorldY(change.position.y).coerceIn(minY, maxY)
                                animateNext = false
                            }
                        }
                    )
                }
        ) {
            // Reading the counter here makes the canvas draw again after every growth step
            @Suppress("UNUSED_VARIABLE")
            val redraw = frame

            val stage = Stage(size.width, size.height)

            tree?.let { current ->
                withTransform({
                    translate(0f, stage.offsetY)
                    scale(stage.scale, stage.scale, pivot = Offset.Zero)
                }) {
                    drawer.draw(this, current, light)
                }
            }

            // The sun is drawn in screen pixels, after the tree, so it can always be grabbed
            val sunCenter = Offset(stage.toScreenX(sunX), stage.toScreenY(sunY))
            val sunRadius = 14.dp.toPx()

            drawCircle(color = Color(0xFFFFD54F).copy(alpha = 0.3f), radius = sunRadius * 1.9f, center = sunCenter)
            drawCircle(color = Color(0xFFFFC107), radius = sunRadius, center = sunCenter)
            drawCircle(
                color = Color(0xFFFF9800),
                radius = sunRadius,
                center = sunCenter,
                style = Stroke(width = 2.dp.toPx())
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = "Seed: $seed", style = MaterialTheme.typography.bodySmall)

            Button(onClick = {
                seed = GrowthEngine.newSeed()
                animateNext = true
            }) {
                Text("Regenerate")
            }
        }
    }
}

private fun displayName(species: TreeSpecies): String =
    species.name.lowercase().replaceFirstChar { it.uppercase() }