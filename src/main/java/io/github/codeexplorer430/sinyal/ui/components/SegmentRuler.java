package io.github.codeexplorer430.sinyal.ui.components;

import io.github.codeexplorer430.sinyal.domain.Encoding;
import io.github.codeexplorer430.sinyal.domain.SegmentEstimate;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;

/** Shows how many parts the text will use as one block per part with its own fill count. */
public final class SegmentRuler extends FlowPane {

    public SegmentRuler() {
        super(6, 6);
        setAccessibleRole(javafx.scene.AccessibleRole.TEXT);
    }

    public void show(SegmentEstimate estimate) {
        getChildren().clear();
        if (estimate.units() == 0) {
            setAccessibleText("No text yet");
            return;
        }
        Encoding enc = estimate.encoding();
        int remaining = estimate.units();
        for (int i = 1; i <= estimate.segments(); i++) {
            int capacity = estimate.segments() == 1 ? enc.singleCapacity() : enc.multipartCapacity();
            int used = Math.min(capacity, remaining);
            remaining -= used;
            Label part = new Label("Part " + i + " • " + used + "/" + capacity);
            part.getStyleClass().add("segment");
            part.getStyleClass().add("segment-text");
            getChildren().add(part);
        }
        setAccessibleText(estimate.segments() + (estimate.segments() == 1 ? " part" : " parts") + ", " + enc.label());
    }
}
