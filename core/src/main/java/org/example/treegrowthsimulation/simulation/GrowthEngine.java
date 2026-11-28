package org.example.treegrowthsimulation.simulation;

import org.example.treegrowthsimulation.math.Vector2;
import org.example.treegrowthsimulation.tree.Branch;
import org.example.treegrowthsimulation.tree.Leaf;
import org.example.treegrowthsimulation.tree.Tree;
import org.example.treegrowthsimulation.tree.TreeSpecies;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class GrowthEngine {

    /** Straight up. Screen y points down, so up is negative y. */
    public static final Vector2 DEFAULT_LIGHT_DIRECTION = new Vector2(0, -1);

    /**
     * How much of a species' lightAttraction is applied to each new segment.
     * A segment is bent toward the light by (lightAttraction * this) of the way.
     */
    private static final double PHOTOTROPISM_STRENGTH = 0.4;

    /** Only branches thinner than this fraction of the trunk get leaves. */
    private static final double LEAF_THICKNESS_RATIO = 0.1;

    /** Chance that a thin segment grows any leaves at all. Lower = sparser canopy. */
    private static final double LEAF_CHANCE = 0.5;

    /** Chance that a thin segment grows a second leaf on the opposite side. */
    private static final double SECOND_LEAF_CHANCE = 0.4;

    /** How much a leaf unfolds each update (1.0 = fully grown). */
    private static final double LEAF_GROWTH_PER_UPDATE = 0.08;

    private final long seed;

    /**
     * Unit vector pointing from the tree toward the sun. It is an input like the seed:
     * the same seed with the same light direction always gives the same tree.
     */
    private final Vector2 lightDirection;

    /** Drives the branch shape. */
    private final Random random;

    /**
     * Drives the leaves. It is separate so that changing leaf settings never
     * changes the shape of the tree a given seed produces.
     */
    private final Random leafRandom;

    /** Drives the bark texture. Separate for the same reason as leafRandom. */
    private final Random textureRandom;

    /** Uses a fresh random seed and the sun straight overhead. */
    public GrowthEngine() {
        this(newSeed());
    }

    public GrowthEngine(long seed) {
        this(seed, DEFAULT_LIGHT_DIRECTION);
    }

    /** Uses a fresh random seed. Read it back with getSeed() to reproduce the tree. */
    public GrowthEngine(Vector2 lightDirection) {
        this(newSeed(), lightDirection);
    }

    public GrowthEngine(long seed, Vector2 lightDirection) {
        this.seed = seed;
        this.lightDirection = lightDirection.normalize();
        this.random = new Random(seed);
        this.leafRandom = new Random(seed ^ 0x9E3779B97F4A7C15L);
        this.textureRandom = new Random(seed ^ 0xC2B2AE3D27D4EB4FL);
    }

    /**
     * A random number from min up to (not including) max. It does the same arithmetic as
     * Random.nextDouble(min, max), which older Android versions do not have, so every
     * seed still gives exactly the same tree.
     */
    private static double nextDouble(Random random, double min, double max) {
        return random.nextDouble() * (max - min) + min;
    }

    /** The one place a random seed is chosen, so every UI picks seeds the same way. */
    public static long newSeed() {
        return System.nanoTime();
    }

    /**
     * The light never tilts further than this from straight up. A lower sun makes the
     * trunk lean toward it, and past about 60 degrees some trees leave an 800 px canvas.
     */
    public static final double MAX_LIGHT_TILT_DEGREES = 50;

    /**
     * Turns the sun's position into a light direction, as seen from the tree's root.
     * Dragging the sun past the tilt limit has no further effect on the tree.
     */
    public static Vector2 directionToLight(Vector2 treeRoot, Vector2 sunPosition) {

        Vector2 toSun = sunPosition.subtract(treeRoot);

        // Angle away from straight up: positive = right, negative = left
        double tilt = Math.toDegrees(Math.atan2(toSun.getX(), -toSun.getY()));
        tilt = Math.max(-MAX_LIGHT_TILT_DEGREES, Math.min(MAX_LIGHT_TILT_DEGREES, tilt));

        double radians = Math.toRadians(tilt);

        return new Vector2(Math.sin(radians), -Math.cos(radians));
    }

    public long getSeed() {
        return seed;
    }

    public Vector2 getLightDirection() {
        return lightDirection;
    }

    /**
     * Advances the tree by one step.
     *
     * @return true while the tree is still changing (branches growing or leaves
     *         unfolding), false once it is finished and can stop being redrawn.
     */
    public boolean update(Tree tree) {
        growBranches(tree);
        boolean leavesStillGrowing = growLeaves(tree);

        return !tree.getGrowingTips().isEmpty() || leavesStillGrowing;
    }

    /**
     * Runs update() until the tree is finished. It always ends, because every branch
     * stops at the species' maxDepth and every leaf stops once fully unfolded.
     * Use it to show a finished tree at once, for example while the light is dragged.
     */
    public void growFully(Tree tree) {
        while (update(tree)) {
            // Keep stepping until nothing is changing any more
        }
    }

    private void growBranches(Tree tree) {

        TreeSpecies species = tree.getSpecies();
        List<Branch> nextGrowingTips = new ArrayList<>();

        for (Branch branch : tree.getGrowingTips()) {

            if (branch.getDepth() >= species.getMaxDepth()) {
                continue;
            }

            Vector2 start = branch.getEnd();

            double length = species.getSegmentLength() * Math.pow(0.95, branch.getDepth());
            double thickness = branch.getThickness() * Branch.THICKNESS_DECAY;

            Branch branchOg = branch.getOg() != null
                    ? branch.getOg()
                    : branch;

            // Trunk stays mostly vertical, smaller branches may curve more sideways
            double turn = branchOg == tree.getTrunk()
                    ? nextDouble(random, -8, 8)
                    : nextDouble(random, -25, 25);

            Vector2 continuationDirection = steerTowardLight(
                    branch.getDirection().rotate(turn).normalize(),
                    species.getLightAttraction()
            );

            Branch continuation = new Branch(
                    start,
                    continuationDirection,
                    length,
                    thickness,
                    branch,
                    branch.getDepth() + 1,
                    branch.getActualDepth(),
                    textureRandom.nextDouble()
            );

            continuation.setOg(branchOg);

            tree.getBranches().add(continuation);
            branch.addChild(continuation);
            nextGrowingTips.add(continuation);

            addLeaves(tree, continuation);

            // For the trunk, depth is the same as the number of trunk segments so far
            boolean isTrunkNotMinor =
                    branchOg != tree.getTrunk()
                            || branch.getDepth() > species.getTrunkBareSegments();

            // Decays with depth so the crown thins out instead of exploding
            double branchingProbability =
                    species.getBranchingProbability()
                            * Math.pow(species.getBranchingDecay(), branch.getDepth());

            // The tip cap is a safety net so that no seed can grow a huge tree.
            // The random number below is still drawn first, as before the cap existed.
            boolean canSprout = isTrunkNotMinor
                    && branch.getActualDepth() < species.getMaxBranchGenerations()
                    && nextGrowingTips.size() < species.getMaxTips();

            if (random.nextDouble() < branchingProbability && canSprout) {

                // Randomly choose left or right
                double sideAngle = species.getSideAngleMin()
                        + nextDouble(random, 0, species.getSideAngleMax() - species.getSideAngleMin());
                if (random.nextBoolean()) {
                    sideAngle = -sideAngle;
                }

                // Not steered toward the light here: the side branch leaves at a wide
                // angle and then curves upward over the next few segments.
                Vector2 sideDirection = keepUpward(
                        branch.getDirection().rotate(sideAngle).normalize()
                );

                Branch sideBranch = new Branch(
                        start,
                        sideDirection,
                        length,
                        thickness,
                        branch,
                        branch.getDepth() + 1,
                        branch.getActualDepth() + 1,
                        textureRandom.nextDouble()
                );

                sideBranch.setOg(sideBranch);

                branch.addChild(sideBranch);
                tree.getBranches().add(sideBranch);
                nextGrowingTips.add(sideBranch);

                addLeaves(tree, sideBranch);
            }
        }

        tree.getGrowingTips().clear();
        tree.getGrowingTips().addAll(nextGrowingTips);
    }

    /**
     * Bends a direction toward the light. The pull is applied every segment, so
     * a branch that starts out horizontal curves upward over several segments.
     */
    private Vector2 steerTowardLight(Vector2 direction, double lightAttraction) {

        double pull = lightAttraction * PHOTOTROPISM_STRENGTH;

        Vector2 bent = direction.multiply(1 - pull)
                .add(lightDirection.multiply(pull))
                .normalize();

        return keepUpward(bent);
    }

    /** Prevents branches from growing downward. */
    private Vector2 keepUpward(Vector2 direction) {

        if (direction.getY() > 0) {
            return new Vector2(
                    direction.getX(),
                    -Math.abs(direction.getY())
            ).normalize();
        }

        return direction;
    }

    /**
     * Leaves only grow on thin, young branches. Each segment gets one leaf, sometimes
     * a second on the opposite side, and the very end of a twig gets a leaf pointing
     * straight along it.
     */
    private void addLeaves(Tree tree, Branch branch) {

        TreeSpecies species = tree.getSpecies();

        if (branch.getThickness() > species.getInitialThickness() * LEAF_THICKNESS_RATIO) {
            return;
        }

        double branchAngle = branch.getDirection().angle();

        // The very end of a twig always gets a leaf pointing straight along it
        if (branch.getDepth() >= species.getMaxDepth()) {
            tree.getLeaves().add(createLeaf(species, branch.getEnd(), branchAngle));
        }

        if (leafRandom.nextDouble() >= LEAF_CHANCE) {
            return;
        }

        // Leaves attach somewhere along the second half of the segment
        Vector2 attachPoint = branch.getStart().add(
                branch.getDirection().multiply(branch.getLength() * (0.5 + 0.5 * leafRandom.nextDouble()))
        );

        double side = leafRandom.nextBoolean() ? 1 : -1;

        tree.getLeaves().add(createLeaf(species, attachPoint, branchAngle + side * leafSpread()));

        if (leafRandom.nextDouble() < SECOND_LEAF_CHANCE) {
            tree.getLeaves().add(createLeaf(species, attachPoint, branchAngle - side * leafSpread()));
        }
    }

    /** How far a leaf points away from its branch, in degrees. */
    private double leafSpread() {
        return 35 + leafRandom.nextDouble() * 35;
    }

    private Leaf createLeaf(TreeSpecies species, Vector2 position, double angle) {
        double size = species.getLeafSize() * (0.75 + leafRandom.nextDouble() * 0.5);

        return new Leaf(position, angle, size, leafRandom.nextDouble());
    }

    private boolean growLeaves(Tree tree) {

        boolean anyStillGrowing = false;

        for (Leaf leaf : tree.getLeaves()) {
            if (!leaf.isFullyGrown()) {
                leaf.grow(LEAF_GROWTH_PER_UPDATE);
                anyStillGrowing = true;
            }
        }

        return anyStillGrowing;
    }
}