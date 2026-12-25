package io.github.codeexplorer430.sinyal.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.codeexplorer430.sinyal.domain.PhoneNumber;
import io.github.codeexplorer430.sinyal.domain.SegmentEstimator;
import io.github.codeexplorer430.sinyal.domain.SendRequest;
import io.github.codeexplorer430.sinyal.net.HttpCall;
import io.github.codeexplorer430.sinyal.net.HttpReply;
import io.github.codeexplorer430.sinyal.net.HttpTransport;
import io.github.codeexplorer430.sinyal.provider.ProviderProfile;
import io.github.codeexplorer430.sinyal.provider.ProviderType;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** REQ-05: "Test connection" in the provider form, over a transport double. No provider is ever reached. */
@Tag("display")
class ConnectionTestFlowTest {

    private static final String ACCEPTED = "The server answered and accepted the credentials. That does not prove that messages can be sent.";

    /** Answers a GET like Twilio's account request, and can hold the answer back. */
    private static final class Provider implements HttpTransport {
        final List<String> asked = new CopyOnWriteArrayList<>();
        volatile CountDownLatch hold = new CountDownLatch(0);
        volatile boolean broken;

        @Override
        public HttpReply get(HttpCall call) throws java.io.IOException {
            asked.add(call.uri().toString());
            try {
                hold.await(20, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                throw new java.io.IOException("interrupted");
            }
            if (broken) {
                throw new IllegalStateException("https://api.example/synthetic-secret");
            }
            if (call.uri().getPath().equals("/ping")) {
                return new HttpReply(200, "Jasmin/PONG", false);
            }
            if (call.uri().getPath().equals("/secure/balance")) {
                return new HttpReply(200, "{\"data\":{\"balance\":\"ND\",\"sms_count\":\"ND\"}}", false);
            }
            return new HttpReply(200, "{\"sid\":\"AC" + "0".repeat(32) + "\",\"auth_token\":\"provider-text\"}", false);
        }

        @Override
        public HttpReply post(HttpCall call) {
            throw new AssertionError("a connection test of Twilio is a GET");
        }
    }

    @TempDir
    Path data;
    private final Provider provider = new Provider();
    private UiFixture ui;
    private ProviderProfile twilio;

    @BeforeEach
    void open() throws Exception {
        ui = new UiFixture(data, false, provider).show(1040, 720);
        twilio = FxSupport.onFx(() -> {
            ProviderProfile p = ui.twilio("Mine");
            ui.secrets.put(p.id(), "authToken", "synthetic".toCharArray());
            ui.context.selectProfile(p.id());
            return p;
        });
        ui.settings(SettingsController.PROVIDERS);
    }

    @AfterEach
    void close() {
        provider.hold.countDown();
        ui.close();
    }

    private String banner() throws Exception {
        return ui.has("connectionTestBanner") ? ui.node("connectionTestBanner").getAccessibleText() : "";
    }

    private String toasts() throws Exception {
        return FxSupport.onFx(() -> ui.scene.getRoot().lookupAll(".toast").stream().map(javafx.scene.Node::getAccessibleText)
                .collect(Collectors.joining("\n")));
    }

    private void awaitIdle() throws Exception {
        for (int i = 0; i < 200 && FxSupport.onFx(() -> ui.context.sendService().isBusy()); i++) {
            Thread.sleep(20);
        }
        FxSupport.runFx(() -> { });
        FxSupport.runFx(() -> { });
    }

    private void awaitAsked() throws Exception {
        for (int i = 0; i < 200 && provider.asked.isEmpty(); i++) {
            Thread.sleep(20);
        }
        assertEquals(1, provider.asked.size());
    }

    @Test
    void itAsksFirstAndCancelContactsNobody() throws Exception {
        ui.dialogs.answer = false;
        ui.click("testConnectionButton");
        assertEquals(1, ui.dialogs.asked.size());
        String question = ui.dialogs.asked.get(0);
        assertTrue(question.contains("https://api.twilio.com") && question.contains("Auth Token") && question.contains("No message is sent"), question);
        assertFalse(ui.context.sendService().isBusy());
        assertEquals(List.of(), provider.asked);
        assertEquals("", banner());
    }

    @Test
    void anAcceptedAnswerIsShownAndNothingElseChanges() throws Exception {
        FxSupport.runFx(() -> ui.context.prefs().persistHistoryProperty().set(true));
        ui.click("testConnectionButton");
        awaitIdle();
        assertTrue(banner().contains(ACCEPTED), banner());
        assertFalse(banner().contains("provider-text"));
        assertEquals(1, provider.asked.size());
        assertFalse(ui.context.liveMode().isArmedFor(twilio), "a test never arms");
        assertEquals(List.of(), ui.context.liveMode().allowedDestinations(twilio));
        assertEquals("", FxSupport.onFx(() -> ui.context.profiles().lastUsedProperty().get()));
        assertEquals(0, FxSupport.onFx(() -> ui.context.history().entries().size()));
        assertEquals(0, ui.liveCalls.get());
        String form = FxSupport.onFx(() -> ui.scene.getRoot().lookupAll(".hint").stream().filter(Label.class::isInstance)
                .map(n -> ((Label) n).getText()).collect(Collectors.joining("\n")));
        assertFalse(form.contains("not tested") || form.contains("Not tested"), form);
        ui.close();
        try (var files = Files.walk(data)) {
            for (Path file : files.filter(Files::isRegularFile).filter(f -> f.toString().endsWith(".json")).toList()) {
                assertFalse(Files.readString(file).contains("accepted the credentials"), file.toString());
            }
        }
    }

    @Test
    void unsavedEditsAndMissingCredentialsComeFirst() throws Exception {
        FxSupport.runFx(() -> ((TextField) ui.node0("field-from")).setText("+15005550007"));
        assertTrue(ui.<Button>node("testConnectionButton").isDisabled());
        ui.click("discardProfileButton");
        assertFalse(ui.<Button>node("testConnectionButton").isDisabled());
        FxSupport.runFx(ui.context::forgetCredentials);
        ui.dialogs.asked.clear();
        ui.click("testConnectionButton");
        assertEquals(List.of(), ui.dialogs.asked, "nothing to ask about yet");
        assertTrue(banner().contains("Auth Token is not set"), banner());
        assertEquals(List.of(), provider.asked);
    }

    @Test
    void aSendWaitsForTheTestAndTheTestForASend() throws Exception {
        provider.hold = new CountDownLatch(1);
        ui.click("testConnectionButton");
        awaitAsked();
        var text = "hi";
        var request = new SendRequest(PhoneNumber.parse("09171234567").value(), text, SegmentEstimator.estimate(text),
                FxSupport.onFx(() -> ui.context.profiles().profiles().get(0)), UiFixture.NOW);
        FxSupport.runFx(() -> assertTrue(assertThrows(IllegalStateException.class, () -> ui.context.currentSend().start(request, (e, o) -> { }))
                .getMessage().startsWith("A connection test is running. Nothing was sent.")));
        ui.click("testConnectionButton");
        assertEquals(1, provider.asked.size(), "one at a time");
        provider.hold.countDown();
        awaitIdle();
        assertTrue(banner().contains(ACCEPTED), banner());

        CountDownLatch release = new CountDownLatch(1);
        ui.simulator = r -> {
            try {
                release.await(20, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return new io.github.codeexplorer430.sinyal.provider.SimulatorGateway().send(r);
        };
        FxSupport.runFx(() -> ui.context.currentSend().start(request, (e, o) -> { }));
        assertTrue(ui.<Button>node("testConnectionButton").isDisabled());
        FxSupport.runFx(() -> assertThrows(IllegalStateException.class, () -> ui.context.sendService().testConnection(twilio)));
        release.countDown();
        awaitIdle();
        assertEquals(1, provider.asked.size());
        assertFalse(ui.<Button>node("testConnectionButton").isDisabled());
    }

    @Test
    void theResultIsDroppedWhenTheProfileChangedMeanwhile() throws Exception {
        provider.hold = new CountDownLatch(1);
        ui.click("testConnectionButton");
        awaitAsked();
        FxSupport.runFx(() -> ((TextField) ui.node0("field-from")).setText("+15005550007"));
        ui.click("saveProfileButton");
        provider.hold.countDown();
        awaitIdle();
        assertEquals("", banner());
        assertFalse(toasts().contains("onnection test"), toasts());
    }

    @Test
    void theResultIsDroppedWhenTheCredentialsWereForgottenMeanwhile() throws Exception {
        provider.hold = new CountDownLatch(1);
        ui.click("testConnectionButton");
        awaitAsked();
        FxSupport.runFx(ui.context::forgetCredentials);
        provider.hold.countDown();
        awaitIdle();
        assertEquals("", banner());
        assertFalse(toasts().contains("onnection test"), toasts());
    }

    /** The form of the tested provider may be gone from the screen by the time the answer comes. */
    @Test
    void theResultIsDroppedWhenAnotherProviderWasOpenedAndTheCredentialsForgotten() throws Exception {
        provider.hold = new CountDownLatch(1);
        ui.click("testConnectionButton");
        awaitAsked();
        select(FxSupport.onFx(() -> ui.twilio("Other")));
        FxSupport.runFx(ui.context::forgetCredentials);
        provider.hold.countDown();
        awaitIdle();
        assertEquals("", banner());
        select(twilio);
        assertEquals("", banner());
        assertFalse(toasts().contains("onnection test"), toasts());
    }

    @Test
    void aTestThatFailsInsideShowsNothingOfTheException() throws Exception {
        provider.broken = true;
        ui.click("testConnectionButton");
        awaitIdle();
        assertTrue(banner().contains("The test did not end normally."), banner());
        assertFalse((banner() + toasts()).contains("api.example") || (banner() + toasts()).contains("synthetic"), banner() + toasts());
    }

    private void select(ProviderProfile p) throws Exception {
        FxSupport.runFx(() -> {
            @SuppressWarnings("unchecked")
            var list = (javafx.scene.control.ListView<ProviderProfile>) ui.node0("profileList");
            list.getSelectionModel().select(ui.context.profiles().find(p.id()).orElseThrow());
        });
    }

    @Test
    void closingAsksNothingAndDoesNotWaitForTheTest() throws Exception {
        provider.hold = new CountDownLatch(1);
        ui.click("testConnectionButton");
        awaitAsked();
        ui.dialogs.asked.clear();
        long start = System.nanoTime();
        assertTrue(FxSupport.onFx(() -> ui.context.readyToClose(new Label())));
        ui.close();
        assertEquals(List.of(), ui.dialogs.asked);
        assertTrue(Duration.ofNanos(System.nanoTime() - start).toMillis() < 1500, "the answer was still held back");
    }

    /** OWN-2: first only "is it there", then, with the second address trusted by name, the credentials. */
    @Test
    void jasminIsReachedWithoutAndCheckedWithItsRestAddress() throws Exception {
        ProviderProfile jasmin = FxSupport.onFx(() -> ui.context.profiles().add(ProviderType.JASMIN, "Jasmin").value());
        select(jasmin);
        FxSupport.runFx(() -> {
            ((TextField) ui.node0("field-baseUrl")).setText("http://127.0.0.1:1401");
            ((TextField) ui.node0("field-username")).setText("foo");
            ((TextField) ui.node0("secret-password")).setText("synthetic");
        });
        ui.click("saveProfileButton");
        assertTrue(ui.<Label>node("connectionTestStatus").getText().contains("Enter the REST API address"));
        ui.click("testConnectionButton");
        awaitIdle();
        assertEquals(List.of("http://127.0.0.1:1401/ping"), provider.asked);
        assertTrue(ui.node("connectionTestBanner").getStyleClass().contains("info"));

        ui.dialogs.asked.clear();
        FxSupport.runFx(() -> ((TextField) ui.node0("field-restUrl")).setText("http://127.0.0.1:8080"));
        ui.click("saveProfileButton");
        assertTrue(ui.dialogs.asked.get(0).contains("http://127.0.0.1:1401 and http://127.0.0.1:8080"), ui.dialogs.asked.toString());
        ui.click("testConnectionButton");
        awaitIdle();
        assertEquals("http://127.0.0.1:8080/secure/balance", provider.asked.get(1));
        assertTrue(ui.node("connectionTestBanner").getStyleClass().contains("ok"));
    }

    @Test
    void theOthersSayWhyThereIsNoTest() throws Exception {
        for (ProviderType type : List.of(ProviderType.GAMMU, ProviderType.ANDROID_GATEWAY)) {
            select(FxSupport.onFx(() -> ui.context.profiles().add(type, type.name()).value()));
            assertFalse(ui.has("testConnectionButton"));
            String reason = ui.<Label>node("connectionTestStatus").getText();
            assertEquals(io.github.codeexplorer430.sinyal.provider.ConnectionTest.whyNot(type), reason);
            assertTrue(reason.startsWith("Local checks only. "), reason);
        }
    }
}
