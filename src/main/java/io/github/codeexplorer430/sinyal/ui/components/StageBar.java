package io.github.codeexplorer430.sinyal.ui.components;

import java.util.ArrayList;
import java.util.List;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;

/** A horizontal bar split in proportion to counts. Segment styles (stage-ok, stage-sim, ...) come from CSS. */
public final class StageBar extends HBox {

    private final List<Region> parts = new ArrayList<>();
    private final List<Integer> counts = new ArrayList<>();

    public StageBar() {
        setMinHeight(14);
        setPrefHeight(14);
        setMaxHeight(14);
        widthProperty().addListener((o, a, b) -> layoutParts());
    }

    /** Replaces the segments. Zero counts are skipped; an all-zero bar shows one neutral track. */
    public void set(List<String> styles, List<Integer> values) {
        getChildren().clear();
        parts.clear();
        counts.clear();
        int total = values.stream().mapToInt(Integer::intValue).sum();
        if (total == 0) {
            Region empty = new Region();
            empty.getStyleClass().add("stage-unavailable");
            empty.setOpacity(0.25);
            parts.add(empty);
            counts.add(1);
        } else {
            for (int i = 0; i < values.size(); i++) {
                if (values.get(i) > 0) {
                    Region part = new Region();
                    part.getStyleClass().add(styles.get(i));
                    parts.add(part);
                    counts.add(values.get(i));
                }
            }
        }
        getChildren().addAll(parts);
        layoutParts();
    }

    private void layoutParts() {
        int total = counts.stream().mapToInt(Integer::intValue).sum();
        double width = getWidth();
        if (total == 0 || width <= 0) {
            return;
        }
        for (int i = 0; i < parts.size(); i++) {
            double w = Math.max(6, width * counts.get(i) / total);
            parts.get(i).setPrefWidth(w);
            parts.get(i).setMinWidth(w);
            parts.get(i).setMaxWidth(w);
        }
    }
}
