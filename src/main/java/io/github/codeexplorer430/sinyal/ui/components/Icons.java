package io.github.codeexplorer430.sinyal.ui.components;

import java.util.List;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.SVGPath;

/** One authored stroke icon set on a 24 × 24 grid. Colour comes from CSS classes, never from the glyph. */
public enum Icons {
    OVERVIEW("M5 21V12M12 21V4M19 21v-7"),
    COMPOSE("M4 20l1-4L16 5l3 3L8 19zM14 7l3 3"),
    TEMPLATES("M4 5h16v5H4zM4 14h16v5H4z"),
    HISTORY("M12 3a9 9 0 1 0 0 18a9 9 0 0 0 0-18zM12 7v5l3 2"),
    SETTINGS("M4 7h10M18 7h2M4 17h2M10 17h10M16 4v6M8 14v6"),
    HELP("M12 3a9 9 0 1 0 0 18a9 9 0 0 0 0-18zM9.5 9.5a2.5 2.5 0 1 1 3.6 2.2c-.8.4-1.1.9-1.1 1.8M12 16.5v.5"),
    SEARCH("M11 4a7 7 0 1 0 0 14a7 7 0 0 0 0-14zM20 20l-4-4"),
    PLUS("M12 5v14M5 12h14"),
    TRASH("M5 7h14M10 7V4h4v3M7 7l1 13h8l1-13M10 11v6M14 11v6"),
    COPY("M8 8h11v12H8zM5 16V4h11"),
    CHECK("M5 12l5 5L20 7"),
    CLOSE("M6 6l12 12M18 6L6 18"),
    ALERT("M12 3L2 20h20zM12 10v4M12 17v.5"),
    INFO("M12 3a9 9 0 1 0 0 18a9 9 0 0 0 0-18zM12 11v6M12 7.5v.5"),
    SHIELD("M12 3l8 3v6c0 5-3.5 8-8 9c-4.5-1-8-4-8-9V6z"),
    SEND("M3 11l18-8l-8 18l-2-7z"),
    BOLT("M13 2L4 14h7l-1 8l9-12h-7z"),
    CHEVRON_LEFT("M15 6l-6 6l6 6"),
    CHEVRON_RIGHT("M9 6l6 6l-6 6"),
    SUN("M12 8a4 4 0 1 0 0 8a4 4 0 0 0 0-8zM12 2v2M12 20v2M2 12h2M20 12h2M5 5l1.5 1.5M17.5 17.5L19 19M5 19l1.5-1.5M17.5 6.5L19 5"),
    LOCK("M6 11h12v9H6zM8 11V8a4 4 0 0 1 8 0v3");

    private final String path;

    Icons(String path) {
        this.path = path;
    }

    /** A size × size icon. Extra style classes (muted, accent, ok, warn, danger, on-accent) pick the colour. */
    public Node node(double size, String... styles) {
        SVGPath shape = new SVGPath();
        shape.setContent(path);
        shape.getStyleClass().add("icon");
        shape.getStyleClass().addAll(List.of(styles));
        double scale = size / 24.0;
        shape.setScaleX(scale);
        shape.setScaleY(scale);
        shape.setMouseTransparent(true);
        StackPane box = new StackPane(new Group(shape));
        box.setMinSize(size, size);
        box.setPrefSize(size, size);
        box.setMaxSize(size, size);
        box.setMouseTransparent(true);
        box.setFocusTraversable(false);
        return box;
    }
}
