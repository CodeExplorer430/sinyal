package io.github.codeexplorer430.sinyal.ui.components;

import io.github.codeexplorer430.sinyal.config.MotionPreference;
import io.github.codeexplorer430.sinyal.config.Preferences;
import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.animation.TranslateTransition;
import javafx.beans.value.WritableValue;
import javafx.scene.Node;
import javafx.util.Duration;

/**
 * The one place that decides whether and how things move. With reduced motion every animation is
 * skipped and the end state is applied immediately. JavaFX 21 cannot read the operating-system
 * "reduce motion" setting, so AUTO honours the {@code SINYAL_REDUCED_MOTION=1} environment variable instead.
 */
public final class Motion {

    private static final Interpolator EASE_OUT = Interpolator.SPLINE(0.16, 1, 0.3, 1);

    private final Preferences prefs;
    private final boolean systemHint;

    public Motion(Preferences prefs) {
        this(prefs, "1".equals(System.getenv("SINYAL_REDUCED_MOTION")));
    }

    public Motion(Preferences prefs, boolean systemHint) {
        this.prefs = prefs;
        this.systemHint = systemHint;
    }

    public boolean isReduced() {
        MotionPreference p = prefs.motionProperty().get();
        return p == MotionPreference.REDUCED || p == MotionPreference.AUTO && systemHint;
    }

    /** Fade and a small upward settle for a page that was just swapped in. */
    public void enter(Node node) {
        if (isReduced()) {
            node.setOpacity(1);
            node.setTranslateY(0);
            return;
        }
        node.setOpacity(0);
        node.setTranslateY(6);
        FadeTransition fade = new FadeTransition(Duration.millis(160), node);
        fade.setToValue(1);
        fade.setInterpolator(EASE_OUT);
        TranslateTransition move = new TranslateTransition(Duration.millis(160), node);
        move.setToY(0);
        move.setInterpolator(EASE_OUT);
        fade.play();
        move.play();
    }

    /** Animates a numeric property, or sets it at once when motion is reduced. */
    public void animate(WritableValue<Number> property, double to, int millis) {
        if (isReduced()) {
            property.setValue(to);
            return;
        }
        new Timeline(new KeyFrame(Duration.millis(millis), new KeyValue(property, to, EASE_OUT))).play();
    }
}
