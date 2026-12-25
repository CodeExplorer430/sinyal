package io.github.codeexplorer430.sinyal.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.codeexplorer430.sinyal.config.Theme;
import io.github.codeexplorer430.sinyal.data.HistoryEntry;
import io.github.codeexplorer430.sinyal.domain.DeliveryStatus;
import io.github.codeexplorer430.sinyal.provider.ProviderProfile;
import io.github.codeexplorer430.sinyal.provider.ProviderType;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javafx.scene.control.ListView;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** R1: the reset button on the General tab does what its question says, and saved history is not part of it. Display lane. */
@Tag("display")
class SettingsResetFlowTest {

    private static final String E164 = "+639171234567";
    private static final long DAY = 86400;
    @TempDir Path data;

    private static void record(UiFixture ui, String alias, long daysAgo) {
        ui.context.history().record(UiFixture.NOW.minusSeconds(daysAgo * DAY), alias, ProviderType.SIMULATOR,
                "+63•••••••567", 1, DeliveryStatus.SIMULATED);
    }

    private static List<String> names(UiFixture ui) throws Exception {
        return FxSupport.onFx(() -> ui.context.history().entries().stream().map(HistoryEntry::providerAlias).toList());
    }

    /** An armed fake provider with a stored credential, and unsaved edits to it in the form. */
    private static ProviderProfile armedProviderWithADirtyDraft(UiFixture ui) throws Exception {
        ProviderProfile twilio = FxSupport.onFx(() -> {
            var added = ui.context.profiles().add(ProviderType.TWILIO, "Twilio test").value();
            var p = new ProviderProfile(added.id(), added.alias(), added.type(),
                    Map.of("accountSid", "AC" + "0".repeat(32), "from", "+15005550006"));
            ui.context.profiles().replace(p);
            ui.context.selectProfile(p.id());
            ui.secrets.put(p.id(), "authToken", "synthetic-stored".toCharArray());
            ui.context.liveMode().arm(p);
            ui.context.liveMode().allowDestination(p, E164);
            return p;
        });
        ui.settings("SMS providers");
        TextField from = ui.node("field-from");
        PasswordField token = ui.node("secret-authToken");
        FxSupport.runFx(() -> {
            from.setText("+15005550009");
            token.setText("synthetic-unsaved");
        });
        return twilio;
    }

    @Test
    void savedHistoryItsAgeLimitAndTemplatesSurviveAResetAndARestart() throws Exception {
        List<String> changes = new ArrayList<>();
        try (UiFixture ui = new UiFixture(data)) {
            FxSupport.runFx(() -> {
                ui.context.prefs().persistHistoryProperty().set(true);
                ui.context.prefs().setRetentionDays(90);
                record(ui, "forty-five days", 45);
                record(ui, "one day", 1);
                ui.context.templates().add("Pickup", "See you at 6 PM.");
                ui.context.prefs().themeProperty().set(Theme.DARK);
                ui.context.prefs().persistHistoryProperty().addListener((o, a, b) -> changes.add("saving " + b));
                ui.context.prefs().retentionDaysProperty().addListener((o, a, b) -> changes.add("days " + b));
            });
            ui.show(1040, 720);
            ProviderProfile twilio = armedProviderWithADirtyDraft(ui);
            ui.settings("General");

            ui.dialogs.answer = false;
            ui.click("resetAllButton");
            assertEquals(1, ui.dialogs.asked.size());
            FxSupport.runFx(() -> {
                assertTrue(ui.context.liveMode().isArmedFor(twilio), "Cancel changes nothing");
                assertEquals(Theme.DARK, ui.context.prefs().themeProperty().get());
                assertEquals("+15005550009", ((TextField) ui.node0("field-from")).getText(), "unsaved edits included");
            });

            ui.dialogs.answer = true;
            ui.click("resetAllButton");
            assertEquals(List.of(), changes, "history saving is never switched off, not even for a moment");
            assertEquals(List.of("one day", "forty-five days"), names(ui));
            assertEquals(2, ui.dialogs.asked.size(), "one question, and none about the unsaved edits: " + ui.dialogs.asked);
            FxSupport.runFx(() -> {
                assertEquals(Theme.LIGHT, ui.context.prefs().themeProperty().get());
                assertEquals(ProviderProfile.SIMULATOR_ID, ui.context.profiles().selected().id());
                assertEquals(1, ui.context.profiles().profiles().size());
                assertEquals("", ui.context.liveMode().armedProfileIdProperty().get());
                assertFalse(ui.secrets.hasStored(twilio.id(), "authToken"));
            });
            assertFalse(ui.has("secret-authToken"), "the form no longer holds the removed provider or what was typed for it");
            ListView<ProviderProfile> list = ui.node("profileList");
            assertEquals(ProviderProfile.SIMULATOR_ID, FxSupport.onFx(() -> list.getSelectionModel().getSelectedItem().id()));
        }
        assertTrue(Files.exists(data.resolve("history.json")));
        try (UiFixture again = new UiFixture(data)) {
            assertEquals(List.of("one day", "forty-five days"), names(again));
            FxSupport.runFx(() -> {
                assertTrue(again.context.prefs().persistHistoryProperty().get());
                assertEquals(90, again.context.prefs().retentionDaysProperty().get());
                assertEquals("Pickup", again.context.templates().items().get(0).name());
                assertEquals(1, again.context.profiles().profiles().size());
            });
        }
    }

    @Test
    void sessionOnlyHistoryStaysOnScreenAndIsNotSavedByAReset() throws Exception {
        try (UiFixture ui = new UiFixture(data)) {
            FxSupport.runFx(() -> record(ui, "session", 1));
            ui.show(1040, 720);
            ui.settings("General");
            ui.click("resetAllButton");
            assertEquals(List.of("session"), names(ui));
            assertFalse(FxSupport.onFx(() -> ui.context.prefs().persistHistoryProperty().get()));
        }
        assertFalse(Files.exists(data.resolve("history.json")));
    }

    @Test
    void onlyThePrivacyTabDeletesSavedHistoryAndOnlyAfterApproval() throws Exception {
        try (UiFixture ui = new UiFixture(data)) {
            FxSupport.runFx(() -> {
                ui.context.prefs().persistHistoryProperty().set(true);
                record(ui, "saved", 1);
            });
            ui.show(1040, 720);
            ui.settings("Privacy");
            ui.dialogs.answer = false;
            ui.click("keepHistoryCheck");
            assertTrue(FxSupport.onFx(() -> ui.context.prefs().persistHistoryProperty().get()), "Cancel keeps saving on");
            assertTrue(FxSupport.waitFor(() -> Files.exists(data.resolve("history.json"))));
            ui.dialogs.answer = true;
            ui.click("keepHistoryCheck");
            assertTrue(FxSupport.waitFor(() -> !Files.exists(data.resolve("history.json"))), "approved, so deleted");
        }
    }
}
