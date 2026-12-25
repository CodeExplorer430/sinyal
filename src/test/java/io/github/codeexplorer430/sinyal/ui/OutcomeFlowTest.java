package io.github.codeexplorer430.sinyal.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.codeexplorer430.sinyal.domain.DeliveryStatus;
import io.github.codeexplorer430.sinyal.domain.SendOutcome;
import io.github.codeexplorer430.sinyal.provider.ProviderProfile;
import io.github.codeexplorer430.sinyal.provider.ProviderType;
import io.github.codeexplorer430.sinyal.provider.SimulatorScenario;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Region;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** What the user is told about a result, where it shows up, and what happens to the keyboard focus. Display lane. */
class OutcomeFlowTest {

    private static final String E164 = "+639171234567";
    private static final String MASKED = "+63•••••••567";
    @TempDir Path data;
    private UiFixture ui;
    private Stage stage;

    @BeforeEach
    void open() throws Exception {
        ui = new UiFixture(data);
        ui.allowLive = true;
        FxSupport.runFx(() -> {
            ui.context.recipientProperty().set(E164);
            ui.context.bodyProperty().set("Hello");
        });
        window(1040, 720);
    }

    private void window(int width, int height) throws Exception {
        ui.show(width, height);
        FxSupport.runFx(() -> {
            if (stage != null) {
                stage.hide();
            }
            stage = new Stage();
            stage.setScene(ui.scene);
            stage.show();
        });
    }

    @AfterEach
    void close() throws Exception {
        if (ui != null) {
            FxSupport.runFx(() -> {
                if (stage != null) {
                    stage.hide();
                }
            });
            ui.close();
        }
    }

    private void useLive() throws Exception {
        FxSupport.runFx(() -> {
            var added = ui.context.profiles().add(ProviderType.TWILIO, "Twilio test").value();
            var p = new ProviderProfile(added.id(), added.alias(), added.type(),
                    Map.of("accountSid", "AC" + "0".repeat(32), "from", "+15005550006"));
            ui.context.profiles().replace(p);
            ui.secrets.put(p.id(), "authToken", "synthetic".toCharArray());
            ui.context.selectProfile(p.id());
            ui.context.liveMode().arm(p);
            ui.context.liveMode().allowDestination(p, E164);
        });
    }

    /** Sends and waits until the result is in history and on the page. */
    private void send() throws Exception {
        int before = FxSupport.onFx(() -> ui.context.history().entries().size());
        ui.click("sendButton");
        assertTrue(FxSupport.waitFor(() -> ui.context.history().entries().size() == before + 1));
    }

    private String text(String id) throws Exception {
        Node node = ui.node(id);
        return FxSupport.onFx(() -> node.lookupAll(".label").stream().filter(Node::isVisible)
                .map(n -> ((Label) n).getText()).collect(Collectors.joining("\n")));
    }

    /** Holds the next send of either kind until the latch opens. */
    private CountDownLatch hold(DeliveryStatus status) {
        CountDownLatch release = new CountDownLatch(1);
        ui.live = request -> {
            try {
                release.await(20, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return new SendOutcome(status, "fake");
        };
        ui.simulator = ui.live;
        return release;
    }

    // ------------------------------------------------------------ TEST-11, UI-03, UI-08
    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            ACCEPTED    | ok     | Accepted by provider |                                        | Accepted by the provider
            QUEUED      | ok     | Queued               |                                        | Queued by the provider
            REJECTED    | danger | Rejected             | Check the number, the message and your provider settings. | Handed to the provider
            UNAVAILABLE | warn   | Unavailable          | Check the provider settings or connection. | Not submitted, nothing was sent
            UNKNOWN     | warn   | Unknown outcome      | Check your provider before sending again; Sinyal will not retry for you. | may or may not have gone
            """)
    void eachLiveOutcomeHasItsToneItsWordsAndItsAdvice(DeliveryStatus status, String tone, String title, String advice, String rung)
            throws Exception {
        useLive();
        ui.live = request -> new SendOutcome(status, "What the adapter says.");
        send();
        String banner = text("outcomeBanner");
        assertTrue(banner.startsWith(title + "\n"), banner);
        assertTrue(FxSupport.onFx(() -> ui.node0("outcomeBanner").getStyleClass().contains(tone)), "tone of " + status);
        assertTrue(banner.contains("To " + MASKED + ", Dec 23 04:00."), banner);
        assertFalse(banner.contains(E164), banner);
        assertTrue(banner.endsWith("What the adapter says." + (advice == null ? "" : " " + advice)), banner);
        assertFalse(banner.contains("Simulated"), banner);
        assertTrue(text("ladderHost").contains(rung), text("ladderHost"));
    }

    @ParameterizedTest
    @CsvSource({"SUCCESS, info, Simulated", "REJECTED, danger, Simulated: rejected", "TIMEOUT, warn, Simulated: unknown outcome",
        "UNAVAILABLE, warn, Simulated: unavailable"})
    void aSimulatedOutcomeNeverSpeaksOfAProvider(SimulatorScenario scenario, String tone, String title) throws Exception {
        FxSupport.runFx(() -> ui.context.profiles().setSimulatorScenario(scenario));
        send();
        String banner = text("outcomeBanner");
        assertEquals(title + "\nTo " + MASKED + ", Dec 23 04:00. Nothing left this device.", banner);
        assertTrue(FxSupport.onFx(() -> ui.node0("outcomeBanner").getStyleClass().contains(tone)));
        String ladder = text("ladderHost");
        assertTrue(ladder.contains("Simulated, nothing left this device"), ladder);
        for (String wrong : new String[] {"provider", "may or may not"}) {
            assertFalse((banner + ladder).contains(wrong), wrong + " in " + banner + ladder);
        }
        ui.go(Destination.HISTORY);
        assertTrue(text("table").contains(title), text("table"));
    }

    // ------------------------------------------------------------ UI-08
    @Test
    void aMarkedFieldIsCheckedWhileItIsEditedAndAnUnmarkedOneIsLeftAlone() throws Exception {
        TextField to = ui.node("recipientField");
        TextArea body = ui.node("bodyArea");
        FxSupport.runFx(() -> to.setText("12"));
        assertFalse(marked("recipientError", to), "not while typing");
        FxSupport.runFx(body::clear);
        ui.click("sendButton");
        assertTrue(marked("recipientError", to) && marked("bodyError", body));
        assertTrue(text("errorBox").contains("Recipient:") && text("errorBox").contains("Message:"));

        FxSupport.runFx(() -> to.setText("0917"));
        assertTrue(marked("recipientError", to), "still wrong");
        FxSupport.runFx(() -> to.setText("09171234567"));
        assertFalse(marked("recipientError", to));
        assertTrue(marked("bodyError", body), "the other one stays marked");
        assertFalse(text("errorBox").contains("Recipient:"), text("errorBox"));
        FxSupport.runFx(() -> to.setText("0917123"));
        assertFalse(marked("recipientError", to), "unmarked again, so left alone until Send");

        FxSupport.runFx(() -> body.setText("Hello"));
        assertFalse(marked("bodyError", body));
        assertFalse(FxSupport.onFx(() -> ui.node0("errorBox").isVisible()), "nothing left to fix is claimed");
    }

    private boolean marked(String label, Node field) throws Exception {
        return FxSupport.onFx(() -> {
            assertEquals(ui.node0(label).isVisible(), field.getStyleClass().contains("invalid"), "text and colour agree");
            return ui.node0(label).isVisible();
        });
    }

    // ------------------------------------------------------------ UI-07
    @Test
    void theEndOfASendDoesNotTakeTheFocusFromAFieldInUse() throws Exception {
        CountDownLatch release = hold(DeliveryStatus.SIMULATED);
        TextArea body = ui.node("bodyArea");
        pressSendWithTheKeyboard();
        FxSupport.runFx(body::requestFocus);
        release.countDown();
        assertTrue(FxSupport.waitFor(() -> ui.context.history().entries().size() == 1));
        assertEquals(body, FxSupport.onFx(() -> ui.scene.getFocusOwner()));
    }

    @Test
    void theFocusComesBackToSendWhenNothingElseTookIt() throws Exception {
        CountDownLatch release = hold(DeliveryStatus.SIMULATED);
        pressSendWithTheKeyboard();
        Thread.sleep(200); // several frames: JavaFX moves the focus off a disabled button by itself
        Node meanwhile = FxSupport.onFx(() -> ui.scene.getFocusOwner());
        assertEquals("progress", FxSupport.onFx(meanwhile::getId), "a place where no key does anything");
        release.countDown();
        assertTrue(FxSupport.waitFor(() -> ui.context.history().entries().size() == 1));
        assertEquals("sendButton", FxSupport.onFx(() -> ui.scene.getFocusOwner().getId()));
    }

    private void pressSendWithTheKeyboard() throws Exception {
        FxSupport.runFx(() -> {
            Node send = ui.node0("sendButton");
            send.requestFocus();
            send.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, " ", " ", KeyCode.SPACE, false, false, false, false));
            send.fireEvent(new KeyEvent(KeyEvent.KEY_RELEASED, " ", " ", KeyCode.SPACE, false, false, false, false));
            assertTrue(ui.context.sendingProperty().get());
        });
    }

    // ------------------------------------------------------------ UI-09
    @Test
    void theResultIsInSightInASmallWindow() throws Exception {
        window(800, 600);
        FxSupport.runFx(() -> ui.context.profiles().setSimulatorScenario(SimulatorScenario.REJECTED));
        send();
        assertInSight();
    }

    @Test
    void anotherPageGetsAShortMessageAndComposeShowsTheResultLater() throws Exception {
        window(800, 600);
        useLive();
        CountDownLatch release = hold(DeliveryStatus.UNKNOWN);
        ui.click("sendButton");
        ui.go(Destination.TEMPLATES);
        release.countDown();
        assertTrue(FxSupport.waitFor(() -> ui.context.history().entries().size() == 1));
        String toast = text("toastLayer");
        assertTrue(toast.contains("Unknown outcome") && toast.contains(MASKED) && toast.contains("Compose"), toast);
        FxSupport.runFx(() -> {
            Node shown = ui.scene.getRoot().lookupAll(".toast").stream().filter(n -> n.getAccessibleText().contains(MASKED)).findFirst()
                    .orElseThrow();
            assertTrue(shown.lookup(".warn") != null && shown.lookup(".ok") == null, "no green check mark for an unknown result");
        });
        ui.go(Destination.COMPOSE);
        assertInSight();
    }

    @Test
    void noMessageAppearsWhereTheResultIsOnThePage() throws Exception {
        send();
        assertFalse(FxSupport.onFx(() -> ui.scene.getRoot().lookupAll(".toast").stream()
                .anyMatch(n -> n.getAccessibleText().contains(MASKED))));
    }

    private void assertInSight() throws Exception {
        assertTrue(FxSupport.waitFor(() -> {
            Region banner = (Region) ui.node0("outcomeBanner");
            var box = banner.localToScene(banner.getLayoutBounds());
            return banner.getHeight() > 0 && box.getMinY() >= 0 && box.getMaxY() <= ui.scene.getHeight();
        }), "the whole result lies inside the window");
    }

    // ------------------------------------------------------------ REQ-03
    @Test
    void theQuestionAndTheProgressAreaSayThatALiveMessageCannotBeRecalled() throws Exception {
        CountDownLatch release = hold(DeliveryStatus.ACCEPTED);
        ui.click("sendButton");
        assertFalse(FxSupport.onFx(() -> ui.node0("recallNote").isVisible()), "a simulation has nothing to recall");
        release.countDown();
        assertTrue(FxSupport.waitFor(() -> ui.context.history().entries().size() == 1));

        useLive();
        release = hold(DeliveryStatus.ACCEPTED);
        ui.click("sendButton");
        assertTrue(ui.dialogs.asked.get(0).contains("cannot be recalled"), ui.dialogs.asked.get(0));
        Label note = ui.node("recallNote");
        assertTrue(FxSupport.onFx(() -> note.isVisible() && note.getText().contains("cannot be recalled")));
        assertTrue(FxSupport.onFx(() -> ui.node0("progress").getAccessibleText()).contains("cannot be recalled"));
        release.countDown();
        assertTrue(FxSupport.waitFor(() -> ui.context.history().entries().size() == 2));
        assertFalse(FxSupport.onFx(note::isVisible));
    }

    // ------------------------------------------------------------ PROV-04
    @Test
    void aLinkToAPhilippineNumberGetsAHintAndIsStillSent() throws Exception {
        Label hint = ui.node("linkNote");
        assertFalse(FxSupport.onFx(hint::isVisible), "no link");
        FxSupport.runFx(() -> ui.context.bodyProperty().set("See https://sinyal.example"));
        assertTrue(FxSupport.onFx(() -> hint.isVisible() && hint.getText().contains("may block")), hint.getText());
        FxSupport.runFx(() -> ui.context.recipientProperty().set("+15005550006"));
        assertFalse(FxSupport.onFx(hint::isVisible), "another country");
        FxSupport.runFx(() -> ui.context.recipientProperty().set("0917"));
        assertFalse(FxSupport.onFx(hint::isVisible), "no number yet");
        FxSupport.runFx(() -> ui.context.recipientProperty().set("09171234567"));
        send();
        assertEquals(1, ui.simulatorCalls.get(), "a hint, not a block");
    }
}
