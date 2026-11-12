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

    private static final int MAX_DEPTH = 40;

    /** Where the sun (light source) is. Screen y points down, so up is negative y. */
    private static final Vector2 LIGHT_DIRECTION = new Vector2(0, -1);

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

    /** Drives the branch shape. */
    private final Random random;

    /**
     * Drives the leaves. It is separate so that changing leaf settings never
     * changes the shape of the tree a given seed produces.
     */
    private final Random leafRandom;

    /** Uses a fresh random seed. Read it back with getSeed() to reproduce the tree. */
    public GrowthEngine() {
        this(System.nanoTime());
    }

    public GrowthEngine(long seed) {
        this.seed = seed;
        this.random = new Random(seed);
        this.leafRandom = new Random(seed ^ 0x9E3779B97F4A7C15L);
    }

    public long getSeed() {
        return seed;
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

    private void growBranches(Tree tree) {

        TreeSpecies species = tree.getSpecies();
        List<Branch> nextGrowingTips = new ArrayList<>();

        for (Branch branch : tree.getGrowingTips()) {

            if (branch.getDepth() >= MAX_DEPTH) {
                continue;
            }

            Vector2 start = branch.getEnd();

            double length = species.getSegmentLength() * Math.pow(0.95, branch.getDepth());
            double thickness = branch.getThickness() * 0.89;

            Branch branchOg = branch.getOg() != null
                    ? branch.getOg()
                    : branch;

            // Trunk stays mostly vertical, smaller branches may curve more sideways
            double turn = branchOg == tree.getTrunk()
                    ? random.nextDouble(-8, 8)
                    : random.nextDouble(-25, 25);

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
                    branch.getActualDepth()
            );

            continuation.setOg(branchOg);

            tree.getBranches().add(continuation);
            branch.addChild(continuation);
            nextGrowingTips.add(continuation);

            addLeaves(tree, continuation);

            // For the trunk, depth is the same as the number of trunk segments so far
            boolean isTrunkNotMinor =
                    branchOg != tree.getTrunk() || branch.getDepth() > 12;

            double branchingProbability =
                    species.getBranchingProbability()
                            * Math.pow(0.998, branch.getDepth());

            if (random.nextDouble() < branchingProbability
                    && isTrunkNotMinor && branch.getActualDepth() < 5) {

                // Randomly choose left or right
                double sideAngle = 65 + random.nextDouble(0, 50);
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
                        branch.getActualDepth() + 1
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
                .add(LIGHT_DIRECTION.multiply(pull))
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
        if (branch.getDepth() >= MAX_DEPTH) {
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