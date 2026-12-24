package io.github.codeexplorer430.sinyal.ui;

import javafx.scene.Group;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.SVGPath;
import javafx.scene.transform.Scale;

/** The Sinyal mark drawn with the same geometry as sinyal-icon.svg (128 × 128 master). */
final class Brand {

    private static final String BUBBLE =
            "M84 28A12 12 0 0 0 100 44A42 42 0 0 1 41 99L25 105Q20 106 22 100L28 85A42 42 0 0 1 84 28Z";
    private static final Color MIDNIGHT = Color.web("#281278");

    private Brand() {
    }

    static Group logo(double size) {
        Rectangle tile = new Rectangle(128, 128);
        tile.setArcWidth(62);
        tile.setArcHeight(62);
        tile.setFill(MIDNIGHT);
        SVGPath bubble = new SVGPath();
        bubble.setContent(BUBBLE);
        bubble.setFill(Color.WHITE);
        Group art = new Group(tile, bubble, bar(40, 66, 16), bar(57, 56, 26), bar(74, 45, 37));
        Circle dot = new Circle(96, 32, 8, Color.web("#49F2BA"));
        art.getChildren().add(dot);
        art.getTransforms().add(new Scale(size / 128, size / 128, 0, 0));
        return new Group(art);
    }

    private static Rectangle bar(double x, double y, double height) {
        Rectangle bar = new Rectangle(x, y, 12, height);
        bar.setArcWidth(6);
        bar.setArcHeight(6);
        bar.setFill(MIDNIGHT);
        return bar;
    }
}
