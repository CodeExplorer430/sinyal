package io.github.codeexplorer430.sinyal.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.codeexplorer430.sinyal.config.MotionPreference;
import io.github.codeexplorer430.sinyal.config.Preferences;
import io.github.codeexplorer430.sinyal.ui.components.Banner;
import io.github.codeexplorer430.sinyal.ui.components.Motion;
import java.util.ArrayList;
import java.util.List;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** UI-23: the short message with a button. Display lane. */
@Tag("display")
class ToastsTest {

    private final List<String> done = new ArrayList<>();
    private VBox layer;
    private Button elsewhere;
    private Toasts toasts;

    @BeforeEach
    void open() throws Exception {
        FxSupport.requireDisplay();
        FxSupport.runFx(() -> {
            Preferences prefs = new Preferences();
            prefs.motionProperty().set(MotionPreference.REDUCED);
            layer = new VBox();
            elsewhere = new Button("Page");
            toasts = new Toasts(layer, new Motion(prefs));
            new Scene(new VBox(elsewhere, layer));
            elsewhere.requestFocus();
        });
    }

    private void offer(String name) {
        toasts.show(Banner.Tone.OK, name + " deleted", "Undo", () -> done.add(name));
    }

    private Button button() {
        return (Button) layer.lookup("#toastAction");
    }

    private List<String> shown() {
        return layer.getChildren().stream().map(Node::getAccessibleText).toList();
    }

    /** What happens when its time is over. */
    private void timeIsUp() {
        toasts.offerLife().getOnFinished().handle(null);
    }

    @Test
    void theButtonRunsItsActionOnceAndTheMessageGoes() throws Exception {
        FxSupport.runFx(() -> {
            offer("A");
            Button undo = button();
            assertTrue(undo.isFocusTraversable());
            assertEquals("A deleted", undo.getAccessibleHelp());
            undo.fire();
            assertEquals(List.of("A"), done);
            assertEquals(List.of(), shown());
        });
    }

    @Test
    void itStaysTenSecondsAndNeverGoesWhileItsButtonHasTheFocus() throws Exception {
        FxSupport.runFx(() -> {
            offer("A");
            assertTrue(toasts.offerLife().getDuration().greaterThanOrEqualTo(Duration.seconds(10)));
            button().requestFocus();
            timeIsUp();
            assertEquals(List.of("A deleted"), shown(), "in use");
            assertEquals(javafx.animation.Animation.Status.RUNNING, toasts.offerLife().getStatus(), "and it is looked at again");
            elsewhere.requestFocus();
            timeIsUp();
            assertEquals(List.of(), shown());
        });
    }

    @Test
    void aNewOfferReplacesTheOlderOneAndPlainMessagesDoNot() throws Exception {
        FxSupport.runFx(() -> {
            offer("A");
            toasts.show(Banner.Tone.OK, "Saved", null, null);
            assertEquals(List.of("A deleted", "Saved"), shown());
            offer("B");
            assertEquals(List.of("Saved", "B deleted"), shown());
            button().fire();
            assertEquals(List.of("B"), done);
        });
    }

    @Test
    void onlyAMessageWithAButtonTakesTheMouseAndSurvivesAChangeToCompose() throws Exception {
        FxSupport.runFx(() -> {
            offer("A");
            toasts.show(Banner.Tone.OK, "Saved", null, null);
            assertFalse(layer.getChildren().get(0).isMouseTransparent());
            assertTrue(layer.getChildren().get(1).isMouseTransparent());
            toasts.clearPlain();
            assertEquals(List.of("A deleted"), shown());
        });
    }
}
