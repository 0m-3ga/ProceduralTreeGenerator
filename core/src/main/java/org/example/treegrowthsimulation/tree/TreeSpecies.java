package org.example.treegrowthsimulation.tree;

public enum TreeSpecies {

    //   segmentLength, initialThickness, lightAttraction, branchingProbability,
    //   branchingDecay, maxBranchGenerations, maxTips,
    //   sideAngleMin, sideAngleMax, trunkBareSegments, maxDepth,
    //   leafSize, leafHue, leafShape,
    //   barkHue, barkSaturation, barkBrightness
    OAK(30, 40, 0.3, 0.35, 0.985, 4, 60, 65, 115, 12, 40,
            11, 105, LeafShape.LOBED, 28, 0.50, 0.36),

    // Tall and narrow: a strong pull toward the light turns side branches upward fast
    PINE(28, 36, 0.9, 0.6, 0.97, 2, 70, 75, 105, 6, 40,
            11, 140, LeafShape.NEEDLE, 16, 0.55, 0.42),

    // Low and wide: forks early, barely follows the light, wide side-branch angles
    WILLOW(24, 44, 0.06, 0.4, 0.96, 4, 35, 50, 125, 3, 34,
            14, 80, LeafShape.NARROW, 40, 0.28, 0.45);

    private final double segmentLength;
    private final double initialThickness;
    private final double lightAttraction;
    private final double branchingProbability;
    private final double branchingDecay;
    private final int maxBranchGenerations;
    private final int maxTips;
    private final double sideAngleMin;
    private final double sideAngleMax;
    private final int trunkBareSegments;
    private final int maxDepth;
    private final double leafSize;
    private final double leafHue;
    private final LeafShape leafShape;
    private final double barkHue;
    private final double barkSaturation;
    private final double barkBrightness;

    TreeSpecies(
            double segmentLength,
            double initialThickness,
            double lightAttraction,
            double branchingProbability,
            double branchingDecay,
            int maxBranchGenerations,
            int maxTips,
            double sideAngleMin,
            double sideAngleMax,
            int trunkBareSegments,
            int maxDepth,
            double leafSize,
            double leafHue,
            LeafShape leafShape,
            double barkHue,
            double barkSaturation,
            double barkBrightness
    ) {
        this.segmentLength = segmentLength;
        this.initialThickness = initialThickness;
        this.lightAttraction = lightAttraction;
        this.branchingProbability = branchingProbability;
        this.branchingDecay = branchingDecay;
        this.maxBranchGenerations = maxBranchGenerations;
        this.maxTips = maxTips;
        this.sideAngleMin = sideAngleMin;
        this.sideAngleMax = sideAngleMax;
        this.trunkBareSegments = trunkBareSegments;
        this.maxDepth = maxDepth;
        this.leafSize = leafSize;
        this.leafHue = leafHue;
        this.leafShape = leafShape;
        this.barkHue = barkHue;
        this.barkSaturation = barkSaturation;
        this.barkBrightness = barkBrightness;
    }

    public double getSegmentLength() {
        return segmentLength;
    }

    public double getInitialThickness() {
        return initialThickness;
    }

    /** 0 = branches ignore the light, 1 = branches bend toward it as hard as possible. */
    public double getLightAttraction() {
        return lightAttraction;
    }

    public double getBranchingProbability() {
        return branchingProbability;
    }

    /**
     * Branching chance is multiplied by this once per depth level, so side branches
     * become rarer higher up. 1 = no decay; smaller values thin the crown out faster.
     */
    public double getBranchingDecay() {
        return branchingDecay;
    }

    /** How many side-branch generations are allowed (the trunk is generation 0). */
    public int getMaxBranchGenerations() {
        return maxBranchGenerations;
    }

    /** No new side branches sprout once this many tips are already growing next tick. */
    public int getMaxTips() {
        return maxTips;
    }

    /** Smallest angle, in degrees, between a side branch and the branch it leaves. */
    public double getSideAngleMin() {
        return sideAngleMin;
    }

    /** Largest angle, in degrees, between a side branch and the branch it leaves. */
    public double getSideAngleMax() {
        return sideAngleMax;
    }

    /** The trunk grows this many segments before it may sprout its first side branch. */
    public int getTrunkBareSegments() {
        return trunkBareSegments;
    }

    /** How many segments a branch can grow, counted from the base of the trunk. */
    public int getMaxDepth() {
        return maxDepth;
    }

    /** Length of a fully grown leaf, in pixels. */
    public double getLeafSize() {
        return leafSize;
    }

    /** Base leaf colour as a hue in degrees (about 120 is pure green). */
    public double getLeafHue() {
        return leafHue;
    }

    public LeafShape getLeafShape() {
        return leafShape;
    }

    /** Bark colour for the trunk, as hue in degrees. Thinner twigs are drawn lighter. */
    public double getBarkHue() {
        return barkHue;
    }

    public double getBarkSaturation() {
        return barkSaturation;
    }

    public double getBarkBrightness() {
        return barkBrightness;
    }
}