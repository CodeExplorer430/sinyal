package io.github.codeexplorer430.sinyal.ui;

import java.io.IOException;
import java.io.UncheckedIOException;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;

/** Loads the shell FXML. The only ui entry point other packages need. */
public final class MainView {

    private MainView() {
    }

    public static Parent load(AppContext context) {
        FXMLLoader loader = new FXMLLoader(Resources.url("fxml/shell.fxml"));
        loader.setControllerFactory(type -> new ShellController(context));
        try {
            return loader.load();
        } catch (IOException e) {
            throw new UncheckedIOException("Could not load the main window", e);
        }
    }
}
