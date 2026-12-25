package io.github.codeexplorer430.sinyal.ui.components;

import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

/** Calm placeholder that says what is missing and offers the next step. */
public final class EmptyState extends VBox {

    public EmptyState(Icons icon, String title, String body, Button action) {
        getStyleClass().add("empty-state");
        Label heading = new Label(title);
        heading.getStyleClass().add("empty-title");
        Label text = new Label(body);
        text.getStyleClass().add("empty-body");
        text.setWrapText(true);
        text.setMaxWidth(420);
        text.setMinHeight(USE_PREF_SIZE);
        getChildren().addAll(icon.node(32, "muted"), heading, text);
        if (action != null) {
            action.setMinWidth(USE_PREF_SIZE);
            getChildren().add(action);
        }
        setAccessibleText(title + ". " + body);
    }
}
