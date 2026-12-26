package io.github.codeexplorer430.sinyal.app;

import io.github.codeexplorer430.sinyal.ui.AppContext;
import io.github.codeexplorer430.sinyal.ui.MainView;
import io.github.codeexplorer430.sinyal.ui.UnexpectedErrors;
import javafx.application.Application;
import javafx.scene.Scene;
import javafx.stage.Stage;

/** Entry point. Starts every launch on the local simulator, with no network activity. */
public final class SinyalApp extends Application {

    private static final UnexpectedErrors ERRORS = new UnexpectedErrors();
    private static volatile boolean failed;

    private AppContext context;

    public SinyalApp() {
        super();
    }

    @Override
    public void start(Stage stage) {
        try {
            open(stage);
        } catch (RuntimeException | Error e) {
            failed = true;
            ERRORS.startFailed(e); // when its message, the only window, is closed, JavaFX ends the program
        }
    }

    private void open(Stage stage) {
        context = AppContext.createDefault(ERRORS);
        Scene scene = new Scene(MainView.load(context), 1040, 720);
        context.theme().install(scene);
        ERRORS.attach(scene.getRoot());
        stage.setTitle("Sinyal — JavaFX SMS Client");
        stage.getIcons().add(new javafx.scene.image.Image(
                SinyalApp.class.getResourceAsStream("/io/github/codeexplorer430/sinyal/icons/sinyal-icon-256.png")));
        stage.setScene(scene);
        WindowPlacement.restore(stage, context.prefs());
        stage.setOnCloseRequest(e -> {
            if (!context.readyToClose(scene.getRoot())) {
                e.consume();
            }
        });
        stage.focusedProperty().addListener((o, was, focused) -> context.history().expire());
        stage.show();
    }

    @Override
    public void stop() {
        if (context != null) {
            context.saveWindow();
            context.close();
        }
    }

    public static void main(String[] args) {
        Thread.setDefaultUncaughtExceptionHandler(ERRORS);
        launch(args);
        if (failed) {
            System.exit(1);
        }
    }
}
