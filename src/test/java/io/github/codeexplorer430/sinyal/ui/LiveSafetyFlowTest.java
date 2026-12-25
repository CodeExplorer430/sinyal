package io.github.codeexplorer430.sinyal.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.codeexplorer430.sinyal.data.HistoryStats;
import io.github.codeexplorer430.sinyal.domain.DeliveryStatus;
import io.github.codeexplorer430.sinyal.net.JdkHttpTransport;
import io.github.codeexplorer430.sinyal.net.LoopbackServer;
import io.github.codeexplorer430.sinyal.provider.ProviderProfile;
import io.github.codeexplorer430.sinyal.provider.ProviderType;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Allowed destinations panel and the live confirmation, driven through the real screens with a fake gateway. */
@Tag("display")
class LiveSafetyFlowTest {

    private static final String E164 = "+639171234567";
    @TempDir Path data;
    private UiFixture ui;
    private ProviderProfile twilio;

    @BeforeEach
    void open() throws Exception {
        ui = new UiFixture(data);
        twilio = FxSupport.onFx(() -> {
            var p = ui.twilio("Twilio test");
            ui.context.selectProfile(p.id());
            return p;
        });
        ui.show(1040, 720);
    }

    @AfterEach
    void close() {
        if (ui != null) {
            ui.close();
        }
    }

    private void openProviders() throws Exception {
        ui.go(Destination.SETTINGS);
        FxSupport.runFx(() -> ((TabPane) ui.scene.getRoot().lookup(".tab-pane")).getSelectionModel().select(1));
    }

    private void allowViaPanel(String text) throws Exception {
        TextField field = ui.node("allowNumberField");
        FxSupport.runFx(() -> field.setText(text));
        ui.click("allowAddButton");
    }

    private List<String> listed() throws Exception {
        ListView<String> list = ui.node("allowList");
        return FxSupport.onFx(() -> List.copyOf(list.getItems()));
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

    @Test
    void panelRejectsBadNumbersAndStoresOnlyTheCanonicalForm() throws Exception {
        openProviders();
        allowViaPanel("12");
        assertTrue(listed().isEmpty());
        assertTrue(FxSupport.onFx(() -> ((Label) ui.node0("allowNumberError")).isVisible()));
        allowViaPanel("09171234567");
        allowViaPanel("+63 917 123 4567");
        assertEquals(List.of(E164), listed(), "two spellings, one destination");
        assertFalse(FxSupport.onFx(() -> ((Label) ui.node0("allowNumberError")).isVisible()));
    }

    @Test
    void removeAndClearWorkAndClearAsksFirst() throws Exception {
        openProviders();
        allowViaPanel("09171234567");
        allowViaPanel("09281234567");
        ListView<String> list = ui.node("allowList");
        FxSupport.runFx(() -> list.getSelectionModel().select(0));
        ui.click("allowRemoveButton");
        assertEquals(1, listed().size());
        ui.dialogs.answer = false;
        ui.click("allowClearButton");
        assertEquals(1, listed().size(), "cancelled");
        ui.dialogs.answer = true;
        ui.click("allowClearButton");
        assertTrue(listed().isEmpty());
    }

    @Test
    void sendWaitsForAnAllowedNumberAndSaysWhy() throws Exception {
        ui.allowLive = true;
        compose("09171234567", "Hello");
        assertBlocked("Live sending is off");
        FxSupport.runFx(() -> ui.arm(twilio));
        assertBlocked("not on your allowed");
        ui.click("sendButton");
        assertEquals(0, ui.liveCalls.get());
        assertTrue(ui.dialogs.asked.isEmpty(), "no confirmation is asked for a blocked number");
        FxSupport.runFx(() -> ui.context.liveMode().allowDestination(twilio, "+639281234567"));
        assertBlocked("not on your allowed");
        FxSupport.runFx(() -> ui.context.liveMode().allowDestination(twilio, E164));
        assertFalse(FxSupport.onFx(() -> ui.node0("sendButton").isDisabled()), "ready as soon as the number is listed");
        assertFalse(FxSupport.onFx(() -> ui.node0("blockedRow").isVisible()));
        compose("+63 917 123 4567", "Hello");
        assertFalse(FxSupport.onFx(() -> ui.node0("sendButton").isDisabled()), "same number, other spelling");
        compose("0917", "Hello");
        assertBlocked("Enter a valid number");
        compose("09171234567", "Hello");
        FxSupport.runFx(() -> ui.context.liveMode().removeDestination(twilio, E164));
        assertBlocked("not on your allowed");
        FxSupport.runFx(() -> ui.context.selectProfile(ProviderProfile.SIMULATOR_ID));
        assertFalse(FxSupport.onFx(() -> ui.node0("sendButton").isDisabled()), "the simulator needs no list");
    }

    private void assertBlocked(String reason) throws Exception {
        FxSupport.runFx(() -> {
            assertTrue(ui.node0("sendButton").isDisabled());
            Label label = (Label) ui.node0("blockedReason");
            assertTrue(label.isVisible() && label.getText().contains(reason), label.getText());
            assertTrue(ui.node0("sendButton").getAccessibleHelp().contains(reason));
        });
    }

    /** The screens turn live off themselves as well. The book must be enough, for a caller that forgets it. */
    @Test
    void anyOtherProviderInUseTurnsLiveOffWithoutHelpFromTheScreen() throws Exception {
        for (java.util.function.Consumer<ProviderProfile> change : List.<java.util.function.Consumer<ProviderProfile>>of(
                p -> ui.context.profiles().select(ProviderProfile.SIMULATOR_ID),
                p -> ui.context.profiles().remove(p.id()),
                p -> ui.context.profiles().reset())) {
            FxSupport.runFx(() -> {
                var p = ui.twilio("Another " + System.nanoTime());
                ui.context.selectProfile(p.id());
                ui.arm(p);
                ui.context.liveMode().allowDestination(p, E164);
                change.accept(p);
                assertEquals("", ui.context.liveMode().armedProfileIdProperty().get());
                assertEquals(List.of(), ui.context.liveMode().allowedDestinations(p));
            });
        }
    }

    @Test
    void theServiceStillRefusesABlockedNumberWhateverTheScreenShows() throws Exception {
        ui.allowLive = true;
        FxSupport.runFx(() -> {
            ui.arm(twilio);
            var to = io.github.codeexplorer430.sinyal.domain.PhoneNumber.parse(E164).value();
            var request = new io.github.codeexplorer430.sinyal.domain.SendRequest(to, "Hi",
                    io.github.codeexplorer430.sinyal.domain.SegmentEstimator.estimate("Hi"), twilio, UiFixture.NOW);
            var confirmed = request.withAuthorization(ui.context.liveMode().authorize(request));
            assertEquals(io.github.codeexplorer430.sinyal.domain.DeliveryStatus.UNAVAILABLE,
                    ui.context.sendService().sendNow(confirmed).status());
        });
        assertEquals(0, ui.liveCalls.get());
    }

    @Test
    void theReasonLinksToTheAllowedDestinationsPanel() throws Exception {
        FxSupport.runFx(() -> ui.arm(twilio));
        compose("09171234567", "Hello");
        ui.click("allowLink");
        assertEquals(Destination.SETTINGS, FxSupport.onFx(() -> ui.context.destinationProperty().get()));
        assertEquals("SMS providers", FxSupport.onFx(() -> ((TabPane) ui.scene.getRoot().lookup(".tab-pane"))
                .getSelectionModel().getSelectedItem().getText()));
    }

    @Test
    void aTwinOfTheMaskedNumberIsPointedOut() throws Exception {
        ui.dialogs.answer = false;
        FxSupport.runFx(() -> {
            ui.arm(twilio);
            ui.context.liveMode().allowDestination(twilio, E164);
        });
        compose("09171234567", "Hello");
        ui.click("sendButton");
        assertFalse(ui.dialogs.asked.get(0).contains("looks the same"));
        FxSupport.runFx(() -> ui.context.liveMode().allowDestination(twilio, "+639281234567"));
        ui.click("sendButton");
        assertTrue(ui.dialogs.asked.get(1).contains("looks the same when masked"), ui.dialogs.asked.get(1));
    }

    /** SIN-23: a new password leaves an equal profile, and must still switch live sending off on screen. */
    @Test
    void savingOnlyANewCredentialTurnsLiveOffEverywhere() throws Exception {
        FxSupport.runFx(() -> {
            ui.context.profiles().replace(new ProviderProfile(twilio.id(), twilio.alias(), twilio.type(),
                    java.util.Map.of("accountSid", "AC" + "0".repeat(32), "from", "+15005550006")));
            ProviderProfile now = ui.context.profiles().selected();
            ui.arm(now);
            var draft = new io.github.codeexplorer430.sinyal.config.ProfileDraft(now, ui.context.profiles().revision());
            draft.setSecret("authToken", "synthetic".toCharArray());
            draft.save(ui.context.profiles(), ui.context.secrets());
            assertEquals("", ui.context.liveMode().armedProfileIdProperty().get());
        });
        ui.go(Destination.COMPOSE);
        assertTrue(FxSupport.onFx(() -> ((Label) ui.node0("modeText")).getText().contains("live sending is off")));
    }

    /** SIN-23: the documented list of changes that do not matter for where a message goes. */
    @Test
    void appearanceAndHistorySettingsLeaveLiveSendingAlone() throws Exception {
        FxSupport.runFx(() -> {
            ui.arm(twilio);
            ui.context.prefs().themeProperty().set(io.github.codeexplorer430.sinyal.config.Theme.DARK);
            ui.context.prefs().largeTextProperty().set(true);
            ui.context.prefs().motionProperty().set(io.github.codeexplorer430.sinyal.config.MotionPreference.FULL);
            ui.context.prefs().persistHistoryProperty().set(true);
            ui.context.prefs().setRetentionDays(7);
            ui.context.profiles().add(ProviderType.VONAGE, "Another");
            assertTrue(ui.context.liveMode().isArmedFor(ui.context.profiles().selected()));
        });
    }

    @Test
    void cancellingTheConfirmationSendsNothingAndRecordsNothing() throws Exception {
        ui.allowLive = true;
        FxSupport.runFx(() -> {
            ui.arm(twilio);
            ui.context.liveMode().allowDestination(twilio, E164);
        });
        ui.dialogs.answer = false;
        compose("09171234567", "Hello");
        ui.click("sendButton");
        assertEquals(1, ui.dialogs.asked.size());
        assertTrue(ui.dialogs.asked.get(0).contains("+63•••••••567") && !ui.dialogs.asked.get(0).contains(E164),
                "masked by default: " + ui.dialogs.asked.get(0));
        assertEquals(List.of(E164), ui.dialogs.revealable, "the dialog can show the canonical number");
        assertEquals(0, ui.liveCalls.get());
        assertTrue(FxSupport.onFx(() -> ui.context.history().entries().isEmpty()));
    }

    @Test
    void confirmedSendReachesTheGatewayOnceAndTheAuthorizationIsSpent() throws Exception {
        ui.allowLive = true;
        FxSupport.runFx(() -> {
            ui.arm(twilio);
            ui.context.liveMode().allowDestination(twilio, E164);
        });
        compose("09171234567", "Hello");
        ui.click("sendButton");
        assertTrue(FxSupport.waitFor(() -> ui.liveCalls.get() == 1));
        assertEquals(1, ui.dialogs.asked.size());
        assertTrue(ui.dialogs.asked.get(0).contains("Twilio test"));
    }

    /** SIN-07: a timeout with a chosen SIM stays uncertain on screen, in History and in the counts. */
    @Test
    void aTimeoutWithAChosenSimReachesHistoryAsUnknown() throws Exception {
        try (LoopbackServer server = new LoopbackServer(LoopbackServer.Reply.json(408, "{}"));
                UiFixture phone = new UiFixture(data.resolve("phone"), false, new JdkHttpTransport())) {
            ui.close();
            ui = phone;
            FxSupport.runFx(() -> {
                var added = ui.context.profiles().add(ProviderType.ANDROID_GATEWAY, "Fixture phone").value();
                var p = new ProviderProfile(added.id(), added.alias(), added.type(),
                        Map.of("baseUrl", server.baseUrl(), "username", "dev", "simNumber", "2"));
                ui.context.profiles().replace(p);
                ui.context.selectProfile(p.id());
                ui.secrets.put(p.id(), "password", "synthetic".toCharArray());
                ui.secrets.trustOrigin(p);
                ui.arm(p);
                ui.context.liveMode().allowDestination(p, E164);
            });
            ui.show(1040, 720);
            compose("09171234567", "你".repeat(71)); // two Unicode parts
            ui.click("sendButton");
            assertTrue(FxSupport.waitFor(() -> ui.context.history().entries().size() == 1));

            FxSupport.runFx(() -> {
                var entry = ui.context.history().entries().get(0);
                assertEquals(DeliveryStatus.UNKNOWN, entry.status());
                assertEquals(2, entry.segments());
                var stats = new HistoryStats(ui.context.history().entries(), ui.context.clock(), 14);
                assertEquals(1, stats.liveTotal());
                assertEquals(1, stats.live(DeliveryStatus.UNKNOWN));
                assertEquals(0, stats.live(DeliveryStatus.ACCEPTED) + stats.live(DeliveryStatus.QUEUED));
                assertEquals(0, stats.liveSegments(), "no parts are counted as taken");
                assertTrue(ui.node0("outcomeBanner").lookupAll(".label").stream()
                        .anyMatch(n -> ((Label) n).getText().contains(DeliveryStatus.UNKNOWN.label())));
            });

            ui.dialogs.answer = false;
            ui.click("sendButton");
            assertEquals(2, ui.dialogs.asked.size());
            assertTrue(ui.dialogs.asked.get(1).contains("may deliver the message twice"), ui.dialogs.asked.get(1));
            assertEquals(1, server.requests().size(), "one request; nothing was retried");
        }
    }

    @Test
    void editingTheProviderEmptiesTheListAndTurnsLiveOff() throws Exception {
        FxSupport.runFx(() -> {
            ui.arm(twilio);
            ui.context.liveMode().allowDestination(twilio, E164);
            ui.context.profiles().replace(new ProviderProfile(twilio.id(), "Twilio renamed", twilio.type(), twilio.settings()));
        });
        assertFalse(FxSupport.onFx(() -> ui.context.liveMode().isArmedFor(ui.context.profiles().selected())));
        assertTrue(FxSupport.onFx(() -> ui.context.liveMode().allowedDestinations(ui.context.profiles().selected()).isEmpty()));
    }

    @Test
    void startingAndBrowsingSettingsAsksTheEnvironmentForNothing() throws Exception {
        openProviders();
        ui.go(Destination.OVERVIEW);
        ui.go(Destination.COMPOSE);
        assertTrue(ui.envLookups.isEmpty(), ui.envLookups.toString());
    }
}
