package io.github.codeexplorer430.sinyal.ui;

import io.github.codeexplorer430.sinyal.ui.components.Banner;
import io.github.codeexplorer430.sinyal.ui.components.Icons;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import javafx.collections.MapChangeListener;
import javafx.geometry.Orientation;
import javafx.scene.control.Button;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.VBox;

/** The notices above every page. It takes about a third of the window at most and scrolls beyond that. */
final class NoticeArea extends ScrollPane {

    private static final double MAX_SHARE = 0.36;

    private record Row(Banner banner, Button dismiss) {
    }

    private final Notices notices;
    private final VBox box = new VBox(8);
    private final Map<String, Row> rows = new HashMap<>();

    NoticeArea(Notices notices) {
        this.notices = notices;
        setId("noticeBox");
        box.getStyleClass().add("notices");
        setContent(box);
        setFitToWidth(true);
        setHbarPolicy(ScrollBarPolicy.NEVER);
        getStyleClass().addAll("page-scroll", "notice-area");
        setMinHeight(USE_PREF_SIZE);
        focusTraversableProperty().bind(box.heightProperty().greaterThan(heightProperty().add(1))); // then the arrow keys scroll it
        notices.shown().addListener((MapChangeListener<String, String>) c -> {
            if (c.wasAdded()) {
                show(c.getKey(), c.getValueAdded());
            } else {
                box.getChildren().remove(rows.remove(c.getKey()).banner());
            }
            refresh();
        });
        notices.shown().forEach(this::show);
        refresh();
    }

    private void show(String subject, String text) {
        Row row = rows.computeIfAbsent(subject, this::row);
        row.banner().set(subject, text);
        row.dismiss().setAccessibleHelp(text); // JavaFX announces no change by itself, so reaching the button reads the notice
    }

    private Row row(String subject) {
        Button dismiss = new Button(null, Icons.CLOSE.node(16, "warn"));
        dismiss.setId("dismiss-" + subject.toLowerCase(Locale.ROOT).replace(' ', '-'));
        dismiss.getStyleClass().addAll("quiet", "icon-button");
        dismiss.setAccessibleText("Dismiss: " + subject);
        dismiss.setTooltip(new Tooltip("Dismiss"));
        dismiss.setOnAction(e -> notices.dismiss(subject));
        Banner banner = new Banner(Banner.Tone.WARN, subject, "");
        banner.getChildren().add(dismiss);
        box.getChildren().add(banner);
        dismiss.focusedProperty().addListener((o, was, focused) -> {
            if (focused && rows.size() > 1) {
                setVvalue(box.getChildren().indexOf(banner) / (rows.size() - 1.0));
            }
        });
        return new Row(banner, dismiss);
    }

    private void refresh() {
        setVisible(!rows.isEmpty());
        setManaged(!rows.isEmpty());
        setAccessibleText("Notices: " + String.join(" ", notices.shown().values()));
    }

    @Override
    public Orientation getContentBias() {
        return Orientation.HORIZONTAL;
    }

    @Override
    protected double computePrefHeight(double width) {
        double whole = box.prefHeight(width);
        return getScene() == null ? whole : Math.min(whole, getScene().getHeight() * MAX_SHARE);
    }
}
