package org.example.treegrowthsimulation.rendering;

import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.shape.StrokeLineCap;
import org.example.treegrowthsimulation.math.Vector2;
import org.example.treegrowthsimulation.tree.Branch;
import org.example.treegrowthsimulation.tree.Leaf;
import org.example.treegrowthsimulation.tree.Tree;

public class TreeRenderer {

    public void render(Tree tree, GraphicsContext gc) {
        drawBranches(tree, gc);
        drawLeaves(tree, gc);
    }

    private void drawBranches(Tree tree, GraphicsContext gc) {

        gc.setStroke(Color.SADDLEBROWN);

        // Round caps fill the gaps where thick segments meet at slightly different angles
        gc.setLineCap(StrokeLineCap.ROUND);

        for (Branch branch : tree.getBranches()) {

            Vector2 start = branch.getStart();
            Vector2 end = branch.getEnd();

            gc.setLineWidth(branch.getThickness());

            gc.strokeLine(
                    start.getX(),
                    start.getY(),
                    end.getX(),
                    end.getY()
            );
        }
    }

    /**
     * Each leaf is drawn in its own coordinate system with the base at (0, 0)
     * and the tip at (length, 0), so rotating by the leaf's angle points it outward.
     */
    private void drawLeaves(Tree tree, GraphicsContext gc) {

        double hue = tree.getSpecies().getLeafHue();

        for (Leaf leaf : tree.getLeaves()) {

            double length = leaf.getSize();

            if (length < 0.5) {
                continue;
            }

            double halfWidth = length * 0.32;

            // Shade picks anything from a dark to a medium green
            Color fill = Color.hsb(hue, 0.65, 0.30 + 0.35 * leaf.getShade());

            gc.save();

            gc.translate(leaf.getPosition().getX(), leaf.getPosition().getY());
            gc.rotate(leaf.getAngle());

            // Pointed oval: two curves from the base to the tip
            gc.setFill(fill);
            gc.beginPath();
            gc.moveTo(0, 0);
            gc.bezierCurveTo(length * 0.2, -halfWidth * 1.3, length * 0.7, -halfWidth * 1.1, length, 0);
            gc.bezierCurveTo(length * 0.7, halfWidth * 1.1, length * 0.2, halfWidth * 1.3, 0, 0);
            gc.closePath();
            gc.fill();

            // Midrib
            gc.setStroke(fill.darker());
            gc.setLineWidth(0.6);
            gc.strokeLine(0, 0, length * 0.92, 0);

            gc.restore();
        }
    }
}