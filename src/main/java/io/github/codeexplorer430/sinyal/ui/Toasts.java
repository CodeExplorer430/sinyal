package io.github.codeexplorer430.sinyal.ui;

import io.github.codeexplorer430.sinyal.ui.components.Banner;
import io.github.codeexplorer430.sinyal.ui.components.Motion;
import javafx.animation.PauseTransition;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.util.Duration;

/** The short messages at the bottom right. At most one of them has a button, and it is always the newest offer. */
final class Toasts {

    /** Shows a short message; without an action label it has no button. */
    interface Toaster {
        void show(Banner.Tone tone, String message, String actionLabel, Runnable action);
    }

    private final Pane layer;
    private final Motion motion;
    private Node offer;
    /** Ends the offer; a new round starts as long as its button has the focus. */
    private PauseTransition offerLife = new PauseTransition();

    Toasts(Pane layer, Motion motion) {
        this.layer = layer;
        this.motion = motion;
    }

    /** @param actionLabel of the button that runs the action once; null for a message without a button */
    void show(Banner.Tone tone, String message, String actionLabel, Runnable action) {
        Label text = new Label(message);
        text.setWrapText(true);
        text.setMinHeight(Region.USE_PREF_SIZE);
        HBox toast = new HBox(10, tone.icon(), text);
        toast.getStyleClass().add("toast");
        toast.setMaxWidth(420);
        toast.setAccessibleText(message);
        toast.setMouseTransparent(actionLabel == null); // what lies behind a plain message can still be clicked
        PauseTransition life = new PauseTransition(Duration.seconds(tone == Banner.Tone.OK ? 3 : 8)); // bad news stays longer
        life.setOnFinished(e -> layer.getChildren().remove(toast));
        if (actionLabel != null) {
            Button button = new Button(actionLabel);
            button.setId("toastAction");
            button.getStyleClass().add("quiet");
            button.setMinWidth(Region.USE_PREF_SIZE);
            button.setAccessibleHelp(message);
            button.setOnAction(e -> {
                withdrawOffer();
                action.run();
            });
            toast.getChildren().add(button);
            withdrawOffer();
            life.setDuration(Duration.seconds(10));
            life.setOnFinished(e -> {
                if (button.getScene() != null && button.getScene().getFocusOwner() == button) {
                    life.playFromStart();
                } else {
                    withdrawOffer();
                }
            });
            offer = toast;
            offerLife = life;
        }
        layer.getChildren().add(toast);
        motion.enter(toast);
        life.play();
    }

    /** Leaves only what can still be used. */
    void clearPlain() {
        layer.getChildren().removeIf(toast -> toast != offer);
    }

    private void withdrawOffer() {
        offerLife.stop();
        layer.getChildren().remove(offer);
        offer = null;
    }

    PauseTransition offerLife() {
        return offerLife;
    }
}
