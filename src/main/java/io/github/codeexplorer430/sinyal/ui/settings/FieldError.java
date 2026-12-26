package io.github.codeexplorer430.sinyal.ui.settings;

import io.github.codeexplorer430.sinyal.ui.components.FieldMark;
import javafx.scene.control.Control;
import javafx.scene.control.Label;

/** Why one field of a form is wrong, as a text of its own beside it. Not there while the field is fine. */
final class FieldError extends Label {

    private final Control field;
    private final FieldMark mark;

    /** @param field with its id and its usual accessible help */
    FieldError(Control field) {
        this.field = field;
        this.mark = new FieldMark(field, this);
        setId("error-" + field.getId());
        getStyleClass().add("field-error");
        setWrapText(true);
        clear();
    }

    Control field() {
        return field;
    }

    void show(String reason) {
        mark.set(reason);
    }

    void clear() {
        mark.set(null);
    }
}
