package org.example.treegrowthsimulation.tree;

public enum TreeSpecies {

    //   segmentLength, initialThickness, lightAttraction, branchingProbability, leafSize, leafHue
    OAK(30, 40, 0.3, 0.35, 11, 105);

    private final double segmentLength;
    private final double initialThickness;
    private final double lightAttraction;
    private final double branchingProbability;
    private final double leafSize;
    private final double leafHue;

    TreeSpecies(
            double segmentLength,
            double initialThickness,
            double lightAttraction,
            double branchingProbability,
            double leafSize,
            double leafHue
    ) {
        this.segmentLength = segmentLength;
        this.initialThickness = initialThickness;
        this.lightAttraction = lightAttraction;
        this.branchingProbability = branchingProbability;
        this.leafSize = leafSize;
        this.leafHue = leafHue;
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

    /** Length of a fully grown leaf, in pixels. */
    public double getLeafSize() {
        return leafSize;
    }

    /** Base leaf colour as a hue in degrees (about 120 is pure green). */
    public double getLeafHue() {
        return leafHue;
    }
}