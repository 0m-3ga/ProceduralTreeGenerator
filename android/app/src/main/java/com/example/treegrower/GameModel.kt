package com.example.treegrower

import org.example.treegrowthsimulation.math.Vector2
import org.example.treegrowthsimulation.simulation.GrowthEngine
import org.example.treegrowthsimulation.tree.Tree
import org.example.treegrowthsimulation.tree.TreeSpecies
import java.time.Instant
import java.time.ZoneId
import kotlin.math.roundToInt

// The rules of the game. Nothing here draws anything or touches the phone, so it is easy to
// change and to test. The saved state is a handful of plain values, which is also what will
// be shared between two players later.

private const val MINUTE = 60_000L
private const val HOUR = 60 * MINUTE

const val MAX_LEVEL = 10

/** Things you can do to care for the tree. Each gives EXP and then needs a rest. */
enum class CareAction(val label: String, val exp: Int, val cooldownMs: Long) {
    WATER("Water", 15, 4 * HOUR),
    SUN("Sunshine", 15, 6 * HOUR),
    FEED("Feed", 25, 12 * HOUR)
}

/** Colours for the leaves. The first is the species' own green; the others are unlocked. */
enum class LeafSkin(val label: String, val unlockLevel: Int) {
    NATURAL("Natural", 1),
    GOLDEN("Golden", 2),
    AUTUMN("Autumn", 3),
    BLOSSOM("Blossom", 5),
    FROST("Frost", 8);

    // Each leaf has a shade from 0 to 1, which picks its colour within the skin
    fun hue(baseHue: Double, shade: Double): Double = when (this) {
        NATURAL -> baseHue + (shade - 0.5) * 14
        GOLDEN -> 44 + (shade - 0.5) * 10
        AUTUMN -> 8 + 40 * shade
        BLOSSOM -> 335 + (shade - 0.5) * 14
        FROST -> 195 + (shade - 0.5) * 16
    }

    fun saturation(shade: Double): Double = when (this) {
        NATURAL -> 0.65
        GOLDEN -> 0.85 - 0.10 * shade
        AUTUMN -> 0.85
        BLOSSOM -> 0.28 + 0.22 * (1 - shade)
        FROST -> 0.22 + 0.18 * (1 - shade)
    }

    fun value(shade: Double): Double = when (this) {
        NATURAL -> 0.30 + 0.35 * shade
        GOLDEN -> 0.62 + 0.33 * shade
        AUTUMN -> 0.55 + 0.35 * shade
        BLOSSOM -> 0.80 + 0.17 * shade
        FROST -> 0.70 + 0.28 * shade
    }
}

/** Total EXP needed to reach a level. Level 1 is 0; level 10 is 5400, about five weeks of care. */
fun expForLevel(level: Int): Int = 60 * level * (level - 1)

fun levelFor(exp: Int): Int {

    var level = 1

    while (level < MAX_LEVEL && exp >= expForLevel(level + 1)) {
        level++
    }

    return level
}

/** How far through the current level, from 0 to 1. At the top level it stays 1. */
fun levelProgress(exp: Int): Float {

    val level = levelFor(exp)

    if (level >= MAX_LEVEL) {
        return 1f
    }

    val start = expForLevel(level)
    val end = expForLevel(level + 1)

    return ((exp - start).toFloat() / (end - start)).coerceIn(0f, 1f)
}

fun stageName(level: Int): String = when {
    level <= 2 -> "Seedling"
    level <= 4 -> "Sapling"
    level <= 6 -> "Young tree"
    level <= 9 -> "Mature tree"
    else -> "Ancient tree"
}

/** How much of its life's growth the tree has done at the start of each level. */
private val GROWTH_BY_LEVEL = doubleArrayOf(0.14, 0.23, 0.32, 0.41, 0.50, 0.59, 0.70, 0.82, 0.93, 1.0)

/** From 0 to 1, rising a little with every bit of EXP and reaching 1 at the top level. */
fun growthFraction(exp: Int): Double {

    val level = levelFor(exp)
    val from = GROWTH_BY_LEVEL[level - 1]

    if (level >= MAX_LEVEL) {
        return from
    }

    val to = GROWTH_BY_LEVEL[level]

    return from + (to - from) * levelProgress(exp)
}

/**
 * How many growth steps the engine runs for this tree. Stopping the engine early gives a
 * real younger tree, and the same seed always gives the same tree at the same step.
 * The extra 10 steps let the last leaves unfold.
 */
fun fullGrowthTicks(species: TreeSpecies): Int = species.maxDepth + 10

fun growthTicks(exp: Int, species: TreeSpecies): Int =
    (growthFraction(exp) * fullGrowthTicks(species)).roundToInt()

/** A young trunk is slimmer: 30% as thick at the start, full thickness when grown. */
fun girthFor(exp: Int): Double = 0.30 + 0.70 * growthFraction(exp)

fun skinsUnlockedAt(level: Int): List<LeafSkin> = LeafSkin.values().filter { it.unlockLevel == level }

/** The whole saved game. Plain values only, so it is easy to save and later to share. */
data class GameState(
    val planted: Boolean = false,
    val name: String = "",
    val speciesName: String = TreeSpecies.OAK.name,
    val seed: Long = 0L,
    val exp: Int = 0,

    /** When each care action was last done, by action name, in milliseconds. */
    val lastCare: Map<String, Long> = emptyMap(),

    val streak: Int = 0,
    val lastCheckInDay: Long = -1L,
    val leafSkin: String = LeafSkin.NATURAL.name
) {
    val level: Int get() = levelFor(exp)

    val skin: LeafSkin
        get() = LeafSkin.values().firstOrNull { it.name == leafSkin } ?: LeafSkin.NATURAL

    /** How long until the action can be done again; 0 means it is ready now. */
    fun remainingMs(action: CareAction, now: Long): Long {
        val last = lastCare[action.name] ?: return 0L
        return maxOf(0L, last + action.cooldownMs - now)
    }
}

/** What happened when the player did something, so the screen can react to a level up. */
class CareOutcome(
    val state: GameState,
    val gained: Int,
    val levelBefore: Int,
    val levelAfter: Int
)

/** Null if the action is still resting. */
fun GameState.care(action: CareAction, now: Long): CareOutcome? {

    if (remainingMs(action, now) > 0L) {
        return null
    }

    val updated = copy(exp = exp + action.exp, lastCare = lastCare + (action.name to now))

    return CareOutcome(updated, action.exp, level, updated.level)
}

/** The day number in the phone's own time zone, so a new day starts at local midnight. */
private fun dayOf(now: Long): Long =
    Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()

fun GameState.canCheckIn(now: Long): Boolean = dayOf(now) != lastCheckInDay

/** The streak as it stands today: it is lost if yesterday was missed. */
fun GameState.currentStreak(now: Long): Int = if (lastCheckInDay >= dayOf(now) - 1) streak else 0

/** 20 EXP, plus 5 for each day in a row, up to 50 on the seventh day. */
fun GameState.nextCheckInGain(now: Long): Int = 20 + 5 * minOf(currentStreak(now), 6)

/** Null if already done today. */
fun GameState.checkIn(now: Long): CareOutcome? {

    if (!canCheckIn(now)) {
        return null
    }

    val gained = nextCheckInGain(now)
    val updated = copy(
        exp = exp + gained,
        streak = currentStreak(now) + 1,
        lastCheckInDay = dayOf(now)
    )

    return CareOutcome(updated, gained, level, updated.level)
}

/**
 * Picks a seed for a new tree. A completely random seed can make a very sparse tree,
 * which would be a sad pet, so this tries a few and keeps one with a healthy crown.
 */
fun pickNiceSeed(species: TreeSpecies): Long {

    var candidate = GrowthEngine.newSeed()

    for (attempt in 0 until 12) {

        candidate = GrowthEngine.newSeed() + attempt * 7919L

        val tree = Tree(species, Vector2(400.0, 700.0))
        GrowthEngine(candidate).growFully(tree)

        if (tree.branches.size in 450..1600 && tree.leaves.size >= 300) {
            return candidate
        }
    }

    return candidate
}
