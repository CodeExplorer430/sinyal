package io.github.codeexplorer430.sinyal.ui.components;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.ScrollPane;

/** JavaFX scrolls to a field when Tab reaches it, but not when the program moves the focus. */
public final class Scrolling {

    private static final double GAP = 12;

    private Scrolling() {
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
