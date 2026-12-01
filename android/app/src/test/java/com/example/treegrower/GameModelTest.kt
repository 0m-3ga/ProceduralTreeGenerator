package com.example.treegrower

import org.example.treegrowthsimulation.tree.TreeSpecies
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Checks the game rules. They run on your computer, with no phone needed. */
class GameModelTest {

    private val day = 86_400_000L

    // Some moment in the middle of a day
    private val base = 1_700_000_000_000L

    @Test
    fun levelsFollowTheExpThresholds() {
        assertEquals(1, levelFor(0))
        assertEquals(1, levelFor(119))
        assertEquals(2, levelFor(120))
        assertEquals(10, levelFor(expForLevel(10)))
        assertEquals(10, levelFor(1_000_000))
    }

    @Test
    fun growthNeverGoesBackwardsAsExpRises() {

        for (species in TreeSpecies.values()) {

            var last = -1

            for (exp in 0..6000 step 5) {
                val ticks = growthTicks(exp, species)
                assertTrue("growth went backwards at $exp EXP", ticks >= last)
                last = ticks
            }
        }
    }

    @Test
    fun theTreeIsFullyGrownAtTheTopLevel() {

        for (species in TreeSpecies.values()) {
            assertEquals(fullGrowthTicks(species), growthTicks(expForLevel(MAX_LEVEL), species))
        }
    }

    @Test
    fun everyLevelMakesTheTreeGrow() {

        for (level in 1 until MAX_LEVEL) {
            val before = growthTicks(expForLevel(level), TreeSpecies.WILLOW)
            val after = growthTicks(expForLevel(level + 1), TreeSpecies.WILLOW)
            assertTrue("level " + (level + 1) + " should add growth", after > before)
        }
    }

    @Test
    fun careGivesExpThenNeedsARest() {

        val state = GameState(planted = true)
        val first = state.care(CareAction.WATER, base)

        assertNotNull(first)
        assertEquals(15, first!!.state.exp)

        // Straight away it is still resting
        assertNull(first.state.care(CareAction.WATER, base + 1000))

        // After its cooldown it works again
        val second = first.state.care(CareAction.WATER, base + CareAction.WATER.cooldownMs)
        assertEquals(30, second!!.state.exp)

        // Other actions are not affected by watering
        assertNotNull(first.state.care(CareAction.FEED, base + 1000))
    }

    @Test
    fun levelingUpIsReported() {

        val state = GameState(planted = true, exp = 110)
        val outcome = state.care(CareAction.WATER, base)!!

        assertEquals(1, outcome.levelBefore)
        assertEquals(2, outcome.levelAfter)
    }

    @Test
    fun checkInIsOncePerDayAndTheStreakGrows() {

        val state = GameState(planted = true)

        val first = state.checkIn(base)!!
        assertEquals(20, first.gained)
        assertEquals(1, first.state.streak)

        // Same day: nothing more to claim
        assertNull(first.state.checkIn(base + 1000))

        // Next day: the streak adds a bonus
        val second = first.state.checkIn(base + day)!!
        assertEquals(25, second.gained)
        assertEquals(2, second.state.streak)

        // Missing days breaks the streak
        val later = second.state.checkIn(base + 4 * day)!!
        assertEquals(20, later.gained)
        assertEquals(1, later.state.streak)
    }

    @Test
    fun skinsUnlockAtTheirLevel() {
        assertEquals(listOf(LeafSkin.GOLDEN), skinsUnlockedAt(2))
        assertEquals(listOf(LeafSkin.FROST), skinsUnlockedAt(8))
        assertTrue(skinsUnlockedAt(10).isEmpty())
    }
}
