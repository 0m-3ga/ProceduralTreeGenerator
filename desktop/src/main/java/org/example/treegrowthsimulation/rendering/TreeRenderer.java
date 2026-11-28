package org.example.treegrowthsimulation.rendering;

import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.shape.StrokeLineCap;
import org.example.treegrowthsimulation.math.Vector2;
import org.example.treegrowthsimulation.tree.Branch;
import org.example.treegrowthsimulation.tree.Leaf;
import org.example.treegrowthsimulation.tree.LeafShape;
import org.example.treegrowthsimulation.tree.Tree;
import org.example.treegrowthsimulation.tree.TreeSpecies;

import java.util.EnumMap;
import java.util.Map;

public class TreeRenderer {

    /** How many straight pieces each side of a leaf outline is made of. */
    private static final int LEAF_STEPS = 16;

    /** Branches thinner than this, in pixels, are drawn as one flat shape without texture. */
    private static final double TEXTURED_BARK_WIDTH = 3.5;

    /**
     * A fixed light from the upper left, mixed in with the sun. Without it a vertical
     * trunk under an overhead sun would have no lit side and look flat.
     */
    private static final Vector2 AMBIENT_LIGHT = new Vector2(-0.6, -0.8);

    /** How much of the shading light comes from the sun; the rest is AMBIENT_LIGHT. */
    private static final double SUN_SHARE = 0.65;

    /** How far, in pixels, a segment's shapes run past its end to hide the seam to the next one. */
    private static final double SEGMENT_OVERLAP = 0.8;

    /** Leaves shorter than this, in pixels, get no veins. */
    private static final double VEIN_MIN_LENGTH = 7;

    private final Map<LeafShape, double[]> outlines = new EnumMap<>(LeafShape.class);

    // Scratch arrays, reused for every polygon so drawing does not allocate in a loop
    private final double[] xs = new double[2 * LEAF_STEPS + 1];
    private final double[] ys = new double[2 * LEAF_STEPS + 1];
    private final double[] halfXs = new double[LEAF_STEPS + 1];
    private final double[] halfYs = new double[LEAF_STEPS + 1];
    private final double[] quadXs = new double[4];
    private final double[] quadYs = new double[4];

    /**
     * Draws the tree. The light direction decides which side of each branch and leaf
     * is drawn lighter, so the shading follows the sun.
     */
    public void render(Tree tree, GraphicsContext gc, Vector2 lightDirection) {

        Vector2 shadingLight = lightDirection.multiply(SUN_SHARE)
                .add(AMBIENT_LIGHT.multiply(1 - SUN_SHARE));

        drawBranches(tree, gc, shadingLight);
        drawLeaves(tree, gc, shadingLight);
    }

    private void drawBranches(Tree tree, GraphicsContext gc, Vector2 light) {

        TreeSpecies species = tree.getSpecies();

        gc.setLineCap(StrokeLineCap.ROUND);

        for (Branch branch : tree.getBranches()) {
            drawBranch(gc, species, branch, light);
        }
    }

    /**
     * Each segment is a trapezoid that narrows from its own thickness to the thickness of
     * the next segment, so the taper is smooth instead of stepping down once per segment.
     * Thick segments also get a shadow side, a lit side and a few bark ridges.
     */
    private void drawBranch(GraphicsContext gc, TreeSpecies species, Branch branch, Vector2 light) {

        Vector2 a = branch.getStart();
        Vector2 b = branch.getEnd();
        Vector2 direction = branch.getDirection();

        // Each strip runs a little past the end so no seam shows where segments meet
        Vector2 overlapEnd = b.add(direction.multiply(SEGMENT_OVERLAP));

        double w0 = branch.getThickness();
        double w1 = branch.getEndThickness();

        // Unit vector across the branch (to the left of its direction)
        double nx = -direction.getY();
        double ny = direction.getX();

        Color bark = barkColour(species, branch);

        gc.setFill(bark);
        fillBand(gc, a, overlapEnd, nx, ny, w0, w1, -1, 1);

        // A round joint at the end hides the gap on the outside of a bend
        if (w1 > 1) {
            gc.fillOval(b.getX() - w1 / 2, b.getY() - w1 / 2, w1, w1);
        }

        if (w0 < TEXTURED_BARK_WIDTH) {
            return;
        }

        // How much the left side faces the light: 1 = fully, -1 = the right side does.
        // It changes smoothly, so the shading never jumps from one segment to the next.
        double facing = Math.max(-1, Math.min(1, 2.5 * (nx * light.getX() + ny * light.getY())));
        double lit = facing >= 0 ? 1 : -1;
        double strength = Math.abs(facing);

        // Two steps on each side stand in for a gradient across the branch
        gc.setFill(bark.deriveColor(0, 1 + 0.05 * strength, 1 - 0.18 * strength, 1));
        fillBand(gc, a, overlapEnd, nx, ny, w0, w1, -lit * 0.40, -lit * 0.75);
        gc.setFill(bark.deriveColor(0, 1 + 0.10 * strength, 1 - 0.34 * strength, 1));
        fillBand(gc, a, overlapEnd, nx, ny, w0, w1, -lit * 0.75, -lit);

        gc.setFill(bark.deriveColor(0, 1 - 0.05 * strength, 1 + 0.15 * strength, 1));
        fillBand(gc, a, overlapEnd, nx, ny, w0, w1, lit * 0.25, lit * 0.65);
        gc.setFill(bark.deriveColor(0, 1 - 0.10 * strength, 1 + 0.30 * strength, 1));
        fillBand(gc, a, overlapEnd, nx, ny, w0, w1, lit * 0.65, lit * 0.92);

        drawRidges(gc, bark, branch, a, direction, nx, ny, w0, w1);
    }

    /** Short dark lines along the branch, a different set for every branch. */
    private void drawRidges(GraphicsContext gc, Color bark, Branch branch, Vector2 a, Vector2 direction,
                            double nx, double ny, double w0, double w1) {

        double tone = branch.getBarkTone();
        double length = branch.getLength();
        int count = Math.min(5, 2 + (int) (w0 / 9));

        gc.setStroke(bark.deriveColor(0, 1.0, 0.45, 0.65));

        for (int k = 0; k < count; k++) {

            // Where across the branch the ridge sits, and which part of the segment it covers
            double across = jitter(tone, 3 * k) * 1.5 - 0.75;
            double from = jitter(tone, 3 * k + 1) * 0.4;
            double to = Math.min(1, from + 0.35 + jitter(tone, 3 * k + 2) * 0.5);

            double widthFrom = w0 + (w1 - w0) * from;
            double widthTo = w0 + (w1 - w0) * to;

            gc.setLineWidth(0.6 + 0.5 * jitter(tone, 3 * k + 20));
            gc.strokeLine(
                    a.getX() + direction.getX() * length * from + nx * across * widthFrom / 2,
                    a.getY() + direction.getY() * length * from + ny * across * widthFrom / 2,
                    a.getX() + direction.getX() * length * to + nx * across * widthTo / 2,
                    a.getY() + direction.getY() * length * to + ny * across * widthTo / 2
            );
        }
    }

    /**
     * Fills the strip of a segment between two positions across it, where -1 is its
     * right edge, 0 the middle and 1 its left edge.
     */
    private void fillBand(GraphicsContext gc, Vector2 a, Vector2 b, double nx, double ny,
                          double w0, double w1, double from, double to) {

        quadXs[0] = a.getX() + nx * from * w0 / 2;
        quadYs[0] = a.getY() + ny * from * w0 / 2;
        quadXs[1] = a.getX() + nx * to * w0 / 2;
        quadYs[1] = a.getY() + ny * to * w0 / 2;
        quadXs[2] = b.getX() + nx * to * w1 / 2;
        quadYs[2] = b.getY() + ny * to * w1 / 2;
        quadXs[3] = b.getX() + nx * from * w1 / 2;
        quadYs[3] = b.getY() + ny * from * w1 / 2;

        gc.fillPolygon(quadXs, quadYs, 4);
    }

    /** Thick old wood is darker; thin young twigs are lighter and a little warmer. */
    private Color barkColour(TreeSpecies species, Branch branch) {

        // 0 on the trunk, close to 1 on the thinnest twigs
        double twig = 1 - Math.min(1, branch.getThickness() / species.getInitialThickness());

        double hue = species.getBarkHue() + 10 * twig;
        double saturation = species.getBarkSaturation() * (1 - 0.15 * twig);
        // Thick old wood varies very little from segment to segment; twigs vary more
        double brightness = species.getBarkBrightness() * (1 + 0.5 * twig)
                + 0.10 * (branch.getBarkTone() - 0.5) * (0.15 + 0.85 * twig);

        return Color.hsb(hue, saturation, brightness);
    }

    /**
     * A repeatable pseudo-random number between 0 and 1 for a branch's bark tone and an
     * index. It only turns the tone the engine chose into more values, so the same
     * seed always gives the same bark.
     */
    private static double jitter(double tone, int index) {
        double x = Math.sin((tone + 1) * 12.9898 * (index + 1) + index * 78.233) * 43758.5453;
        return x - Math.floor(x);
    }

    /**
     * Each leaf is drawn in its own coordinate system with the base at (0, 0)
     * and the tip at (length, 0), so rotating by the leaf's angle points it outward.
     */
    private void drawLeaves(Tree tree, GraphicsContext gc, Vector2 light) {

        TreeSpecies species = tree.getSpecies();
        LeafShape shape = species.getLeafShape();
        double[] outline = outlines.computeIfAbsent(shape, s -> s.outline(LEAF_STEPS));
        int pointCount = 2 * LEAF_STEPS + 1;

        for (Leaf leaf : tree.getLeaves()) {

            double length = leaf.getSize();

            if (length < 0.5) {
                continue;
            }

            double shade = leaf.getShade();

            // Shade picks anything from a dark to a medium green; lighter leaves are a bit yellower
            Color fill = Color.hsb(species.getLeafHue() + (shade - 0.5) * 14, 0.65, 0.30 + 0.35 * shade);

            // After rotating, the leaf's +y side points along (-sin, cos) on the screen
            double radians = Math.toRadians(leaf.getAngle());
            boolean positiveSideLit = -Math.sin(radians) * light.getX() + Math.cos(radians) * light.getY() >= 0;

            for (int i = 0; i < pointCount; i++) {
                xs[i] = outline[2 * i] * length;
                ys[i] = outline[2 * i + 1] * length;
            }

            gc.save();

            gc.translate(leaf.getPosition().getX(), leaf.getPosition().getY());
            gc.rotate(leaf.getAngle());

            gc.setFill(fill);
            gc.fillPolygon(xs, ys, pointCount);

            // The half facing the light is lighter
            gc.setFill(fill.deriveColor(0, 0.95, 1.25, 1));
            fillLeafHalf(gc, positiveSideLit);

            if (shape != LeafShape.NEEDLE) {
                drawVeins(gc, shape, fill, length);
            }

            gc.restore();
        }
    }

    /** The outline's points 0..n are the positive-y half; the tip plus n+1..2n are the other. */
    private void fillLeafHalf(GraphicsContext gc, boolean positiveSide) {

        if (positiveSide) {
            gc.fillPolygon(xs, ys, LEAF_STEPS + 1);
            return;
        }

        halfXs[0] = xs[LEAF_STEPS];
        halfYs[0] = ys[LEAF_STEPS];

        for (int i = 1; i <= LEAF_STEPS; i++) {
            halfXs[i] = xs[LEAF_STEPS + i];
            halfYs[i] = ys[LEAF_STEPS + i];
        }

        gc.fillPolygon(halfXs, halfYs, LEAF_STEPS + 1);
    }

    /** The midrib and the side veins, drawn as one path so each leaf needs a single stroke. */
    private void drawVeins(GraphicsContext gc, LeafShape shape, Color fill, double length) {

        gc.setStroke(fill.deriveColor(0, 1.0, 0.65, 0.8));
        gc.setLineWidth(0.5);

        gc.beginPath();
        gc.moveTo(0, 0);
        gc.lineTo(length * 0.92, 0);

        if (length >= VEIN_MIN_LENGTH) {

            for (int pair = 0; pair < shape.getVeinPairs(); pair++) {

                double from = 0.18 + 0.20 * pair;
                double to = from + 0.20;
                double edge = shape.halfWidth(to) * 0.8 * length;

                gc.moveTo(from * length, 0);
                gc.lineTo(to * length, edge);
                gc.moveTo(from * length, 0);
                gc.lineTo(to * length, -edge);
            }
        }

        gc.stroke();
    }
}