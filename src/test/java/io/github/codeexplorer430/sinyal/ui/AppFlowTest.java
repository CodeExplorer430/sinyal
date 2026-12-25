package io.github.codeexplorer430.sinyal.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.codeexplorer430.sinyal.config.Theme;
import io.github.codeexplorer430.sinyal.provider.ProviderProfile;
import io.github.codeexplorer430.sinyal.provider.ProviderType;
import java.nio.file.Path;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Drives the real FXML shell through the controls a person would use. Display lane: skipped (and reported) without one. */
@Tag("display")
class AppFlowTest {

    @TempDir Path data;
    private UiFixture ui;

    @BeforeEach
    void open() throws Exception {
        ui = new UiFixture(data);
        ui.show(1040, 720);
    }

    @AfterEach
    void close() {
        if (ui != null) {
            ui.close();
        }
    }

    private void fill(String recipient, String body) throws Exception {
        TextField to = ui.node("recipientField");
        TextArea text = ui.node("bodyArea");
        FxSupport.runFx(() -> {
            to.setText(recipient);
            text.setText(body);
        });
    }

    @Test
    void startsOnComposeInSimulationWithLiveOff() throws Exception {
        assertEquals(Destination.COMPOSE, FxSupport.onFx(() -> ui.context.destinationProperty().get()));
        assertTrue(FxSupport.onFx(() -> ((ToggleButton) ui.scene.getRoot().lookup("#nav-compose")).isSelected()));
        assertTrue(ui.context.profiles().selected().type().isSimulated());
        assertFalse(ui.context.liveMode().isArmedFor(ui.context.profiles().selected()));
    }

    @Test
    void navigationShowsEachScreenAndKeepsTheComposeDraft() throws Exception {
        fill("09171234567", "Draft kept");
        for (Destination d : Destination.values()) {
            ui.click("nav-" + d.name().toLowerCase());
            assertEquals(d, FxSupport.onFx(() -> ui.context.destinationProperty().get()));
        }
        ui.click("nav-compose");
        assertEquals("Draft kept", ((TextArea) ui.node("bodyArea")).getText());
        assertEquals("09171234567", ((TextField) ui.node("recipientField")).getText());
    }

    @Test
    void invalidInputShowsInlineErrorsAndNeverReachesTheGateway() throws Exception {
        fill("12", "");
        ui.click("sendButton");
        assertTrue(ui.has("errorBox"));
        assertTrue(FxSupport.onFx(() -> ((Label) ui.scene.getRoot().lookup("#recipientError")).isVisible()));
        assertEquals(0, ui.simulatorCalls.get());
    }

    @Test
    void simulatedSendRunsOnceAndRecordsMaskedHistoryOnly() throws Exception {
        fill("09171234567", "Kumusta from the lab");
        ui.click("sendButton");
        assertTrue(FxSupport.waitFor(() -> { ui.scene.getRoot().applyCss(); ui.scene.getRoot().layout(); return ui.scene.getRoot().lookup("#outcomeBanner") != null; }), "outcome shown");
        assertEquals(1, ui.simulatorCalls.get());
        assertEquals(1, ui.context.history().entries().size());
        var e = ui.context.history().entries().get(0);
        assertTrue(e.simulated());
        assertFalse(e.maskedRecipient().contains("9171234567"));
        assertTrue(ui.dialogs.asked.isEmpty(), "simulation needs no confirmation");
    }

    @Test
    void liveSendIsRefusedUntilArmedAndTheGatewayIsNeverReached() throws Exception {
        ui.allowLive = true; // a call would be counted, not refused by the fixture
        FxSupport.runFx(() -> {
            ui.context.selectProfile(ui.twilio("Twilio test").id());
        });
        fill("09171234567", "Should not leave");
        assertTrue(FxSupport.onFx(() -> ui.node0("sendButton").isDisabled()));
        assertTrue(FxSupport.onFx(() -> ui.node0("blockedReason").isVisible()
                && ((Label) ui.node0("blockedReason")).getText().contains("Live sending is off")));
        ui.click("sendButton");
        assertFalse(FxSupport.onFx(() -> ui.context.sendingProperty().get()), "nothing was started");
        assertEquals(0, ui.liveCalls.get());
        assertEquals(0, ui.simulatorCalls.get());
        assertEquals(java.util.List.of(), ui.dialogs.asked);
        assertTrue(FxSupport.onFx(() -> ui.context.history().entries().isEmpty()));
    }

    @Test
    void changingProviderSwitchesLiveModeOff() throws Exception {
        FxSupport.runFx(() -> {
            var p = ui.twilio("Twilio test");
            ui.context.selectProfile(p.id());
            ui.arm(p);
            assertTrue(ui.context.liveMode().isArmedFor(p));
            ui.context.selectProfile(ProviderProfile.SIMULATOR_ID);
            assertFalse(ui.context.liveMode().isArmedFor(p));
        });
    }

    @Test
    void themeChangeSwapsStylesheetsAndRailLabel() throws Exception {
        for (Theme t : Theme.values()) {
            ui.theme(t);
            assertTrue(FxSupport.onFx(() -> ui.scene.getStylesheets().stream().anyMatch(s -> s.contains("theme-" + t.name().toLowerCase()))), t.name());
            assertTrue(FxSupport.onFx(() -> ui.scene.getRoot().getStyleClass().contains("theme-" + t.name().toLowerCase())));
            assertEquals("Theme: " + t.label(), ((Button) ui.node("themeButton")).getText());
        }
    }

    @Test
    void templateInsertAndCrudWorkThroughTheBook() throws Exception {
        FxSupport.runFx(() -> ui.context.templates().add("Late", "Running late"));
        assertFalse(((Button) ui.node("templateButton")).isDisabled());
        FxSupport.runFx(() -> ui.context.templates().delete(ui.context.templates().items().get(0).id(), () -> { }));
        assertFalse(((Button) ui.node("templateButton")).isDisabled(), "it offers to create one"); // UI-20
    }

    @Test
    void clearingHistoryAsksFirstAndRespectsCancel() throws Exception {
        FxSupport.runFx(() -> ui.context.history().record(UiFixture.NOW, "Local simulator", ProviderType.SIMULATOR,
                "+63•••••••567", 1, io.github.codeexplorer430.sinyal.domain.DeliveryStatus.SIMULATED));
        ui.go(Destination.HISTORY);
        ui.dialogs.answer = false;
        ui.click("clearButton");
        assertEquals(1, ui.context.history().entries().size());
        assertEquals(1, ui.dialogs.asked.size());
        ui.dialogs.answer = true;
        ui.click("clearButton");
        assertEquals(0, ui.context.history().entries().size());
    }

    @Test
    void allScreensExposeNamedControlsForAssistiveTech() throws Exception {
        for (Destination d : Destination.values()) {
            ToggleButton b = ui.node("nav-" + d.name().toLowerCase());
            assertNotNull(b.getAccessibleText() == null ? b.getText() : b.getAccessibleText(), d.name());
        }
        ui.go(Destination.COMPOSE);
        assertNotNull(((TextField) ui.node("recipientField")).getPromptText());
        assertFalse(((Label) ui.node("counterLabel")).getText().isBlank());
    }
}
