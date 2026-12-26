package io.github.codeexplorer430.sinyal.ui.components;

import io.github.codeexplorer430.sinyal.domain.Encoding;
import io.github.codeexplorer430.sinyal.domain.SegmentEstimate;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;

/** Shows how many parts the text will use: one block per part with its own fill count, and one for all parts after the tenth. */
public final class SegmentRuler extends FlowPane {

    /** Far more than a message may have; a block for every part of a long pasted document would block the window. */
    private static final int MOST = 10;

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
        for (int used : estimate.parts().subList(0, Math.min(MOST, estimate.segments()))) {
            block("Part " + (getChildren().size() + 1) + " • " + used + "/" + capacity);
        }
        if (estimate.segments() > MOST) {
            block("+" + (estimate.segments() - MOST) + " more");
        }
        setAccessibleText(estimate.segments() + (estimate.segments() == 1 ? " part" : " parts") + ", " + enc.label());
    }

    private void block(String text) {
        Label block = new Label(text);
        block.getStyleClass().addAll("segment", "segment-text");
        getChildren().add(block);
    }
}
