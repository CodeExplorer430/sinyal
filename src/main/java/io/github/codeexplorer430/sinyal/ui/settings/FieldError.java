package io.github.codeexplorer430.sinyal.ui.settings;

import javafx.scene.control.Control;
import javafx.scene.control.Label;

/** Why one field is wrong: the text beside it, the mark on it, and the start of its accessible help. Not there while it is fine. */
final class FieldError extends Label {

    private final Control field;
    private final String hint;

    /** @param field with its id and its usual accessible help */
    FieldError(Control field) {
        this.field = field;
        this.hint = field.getAccessibleHelp();
        setId("error-" + field.getId());
        getStyleClass().add("field-error");
        setWrapText(true);
        clear();
    }

    Control field() {
        return field;
    }

    void show(String reason) {
        clear();
        setText(reason);
        setVisible(true);
        setManaged(true);
        field.getStyleClass().add("invalid");
        field.setAccessibleHelp(hint == null ? reason : reason + " " + hint);
    }

    void clear() {
        setVisible(false);
        setManaged(false);
        field.getStyleClass().remove("invalid");
        field.setAccessibleHelp(hint);
    }
}
