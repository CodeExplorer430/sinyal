package io.github.codeexplorer430.sinyal.ui;

import io.github.codeexplorer430.sinyal.ui.components.Banner;
import io.github.codeexplorer430.sinyal.ui.components.Icons;
import io.github.codeexplorer430.sinyal.ui.components.Scrolling;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javafx.collections.MapChangeListener;
import javafx.geometry.Orientation;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.VBox;

/** The notices above every page. It takes about a third of the window at most and scrolls beyond that. */
final class NoticeArea extends ScrollPane {

    private static final double MAX_SHARE = 0.36;

    private record Row(Banner banner, Label count, Button dismiss) {
    }

    private final Notices notices;
    private final Runnable focusPage;
    private final VBox box = new VBox(8);
    private final Map<String, Row> rows = new HashMap<>();

    /** @param focusPage where the keyboard goes on when the last notice was dismissed */
    NoticeArea(Notices notices, Runnable focusPage) {
        this.notices = notices;
        this.focusPage = focusPage;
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
                refresh();
            } else {
                remove(rows.remove(c.getKey()));
            }
        });
        notices.shown().forEach(this::show);
        refresh();
    }

    private void show(String subject, String text) {
        rows.computeIfAbsent(subject, this::row).banner().set(subject, text);
    }

    /** The keyboard goes on with the next notice, else the one before, else the page. */
    private void remove(Row row) {
        Node owner = getScene() == null ? null : getScene().getFocusOwner();
        int at = box.getChildren().indexOf(row.banner());
        box.getChildren().remove(row.banner());
        refresh();
        if (rows.isEmpty() && (owner == row.dismiss() || owner == this)) {
            focusPage.run();
        } else if (owner == row.dismiss()) {
            Node next = box.getChildren().get(Math.min(at, rows.size() - 1));
            rows.values().stream().filter(r -> r.banner() == next).forEach(r -> r.dismiss().requestFocus());
        }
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
            if (focused) {
                getParent().layout(); // the one before it may have just gone
                Scrolling.toTop(this, banner);
            }
        });
        Label count = new Label();
        count.getStyleClass().add("notice-count");
        count.setMinWidth(USE_PREF_SIZE);
        return new Row(banner, count, dismiss);
    }

    private void refresh() {
        setVisible(!rows.isEmpty());
        setManaged(!rows.isEmpty());
        setAccessibleText("Notices: " + String.join(" ", notices.shown().values()));
        notices.shown().forEach((subject, text) -> {
            Row row = rows.get(subject);
            List<Node> parts = row.banner().getChildren();
            parts.remove(row.count());
            if (rows.size() > 1) {
                row.count().setText(box.getChildren().indexOf(row.banner()) + 1 + " of " + rows.size());
                parts.add(parts.indexOf(row.dismiss()), row.count());
            }
            // JavaFX announces no change by itself, so reaching the button reads the notice
            row.dismiss().setAccessibleHelp(rows.size() > 1 ? row.count().getText() + ". " + text : text);
        });
    }

    @Override
    public Orientation getContentBias() {
        return Orientation.HORIZONTAL;
    }

    @Override
    protected double computePrefHeight(double width) {
        double sides = snappedLeftInset() + snappedRightInset();
        double whole = snappedTopInset() + box.prefHeight(width < 0 ? width : width - sides) + snappedBottomInset();
        return getScene() == null ? whole : Math.min(whole, getScene().getHeight() * MAX_SHARE);
    }
}
