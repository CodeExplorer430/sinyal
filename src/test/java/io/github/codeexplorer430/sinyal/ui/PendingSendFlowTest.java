package io.github.codeexplorer430.sinyal.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.codeexplorer430.sinyal.domain.DeliveryStatus;
import io.github.codeexplorer430.sinyal.domain.SendOutcome;
import io.github.codeexplorer430.sinyal.provider.ProviderProfile;
import io.github.codeexplorer430.sinyal.provider.ProviderType;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** R3 and R4: sends that may have gone out are remembered, and the provider stays put while a send runs. Display lane. */
@Tag("display")
class PendingSendFlowTest {

    private static final String A = "+639171234567";
    private static final String B = "+639281234567";
    private static final String WARNING = "may deliver the message twice";
    @TempDir Path data;
    private UiFixture ui;
    private ProviderProfile twilio;

    @BeforeEach
    void open() throws Exception {
        ui = new UiFixture(data);
        ui.allowLive = true;
        twilio = provider(ProviderType.TWILIO, "Twilio test", Map.of("accountSid", "AC" + "0".repeat(32), "from", "+15005550006"));
        arm(twilio);
        ui.show(1040, 720);
    }

    @AfterEach
    void close() {
        if (ui != null) {
            ui.close();
        }
    }

    private ProviderProfile provider(ProviderType type, String alias, Map<String, String> settings) throws Exception {
        return FxSupport.onFx(() -> {
            var added = ui.context.profiles().add(type, alias).value();
            var p = new ProviderProfile(added.id(), alias, type, settings);
            ui.context.profiles().replace(p);
            return p;
        });
    }

    private void arm(ProviderProfile p) throws Exception {
        FxSupport.runFx(() -> {
            ui.context.selectProfile(p.id());
            ui.arm(p);
            ui.context.liveMode().allowDestination(p, A);
            ui.context.liveMode().allowDestination(p, B);
        });
    }

    private void answer(DeliveryStatus status) {
        ui.live = request -> new SendOutcome(status, "fake");
    }

    /** Presses Send and, unless the question is cancelled, waits for the result. @return the question asked, or "" */
    private String send(String to, String body) throws Exception {
        ui.go(Destination.COMPOSE);
        int asked = ui.dialogs.asked.size();
        int before = FxSupport.onFx(() -> {
            ui.context.recipientProperty().set(to);
            ui.context.bodyProperty().set(body);
            return ui.context.history().entries().size();
        });
        ui.click("sendButton");
        if (ui.dialogs.answer) {
            assertTrue(FxSupport.waitFor(() -> ui.context.history().entries().size() == before + 1
                    && !ui.context.sendService().isBusy()), "the send finished");
        }
        return ui.dialogs.asked.size() == asked ? "" : ui.dialogs.asked.get(asked);
    }

    // ------------------------------------------------------------ R3
    @Test
    void anUnknownSendIsStillRememberedAfterAnotherOneSucceeds() throws Exception {
        answer(DeliveryStatus.UNKNOWN);
        assertFalse(send(A, "Hello").contains(WARNING));
        answer(DeliveryStatus.ACCEPTED);
        assertFalse(send(B, "Hello").contains(WARNING), "another recipient");
        assertFalse(send(A, "Other text").contains(WARNING), "another message");
        ui.dialogs.answer = false;
        assertTrue(send(A, "Hello").contains(WARNING), "the first one is still uncertain");
        assertEquals(3, ui.liveCalls.get(), "a warning, not a send");
    }

    @Test
    void everyUnknownSendIsRememberedNotJustTheLast() throws Exception {
        answer(DeliveryStatus.UNKNOWN);
        send(A, "One");
        send(B, "Two");
        ui.dialogs.answer = false;
        assertTrue(send(A, "One").contains(WARNING));
        assertTrue(send(B, "Two").contains(WARNING));
        assertFalse(send(A, "Two").contains(WARNING));
    }

    @Test
    void nothingTheOperatorDoesInBetweenDismissesTheWarning() throws Exception {
        answer(DeliveryStatus.UNKNOWN);
        send(A, "Hello");
        ui.dialogs.answer = false;
        assertTrue(send(A, "Hello").contains(WARNING));
        assertTrue(send(A, "Hello").contains(WARNING), "Cancel does not settle it");
        ui.dialogs.answer = true;
        ui.click("clearButton");
        FxSupport.runFx(() -> {
            ui.context.liveMode().disarm();
            ui.context.selectProfile(ProviderProfile.SIMULATOR_ID);
        });
        send(A, "Hello"); // simulated
        arm(twilio);
        answer(DeliveryStatus.REJECTED);
        assertTrue(send(A, "Hello").contains(WARNING), "simulating the same text settles nothing");
        ui.dialogs.answer = false;
        assertTrue(send(A, "Hello").contains(WARNING), "nor does a refused repeat");
    }

    /** TEST-11: only an unknown result is one; a warning on every repeat would soon be ignored. */
    @ParameterizedTest
    @EnumSource(value = DeliveryStatus.class, names = {"ACCEPTED", "QUEUED", "REJECTED", "UNAVAILABLE"})
    void aClearResultIsNotRememberedAsUncertain(DeliveryStatus status) throws Exception {
        answer(status);
        send(A, "Hello");
        ui.dialogs.answer = false;
        assertFalse(send(A, "Hello").contains(WARNING));
    }

    @Test
    void theWarningAlsoCoversAnotherProvider() throws Exception {
        answer(DeliveryStatus.UNKNOWN);
        send(A, "Hello");
        arm(provider(ProviderType.VONAGE, "Vonage test", Map.of("apiKey", "abcd1234", "from", "Sinyal")));
        ui.dialogs.answer = false;
        assertTrue(send(A, "Hello").contains(WARNING), "the same text can arrive twice through two providers");
    }

    @Test
    void simulatedUnknownsAndARestartLeaveNoWarning() throws Exception {
        answer(DeliveryStatus.UNKNOWN);
        send(A, "Hello");
        ui.close();
        ui = new UiFixture(data);
        ui.allowLive = true;
        twilio = FxSupport.onFx(() -> ui.context.profiles().find(twilio.id()).orElseThrow());
        FxSupport.runFx(() -> ui.context.profiles().setSimulatorScenario(
                io.github.codeexplorer430.sinyal.provider.SimulatorScenario.TIMEOUT));
        ui.show(1040, 720);
        assertEquals("", send(B, "Simulated"));
        arm(twilio);
        ui.dialogs.answer = false;
        assertFalse(send(A, "Hello").contains(WARNING), "kept for the session only");
        assertFalse(send(B, "Simulated").contains(WARNING), "a simulated unknown never left this device");
    }

    // ------------------------------------------------------------ R4
    private enum Ending { ACCEPTED, EXCEPTION, TIMEOUT }

    @ParameterizedTest
    @EnumSource(Ending.class)
    void theProviderInUseCannotChangeUntilTheSendEnds(Ending ending) throws Exception {
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        ui.live = request -> {
            started.countDown();
            try {
                release.await(20, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            if (ending == Ending.EXCEPTION) {
                throw new IllegalStateException("synthetic failure");
            }
            return new SendOutcome(ending == Ending.TIMEOUT ? DeliveryStatus.UNKNOWN : DeliveryStatus.ACCEPTED, "fake");
        };
        ProviderProfile other = provider(ProviderType.VONAGE, "Vonage test", Map.of("apiKey", "abcd1234", "from", "Sinyal"));
        ui.settings("SMS providers");
        ui.go(Destination.COMPOSE);
        FxSupport.runFx(() -> {
            ui.context.recipientProperty().set(A);
            ui.context.bodyProperty().set("Hello");
        });
        ui.click("sendButton");
        assertTrue(started.await(20, TimeUnit.SECONDS));
        try {
            tryEverythingWhileSending(other);
            ui.click("liveProfileButton");
            assertEquals("", FxSupport.onFx(() -> ui.context.liveMode().armedProfileIdProperty().get()), "live can always be turned off");
        } finally {
            release.countDown();
        }
        assertTrue(FxSupport.waitFor(() -> ui.context.history().entries().size() == 1));
        assertEquals("Twilio test", FxSupport.onFx(() -> ui.context.history().entries().get(0).providerAlias()));
        assertEquals(ending == Ending.ACCEPTED ? DeliveryStatus.ACCEPTED : DeliveryStatus.UNKNOWN,
                FxSupport.onFx(() -> ui.context.history().entries().get(0).status()));
        assertEquals(1, ui.liveCalls.get(), "exactly one attempt");
        for (String id : new String[] {"saveProfileButton", "removeProfileButton", "resetAllButton"}) {
            assertFalse(FxSupport.onFx(() -> ui.node0(id).isDisabled()), id + " works again");
        }
        ui.click("saveProfileButton");
        assertEquals("+15005550009", FxSupport.onFx(() -> ui.context.profiles().find(twilio.id()).orElseThrow().settings().get("from")),
                "the edit typed meanwhile was kept and can be saved now");
        FxSupport.runFx(() -> ui.context.selectProfile(ProviderProfile.SIMULATOR_ID));
    }

    private void tryEverythingWhileSending(ProviderProfile other) throws Exception {
        ui.settings("SMS providers");
        ListView<ProviderProfile> list = ui.node("profileList");
        FxSupport.runFx(() -> list.getSelectionModel().select(other));
        ui.click("useProfileButton");
        FxSupport.runFx(() -> list.getSelectionModel().select(twilio));
        TextField from = ui.node("field-from");
        FxSupport.runFx(() -> from.setText("+15005550009"));
        ui.click("saveProfileButton");
        ui.click("removeProfileButton");
        ui.click("resetAllButton");
        FxSupport.runFx(() -> {
            var book = ui.context.profiles();
            assertEquals(twilio, book.selected(), "still the provider the message went through, unchanged");
            assertEquals(3, book.profiles().size());
            // The same rule holds below the screens.
            assertThrows(IllegalStateException.class, () -> ui.context.selectProfile(other.id()));
            assertThrows(IllegalStateException.class, () -> book.select(other.id()));
            assertThrows(IllegalStateException.class, () -> book.replace(new ProviderProfile(twilio.id(), "Renamed", twilio.type(),
                    twilio.settings())));
            assertThrows(IllegalStateException.class, book::reset);
            assertFalse(book.remove(twilio.id()).isValid());
            assertEquals(twilio, book.selected());
            book.replace(new ProviderProfile(other.id(), "Vonage renamed", other.type(), other.settings()));
            assertEquals("Vonage renamed", book.find(other.id()).orElseThrow().alias(), "a provider that is not in use may change");
        });
    }
}
