package com.example.treegrower

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.example.treegrowthsimulation.math.Vector2
import org.example.treegrowthsimulation.simulation.GrowthEngine
import org.example.treegrowthsimulation.tree.Tree
import org.example.treegrowthsimulation.tree.TreeSpecies
import kotlin.math.max
import kotlin.math.roundToInt

/** Time between growth steps, the same as the desktop app. */
private const val GROWTH_STEP_MS = 60L

/**
 * The whole screen: the scene (sky, hills, ground, tree and sun) fills it, with a title bar
 * on top and the controls in a panel at the bottom.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TreeScreen(onBack: (() -> Unit)? = null) {

    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val snackbarHostState = remember { SnackbarHostState() }

    var speciesName by rememberSaveable { mutableStateOf(TreeSpecies.OAK.name) }
    var seed by rememberSaveable { mutableStateOf(GrowthEngine.newSeed()) }
    var sunU by rememberSaveable { mutableStateOf(DEFAULT_SUN_U) }
    var sunV by rememberSaveable { mutableStateOf(DEFAULT_SUN_V) }
    var hasDragged by rememberSaveable { mutableStateOf(false) }

    // The text in the seed box. It starts again from the real seed whenever that changes.
    var seedText by remember(seed) { mutableStateOf(seed.toString()) }

    val species = TreeSpecies.valueOf(speciesName)

    var tree by remember { mutableStateOf<Tree?>(null) }
    var light by remember { mutableStateOf<Vector2>(GrowthEngine.DEFAULT_LIGHT_DIRECTION) }

    // The tree is changed in place as it grows, so this counter tells the canvas to redraw
    var frame by remember { mutableIntStateOf(0) }

    // New seed or species: watch the tree grow. Dragging the sun: show the finished tree at once.
    var animateNext by remember { mutableStateOf(true) }

    var sceneSize by remember { mutableStateOf(IntSize.Zero) }

    val drawer = remember { TreeDrawer() }

    val sunRadiusPx = with(density) { 20.dp.toPx() }
    val statusBarPx = WindowInsets.statusBars.getTop(density)
    val topReservedPx = statusBarPx + with(density) { 64.dp.toPx() }

    val geo = remember(sceneSize, topReservedPx, sunRadiusPx) {
        SceneGeometry(sceneSize.width.toFloat(), sceneSize.height.toFloat(), topReservedPx, sunRadiusPx)
    }

    val day = geo.dayFraction(sunV)

    // Starts again whenever the species, the seed or the sun changes. The same seed with
    // a different sun gives the same branches, bent toward the light.
    LaunchedEffect(species, seed, sunU, sunV) {

        // Measured from the root, on a scene about 1.6 times taller than it is wide
        val newLight = GrowthEngine.directionToLight(
            Vector2(0.0, 0.0),
            Vector2((sunU - 0.5f).toDouble(), (sunV - ROOT_V).toDouble() * 1.6)
        )

        val engine = GrowthEngine(seed, newLight)
        val grown = Tree(species, Vector2(400.0, 700.0))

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

    fun copySeed() {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Tree seed", seed.toString()))

        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar("Seed copied")
        }
    }

    fun applySeed() {
        val typed = seedText.toLongOrNull() ?: return

        focusManager.clearFocus()
        seed = typed
        animateNext = true
    }

    fun growNewTree() {
        focusManager.clearFocus()
        seed = GrowthEngine.newSeed()
        animateNext = true
    }

    fun savePicture(share: Boolean) {

        val current = tree ?: return

        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()

            val picture = renderScenePicture(current, light, sunU, sunV, day, drawer)
            val uri = saveToPictures(context, picture, "tree-" + species.name.lowercase() + "-" + seed + ".png")

            if (uri == null) {
                snackbarHostState.showSnackbar("Saving pictures needs Android 10 or newer")
            } else if (share) {
                sharePicture(context, uri)
            } else {
                snackbarHostState.showSnackbar("Saved to Pictures/TreeGrower")
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {

        Column(modifier = Modifier.fillMaxSize()) {

            // The scene. Layers from back to front: backdrop, tree, sun.
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clipToBounds()
                    .onSizeChanged { sceneSize = it }
                    .pointerInput(topReservedPx) {

                        val grabRadius = 44.dp.toPx()
                        var grabbing = false

                        detectDragGestures(
                            onDragStart = { start ->
                                val dragGeo = SceneGeometry(
                                    size.width.toFloat(), size.height.toFloat(), topReservedPx, sunRadiusPx
                                )
                                val sun = dragGeo.sunCenter(sunU, sunV)
                                val dx = start.x - sun.x
                                val dy = start.y - sun.y

                                grabbing = dx * dx + dy * dy <= grabRadius * grabRadius
                            },
                            onDragEnd = { grabbing = false },
                            onDragCancel = { grabbing = false },
                            onDrag = { change, _ ->
                                if (grabbing) {
                                    change.consume()

                                    val dragGeo = SceneGeometry(
                                        size.width.toFloat(), size.height.toFloat(), topReservedPx, sunRadiusPx
                                    )

                                    sunU = (change.position.x / dragGeo.width).coerceIn(SUN_MIN_U, SUN_MAX_U)
                                    sunV = (change.position.y / dragGeo.height).coerceIn(dragGeo.sunMinV, SUN_MAX_V)
                                    hasDragged = true
                                    animateNext = false
                                }
                            }
                        )
                    }
            ) {

                BackdropLayer(geo, sunU, sunV, day, light, species.initialThickness)

                TreeLayer(geo, tree, light, day, { frame }, drawer)

                SunLayer(geo, sunU, sunV, day, showPulse = !hasDragged)

                if (!hasDragged && geo.width > 0f) {

                    val sun = geo.sunCenter(sunU, sunV)

                    Surface(
                        modifier = Modifier.offset {
                            val left = 8.dp.toPx()
                            val right = max(left, geo.width - 112.dp.toPx())

                            IntOffset(
                                (sun.x - 52.dp.toPx()).coerceIn(left, right).roundToInt(),
                                (sun.y + 36.dp.toPx()).roundToInt()
                            )
                        },
                        shape = RoundedCornerShape(50),
                        color = Color.Black.copy(alpha = 0.38f),
                        contentColor = Color.White
                    ) {
                        Text(
                            text = "Drag the sun",
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            // The panel's rounded corners show the ground's colour through them
            Box(modifier = Modifier.background(groundBottomColor(day))) {
                ControlPanel(
                    species = species,
                    onSpecies = { picked ->
                        speciesName = picked.name
                        animateNext = true
                    },
                    seedText = seedText,
                    onSeedText = { typed -> seedText = typed.filter { it.isDigit() }.take(18) },
                    onApplySeed = { applySeed() },
                    onCopySeed = { copySeed() },
                    onGrow = { growNewTree() }
                )
            }
        }

        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            if (onBack != null) {
                GlassPill(text = "My Tree", onClick = onBack)
            } else {
                Text(
                    text = "Tree Grower",
                    style = MaterialTheme.typography.titleLarge.copy(
                        shadow = Shadow(Color.Black.copy(alpha = 0.35f), Offset(0f, 2f), 6f)
                    ),
                    color = Color.White
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassPill(text = "Save", onClick = { savePicture(share = false) })
                GlassPill(text = "Share", onClick = { savePicture(share = true) })
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 64.dp)
        )
    }
}

/** Sky, sun glow, drifting clouds, hills, ground and the tree's shadow. */
@Composable
internal fun BackdropLayer(
    geo: SceneGeometry,
    sunU: Float,
    sunV: Float,
    day: Float,
    light: Vector2,
    trunkThickness: Double
) {
    // Its own layer, so the moving clouds redraw only this and not the tree
    val drift = rememberInfiniteTransition(label = "clouds").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(120_000, easing = LinearEasing)),
        label = "drift"
    )

    Canvas(modifier = Modifier.fillMaxSize()) {

        if (geo.width <= 0f) return@Canvas

        drawBackdrop(geo, day, geo.sunCenter(sunU, sunV), light, drift.value, trunkThickness)
    }
}

/** The tree and the grass in front of its base. */
@Composable
internal fun TreeLayer(
    geo: SceneGeometry,
    tree: Tree?,
    light: Vector2,
    day: Float,
    frame: () -> Int,
    drawer: TreeDrawer,
    skin: LeafSkin = LeafSkin.NATURAL,
    buds: Boolean = false,
    girth: Double = 1.0
) {
    Canvas(modifier = Modifier.fillMaxSize()) {

        // Reading the counter here makes this layer draw again after every growth step
        @Suppress("UNUSED_VARIABLE")
        val redraw = frame()

        if (geo.width <= 0f) return@Canvas

        if (tree != null) {
            drawTreeLayer(geo, tree, light, day, drawer, skin, buds, girth)
        }

        drawForeground(geo, day)
    }
}

/** The sun disc, drawn last so it can always be grabbed. It pulses until it has been dragged. */
@Composable
internal fun SunLayer(geo: SceneGeometry, sunU: Float, sunV: Float, day: Float, showPulse: Boolean) {

    val pulse = if (showPulse) {
        rememberInfiniteTransition(label = "pulse").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(1600, easing = FastOutSlowInEasing)),
            label = "pulse"
        )
    } else {
        null
    }

    Canvas(modifier = Modifier.fillMaxSize()) {

        if (geo.width <= 0f) return@Canvas

        drawSunDisc(geo.sunCenter(sunU, sunV), day, pulse?.value)
    }
}
