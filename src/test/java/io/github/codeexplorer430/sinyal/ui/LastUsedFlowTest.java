package io.github.codeexplorer430.sinyal.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.codeexplorer430.sinyal.provider.ProviderProfile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** REQ-04: Compose offers the provider used last. Accepting only selects it. Display lane. */
@Tag("display")
class LastUsedFlowTest {

    @TempDir Path data;

    /** One session that sends through a fake provider and closes. */
    private void useTwilioOnce() throws Exception {
        try (UiFixture ui = new UiFixture(data)) {
            ui.allowLive = true;
            ui.show(1040, 720);
            FxSupport.runFx(() -> {
                ProviderProfile p = ui.twilio("My Twilio");
                ui.context.selectProfile(p.id());
                ui.arm(p);
                ui.context.liveMode().allowDestination(p, "+639171234567");
                ui.context.recipientProperty().set("09171234567");
                ui.context.bodyProperty().set("Hello");
            });
            assertFalse(shown(ui), "nothing was used yet");
            ui.click("sendButton");
            assertTrue(FxSupport.waitFor(() -> !ui.context.sendingProperty().get()));
            assertEquals(1, ui.liveCalls.get());
            FxSupport.runFx(() -> ui.context.selectProfile(ProviderProfile.SIMULATOR_ID));
            assertFalse(shown(ui), "it is an offer after a start, not after every switch");
        }
    }

    private static boolean shown(UiFixture ui) throws Exception {
        return ui.node("lastUsedOffer").isVisible();
    }

    @Test
    void acceptingSelectsTheProviderAndNothingMore() throws Exception {
        useTwilioOnce();
        try (UiFixture ui = new UiFixture(data)) {
            ui.show(1040, 720);
            assertTrue(FxSupport.onFx(() -> ui.context.profiles().selected().type().isSimulated()), "a start is in the simulator");
            assertTrue(shown(ui));
            assertEquals("Last used: My Twilio. Use it?", ((Label) ui.node("lastUsedText")).getText());
            assertEquals(List.of(), ui.envLookups);
            ui.click("lastUsedButton");
            FxSupport.runFx(() -> {
                ProviderProfile p = ui.context.profiles().selected();
                assertEquals("My Twilio", p.alias());
                assertEquals("", ui.context.liveMode().armedProfileIdProperty().get());
                assertEquals(List.of(), ui.context.liveMode().allowedDestinations(p));
            });
            assertFalse(shown(ui));
            assertTrue(ui.node("sendButton").isDisabled());
            assertEquals(List.of(), ui.envLookups, "no credential is looked up");
            assertEquals(List.of(), ui.dialogs.asked);
        }
    }

    @Test
    void itGoesAwayWhenDismissedReplacedOrRemoved() throws Exception {
        useTwilioOnce();
        try (UiFixture ui = new UiFixture(data)) {
            ui.show(1040, 720);
            ui.click("lastUsedDismiss");
            assertFalse(shown(ui));
            assertTrue(FxSupport.onFx(() -> ui.context.profiles().selected().type().isSimulated()));
        }
        try (UiFixture ui = new UiFixture(data)) {
            ui.show(1040, 720);
            assertTrue(shown(ui), "dismissed for one session only");
            FxSupport.runFx(() -> {
                ui.context.selectProfile(ui.twilio("Another").id());
                ui.context.selectProfile(ProviderProfile.SIMULATOR_ID);
            });
            assertFalse(shown(ui));
        }
        assertTrue(Files.readString(data.resolve("settings.json")).contains("lastUsed"), "another one was only chosen, not used");
        try (UiFixture ui = new UiFixture(data)) {
            ui.show(1040, 720);
            assertTrue(shown(ui));
            FxSupport.runFx(() -> ui.context.profiles().remove(ui.context.profiles().lastUsedProperty().get()));
            assertFalse(shown(ui));
        }
        assertFalse(Files.readString(data.resolve("settings.json")).contains("lastUsed"));
    }

    @Test
    void itWaitsWhileASendRuns() throws Exception {
        useTwilioOnce();
        try (UiFixture ui = new UiFixture(data)) {
            var release = new java.util.concurrent.CountDownLatch(1);
            var original = ui.simulator;
            ui.simulator = request -> {
                try {
                    release.await();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return original.send(request);
            };
            ui.show(1040, 720);
            FxSupport.runFx(() -> {
                ui.context.recipientProperty().set("09171234567");
                ui.context.bodyProperty().set("Hello");
            });
            ui.click("sendButton");
            Button use = ui.node("lastUsedButton");
            assertTrue(use.isDisabled(), "the provider in use is locked");
            release.countDown();
            assertTrue(FxSupport.waitFor(() -> !ui.context.sendingProperty().get()));
            assertFalse(use.isDisabled());
            assertTrue(shown(ui), "a simulated send is no use of a provider");
        }
    }
}
