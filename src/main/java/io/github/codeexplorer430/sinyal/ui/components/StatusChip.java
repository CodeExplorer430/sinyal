package io.github.codeexplorer430.sinyal.ui.components;

import io.github.codeexplorer430.sinyal.domain.DeliveryStatus;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;

/** A status as icon + words (never colour alone). Simulated results get a dashed outline. */
public final class StatusChip extends HBox {

    /** The status in words, the same on every screen. */
    public static String text(DeliveryStatus status, boolean simulated) {
        return simulated && status != DeliveryStatus.SIMULATED
                ? "Simulated: " + status.label().toLowerCase(java.util.Locale.ROOT) : status.label();
    }

    public StatusChip(DeliveryStatus status, boolean simulated) {
        getStyleClass().add("chip");
        Icons icon;
        String tone;
        switch (status) {
            case SIMULATED -> {
                icon = Icons.CHECK;
                tone = "sim";
            }
            case ACCEPTED, QUEUED -> {
                icon = Icons.CHECK;
                tone = "ok";
            }
            case REJECTED -> {
                icon = Icons.CLOSE;
                tone = "danger";
            }
            case UNAVAILABLE, UNKNOWN -> {
                icon = Icons.ALERT;
                tone = "unsure";
            }
            default -> {
                icon = Icons.INFO;
                tone = "sim";
            }
        }
        if (simulated && !"sim".equals(tone)) {
            tone = "sim";
        }
        getStyleClass().add(tone);
        String text = text(status, simulated);
        Label label = new Label(text);
        label.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        getChildren().addAll(icon.node(14, "ok".equals(tone) ? "ok" : "danger".equals(tone) ? "danger"
                : "unsure".equals(tone) ? "unsure" : "muted"), label);
        setAccessibleText(text);
    }
}
