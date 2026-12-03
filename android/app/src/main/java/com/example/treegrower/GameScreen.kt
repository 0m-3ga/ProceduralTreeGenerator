package com.example.treegrower

import android.content.pm.ApplicationInfo
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.example.treegrowthsimulation.math.Vector2
import org.example.treegrowthsimulation.simulation.GrowthEngine
import org.example.treegrowthsimulation.tree.Tree
import org.example.treegrowthsimulation.tree.TreeSpecies
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/** Time between growth steps when the tree grows after a level change. */
private const val GROWTH_STEP_MS = 160L

private val TWO_PI = (2 * PI).toFloat()

private val TextShadow = Shadow(Color.Black.copy(alpha = 0.35f), Offset(0f, 2f), 6f)

/**
 * The main screen: you look after one tree. Caring for it earns EXP; EXP raises its level;
 * a higher level means the tree has really grown and unlocks new leaf colours.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameScreen(onOpenStudio: () -> Unit, onOpenAccount: () -> Unit) {

    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val store = remember { GameStore(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    var game by remember { mutableStateOf(store.load()) }
    var sunU by rememberSaveable { mutableStateOf(DEFAULT_SUN_U) }
    var sunV by rememberSaveable { mutableStateOf(DEFAULT_SUN_V) }
    var hasDragged by rememberSaveable { mutableStateOf(false) }

    // The clock, only used to show how long until each action is ready
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }

    var levelUp by remember { mutableStateOf<Int?>(null) }
    var effectKind by remember { mutableStateOf(CareAction.WATER) }
    var sceneSize by remember { mutableStateOf(IntSize.Zero) }

    // 0 to 1 while a care effect plays; 1 means nothing is playing
    val effect = remember { Animatable(1f) }

    var tree by remember { mutableStateOf<Tree?>(null) }
    var light by remember { mutableStateOf<Vector2>(GrowthEngine.DEFAULT_LIGHT_DIRECTION) }

    // The tree is changed in place as it grows, so this counter tells the canvas to redraw
    var frame by remember { mutableIntStateOf(0) }

    // How many growth steps are on screen. -1 until the tree has been built once.
    var shownTicks by remember { mutableIntStateOf(-1) }

    val species = TreeSpecies.valueOf(game.speciesName)
    val targetTicks = growthTicks(game.exp, species)
    val fullTicks = fullGrowthTicks(species)

    // Test buttons only show in builds run from Android Studio
    val isDebug = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0

    val sunRadiusPx = with(density) { 20.dp.toPx() }
    val statusBarPx = WindowInsets.statusBars.getTop(density)
    val topReservedPx = statusBarPx + with(density) { 104.dp.toPx() }

    val geo = remember(sceneSize, topReservedPx, sunRadiusPx) {
        SceneGeometry(sceneSize.width.toFloat(), sceneSize.height.toFloat(), topReservedPx, sunRadiusPx)
    }

    val day = geo.dayFraction(sunV)

    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000L)
            now = System.currentTimeMillis()
        }
    }

    // Saves after every change
    LaunchedEffect(game) {
        store.save(game)
    }

    // Builds the tree for the current EXP. The same seed gives the same tree whether the engine
    // runs 20 steps or 50, so growing more only adds to what is already there.
    LaunchedEffect(game.planted, game.seed, game.speciesName, sunU, sunV, targetTicks) {

        if (!game.planted) return@LaunchedEffect

        val newLight = GrowthEngine.directionToLight(
            Vector2(0.0, 0.0),
            Vector2((sunU - 0.5f).toDouble(), (sunV - ROOT_V).toDouble() * 1.6)
        )

        val engine = GrowthEngine(game.seed, newLight)
        val grown = Tree(species, Vector2(400.0, 700.0))

        // The tree jumps to where it was before, and only new growth is shown slowly
        val start = if (shownTicks < 0) targetTicks else minOf(shownTicks, targetTicks)

        growSteps(engine, grown, start, fullTicks)
        grown.leaves.forEach { it.grow(1.0) }

        light = newLight
        tree = grown
        frame++

        for (step in start + 1..targetTicks) {
            delay(GROWTH_STEP_MS)
            engine.update(grown)
            grown.leaves.forEach { it.grow(0.35) }
            shownTicks = step
            frame++
        }

        if (targetTicks > start) {
            grown.leaves.forEach { it.grow(1.0) }
            frame++
        }

        shownTicks = targetTicks
    }

    fun showMessage(text: String) {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(text)
        }
    }

    fun receive(outcome: CareOutcome, label: String) {
        game = outcome.state
        showMessage("+" + outcome.gained + " EXP · " + label)

        if (outcome.levelAfter > outcome.levelBefore) {
            levelUp = outcome.levelAfter
        }
    }

    fun doCare(action: CareAction) {

        val time = System.currentTimeMillis()
        val outcome = game.care(action, time) ?: return

        now = time
        effectKind = action

        scope.launch {
            effect.snapTo(0f)
            effect.animateTo(1f, tween(1500))
        }

        receive(outcome, action.label)
    }

    fun doCheckIn() {

        val time = System.currentTimeMillis()
        val outcome = game.checkIn(time) ?: return

        now = time
        receive(outcome, "Daily check-in")
    }

    fun debugAddExp(amount: Int) {

        val before = game.level
        val next = game.copy(exp = game.exp + amount)

        game = next

        if (next.level > before) {
            levelUp = next.level
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {

        Column(modifier = Modifier.fillMaxSize()) {

            // The scene. Layers from back to front: backdrop, tree, care effect, sun.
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
                                }
                            }
                        )
                    }
            ) {

                BackdropLayer(geo, sunU, sunV, day, light, species.initialThickness)

                TreeLayer(
                    geo, tree, light, day, { frame }, remember { TreeDrawer() },
                    skin = game.skin,
                    buds = true,
                    girth = girthFor(game.exp)
                )

                EffectLayer(geo, sunU, sunV, effectKind) { effect.value }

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
                GamePanel(
                    game = game,
                    now = now,
                    isDebug = isDebug,
                    onCare = { doCare(it) },
                    onCheckIn = { doCheckIn() },
                    onWear = { skin -> game = game.copy(leafSkin = skin.name) },
                    onDebugExp = { debugAddExp(100) },
                    onDebugReset = { game = game.copy(lastCare = emptyMap(), lastCheckInDay = -1L) }
                )
            }
        }

        StatusHeader(
            game = game,
            onOpenStudio = onOpenStudio,
            onOpenAccount = onOpenAccount,
            modifier = Modifier.align(Alignment.TopCenter)
        )

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 104.dp)
        )
    }

    if (!game.planted) {

        var treeName by remember { mutableStateOf("") }
        var picked by remember { mutableStateOf(TreeSpecies.OAK) }

        AlertDialog(
            onDismissRequest = {},
            title = { Text("Plant your seed") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text("Choose a tree and give it a name. You will look after it and watch it grow.")

                    OutlinedTextField(
                        value = treeName,
                        onValueChange = { treeName = it.take(20) },
                        label = { Text("Name") },
                        singleLine = true
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TreeSpecies.values().forEach { option ->
                            SpeciesCard(
                                species = option,
                                selected = option == picked,
                                onClick = { picked = option },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = treeName.isNotBlank(),
                    onClick = {
                        shownTicks = -1
                        game = GameState(
                            planted = true,
                            name = treeName.trim(),
                            speciesName = picked.name,
                            seed = pickNiceSeed(picked)
                        )
                    }
                ) {
                    Text("Plant")
                }
            }
        )
    }

    levelUp?.let { reached ->

        val unlocked = skinsUnlockedAt(reached)

        val unlockedText = if (unlocked.isEmpty()) {
            ""
        } else {
            " New in your wardrobe: " + unlocked.joinToString { it.label + " leaves" } + "."
        }

        AlertDialog(
            onDismissRequest = { levelUp = null },
            title = { Text("Level " + reached + "!") },
            text = {
                Text(game.name + " is now a " + stageName(reached).lowercase() + "." + unlockedText)
            },
            confirmButton = {
                TextButton(onClick = { levelUp = null }) {
                    Text("Nice!")
                }
            }
        )
    }
}

/** Runs the engine for a number of steps. At full growth it simply runs to the end. */
private fun growSteps(engine: GrowthEngine, tree: Tree, steps: Int, fullTicks: Int) {

    if (steps >= fullTicks) {
        engine.growFully(tree)
        return
    }

    for (i in 0 until steps) {
        if (!engine.update(tree)) break
    }
}

/** The tree's name, its level and how far to the next one, over the sky. */
@Composable
private fun StatusHeader(
    game: GameState,
    onOpenStudio: () -> Unit,
    onOpenAccount: () -> Unit,
    modifier: Modifier = Modifier
) {

    Column(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (game.planted) game.name else "Tree Grower",
                style = MaterialTheme.typography.titleLarge.copy(shadow = TextShadow),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassPill(text = "Partner", onClick = onOpenAccount)
                GlassPill(text = "Studio", onClick = onOpenStudio)
            }
        }

        if (game.planted) {

            val level = game.level
            val expLabel = if (level >= MAX_LEVEL) "MAX" else
                (game.exp - expForLevel(level)).toString() + " / " + (expForLevel(level + 1) - expForLevel(level))

            Spacer(Modifier.height(6.dp))

            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {

                Text(
                    text = "Lv " + level + " · " + stageName(level),
                    style = MaterialTheme.typography.labelLarge.copy(shadow = TextShadow),
                    color = Color.White
                )

                Spacer(Modifier.width(10.dp))

                LinearProgressIndicator(
                    progress = { levelProgress(game.exp) },
                    modifier = Modifier
                        .weight(1f)
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = Color(0xFFFFE066),
                    trackColor = Color.White.copy(alpha = 0.3f)
                )

                Spacer(Modifier.width(10.dp))

                Text(
                    text = expLabel,
                    style = MaterialTheme.typography.labelMedium.copy(shadow = TextShadow),
                    color = Color.White
                )
            }
        }
    }
}

/** Care buttons, the daily check-in and the wardrobe. */
@Composable
private fun GamePanel(
    game: GameState,
    now: Long,
    isDebug: Boolean,
    onCare: (CareAction) -> Unit,
    onCheckIn: () -> Unit,
    onWear: (LeafSkin) -> Unit,
    onDebugExp: () -> Unit,
    onDebugReset: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 16.dp
    ) {
        Column(
            modifier = Modifier
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CareAction.values().forEach { action ->
                    CareButton(
                        action = action,
                        remainingMs = game.remainingMs(action, now),
                        onClick = { onCare(action) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (game.canCheckIn(now)) {
                FilledTonalButton(onClick = onCheckIn, modifier = Modifier.fillMaxWidth()) {
                    Text("Daily check-in  +" + game.nextCheckInGain(now) + " EXP")
                }
            } else {
                Text(
                    text = "Checked in today · " + game.currentStreak(now) + " day streak",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(text = "Wardrobe", style = MaterialTheme.typography.labelLarge)

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LeafSkin.values().forEach { skin ->

                    val unlocked = game.level >= skin.unlockLevel

                    FilterChip(
                        selected = unlocked && game.skin == skin,
                        onClick = { if (unlocked) onWear(skin) },
                        enabled = unlocked,
                        label = {
                            Text(if (unlocked) skin.label else skin.label + " · Lv " + skin.unlockLevel)
                        }
                    )
                }
            }

            if (isDebug) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = onDebugExp) { Text("Test: +100 EXP") }
                    TextButton(onClick = onDebugReset) { Text("Test: reset timers") }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CareButton(
    action: CareAction,
    remainingMs: Long,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ready = remainingMs <= 0L
    val colors = MaterialTheme.colorScheme

    Surface(
        onClick = onClick,
        enabled = ready,
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = if (ready) colors.primaryContainer else colors.surfaceVariant
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .alpha(if (ready) 1f else 0.6f)
                .padding(horizontal = 6.dp, vertical = 10.dp)
        ) {
            CareGlyph(action, Modifier.size(30.dp))
            Spacer(Modifier.height(2.dp))
            Text(
                text = action.label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = if (ready) "+" + action.exp + " EXP" else formatRemaining(remainingMs),
                style = MaterialTheme.typography.labelSmall
            )
        }
    }
}

/** "3h 12m", or "45m" when under an hour. Rounds up, so it never shows 0m while waiting. */
private fun formatRemaining(ms: Long): String {

    val totalMinutes = (ms + 59_999L) / 60_000L
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60

    return if (hours > 0) hours.toString() + "h " + minutes + "m" else minutes.toString() + "m"
}

/** A small drawn icon for each care action: a drop, a sun and a sprout. */
@Composable
private fun CareGlyph(action: CareAction, modifier: Modifier = Modifier) {

    val path = remember { Path() }

    Canvas(modifier = modifier) {

        val w = size.width
        val h = size.height

        when (action) {

            CareAction.WATER -> {
                path.reset()
                path.moveTo(w / 2, h * 0.06f)
                path.cubicTo(w * 0.95f, h * 0.55f, w * 0.80f, h * 0.94f, w / 2, h * 0.94f)
                path.cubicTo(w * 0.20f, h * 0.94f, w * 0.05f, h * 0.55f, w / 2, h * 0.06f)
                path.close()
                drawPath(path, Color(0xFF4A9BE0))
                drawCircle(Color.White.copy(alpha = 0.55f), radius = w * 0.07f, center = Offset(w * 0.40f, h * 0.62f))
            }

            CareAction.SUN -> {
                val center = Offset(w / 2, h / 2)

                for (i in 0 until 8) {
                    val angle = i * TWO_PI / 8
                    drawLine(
                        color = Color(0xFFFFB300),
                        start = Offset(center.x + cos(angle) * w * 0.34f, center.y + sin(angle) * w * 0.34f),
                        end = Offset(center.x + cos(angle) * w * 0.48f, center.y + sin(angle) * w * 0.48f),
                        strokeWidth = w * 0.07f,
                        cap = StrokeCap.Round
                    )
                }

                drawCircle(Color(0xFFFFC107), radius = w * 0.24f, center = center)
            }

            CareAction.FEED -> {
                drawLine(
                    color = Color(0xFF7A5236),
                    start = Offset(w / 2, h * 0.95f),
                    end = Offset(w / 2, h * 0.50f),
                    strokeWidth = w * 0.08f,
                    cap = StrokeCap.Round
                )

                path.reset()
                path.moveTo(w / 2, h * 0.58f)
                path.quadraticBezierTo(w * 0.08f, h * 0.55f, w * 0.12f, h * 0.20f)
                path.quadraticBezierTo(w * 0.55f, h * 0.25f, w / 2, h * 0.58f)
                path.close()
                drawPath(path, Color(0xFF4FA35B))

                path.reset()
                path.moveTo(w / 2, h * 0.50f)
                path.quadraticBezierTo(w * 0.92f, h * 0.47f, w * 0.88f, h * 0.12f)
                path.quadraticBezierTo(w * 0.45f, h * 0.17f, w / 2, h * 0.50f)
                path.close()
                drawPath(path, Color(0xFF6BBF6E))
            }
        }
    }
}

/** Drops, sunshine or sparkles that play for a moment after a care action. */
@Composable
private fun EffectLayer(
    geo: SceneGeometry,
    sunU: Float,
    sunV: Float,
    kind: CareAction,
    progress: () -> Float
) {
    Canvas(modifier = Modifier.fillMaxSize()) {

        val p = progress()

        if (p >= 1f || geo.width <= 0f) return@Canvas

        when (kind) {
            CareAction.WATER -> drawRain(geo, p)
            CareAction.SUN -> drawSunBurst(geo.sunCenter(sunU, sunV), p)
            CareAction.FEED -> drawSparkles(geo, p)
        }
    }
}

private fun DrawScope.drawRain(geo: SceneGeometry, p: Float) {

    val startY = -20.dp.toPx()
    val endY = geo.rootY - 300f * geo.scale

    for (i in 0 until 28) {

        // Fixed numbers, so each drop has its own place and timing
        val delayFraction = ((i * 7919) % 97) / 97f
        val x = geo.rootX + (((i * 31) % 13) / 13f - 0.5f) * geo.width * 0.7f
        val local = ((p - delayFraction * 0.35f) / 0.6f).coerceIn(0f, 1f)

        if (local <= 0f || local >= 1f) continue

        val y = startY + (endY - startY) * local

        drawLine(
            color = Color(0xFF5BA8E8).copy(alpha = sin(local * PI.toFloat())),
            start = Offset(x, y),
            end = Offset(x, y + 14.dp.toPx()),
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawSunBurst(center: Offset, p: Float) {

    val radius = 24.dp.toPx() + 140.dp.toPx() * p
    val fade = 1f - p

    drawCircle(Color(0xFFFFD54F).copy(alpha = 0.45f * fade), radius = radius, center = center)

    for (i in 0 until 10) {

        val angle = i * TWO_PI / 10 + p * 0.8f

        drawLine(
            color = Color(0xFFFFE082).copy(alpha = 0.8f * fade),
            start = Offset(center.x + cos(angle) * radius * 0.6f, center.y + sin(angle) * radius * 0.6f),
            end = Offset(center.x + cos(angle) * radius * 1.1f, center.y + sin(angle) * radius * 1.1f),
            strokeWidth = 3.dp.toPx(),
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawSparkles(geo: SceneGeometry, p: Float) {

    for (i in 0 until 20) {

        val h = ((i * 7919) % 89) / 89f
        val x = geo.rootX + (((i * 17) % 11) / 11f - 0.5f) * 90.dp.toPx()
        val rise = (0.35f + 0.65f * h) * 260.dp.toPx()
        val local = ((p - h * 0.3f) / 0.7f).coerceIn(0f, 1f)

        if (local <= 0f || local >= 1f) continue

        drawCircle(
            color = Color(0xFFB8E986).copy(alpha = sin(local * PI.toFloat())),
            radius = (2.5f + 3f * h).dp.toPx(),
            center = Offset(x + sin(local * 6f + i) * 8.dp.toPx(), geo.rootY - rise * local)
        )
    }
}
