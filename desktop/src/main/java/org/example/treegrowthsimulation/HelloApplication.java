package org.example.treegrowthsimulation;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Application;
import javafx.scene.Group;
import javafx.scene.Scene;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.stage.Stage;
import javafx.util.Duration;
import org.example.treegrowthsimulation.math.Vector2;
import org.example.treegrowthsimulation.rendering.TreeRenderer;
import org.example.treegrowthsimulation.simulation.GrowthEngine;
import org.example.treegrowthsimulation.tree.Tree;
import org.example.treegrowthsimulation.tree.TreeSpecies;

import java.util.List;

public class HelloApplication extends Application {

    private static final double CANVAS_SIZE = 800;

    private static final Vector2 ROOT_POSITION = new Vector2(400, 700);

    /** Radius of the sun on screen. A press within 1.5x this distance grabs it. */
    private static final double SUN_RADIUS = 22;

    /** The sun stays at least this far above the root so it never sits on the tree. */
    private static final double SUN_MIN_HEIGHT_ABOVE_ROOT = 100;

    private final TreeRenderer renderer = new TreeRenderer();

    // Fields instead of locals so that the key and mouse handlers can replace the tree
    private Stage stage;
    private Canvas canvas;
    private GraphicsContext gc;
    private Timeline timeline;
    private Tree tree;
    private GrowthEngine growthEngine;

    private TreeSpecies species = TreeSpecies.OAK;

    /** Straight above the root, which is the default light direction. */
    private Vector2 sunPosition = new Vector2(ROOT_POSITION.getX(), 60);

    private boolean draggingSun;

    @Override
    public void start(Stage stage) {

        this.stage = stage;
        this.canvas = new Canvas(CANVAS_SIZE, CANVAS_SIZE);
        this.gc = canvas.getGraphicsContext2D();

        timeline = new Timeline(new KeyFrame(Duration.millis(60), event -> step()));
        timeline.setCycleCount(Timeline.INDEFINITE);

        Scene scene = new Scene(new Group(canvas), CANVAS_SIZE, CANVAS_SIZE);

        scene.setOnKeyPressed(this::onKeyPressed);
        canvas.setOnMousePressed(this::onMousePressed);
        canvas.setOnMouseDragged(this::onMouseDragged);
        canvas.setOnMouseReleased(event -> draggingSun = false);

        stage.setScene(scene);

        // A seed given on the command line only applies to the first tree
        List<String> args = getParameters().getRaw();
        startGrowth(args.isEmpty()
                ? GrowthEngine.newSeed()
                : Long.parseLong(args.get(0)));

        stage.show();
    }

    private void onKeyPressed(KeyEvent event) {

        if (event.getCode() == KeyCode.R) {
            startGrowth(GrowthEngine.newSeed());
            return;
        }

        // Number keys pick a species: 1 is the first constant in TreeSpecies, and so on
        String text = event.getText();

        if (text.length() == 1 && Character.isDigit(text.charAt(0))) {

            int index = text.charAt(0) - '1';
            TreeSpecies[] all = TreeSpecies.values();

            if (index >= 0 && index < all.length) {
                species = all[index];

                // Same seed, so the species can be compared on the same random choices
                startGrowth(growthEngine.getSeed());
            }
        }
    }

    private void onMousePressed(MouseEvent event) {

        Vector2 click = new Vector2(event.getX(), event.getY());

        draggingSun = click.subtract(sunPosition).length() <= SUN_RADIUS * 1.5;
    }

    private void onMouseDragged(MouseEvent event) {

        if (!draggingSun) {
            return;
        }

        sunPosition = new Vector2(
                clamp(event.getX(), SUN_RADIUS, CANVAS_SIZE - SUN_RADIUS),
                clamp(event.getY(), SUN_RADIUS, ROOT_POSITION.getY() - SUN_MIN_HEIGHT_ABOVE_ROOT)
        );

        showFinishedTree();
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    /** The direction the light comes from, given where the sun is on screen. */
    private Vector2 lightDirection() {
        return GrowthEngine.directionToLight(ROOT_POSITION, sunPosition);
    }

    /** Throws away the current tree and grows a new one from this seed, step by step. */
    private void startGrowth(long seed) {

        timeline.stop();

        growthEngine = new GrowthEngine(seed, lightDirection());
        tree = new Tree(species, ROOT_POSITION);

        System.out.println("Seed: " + seed + " (" + species + ")");
        stage.setTitle("Tree Growth Simulation - " + species + ", seed " + seed);

        redraw();

        timeline.playFromStart();
    }

    /**
     * Regrows the current seed in one go with the new light direction. The tree has the
     * same branches as before, bent toward the sun, so dragging looks like one tree
     * leaning rather than a new tree every frame.
     */
    private void showFinishedTree() {

        timeline.stop();

        growthEngine = new GrowthEngine(growthEngine.getSeed(), lightDirection());
        tree = new Tree(species, ROOT_POSITION);

        growthEngine.growFully(tree);

        redraw();
    }

    private void step() {

        boolean stillChanging = growthEngine.update(tree);

        redraw();

        if (!stillChanging) {
            timeline.stop();
        }
    }

    private void redraw() {

        gc.clearRect(0, 0, canvas.getWidth(), canvas.getHeight());

        renderer.render(tree, gc, growthEngine.getLightDirection());

        // Drawn after the tree so the sun can always be grabbed
        drawSun();
        drawHud();
    }

    private void drawSun() {

        double x = sunPosition.getX();
        double y = sunPosition.getY();

        gc.setFill(Color.GOLD);
        gc.fillOval(x - SUN_RADIUS, y - SUN_RADIUS, SUN_RADIUS * 2, SUN_RADIUS * 2);

        gc.setStroke(Color.ORANGE);
        gc.setLineWidth(2);
        gc.strokeOval(x - SUN_RADIUS, y - SUN_RADIUS, SUN_RADIUS * 2, SUN_RADIUS * 2);
    }

    /** Shows the seed, the species and the controls. Drawn last so nothing covers it. */
    private void drawHud() {

        gc.setFill(Color.DIMGRAY);
        gc.setFont(Font.font(14));
        gc.fillText("Seed: " + growthEngine.getSeed(), 12, 22);
        gc.fillText("Species: " + species, 12, 42);
        gc.fillText("R: new seed   1-" + TreeSpecies.values().length + ": species   drag the sun", 12, 62);
    }

    public static void main(String[] args) {
        launch(args);
    }
}