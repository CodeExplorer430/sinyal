package io.github.codeexplorer430.sinyal.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.codeexplorer430.sinyal.provider.ProviderProfile;
import io.github.codeexplorer430.sinyal.provider.ProviderType;
import java.nio.file.Path;
import javafx.scene.control.ListView;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextField;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Click-through of Settings, SMS providers: edit, check, save, use, arm. Display lane. */
@Tag("display")
class ProvidersFlowTest {

    private static final String SECRET = "synthetic-secret-123";
    @TempDir Path data;
    private UiFixture ui;
    private ProviderProfile twilio;

    @BeforeEach
    void open() throws Exception {
        ui = new UiFixture(data);
        twilio = FxSupport.onFx(() -> ui.context.profiles().add(ProviderType.TWILIO, "Twilio test").value());
        ui.show(1040, 720);
        ui.go(Destination.SETTINGS);
        FxSupport.runFx(() -> {
            ui.scene.getRoot().applyCss();
            ui.scene.getRoot().layout();
            TabPane tabs = (TabPane) ui.scene.getRoot().lookup(".tab-pane");
            tabs.getSelectionModel().select(1);
        });
        ListView<ProviderProfile> list = ui.node("profileList");
        FxSupport.runFx(() -> list.getSelectionModel().select(twilio));
    }

    @AfterEach
    void close() {
        if (ui != null) {
            ui.close();
        }
    }

    private void type(String id, String text) throws Exception {
        TextField field = ui.node(id);
        FxSupport.runFx(() -> field.setText(text));
    }

    private boolean banner(String tone) throws Exception {
        return FxSupport.onFx(() -> ui.scene.getRoot().lookupAll(".banner").stream().anyMatch(n -> n.getStyleClass().contains(tone)));
    }

    @Test
    void badValuesAreReportedLocallyAndNothingIsSaved() throws Exception {
        type("field-accountSid", "AC123");
        type("field-from", "12");
        ui.click("validateProfileButton");
        assertTrue(banner("danger"));
        ui.click("saveProfileButton");
        assertTrue(banner("danger"));
        assertFalse(ui.context.profiles().find(twilio.id()).orElseThrow().settings().containsKey("accountSid"));
    }

    @Test
    void validEditsSaveWithoutPersistingTheSecretAndNeverArmLive() throws Exception {
        type("field-accountSid", "AC" + "a".repeat(32));
        type("field-from", "+15005550006");
        PasswordField token = ui.node("secret-authToken");
        FxSupport.runFx(() -> token.setText(SECRET));
        ui.click("validateProfileButton");
        assertTrue(banner("ok"));
        ui.click("saveProfileButton");
        var saved = ui.context.profiles().find(twilio.id()).orElseThrow();
        assertEquals("AC" + "a".repeat(32), saved.settings().get("accountSid"));
        assertFalse(saved.settings().toString().contains(SECRET));
        assertTrue(ui.secrets.hasStored(twilio.id(), "authToken"));
        assertFalse(ui.context.liveMode().isArmedFor(saved), "saving never arms live sending");
        assertTrue(FxSupport.onFx(() -> {
            try {
                return !java.nio.file.Files.readString(data.resolve("settings.json")).contains(SECRET);
            } catch (java.io.IOException e) {
                return false;
            }
        }));
    }

    /** UI-12: the live switch refuses with the list that "Check settings" shows, on both screens and below them. */
    @Test
    void liveStaysOffWhileTheProfileIsIncompleteAndTheReasonNamesWhatIsMissing() throws Exception {
        ui.click("useProfileButton");
        ui.click("liveProfileButton");
        assertRefused("Account SID is required.", "Auth Token is not set.");
        type("field-accountSid", "AC" + "a".repeat(32));
        type("field-from", "Sinyal");
        ui.click("saveProfileButton");
        ui.click("liveProfileButton");
        String refusal = assertRefused("Auth Token is not set.");
        assertFalse(refusal.contains("Account SID"), refusal);

        ui.click("validateProfileButton");
        String check = FxSupport.onFx(() -> ui.scene.getRoot().lookupAll(".banner.danger").iterator().next().getAccessibleText());
        assertTrue(refusal.lines().filter(line -> line.contains("Auth Token")).allMatch(check::contains), check + "\n" + refusal);

        ui.go(Destination.COMPOSE);
        ui.click("modeLink");
        assertRefused("Auth Token is not set.");
        ProviderProfile now = ui.context.profiles().selected();
        FxSupport.runFx(() -> org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class, () -> ui.context.liveMode().arm(now)));

        ui.secrets.put(now.id(), "authToken", SECRET.toCharArray());
        ui.click("modeLink");
        assertTrue(ui.context.liveMode().isArmedFor(now), "complete, and the question was answered with yes");
    }

    /** What was complete before the question may be gone when it is answered. */
    @Test
    void aCredentialForgottenBehindTheQuestionKeepsLiveOffAndSaysWhy() throws Exception {
        ProviderProfile twilio = FxSupport.onFx(() -> {
            ProviderProfile p = ui.twilio("Complete");
            ui.context.selectProfile(p.id());
            return p;
        });
        ui.secrets.put(twilio.id(), "authToken", SECRET.toCharArray());
        ui.dialogs.whileOpen = ui.context::forgetCredentials;
        ui.go(Destination.COMPOSE);
        ui.click("modeLink");
        assertTrue(ui.dialogs.asked.get(0).startsWith("Enable live sending?"), ui.dialogs.asked.toString());
        assertEquals(2, ui.dialogs.asked.size(), ui.dialogs.asked.toString());
        assertRefused("Auth Token is not set.");
    }

    private String assertRefused(String... reasons) throws Exception {
        String last = ui.dialogs.asked.get(ui.dialogs.asked.size() - 1);
        assertTrue(last.startsWith("INFO Live sending cannot be turned on"), last);
        for (String reason : reasons) {
            assertTrue(last.contains(reason), last);
        }
        assertEquals("", FxSupport.onFx(() -> ui.context.liveMode().armedProfileIdProperty().get()));
        return last;
    }

    @Test
    void useThenEnableLiveAsksAndSwitchingBackTurnsItOff() throws Exception {
        type("field-accountSid", "AC" + "a".repeat(32));
        type("field-from", "+15005550006");
        type("secret-authToken", SECRET);
        ui.click("saveProfileButton");
        ui.click("useProfileButton");
        assertEquals(twilio.id(), ui.context.profiles().selected().id());
        ui.dialogs.answer = false;
        ui.click("liveProfileButton");
        assertFalse(ui.context.liveMode().isArmedFor(ui.context.profiles().selected()));
        ui.dialogs.answer = true;
        ui.click("liveProfileButton");
        assertTrue(ui.context.liveMode().isArmedFor(ui.context.profiles().selected()));
        FxSupport.runFx(() -> ui.context.selectProfile(ProviderProfile.SIMULATOR_ID));
        assertFalse(ui.context.liveMode().isArmedFor(twilio));
        assertEquals(0, ui.simulatorCalls.get());
    }

    @Test
    void leavingADirtyProfileAsksAndCancelKeepsTheEdit() throws Exception {
        type("field-accountSid", "AC" + "b".repeat(32));
        ListView<ProviderProfile> list = ui.node("profileList");
        ui.dialogs.answer = false;
        FxSupport.runFx(() -> list.getSelectionModel().select(0));
        assertTrue(ui.dialogs.asked.stream().anyMatch(s -> s.contains("Discard your changes")));
        assertEquals(twilio, FxSupport.onFx(() -> list.getSelectionModel().getSelectedItem()));
        TextField field = ui.node("field-accountSid");
        assertEquals("AC" + "b".repeat(32), FxSupport.onFx(field::getText));
    }

    /** CODE-13: choosing an outcome replaces the simulator's profile, and it stays the one in use. */
    @Test
    void theSimulatorStaysInUseAfterChoosingAnOutcome() throws Exception {
        ListView<ProviderProfile> list = ui.node("profileList");
        FxSupport.runFx(() -> list.getSelectionModel().select(0));
        javafx.scene.control.ComboBox<io.github.codeexplorer430.sinyal.provider.SimulatorScenario> outcome = ui.node("scenarioCombo");
        FxSupport.runFx(() -> outcome.setValue(io.github.codeexplorer430.sinyal.provider.SimulatorScenario.TIMEOUT));
        javafx.scene.control.Button use = ui.node("useProfileButton");
        assertEquals("In use", use.getText());
        assertTrue(use.isDisabled());
        javafx.scene.control.Label facts = ui.node("summaryFacts");
        assertTrue(facts.getText().endsWith("• in use"), facts.getText());
    }
}
