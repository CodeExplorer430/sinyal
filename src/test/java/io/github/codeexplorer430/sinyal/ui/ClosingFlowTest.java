package io.github.codeexplorer430.sinyal.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.codeexplorer430.sinyal.config.Theme;
import io.github.codeexplorer430.sinyal.domain.DeliveryStatus;
import io.github.codeexplorer430.sinyal.domain.SendOutcome;
import io.github.codeexplorer430.sinyal.domain.Unconfirmed;
import io.github.codeexplorer430.sinyal.provider.SmsGateway;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import javafx.application.Platform;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** UI-02: closing while a send runs. A held fake provider stands for a slow one; nothing real is contacted. Display lane. */
@Tag("display")
class ClosingFlowTest {

    private static final String E164 = "+639171234567";
    @TempDir Path data;
    private final CountDownLatch started = new CountDownLatch(1);
    private final CountDownLatch release = new CountDownLatch(1);
    private UiFixture ui;

    private void open(boolean realDialogs) throws Exception {
        ui = new UiFixture(data, realDialogs);
        ui.allowLive = true;
        ui.live = held(DeliveryStatus.ACCEPTED);
        ui.simulator = held(DeliveryStatus.SIMULATED);
        FxSupport.runFx(() -> {
            ui.context.prefs().persistHistoryProperty().set(true);
            ui.context.recipientProperty().set(E164);
            ui.context.bodyProperty().set("Hello");
        });
        ui.show(1040, 720);
    }

    /** Answers once the test lets it, and like every real adapter says "not confirmed" when it is interrupted. */
    private SmsGateway held(DeliveryStatus status) {
        return request -> {
            started.countDown();
            try {
                release.await(20, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                throw new IllegalStateException("interrupted", e);
            }
            return new SendOutcome(status, "fake");
        };
    }

    private void sendLive() throws Exception {
        FxSupport.runFx(() -> {
            var p = ui.twilio("Twilio test");
            ui.context.selectProfile(p.id());
            ui.arm(p);
            ui.context.liveMode().allowDestination(p, E164);
        });
    }

    private void press() throws Exception {
        ui.click("sendButton");
        assertTrue(started.await(20, TimeUnit.SECONDS));
    }

    @AfterEach
    void close() {
        release.countDown();
        if (ui != null) {
            ui.close();
        }
    }

    private boolean readyToClose() throws Exception {
        return FxSupport.onFx(() -> ui.context.readyToClose(new Label()));
    }

    private List<DeliveryStatus> shown() throws Exception {
        return FxSupport.onFx(() -> ui.context.history().entries().stream().map(e -> e.status()).toList());
    }

    /** What the next start finds on disk. */
    private List<DeliveryStatus> saved() throws Exception {
        ui.close();
        try (UiFixture next = new UiFixture(data)) {
            return FxSupport.onFx(() -> next.context.history().entries().stream().map(e -> e.status()).toList());
        }
    }

    @Test
    void stayingKeepsTheSendAndItsRealResult() throws Exception {
        open(false);
        sendLive();
        press();
        ui.dialogs.answer = false;
        assertFalse(readyToClose());
        assertEquals(2, ui.dialogs.asked.size(), "the live question, then this one");
        assertTrue(ui.dialogs.asked.get(1).contains("may already be on its way")
                && ui.dialogs.asked.get(1).contains("cannot be recalled"), ui.dialogs.asked.get(1));
        assertEquals(List.of(), shown());
        release.countDown();
        assertTrue(FxSupport.waitFor(() -> !ui.context.history().entries().isEmpty()));
        assertEquals(List.of(DeliveryStatus.ACCEPTED), shown());
        assertTrue(readyToClose(), "nothing is running any more");
        assertEquals(2, ui.dialogs.asked.size());
        assertEquals(List.of(DeliveryStatus.ACCEPTED), saved());
    }

    @Test
    void quittingLeavesOneEntryThatSaysWhy() throws Exception {
        open(false);
        sendLive();
        press();
        assertTrue(readyToClose());
        assertEquals(List.of(DeliveryStatus.UNKNOWN), saved());
        FxSupport.runFx(() -> { }); // the late event of the interrupted send has run by now
        assertEquals(List.of(DeliveryStatus.UNKNOWN), shown(), "and adds nothing");
        assertEquals(1, ui.liveCalls.get());
        assertEquals(Unconfirmed.CLOSED_EARLY, FxSupport.onFx(() -> ui.context.history().entries().get(0).why()));
    }

    /** OWN-1: what the person sees after the next start, with the way to find out. */
    @Test
    void historySaysWhyAndWhereToLookAfterTheRestart() throws Exception {
        open(false);
        sendLive();
        press();
        assertEquals(List.of(DeliveryStatus.UNKNOWN), saved());
        try (UiFixture next = new UiFixture(data)) {
            next.show(1040, 720);
            next.go(Destination.HISTORY);
            FxSupport.runFx(() -> ((TableView<?>) next.node0("table")).getSelectionModel().select(0));
            String note = next.<Label>node("actionHint").getText();
            assertTrue(note.contains("The message may have been sent. Sinyal was closed before the answer came."), note);
            assertTrue(note.contains("look for it in the Twilio Console") && note.endsWith("Code: closed-early"), note);
            String page = FxSupport.onFx(() -> next.node0("table").lookupAll(".label").stream().map(n -> ((Label) n).getText())
                    .collect(Collectors.joining("|")));
            assertTrue(page.contains("Not confirmed"), page);
            assertFalse((note + page).toLowerCase(Locale.ROOT).contains("unknown"), note + page);
        }
    }

    // ------------------------------------------------------------ OWN-1: wait for the answer, then close
    private int closed;

    private boolean askToClose() throws Exception {
        return FxSupport.onFx(() -> ui.context.closing().ready(new Label(), () -> closed++));
    }

    private boolean waiting() throws Exception {
        return FxSupport.onFx(() -> ui.context.notices().shown().containsKey("Closing soon"));
    }

    private void waitForTheAnswer(DeliveryStatus status) throws Exception {
        open(false);
        ui.live = held(status);
        sendLive();
        press();
        ui.dialogs.pick = "Close after the answer";
        assertFalse(askToClose(), "not before the answer");
        assertTrue(waiting());
        assertEquals(0, closed);
    }

    /** With UI-21 and UI-23: what is done while Sinyal waits is saved, and so is the state of the window. */
    @Test
    void anUndoAndTheMenuAreSavedWhenTheWaitEnds() throws Exception {
        waitForTheAnswer(DeliveryStatus.ACCEPTED);
        FxSupport.runFx(() -> ui.context.templates().add("Late", "Running late."));
        ui.go(Destination.TEMPLATES);
        FxSupport.runFx(() -> ((javafx.scene.control.ListView<?>) ui.node0("list")).getSelectionModel().select(0));
        ui.click("deleteButton");
        assertTrue(FxSupport.waitFor(() -> ui.node0("toastAction") != null));
        ui.click("toastAction");
        ui.click("collapseButton");
        assertEquals(0, closed);
        release.countDown();
        assertTrue(FxSupport.waitFor(() -> closed == 1));
        assertTrue(readyToClose());
        FxSupport.runFx(ui.context::saveWindow); // what the program does when its window is gone
        ui.close();
        try (UiFixture next = new UiFixture(data)) {
            assertEquals("Late", FxSupport.onFx(() -> next.context.templates().items().get(0).name()));
            assertTrue(FxSupport.onFx(() -> next.context.prefs().menuCollapsedProperty().get()));
        }
    }

    private void theAnswerComes() throws Exception {
        release.countDown();
        assertTrue(FxSupport.waitFor(() -> !ui.context.history().entries().isEmpty()));
        FxSupport.runFx(() -> { });
        assertFalse(waiting());
    }

    @ParameterizedTest
    @EnumSource(value = DeliveryStatus.class, names = {"ACCEPTED", "QUEUED"})
    void waitingClosesWhenTheProviderTookTheMessage(DeliveryStatus status) throws Exception {
        waitForTheAnswer(status);
        theAnswerComes();
        assertEquals(1, closed);
        assertEquals(List.of(status), shown());
    }

    @ParameterizedTest
    @EnumSource(value = DeliveryStatus.class, names = {"REJECTED", "UNAVAILABLE", "UNKNOWN"})
    void waitingStaysOpenAndShowsAnythingElse(DeliveryStatus status) throws Exception {
        waitForTheAnswer(status);
        ui.go(Destination.HISTORY);
        theAnswerComes();
        assertEquals(0, closed);
        assertEquals(Destination.COMPOSE, FxSupport.onFx(() -> ui.context.destinationProperty().get()), "where the result is");
        assertTrue(ui.has("outcomeBanner"));
    }

    @Test
    void dismissingTheNoticeOrCancellingTheNextQuestionKeepsSinyalOpen() throws Exception {
        waitForTheAnswer(DeliveryStatus.ACCEPTED);
        ui.dialogs.answer = false;
        assertFalse(askToClose());
        assertFalse(waiting(), "Cancel takes the earlier choice back");
        ui.dialogs.answer = true;
        assertFalse(askToClose());
        assertTrue(waiting());
        ui.click("dismiss-closing-soon");
        theAnswerComes();
        assertEquals(0, closed);
        assertTrue(askToClose(), "and the next request closes, with nothing left to ask");
    }

    @ParameterizedTest
    @EnumSource(value = DeliveryStatus.class, names = {"ACCEPTED", "REJECTED"})
    void anAnswerBehindTheQuestionCountsForWaitingToo(DeliveryStatus status) throws Exception {
        open(false);
        ui.live = held(status);
        sendLive();
        press();
        ui.dialogs.pick = "Close after the answer";
        ui.dialogs.whileOpen = () -> { // a real question lets events through, too
            release.countDown();
            Object loop = new Object();
            ui.context.sendingProperty().addListener((o, was, sending) -> Platform.runLater(() -> Platform.exitNestedEventLoop(loop, null)));
            Platform.enterNestedEventLoop(loop);
        };
        assertEquals(status == DeliveryStatus.ACCEPTED, askToClose());
        assertFalse(waiting());
        assertEquals(List.of(status), shown());
    }

    /** What is typed and was not taken by anyone is asked about; what was sent is not. */
    @Test
    void anUnsentMessageIsAskedAbout() throws Exception {
        open(false);
        release.countDown();
        assertTrue(readyToClose());
        assertTrue(ui.dialogs.asked.get(0).contains("You are still editing a message that was not sent."), ui.dialogs.asked.toString());
        press();
        assertTrue(FxSupport.waitFor(() -> !ui.context.history().entries().isEmpty() && !ui.context.sendingProperty().get()));
        ui.dialogs.asked.clear();
        assertTrue(readyToClose());
        assertEquals(List.of(), ui.dialogs.asked, "simulated as it stands");
        FxSupport.runFx(() -> ui.context.bodyProperty().set("Hello again"));
        ui.dialogs.answer = false;
        assertFalse(readyToClose());
        FxSupport.runFx(() -> ui.context.bodyProperty().set(" "));
        assertTrue(readyToClose());
    }

    /** The race: the provider has answered, but the screen could not take the answer yet when Sinyal quits. */
    @Test
    void aResultThatArrivedWhileTheQuestionWasOpenCounts() throws Exception {
        open(false);
        sendLive();
        press();
        ui.dialogs.whileOpen = () -> {
            release.countDown();
            while (ui.context.sendService().isBusy()) {
                Thread.onSpinWait();
            }
        };
        FxSupport.runFx(() -> { // one turn, so the result cannot be delivered in between
            assertTrue(ui.context.readyToClose(new Label()));
            ui.context.close();
        });
        assertEquals(List.of(DeliveryStatus.ACCEPTED), saved());
        FxSupport.runFx(() -> { });
        assertEquals(List.of(DeliveryStatus.ACCEPTED), shown(), "one entry");
    }

    /** Stopping the service may still bring an answer, so the entry is made after that and not before. */
    @Test
    void anAnswerThatComesWhileTheServiceStopsCounts() throws Exception {
        open(false);
        ui.live = request -> {
            started.countDown();
            try {
                release.await(20, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                // the provider had answered just before Sinyal gave up
            }
            return new SendOutcome(DeliveryStatus.ACCEPTED, "fake");
        };
        sendLive();
        press();
        assertEquals(List.of(DeliveryStatus.ACCEPTED), saved());
    }

    @Test
    void theRealQuestionStaysByDefaultAndTheResultCanArriveBehindIt() throws Exception {
        open(true);
        sendLive();
        Stage stage = FxSupport.onFx(() -> {
            Stage s = new Stage();
            s.setScene(ui.scene);
            s.show();
            return s;
        });
        try {
            Platform.runLater(() -> ((javafx.scene.control.Button) ui.node0("sendButton")).fire());
            answer(ButtonData.OK_DONE);
            assertTrue(started.await(20, TimeUnit.SECONDS));
            boolean[] ready = new boolean[1];
            Platform.runLater(() -> ready[0] = ui.context.readyToClose(ui.scene.getRoot()));
            assertTrue(FxSupport.waitFor(() -> InteractionFlowTest.showingDialog() != null));
            FxSupport.runFx(() -> {
                DialogPane pane = InteractionFlowTest.showingDialog();
                assertTrue(InteractionFlowTest.button(pane, ButtonData.CANCEL_CLOSE).isDefaultButton(), "Enter stays");
            });
            release.countDown();
            assertTrue(FxSupport.waitFor(() -> ui.context.history().entries().size() == 1), "the result arrives behind the question");
            answer(ButtonData.OK_DONE);
            assertTrue(FxSupport.onFx(() -> ready[0]));
            assertEquals(List.of(DeliveryStatus.ACCEPTED), saved());
        } finally {
            FxSupport.runFx(stage::hide);
        }
    }

    private static void answer(ButtonData choice) throws Exception {
        assertTrue(FxSupport.waitFor(() -> InteractionFlowTest.showingDialog() != null));
        FxSupport.runFx(() -> InteractionFlowTest.button(InteractionFlowTest.showingDialog(), choice).fire());
        assertTrue(FxSupport.waitFor(() -> InteractionFlowTest.showingDialog() == null));
    }

    @Test
    void aSimulatedSendNeedsNoQuestion() throws Exception {
        open(false);
        press();
        assertTrue(readyToClose());
        assertEquals(List.of(), ui.dialogs.asked);
        ui.close();
        assertEquals(1, shown().size(), "one entry, and it is a simulated one");
        assertTrue(FxSupport.onFx(() -> ui.context.history().entries().get(0).simulated()));
    }

    @Test
    void aSecondCloseRequestDoesNotAskTwiceAndUnsavedFilesAreStillAskedAbout() throws Exception {
        open(false);
        sendLive();
        press();
        Path blocker = data.resolve("settings.json").resolve("in-the-way");
        FxSupport.waitFor(() -> ui.context.readyToClose(new Label())); // everything written so far; asks once
        ui.dialogs.asked.clear();
        Files.deleteIfExists(data.resolve("settings.json"));
        Files.createDirectories(blocker);
        boolean[] again = new boolean[1];
        ui.dialogs.whileOpen = () -> again[0] |= ui.context.readyToClose(new Label());
        FxSupport.runFx(() -> {
            ui.context.prefs().themeProperty().set(Theme.DARK);
            assertTrue(ui.context.readyToClose(new Label()));
        });
        assertFalse(again[0], "a question is on screen already");
        assertEquals(2, ui.dialogs.asked.size(), ui.dialogs.asked.toString());
        assertTrue(ui.dialogs.asked.get(0).contains("on its way"));
        assertTrue(ui.dialogs.asked.get(1).contains("settings.json"));
    }

    @Test
    void theQuestionSaysWhenNothingWillBeRemembered() throws Exception {
        open(false);
        sendLive();
        press();
        readyToClose();
        assertTrue(ui.dialogs.asked.get(1).contains("History tries to keep the message as \"Not confirmed\""), ui.dialogs.asked.get(1));
        FxSupport.runFx(() -> ui.context.prefs().persistHistoryProperty().set(false));
        readyToClose();
        assertTrue(ui.dialogs.asked.get(2).contains("not saved"), ui.dialogs.asked.get(2));
    }
}
