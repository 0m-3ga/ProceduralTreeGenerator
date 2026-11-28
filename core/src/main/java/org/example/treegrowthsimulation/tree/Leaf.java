package org.example.treegrowthsimulation.tree;

import org.example.treegrowthsimulation.math.Vector2;

public class Leaf {

    private final Vector2 position;   // where the leaf attaches to the branch
    private final double angle;       // direction the leaf points, in degrees
    private final double maxSize;     // length of the leaf when fully grown
    private final double shade;       // 0..1, picks a darker or lighter green

    private double growth;            // 0..1, how far the leaf has unfolded

    public Leaf(Vector2 position, double angle, double maxSize, double shade) {
        this.position = position;
        this.angle = angle;
        this.maxSize = maxSize;
        this.shade = shade;
        this.growth = 0;
    }

    public Vector2 getPosition() {
        return position;
    }

    public double getAngle() {
        return angle;
    }

    public double getShade() {
        return shade;
    }

    /** Current length of the leaf. Eases in and out so leaves unfold smoothly. */
    public double getSize() {
        double eased = growth * growth * (3 - 2 * growth);
        return maxSize * eased;
    }

    public void grow(double amount) {
        growth = Math.min(1, growth + amount);
    }

    public boolean isFullyGrown() {
        return growth >= 1;
    }
}