package io.github.codeexplorer430.sinyal.ui;

import java.nio.file.Path;
import java.util.Optional;
import javafx.scene.Node;

/** Confirmations the UI needs. An interface so tests can answer without showing a window. */
public interface Dialogs {

    /**
     * Asks before a destructive or live action; Cancel is the default.
     *
     * @param anchor node whose window owns the dialog and which gets focus back afterwards
     */
    boolean confirm(Node anchor, String title, String message, String actionLabel);

    /** As {@link #confirm}, with more than one way to go on. @return the index of the chosen action, or -1 for Cancel */
    int choose(Node anchor, String title, String message, String... actions);

    /**
     * As {@link #confirm}, for a message that contains {@code masked}. The dialog offers a control that shows
     * {@code full} in its place, in that dialog only.
     */
    boolean confirmMasked(Node anchor, String title, String message, String actionLabel, String masked, String full);

    /** Plain information the user must acknowledge. */
    void inform(Node anchor, String title, String message);

    /** Where to write a file; empty when the user changed their mind. Asks before a file is replaced. */
    Optional<Path> saveFile(Node anchor, String title, String suggestedName);

    /** Shows a folder in the file manager of the system. @param onFailure runs on the JavaFX thread if that did not work */
    void openFolder(Path folder, Runnable onFailure);
}
