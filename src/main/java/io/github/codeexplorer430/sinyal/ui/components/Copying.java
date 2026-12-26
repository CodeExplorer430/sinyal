package io.github.codeexplorer430.sinyal.ui.components;

import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;

/** The system clipboard. Only what the user asks for goes there: other programs can read it. */
public final class Copying {

    private Copying() {
    }

    public static void text(String text) {
        ClipboardContent content = new ClipboardContent();
        content.putString(text);
        Clipboard.getSystemClipboard().setContent(content);
    }
}
