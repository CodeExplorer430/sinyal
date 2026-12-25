package io.github.codeexplorer430.sinyal.ui;

import javafx.scene.control.TextArea;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

/** Tab in a message field. A tab character is not part of GSM-7, so an unseen one would make the message dearer. */
final class TabKey {

    private TabKey() {
    }

    /** Tab and Shift+Tab move on as in every other field. JavaFX does that for Ctrl+Tab, so this passes it on as one. */
    static void leaves(TextArea area) {
        area.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.TAB && !e.isControlDown()) {
                e.consume();
                area.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.TAB, e.isShiftDown(), true, false, false));
            }
        });
    }
}
