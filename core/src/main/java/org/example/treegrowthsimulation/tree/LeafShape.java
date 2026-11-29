package org.example.treegrowthsimulation.tree;

/**
 * The outline of a leaf. Every shape is described for a leaf of length 1 with its base
 * at (0, 0) and its tip at (1, 0), so a renderer only has to scale and rotate it.
 */
public enum LeafShape {

    /** A pointed oval with a smooth edge. */
    OVAL(3),

    /** Rounded lobes along the edge, like an oak leaf. */
    LOBED(3),

    /** Long and narrow, like a willow leaf. */
    NARROW(0),

    /** A thin needle. */
    NEEDLE(0);

    private final int veinPairs;

    LeafShape(int veinPairs) {
        this.veinPairs = veinPairs;
    }

    /** How many pairs of side veins the leaf has, on top of the midrib. */
    public int getVeinPairs() {
        return veinPairs;
    }

    /**
     * Half the width of the leaf at distance t along it (0 = base, 1 = tip),
     * as a fraction of the leaf's length.
     */
    public double halfWidth(double t) {

        // 0 at the base and the tip, widest a little before the middle
        double envelope = Math.sin(Math.PI * Math.pow(t, 0.8));

        switch (this) {
            case LOBED:
                // Scallops along the edge: 3 lobes per side, with shallow notches between
                double lobe = 0.5 + 0.5 * Math.cos(2 * Math.PI * 3 * t);
                return 0.34 * envelope * (0.55 + 0.45 * lobe);
            case NARROW:
                return 0.12 * Math.sin(Math.PI * Math.pow(t, 0.6));
            case NEEDLE:
                return 0.07 * Math.pow(1 - t, 0.35);
            default:
                return 0.30 * envelope;
        }
    }

    /**
     * The outline as x, y pairs. With steps = n there are 2n + 1 points: first the
     * side with positive y from the base (point 0) to the tip (point n), then the side
     * with negative y from just before the tip back to the base (points n + 1 to 2n).
     * So points 0..n are one half of the leaf, and the tip plus points n + 1..2n are the other.
     */
    public double[] outline(int steps) {

        double[] points = new double[2 * (2 * steps + 1)];

        for (int i = 0; i <= steps; i++) {
            double t = (double) i / steps;
            points[2 * i] = t;
            points[2 * i + 1] = halfWidth(t);
        }

        for (int i = 1; i <= steps; i++) {
            double t = (double) (steps - i) / steps;
            points[2 * (steps + i)] = t;
            points[2 * (steps + i) + 1] = -halfWidth(t);
        }

        return points;
    }
}