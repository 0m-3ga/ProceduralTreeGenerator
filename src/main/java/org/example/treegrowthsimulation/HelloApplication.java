package org.example.treegrowthsimulation;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Application;
import javafx.scene.Group;
import javafx.scene.Scene;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.input.KeyCode;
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

    private final TreeRenderer renderer = new TreeRenderer();

    // Fields instead of locals so that regrow() can replace the tree and engine
    private Stage stage;
    private Canvas canvas;
    private GraphicsContext gc;
    private Timeline timeline;
    private Tree tree;
    private GrowthEngine growthEngine;

    @Override
    public void start(Stage stage) {

        this.stage = stage;
        this.canvas = new Canvas(CANVAS_SIZE, CANVAS_SIZE);
        this.gc = canvas.getGraphicsContext2D();

        timeline = new Timeline(new KeyFrame(Duration.millis(60), event -> step()));
        timeline.setCycleCount(Timeline.INDEFINITE);

        Scene scene = new Scene(new Group(canvas), CANVAS_SIZE, CANVAS_SIZE);

        scene.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.R) {
                // A fresh GrowthEngine() picks a new random seed
                startGrowth(new GrowthEngine());
            }
        });

        stage.setScene(scene);

        // A seed given on the command line only applies to the first tree
        List<String> args = getParameters().getRaw();
        startGrowth(args.isEmpty()
                ? new GrowthEngine()
                : new GrowthEngine(Long.parseLong(args.get(0))));

        stage.show();
    }

    /** Throws away the current tree and starts growing a new one with the given engine. */
    private void startGrowth(GrowthEngine engine) {

        timeline.stop();

        growthEngine = engine;
        tree = new Tree(TreeSpecies.OAK, ROOT_POSITION);

        System.out.println("Seed: " + growthEngine.getSeed());
        stage.setTitle("Tree Growth Simulation - seed " + growthEngine.getSeed());

        redraw();

        timeline.playFromStart();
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

        renderer.render(tree, gc);

        drawHud();
    }

    /** Shows the seed and the key hint. Drawn last so the tree never covers it. */
    private void drawHud() {

        gc.setFill(Color.DIMGRAY);
        gc.setFont(Font.font(14));
        gc.fillText("Seed: " + growthEngine.getSeed(), 12, 22);
        gc.fillText("R: regrow with a new seed", 12, 42);
    }

    public static void main(String[] args) {
        launch(args);
    }
}