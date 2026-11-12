package org.example.treegrowthsimulation;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Application;
import javafx.scene.Group;
import javafx.scene.Scene;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.stage.Stage;
import javafx.util.Duration;
import org.example.treegrowthsimulation.math.Vector2;
import org.example.treegrowthsimulation.rendering.TreeRenderer;
import org.example.treegrowthsimulation.simulation.GrowthEngine;
import org.example.treegrowthsimulation.tree.Tree;
import org.example.treegrowthsimulation.tree.TreeSpecies;

import java.util.List;

public class HelloApplication extends Application {

    @Override
    public void start(Stage stage) {

        Canvas canvas = new Canvas(800, 800);
        GraphicsContext gc = canvas.getGraphicsContext2D();

        Tree tree = new Tree(
                TreeSpecies.OAK,
                new Vector2(400, 700)
        );

        // Pass a seed on the command line to reproduce a tree: ./gradlew run --args="12345"
        List<String> args = getParameters().getRaw();
        GrowthEngine growthEngine = args.isEmpty()
                ? new GrowthEngine()
                : new GrowthEngine(Long.parseLong(args.get(0)));

        System.out.println("Seed: " + growthEngine.getSeed());

        TreeRenderer renderer = new TreeRenderer();

        renderer.render(tree, gc);

        Timeline timeline = new Timeline();

        timeline.getKeyFrames().add(
                new KeyFrame(Duration.millis(60), event -> {

                    boolean stillChanging = growthEngine.update(tree);

                    gc.clearRect(
                            0,
                            0,
                            canvas.getWidth(),
                            canvas.getHeight()
                    );

                    renderer.render(tree, gc);

                    if (!stillChanging) {
                        timeline.stop();
                    }
                })
        );

        timeline.setCycleCount(Timeline.INDEFINITE);
        timeline.play();

        Group root = new Group(canvas);

        Scene scene = new Scene(root, 800, 800);

        stage.setTitle("Tree Growth Simulation - seed " + growthEngine.getSeed());
        stage.setScene(scene);
        stage.show();
    }

    public static void main(String[] args) {
        launch(args);
    }
}