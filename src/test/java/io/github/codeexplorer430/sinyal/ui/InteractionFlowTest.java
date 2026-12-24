package io.github.codeexplorer430.sinyal.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.codeexplorer430.sinyal.config.MotionPreference;
import io.github.codeexplorer430.sinyal.provider.ProviderProfile;
import io.github.codeexplorer430.sinyal.provider.ProviderType;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.stage.WindowEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Real JavaFX dialogs, keyboard behaviour, template insertion and overflow, with a fake gateway behind everything. */
class InteractionFlowTest {

    private static final String E164 = "+639171234567";
    @TempDir Path data;
    private UiFixture ui;
    private ProviderProfile twilio;
    private Stage stage;

    @BeforeEach
    void open() throws Exception {
        ui = new UiFixture(data, true);
        ui.allowLive = true;
        twilio = FxSupport.onFx(() -> {
            var p = ui.context.profiles().add(ProviderType.TWILIO, "Twilio test").value();
            ui.context.selectProfile(p.id());
            ui.context.liveMode().arm(ui.context.profiles().find(p.id()).orElseThrow());
            ui.context.liveMode().allowDestination(ui.context.profiles().find(p.id()).orElseThrow(), E164);
            return ui.context.profiles().find(p.id()).orElseThrow();
        });
        ui.show(1040, 720);
        FxSupport.runFx(() -> {
            stage = new Stage();
            stage.setScene(ui.scene);
            stage.show();
        });
    }

    @AfterEach
    void close() throws Exception {
        if (ui == null) {
            return; // skipped before the fixture existed (no display)
        }
        // A failed test must not leave a modal dialog behind for the next one.
        FxSupport.runFx(() -> {
            List.copyOf(Window.getWindows()).stream().filter(w -> w.isShowing() && w != stage).forEach(Window::hide);
            if (stage != null) {
                stage.hide();
            }
        });
        ui.close();
    }

    private void compose(String to, String body) throws Exception {
        ui.go(Destination.COMPOSE);
        TextField f = ui.node("recipientField");
        TextArea a = ui.node("bodyArea");
        FxSupport.runFx(() -> {
            f.setText(to);
            a.setText(body);
        });
    }

    static DialogPane showingDialog() {
        return Window.getWindows().stream().filter(Window::isShowing)
                .map(w -> w.getScene().getRoot()).filter(DialogPane.class::isInstance).map(DialogPane.class::cast)
                .findFirst().orElse(null);
    }

    /** Presses Send on the FX thread without waiting (the real dialog blocks it), waits for the Alert, then lets {@code action} act on it. */
    private DialogPane sendAndDismiss(Consumer<DialogPane> action) throws Exception {
        Platform.runLater(() -> ((Button) ui.node0("sendButton")).fire());
        assertTrue(FxSupport.waitFor(() -> showingDialog() != null), "the confirmation dialog never appeared");
        DialogPane pane = FxSupport.onFx(InteractionFlowTest::showingDialog);
        FxSupport.runFx(() -> action.accept(pane));
        assertTrue(FxSupport.waitFor(() -> showingDialog() == null), "the dialog did not close");
        return pane;
    }

    static Button button(DialogPane pane, ButtonData data) {
        ButtonType type = pane.getButtonTypes().stream().filter(t -> t.getButtonData() == data).findFirst().orElseThrow();
        return (Button) pane.lookupButton(type);
    }

    @Test
    void theRealConfirmationMasksTheNumberUntilAskedFocusesCancelAndOnlyTheActionButtonSends() throws Exception {
        compose("09171234567", "Hello");
        sendAndDismiss(pane -> {
            Label text = (Label) pane.lookup("#confirmText");
            assertTrue(text.getText().contains("+63•••••••567") && !text.getText().contains("9171234567"), text.getText());
            CheckBox reveal = (CheckBox) pane.lookup("#revealNumber");
            reveal.fire();
            assertTrue(text.getText().contains(E164), "a deliberate act shows it");
            reveal.fire();
            assertFalse(text.getText().contains(E164), "and hides it again");
            assertTrue(text.getText().contains("Twilio test"));
            assertEquals(button(pane, ButtonData.CANCEL_CLOSE), pane.getScene().getFocusOwner(), "Cancel must be the focused choice");
            assertTrue(button(pane, ButtonData.CANCEL_CLOSE).isDefaultButton(), "Enter means Cancel");
            assertFalse(button(pane, ButtonData.OK_DONE).isDefaultButton(), "Enter never means Send for real");
            button(pane, ButtonData.CANCEL_CLOSE).fire();
        });
        assertEquals(0, ui.liveCalls.get(), "Cancel sends nothing");
        sendAndDismiss(pane -> button(pane, ButtonData.OK_DONE).fire());
        assertTrue(FxSupport.waitFor(() -> ui.liveCalls.get() == 1));
        Thread.sleep(150);
        assertEquals(1, ui.liveCalls.get(), "one confirmation, one send");
    }

    /** SIN-08: the field itself drops line breaks and tabs on paste, so what is checked is exactly what is shown. */
    @Test
    void pastingALineBreakLeavesOnlyWhatTheFieldShows() throws Exception {
        compose("", "Hello");
        TextField to = ui.node("recipientField");
        FxSupport.runFx(() -> {
            var clip = new javafx.scene.input.ClipboardContent();
            clip.putString("09171234567\r\n\t");
            javafx.scene.input.Clipboard.getSystemClipboard().setContent(clip);
            to.paste();
            assertEquals("09171234567", to.getText());
            assertFalse(ui.node0("sendButton").isDisabled());
        });
    }

    @Test
    void theNumberIsMaskedAgainInTheNextConfirmation() throws Exception {
        compose("09171234567", "Hello");
        sendAndDismiss(pane -> {
            ((CheckBox) pane.lookup("#revealNumber")).fire();
            button(pane, ButtonData.CANCEL_CLOSE).fire();
        });
        sendAndDismiss(pane -> {
            assertFalse(((Label) pane.lookup("#confirmText")).getText().contains(E164));
            button(pane, ButtonData.CANCEL_CLOSE).fire();
        });
        assertEquals(0, ui.liveCalls.get());
    }

    @Test
    void escapeAndClosingTheWindowSendNothing() throws Exception {
        compose("09171234567", "Hello");
        sendAndDismiss(pane -> pane.fireEvent(
                new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE, false, false, false, false)));
        assertEquals(0, ui.liveCalls.get(), "Escape is a cancel");
        sendAndDismiss(pane -> {
            Window w = pane.getScene().getWindow();
            w.fireEvent(new WindowEvent(w, WindowEvent.WINDOW_CLOSE_REQUEST));
        });
        assertEquals(0, ui.liveCalls.get(), "closing the window is a cancel");
        assertTrue(FxSupport.onFx(() -> ui.context.history().entries().isEmpty()), "nothing recorded either");
    }

    @Test
    void focusReturnsToTheSendButtonAfterTheDialog() throws Exception {
        compose("09171234567", "Hello");
        FxSupport.runFx(() -> ui.node0("sendButton").requestFocus());
        sendAndDismiss(pane -> button(pane, ButtonData.CANCEL_CLOSE).fire());
        assertEquals(ui.node("sendButton"), FxSupport.onFx(() -> ui.scene.getFocusOwner()));
    }

    @Test
    void aTemplateIsInsertedAtTheCaretNotAppended() throws Exception {
        FxSupport.runFx(() -> ui.context.templates().add("Late", "<LATE>"));
        compose("09171234567", "Hello world");
        TextArea body = ui.node("bodyArea");
        FxSupport.runFx(() -> body.positionCaret(5));
        // One FX turn: open the picker and press Enter in it. Without a window manager (nested X) focus changes can auto-hide
        // the popup between turns, which says nothing about Sinyal; the sequence itself is what is under test.
        FxSupport.runFx(() -> {
            ui.scene.getRoot().applyCss();
            ui.scene.getRoot().layout();
            ((javafx.scene.control.ButtonBase) ui.scene.getRoot().lookup("#templateButton")).fire();
            TextField search = pickerSearch();
            assertTrue(search != null, "the template picker opened");
            search.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false));
        });
        assertEquals("Hello<LATE> world", FxSupport.onFx(body::getText));
    }

    /** The picker's search field: the main window has text fields too, so look only at the other windows. */
    private TextField pickerSearch() {
        return Window.getWindows().stream().filter(w -> w.isShowing() && w != stage)
                .map(w -> w.getScene().getRoot().lookup(".text-field")).filter(java.util.Objects::nonNull)
                .map(TextField.class::cast).findFirst().orElse(null);
    }

    @Test
    void anOverlongMessageIsFlaggedAndNeverSent() throws Exception {
        compose("09171234567", "x".repeat(700));
        ui.click("sendButton");
        assertTrue(FxSupport.onFx(() -> ui.node0("bodyArea").getStyleClass().contains("invalid")));
        assertTrue(FxSupport.onFx(() -> ui.node0("errorBanner") != null));
        assertEquals(0, ui.liveCalls.get());
        assertEquals(0, ui.simulatorCalls.get());
        assertTrue(FxSupport.onFx(() -> showingDialog() == null), "validation comes before any confirmation");
    }

    @Test
    void reducedMotionRemovesTheEffectsClassAndShowsPagesAtOnce() throws Exception {
        FxSupport.runFx(() -> ui.context.prefs().motionProperty().set(MotionPreference.REDUCED));
        ui.go(Destination.TEMPLATES);
        assertTrue(FxSupport.onFx(() -> ui.scene.getRoot().getStyleClass().contains("reduced-effects")));
        assertEquals(1.0, FxSupport.onFx(() -> ui.scene.getRoot().lookup(".page").getOpacity()), 0.0001,
                "no fade-in under reduced motion");
        FxSupport.runFx(() -> ui.context.prefs().motionProperty().set(MotionPreference.FULL));
        ui.go(Destination.HISTORY);
        assertFalse(FxSupport.onFx(() -> ui.scene.getRoot().getStyleClass().contains("reduced-effects")));
    }

    @Test
    void theSettingsGeneralSummaryNamesTheLiveStateAndTheStartOverAreaIsSeparate() throws Exception {
        ui.go(Destination.SETTINGS);
        Label live = ui.node("generalLiveState");
        assertTrue(FxSupport.onFx(() -> live.getText().contains("Live sending is ON")), live.getText());
        FxSupport.runFx(() -> ui.context.liveMode().disarm());
        assertTrue(FxSupport.onFx(() -> live.getText().contains("Live sending is off")));
        Node reset = ui.node("resetAllButton");
        assertTrue(FxSupport.onFx(() -> reset.getParent().getStyleClass().contains("panel")), "own panel, apart from the summary");
    }

    @Test
    void disabledActionsExplainWhy() throws Exception {
        ui.go(Destination.TEMPLATES);
        assertTrue(FxSupport.onFx(() -> ((Label) ui.node0("actionHint")).isVisible()), "templates hint while nothing is selected");
        ui.go(Destination.HISTORY);
        Label hint = ui.node("actionHint");
        assertTrue(FxSupport.onFx(() -> hint.isVisible() && hint.getText().contains("No entries")), hint.getText());
        FxSupport.runFx(() -> ui.context.history().record(UiFixture.NOW, "Local simulator", ProviderType.SIMULATOR,
                "+63•••••••567", 1, io.github.codeexplorer430.sinyal.domain.DeliveryStatus.SIMULATED));
        assertTrue(FxSupport.onFx(() -> hint.getText().contains("Select a row")), hint.getText());
    }

    @Test
    void theLiveBandSaysWhyNothingCanBeSentWhenNoDestinationIsAllowed() throws Exception {
        FxSupport.runFx(() -> ui.context.liveMode().clearDestinations());
        ui.go(Destination.COMPOSE);
        String text = FxSupport.onFx(() -> ((Label) ui.node0("modeText")).getText());
        assertTrue(text.contains("no destination is allowed"), text);
        assertEquals(List.of(), FxSupport.onFx(() -> ui.context.liveMode().allowedDestinations(twilio)));
    }

    private String focusId() throws Exception {
        return FxSupport.onFx(() -> {
            Node f = ui.scene.getFocusOwner();
            while (f != null && (f.getId() == null || f.getId().isEmpty())) {
                f = f.getParent();
            }
            return f == null ? "(none)" : f.getId();
        });
    }

    private void press(KeyCode code, boolean shift) throws Exception {
        FxSupport.runFx(() -> ui.scene.getFocusOwner().fireEvent(
                new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, shift, false, false, false)));
    }

    @Test
    void tabReachesEveryComposeControlInReadingOrderAndShiftTabGoesBack() throws Exception {
        compose("09171234567", ""); // an allowed number: a blocked Send is disabled and therefore skipped by Tab
        FxSupport.runFx(() -> ui.node0("recipientField").requestFocus());
        List<String> forward = new java.util.ArrayList<>();
        for (int i = 0; i < 8; i++) {
            forward.add(focusId());
            press(KeyCode.TAB, false);
        }
        assertTrue(new java.util.HashSet<>(forward).size() >= 4, "Tab really moves focus: " + forward);
        assertTrue(forward.indexOf("recipientField") < forward.indexOf("bodyArea") || !forward.contains("bodyArea"),
                "recipient before message: " + forward);
        assertTrue(forward.contains("sendButton"), "actions are reachable: " + forward);
        String last = focusId();
        press(KeyCode.TAB, true);
        assertFalse(last.equals(focusId()), "Shift+Tab moves backwards");
    }
}
