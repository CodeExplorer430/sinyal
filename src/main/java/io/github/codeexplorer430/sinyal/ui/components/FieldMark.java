package io.github.codeexplorer430.sinyal.ui.components;

import javafx.scene.control.Control;
import javafx.scene.control.Label;

/** Why a field is wrong: the mark on it, the text under it, and the start of its accessible help. */
public final class FieldMark {

    private final Control field;
    private final Label label;
    private final String help;

    /** @param field with its usual accessible help */
    public FieldMark(Control field, Label label) {
        this.field = field;
        this.label = label;
        this.help = field.getAccessibleHelp();
    }

    /** @param reason null when the field is right */
    public void set(String reason) {
        field.getStyleClass().remove("invalid");
        if (reason != null) {
            field.getStyleClass().add("invalid");
        }
        label.setText(reason == null ? "" : reason);
        label.setVisible(reason != null);
        label.setManaged(reason != null);
        field.setAccessibleHelp(reason == null ? help : help == null ? reason : reason + " " + help);
    }

    public boolean isShown() {
        return label.isVisible();
    }

    public void focus() {
        field.requestFocus();
    }
}
