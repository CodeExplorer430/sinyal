package io.github.codeexplorer430.sinyal.ui.components;

import io.github.codeexplorer430.sinyal.domain.DeliveryStatus;
import java.util.ArrayList;
import java.util.List;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * Sinyal's signature: the four rungs of a send. The last rung, delivery, is always drawn hollow and
 * dashed because Sinyal cannot confirm it. Each rung says its state in words as well as shape.
 */
public final class StatusLadder extends VBox {

    private enum State { DONE, PENDING, BAD, UNSURE, NEVER }

    public StatusLadder() {
        super(2);
        showReady(false);
    }

    /** Before sending: composed once the draft passes validation. */
    public void showReady(boolean valid) {
        render(valid ? State.DONE : State.PENDING, "Composed", valid ? "Number and message are valid" : "Waiting for a valid number and message",
                State.PENDING, "Submitted", "Not yet", State.PENDING, "Accepted", "Not yet");
    }

    public void showSubmitting() {
        render(State.DONE, "Composed", "Ready", State.PENDING, "Submitted", "Submitting…", State.PENDING, "Accepted", "Not yet");
    }

    /** Simulated results keep the shape of the real ones, but the words say that nothing was handed to anyone. */
    public void showOutcome(DeliveryStatus status, boolean simulated) {
        if (simulated) {
            render(State.DONE, "Composed", "Ready", status == DeliveryStatus.UNAVAILABLE ? State.BAD : status == DeliveryStatus.UNKNOWN
                    ? State.UNSURE : State.DONE, "Submitted", "Simulated, nothing left this device",
                    status == DeliveryStatus.REJECTED ? State.BAD : State.PENDING, "Accepted", status == DeliveryStatus.SIMULATED
                    ? "Not applicable in simulation" : StatusChip.text(status, true));
            return;
        }
        switch (status) {
            case ACCEPTED, QUEUED -> render(State.DONE, "Composed", "Ready", State.DONE, "Submitted", "Handed to the provider",
                    State.DONE, "Accepted", status == DeliveryStatus.QUEUED ? "Queued by the provider" : "Accepted by the provider");
            case REJECTED -> render(State.DONE, "Composed", "Ready", State.DONE, "Submitted", "Handed to the provider",
                    State.BAD, "Accepted", "Rejected");
            case UNAVAILABLE -> render(State.DONE, "Composed", "Ready", State.BAD, "Submitted", "Not submitted, nothing was sent",
                    State.PENDING, "Accepted", "Not yet");
            case UNKNOWN -> render(State.DONE, "Composed", "Ready", State.UNSURE, "Submitted", "It may or may not have gone out",
                    State.PENDING, "Accepted", "No clear answer");
            default -> showSubmitting();
        }
    }

    private void render(State s1, String n1, String d1, State s2, String n2, String d2, State s3, String n3, String d3) {
        getChildren().clear();
        List<HBox> rows = new ArrayList<>();
        rows.add(rung(s1, n1, d1));
        rows.add(rung(s2, n2, d2));
        rows.add(rung(s3, n3, d3));
        rows.add(rung(State.NEVER, "Delivery", "Sinyal cannot confirm this"));
        for (int i = 0; i < rows.size(); i++) {
            getChildren().add(rows.get(i));
            if (i < rows.size() - 1) {
                Region line = new Region();
                line.getStyleClass().add("ladder-line");
                VBox.setMargin(line, new javafx.geometry.Insets(0, 0, 0, 4));
                getChildren().add(line);
            }
        }
        setAccessibleText("Status: " + n1 + " " + d1 + ". " + n2 + " " + d2 + ". " + n3 + " " + d3 + ". Delivery cannot be confirmed.");
    }

    private static HBox rung(State state, String name, String detail) {
        Region dot = new Region();
        dot.getStyleClass().add("rung-dot");
        Label label = new Label(name + " • " + detail);
        label.setWrapText(true);
        HBox row = new HBox(10, dot, label);
        row.getStyleClass().add("rung");
        switch (state) {
            case PENDING -> row.getStyleClass().add("pending");
            case NEVER -> row.getStyleClass().add("never");
            case BAD -> row.getStyleClass().add("bad");
            case UNSURE -> row.getStyleClass().add("unsure");
            default -> { }
        }
        return row;
    }
}
