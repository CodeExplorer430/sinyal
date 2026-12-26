package io.github.codeexplorer430.sinyal.app;

import io.github.codeexplorer430.sinyal.config.Preferences;
import io.github.codeexplorer430.sinyal.config.WindowState;
import java.util.List;
import java.util.Optional;
import javafx.beans.value.ObservableValue;
import javafx.geometry.Rectangle2D;
import javafx.stage.Screen;
import javafx.stage.Stage;

/** Opens the window where it was closed, if it can be reached there, and notes where it goes. */
final class WindowPlacement {

    static final double MIN_WIDTH = 800;
    static final double MIN_HEIGHT = 600;
    /** The part of the title bar that must be on a screen, so that the mouse can take hold of it. */
    private static final double GRIP_WIDTH = 100;
    private static final double GRIP_HEIGHT = 20;

    private WindowPlacement() {
    }

    /**
     * The saved place, made smaller for the screen it is on but never smaller than the window may be.
     *
     * @param screens their usable areas now
     * @return empty when the title bar would be out of reach on every screen: then the default size, centred, is right
     */
    static Optional<Rectangle2D> fit(Rectangle2D saved, List<Rectangle2D> screens) {
        return screens.stream().filter(s -> canGrip(sizedFor(s, saved), s)).findFirst().map(s -> sizedFor(s, saved));
    }

    private static Rectangle2D sizedFor(Rectangle2D screen, Rectangle2D saved) {
        return new Rectangle2D(saved.getMinX(), saved.getMinY(), Math.max(MIN_WIDTH, Math.min(saved.getWidth(), screen.getWidth())),
                Math.max(MIN_HEIGHT, Math.min(saved.getHeight(), screen.getHeight())));
    }

    private static boolean canGrip(Rectangle2D window, Rectangle2D screen) {
        double wide = Math.min(window.getMaxX(), screen.getMaxX()) - Math.max(window.getMinX(), screen.getMinX());
        return wide >= GRIP_WIDTH && window.getMinY() >= screen.getMinY() && window.getMinY() + GRIP_HEIGHT <= screen.getMaxY();
    }

    /** Call before the stage is shown. */
    static void restore(Stage stage, Preferences prefs) {
        stage.setMinWidth(MIN_WIDTH);
        stage.setMinHeight(MIN_HEIGHT);
        WindowState saved = prefs.windowProperty().get();
        if (saved != null) {
            fit(new Rectangle2D(saved.x(), saved.y(), saved.width(), saved.height()),
                    Screen.getScreens().stream().map(Screen::getVisualBounds).toList()).ifPresent(place -> {
                        stage.setX(place.getMinX());
                        stage.setY(place.getMinY());
                        stage.setWidth(place.getWidth());
                        stage.setHeight(place.getHeight());
                    });
            stage.setMaximized(saved.maximized());
        }
        for (ObservableValue<?> part : List.of(stage.xProperty(), stage.yProperty(), stage.widthProperty(), stage.heightProperty(),
                stage.maximizedProperty())) {
            part.addListener((o, a, b) -> note(stage, prefs));
        }
    }

    /** In memory only; it is written when the program ends. */
    private static void note(Stage stage, Preferences prefs) {
        WindowState now = new WindowState(stage.getX(), stage.getY(), stage.getWidth(), stage.getHeight(), stage.isMaximized());
        if (!stage.isIconified() && now.isPossible()) { // while it is being opened some numbers are missing
            prefs.windowProperty().set(next(prefs.windowProperty().get(), now));
        }
    }

    /** A window that fills the screen keeps the numbers it had before, to go back to. */
    static WindowState next(WindowState last, WindowState now) {
        return now.maximized() && last != null ? new WindowState(last.x(), last.y(), last.width(), last.height(), true) : now;
    }
}
