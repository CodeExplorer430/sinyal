package io.github.codeexplorer430.sinyal.ui;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import javafx.fxml.FXML;
import javafx.scene.control.Accordion;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TitledPane;
import javafx.scene.layout.VBox;

/** Help: how to set up each provider and the list of keys, one part open at a time. The text is in help/help.md. */
public final class HelpController {

    private final AppContext context;

    @FXML private ScrollPane page;
    @FXML private Accordion parts;

    public HelpController(AppContext context) {
        this.context = context;
    }

    @FXML
    private void initialize() {
        VBox lines = null;
        for (String line : text().split("\\R")) {
            if (line.startsWith("## ")) {
                lines = new VBox(8);
                lines.getStyleClass().add("help-part");
                TitledPane part = new TitledPane(line.substring(3), lines);
                part.setAnimated(false); // reduced motion or not, the page scrolls to a part right after opening it
                parts.getPanes().add(part);
            } else if (lines != null && !line.isBlank()) {
                Label text = new Label(line.startsWith("- ") ? "•  " + line.substring(2) : line);
                text.setWrapText(true);
                text.setMinHeight(Label.USE_PREF_SIZE);
                lines.getChildren().add(text);
            }
        }
        context.helpTopicProperty().addListener((o, a, title) -> open(title));
        parts.setExpandedPane(parts.getPanes().get(0));
        open(context.helpTopicProperty().get());
    }

    private void open(String title) {
        if (title == null) { // opened from the menu: at the top, like every other page
            return;
        }
        TitledPane part = parts.getPanes().stream().filter(p -> p.getText().equals(title)).findFirst().orElse(parts.getPanes().get(0));
        parts.setExpandedPane(part);
        javafx.application.Platform.runLater(() -> { // the page is on screen only after this
            part.requestFocus();
            page.applyCss();
            page.layout();
            double hidden = page.getContent().getLayoutBounds().getHeight() - page.getViewportBounds().getHeight();
            double top = part.localToScene(0, 0).getY() - page.getContent().localToScene(0, 0).getY() - 12;
            page.setVvalue(hidden <= 0 || part == parts.getPanes().get(0) ? 0 : Math.min(1, top / hidden));
        });
    }

    private static String text() {
        try (InputStream in = Resources.url("help/help.md").openStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("Could not load the help", e);
        }
    }
}
