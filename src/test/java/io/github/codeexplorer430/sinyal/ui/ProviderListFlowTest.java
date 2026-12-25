package io.github.codeexplorer430.sinyal.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.codeexplorer430.sinyal.provider.ProviderProfile;
import io.github.codeexplorer430.sinyal.provider.ProviderType;
import java.nio.file.Path;
import java.util.List;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuButton;
import javafx.scene.control.TextField;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** TEST-03: adding, duplicating and removing providers with the real buttons and dialogs, both answers. Display lane. */
@Tag("display")
class ProviderListFlowTest {

    @TempDir Path data;
    private UiFixture ui;
    private RealDialogs answer;

    @BeforeEach
    void open() throws Exception {
        ui = new UiFixture(data, true);
        ui.show(1040, 720);
        answer = new RealDialogs(ui);
        ui.settings("SMS providers");
    }

    @AfterEach
    void close() throws Exception {
        answer.closeAll();
        ui.close();
    }

    private List<String> names() throws Exception {
        return FxSupport.onFx(() -> ui.context.profiles().profiles().stream().map(ProviderProfile::alias).toList());
    }

    private void fireAdd(ProviderType type) {
        ((MenuButton) ui.node0("addProfileButton")).getItems().stream()
                .filter(i -> i.getText().equals(type.displayName())).findFirst().orElseThrow().fire();
    }

    private void add(ProviderType type) throws Exception {
        ui.node("addProfileButton");
        FxSupport.runFx(() -> fireAdd(type));
    }

    private ProviderProfile chosen() throws Exception {
        ListView<ProviderProfile> list = ui.node("profileList");
        return FxSupport.onFx(() -> list.getSelectionModel().getSelectedItem());
    }

    private void edit(String text) throws Exception {
        TextField field = ui.node("field-accountSid");
        FxSupport.runFx(() -> field.setText(text));
    }

    private String sid() throws Exception {
        TextField field = ui.node("field-accountSid");
        return FxSupport.onFx(field::getText);
    }

    @Test
    void theMenuAddsEachTypeOpensItsFormAndNamesASecondOneApart() throws Exception {
        for (ProviderType type : ProviderType.values()) {
            if (!type.isSimulated()) {
                add(type);
                assertEquals(type, chosen().type());
                assertEquals(type.displayName(), chosen().alias());
            }
        }
        add(ProviderType.TWILIO);
        assertEquals("Twilio Messages 2", chosen().alias());
        assertTrue(ui.has("field-accountSid"));
        assertEquals(ProviderProfile.SIMULATOR_ID, FxSupport.onFx(() -> ui.context.profiles().selected().id()), "adding does not use it");
    }

    @Test
    void addingAsksAboutUnsavedEditsFirst() throws Exception {
        add(ProviderType.TWILIO);
        edit("AC1");
        answer.to(() -> fireAdd(ProviderType.VONAGE), false);
        assertEquals(List.of("Local simulator", "Twilio Messages"), names());
        assertEquals("AC1", sid());
        answer.to(() -> fireAdd(ProviderType.VONAGE), true);
        assertEquals(List.of("Local simulator", "Twilio Messages", "Vonage SMS"), names());
        assertEquals(ProviderType.VONAGE, chosen().type());
    }

    @Test
    void duplicatingCopiesTheSettingsButNoCredentialAndAsksAboutUnsavedEdits() throws Exception {
        ProviderProfile original = FxSupport.onFx(() -> ui.twilio("Twilio"));
        ui.secrets.put(original.id(), "authToken", "synthetic".toCharArray());
        ListView<ProviderProfile> list = ui.node("profileList");
        FxSupport.runFx(() -> list.getSelectionModel().select(1));
        ui.click("duplicateProfileButton");
        ProviderProfile copy = chosen();
        assertFalse(copy.id().equals(original.id()));
        assertEquals(original.settings(), copy.settings());
        assertTrue(ui.secrets.hasStored(original.id(), "authToken"));
        assertFalse(ui.secrets.hasStored(copy.id(), "authToken"));

        edit("AC1");
        answer.click("duplicateProfileButton", false);
        assertEquals("AC1", sid(), "Cancel keeps the edit");
        assertEquals(copy.id(), chosen().id());
        assertEquals(3, names().size(), "and makes no copy: " + names());
        answer.click("duplicateProfileButton", true);
        assertEquals(4, names().size(), names().toString());
        assertEquals("AC" + "0".repeat(32), sid(), "a copy of what was saved");
    }

    @Test
    void removingTheProviderInUseTurnsLiveOffAndForgetsItsCredentials() throws Exception {
        ProviderProfile twilio = FxSupport.onFx(() -> {
            ProviderProfile p = ui.twilio("Twilio");
            ui.context.selectProfile(p.id());
            ui.arm(p);
            ui.context.liveMode().allowDestination(p, "+639171234567");
            return p;
        });
        ListView<ProviderProfile> list = ui.node("profileList");
        FxSupport.runFx(() -> list.getSelectionModel().select(1));
        assertTrue(answer.click("removeProfileButton", false).contains("Remove \"Twilio\"?"));
        assertEquals(2, names().size());
        assertTrue(ui.context.liveMode().isArmedFor(twilio), "Cancel changes nothing");
        assertTrue(ui.secrets.hasStored(twilio.id(), "authToken"));

        answer.click("removeProfileButton", true);
        assertEquals(List.of("Local simulator"), names());
        assertEquals("", FxSupport.onFx(() -> ui.context.liveMode().armedProfileIdProperty().get()));
        assertEquals(List.of(), FxSupport.onFx(() -> ui.context.liveMode().allowedDestinations(twilio)));
        assertFalse(ui.secrets.hasStored(twilio.id(), "authToken"));
        assertEquals(ProviderProfile.SIMULATOR_ID, FxSupport.onFx(() -> ui.context.profiles().selected().id()));
        assertEquals(ProviderProfile.SIMULATOR_ID, chosen().id());
        assertTrue(ui.has("scenarioCombo"), "its form is gone as well");
        ui.close();
        try (UiFixture later = new UiFixture(data)) {
            assertEquals(1, FxSupport.onFx(() -> later.context.profiles().profiles().size()), "gone on disk too");
        }
    }

    @Test
    void removingAnotherProviderKeepsTheOneInUse() throws Exception {
        FxSupport.runFx(() -> {
            ProviderProfile p = ui.twilio("Twilio");
            ui.context.selectProfile(p.id());
        });
        add(ProviderType.VONAGE);
        answer.click("removeProfileButton", true);
        assertEquals(List.of("Local simulator", "Twilio"), names());
        assertEquals("Twilio", FxSupport.onFx(() -> ui.context.profiles().selected().alias()));
    }
}
