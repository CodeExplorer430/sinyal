package io.github.codeexplorer430.sinyal.ui.components;

import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.beans.value.ObservableValue;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ScrollPane;

/** JavaFX scrolls to a field when Tab reaches it, but not when the program moves the focus. */
public final class Scrolling {

    private static final double GAP = 12;

    private Scrolling() {
    }

    /** Runs the action in a later step, once the node is in a scene: what is inside a new tab or pane gets there with the first frame. */
    public static void whenInScene(Node node, Runnable action) {
        if (node.getScene() != null) {
            Platform.runLater(action);
            return;
        }
        node.sceneProperty().addListener(new ChangeListener<>() {
            @Override
            public void changed(ObservableValue<? extends Scene> scene, Scene before, Scene now) {
                scene.removeListener(this);
                Platform.runLater(action);
            }
        });
    }

    /** Puts the node at the top of the pane, or as near as the end of the content allows. */
    public static void toTop(ScrollPane pane, Node node) {
        Parent root = pane.getScene().getRoot(); // all of it: a page that was just opened has no size yet
        root.applyCss();
        root.layout();
        double hidden = pane.getContent().getLayoutBounds().getHeight() - pane.getViewportBounds().getHeight();
        double top = node.localToScene(0, 0).getY() - pane.getContent().localToScene(0, 0).getY() - GAP;
        pane.setVvalue(hidden <= 0 ? 0 : Math.max(0, Math.min(1, top / hidden)));
    }
}
