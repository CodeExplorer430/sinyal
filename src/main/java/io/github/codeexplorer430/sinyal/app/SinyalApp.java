package io.github.codeexplorer430.sinyal.app;

import io.github.codeexplorer430.sinyal.ui.AppContext;
import io.github.codeexplorer430.sinyal.ui.MainView;
import javafx.application.Application;
import javafx.scene.Scene;
import javafx.stage.Stage;

/** Entry point. Starts every launch on the local simulator, with no network activity. */
public final class SinyalApp extends Application {

    private AppContext context;

    public SinyalApp() {
        super();
    }

    @Override
    public void start(Stage stage) {
        context = AppContext.createDefault();
        Scene scene = new Scene(MainView.load(context), 1040, 720);
        context.theme().install(scene);
        stage.setTitle("Sinyal — JavaFX SMS Client");
        stage.getIcons().add(new javafx.scene.image.Image(
                SinyalApp.class.getResourceAsStream("/io/github/codeexplorer430/sinyal/icons/sinyal-icon-256.png")));
        stage.setMinWidth(800);
        stage.setMinHeight(600);
        stage.setScene(scene);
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
            context.close();
        }
    }

    public static void main(String[] args) {
        launch(args);
    }
}
