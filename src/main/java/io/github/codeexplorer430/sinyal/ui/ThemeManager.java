package io.github.codeexplorer430.sinyal.ui;

import io.github.codeexplorer430.sinyal.config.Preferences;
import io.github.codeexplorer430.sinyal.config.Theme;
import io.github.codeexplorer430.sinyal.ui.components.Motion;
import javafx.scene.Parent;
import javafx.scene.Scene;

/** Applies the chosen theme, larger text and reduced-motion state to a scene's stylesheets and root style classes. */
public final class ThemeManager {

    private final Preferences prefs;
    private final Motion motion;

    public ThemeManager(Preferences prefs, Motion motion) {
        this.prefs = prefs;
        this.motion = motion;
    }

    public void install(Scene scene) {
        apply(scene);
        prefs.themeProperty().addListener((o, a, b) -> apply(scene));
        prefs.largeTextProperty().addListener((o, a, b) -> apply(scene));
        prefs.motionProperty().addListener((o, a, b) -> apply(scene));
    }

    private void apply(Scene scene) {
        Theme theme = prefs.themeProperty().get();
        scene.getStylesheets().setAll(Resources.external("css/" + theme.stylesheet() + ".css"),
                Resources.external("css/components.css"));
        Parent root = scene.getRoot();
        if (root == null) {
            return;
        }
        root.getStyleClass().removeAll("theme-light", "theme-dark", "theme-classic", "large-text", "reduced-effects");
        root.getStyleClass().add("theme-" + theme.name().toLowerCase(java.util.Locale.ROOT));
        if (prefs.largeTextProperty().get()) {
            root.getStyleClass().add("large-text");
        }
        if (motion.isReduced()) {
            root.getStyleClass().add("reduced-effects");
        }
    }
}
