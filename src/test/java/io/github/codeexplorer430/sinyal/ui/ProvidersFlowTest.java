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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Click-through of Settings, SMS providers: edit, check, save, use, arm. Display lane. */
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

    @Test
    void useThenEnableLiveAsksAndSwitchingBackTurnsItOff() throws Exception {
        type("field-accountSid", "AC" + "a".repeat(32));
        type("field-from", "+15005550006");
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
}
