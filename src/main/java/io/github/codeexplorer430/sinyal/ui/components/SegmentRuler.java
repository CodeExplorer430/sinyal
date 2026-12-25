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
        int capacity = estimate.isMultipart() ? enc.multipartCapacity() : enc.singleCapacity();
        for (int used : estimate.parts()) {
            Label part = new Label("Part " + (getChildren().size() + 1) + " • " + used + "/" + capacity);
            part.getStyleClass().add("segment");
            part.getStyleClass().add("segment-text");
            getChildren().add(part);
        }
        setAccessibleText(estimate.segments() + (estimate.segments() == 1 ? " part" : " parts") + ", " + enc.label());
    }
}
