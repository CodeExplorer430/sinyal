package io.github.codeexplorer430.sinyal.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.codeexplorer430.sinyal.config.Theme;
import io.github.codeexplorer430.sinyal.domain.SendOutcome;
import io.github.codeexplorer430.sinyal.domain.Unconfirmed;
import io.github.codeexplorer430.sinyal.provider.ProviderProfile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.DialogPane;
import javafx.scene.control.ListView;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.stage.Window;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Evidence for states the size/theme matrix does not show: typed, error, sent, live, forms, empty, large text, dialog. */
@Tag("display")
class StatesScreenshotTest {

    private static final Path OUT = Path.of("target", "screenshots");

    private static void shoot(UiFixture ui, String name, Theme theme) throws Exception {
        ui.theme(theme);
        Path file = OUT.resolve("state-" + name + "-" + theme.name().toLowerCase() + ".png");
        ScreenshotMatrixTest.shoot(ui, file);
    }

    private static javafx.scene.control.ScrollPane formScroll(UiFixture ui) {
        return (javafx.scene.control.ScrollPane) ui.node0("providerFormScroll");
    }

    private static void scrollToBottom(UiFixture ui) {
        ui.scene.getRoot().applyCss();
        ui.scene.getRoot().layout();
        formScroll(ui).setVvalue(1.0);
    }

    /** Scrolls the provider form so that {@code target} sits near the top of the viewport. */
    private static void scrollTo(UiFixture ui, javafx.scene.Node target) {
        ui.scene.getRoot().applyCss();
        ui.scene.getRoot().layout();
        javafx.scene.control.ScrollPane scroll = formScroll(ui);
        javafx.scene.Node content = scroll.getContent();
        double y = target.localToScene(target.getBoundsInLocal()).getMinY() - content.localToScene(content.getBoundsInLocal()).getMinY();
        double range = content.getBoundsInLocal().getHeight() - scroll.getViewportBounds().getHeight();
        scroll.setVvalue(range <= 0 ? 0 : Math.max(0, Math.min(1, (y - 24) / range)));
    }

    private static void fill(UiFixture ui, String to, String body) throws Exception {
        TextField r = ui.node("recipientField");
        TextArea b = ui.node("bodyArea");
        FxSupport.runFx(() -> {
            r.setText(to);
            b.setText(body);
        });
    }

    @Test
    void renderStates(@TempDir Path data, @TempDir Path empty) throws Exception {
        Files.createDirectories(OUT);
        try (UiFixture ui = new UiFixture(data)) {
            ui.seed();
            ui.show(1040, 720);
            ui.go(Destination.COMPOSE);
            fill(ui, "0917 000 0000", "Kumusta! Tapos na ang first Java lab ko. 😀 Salamat sa tulong!");
            for (Theme t : Theme.values()) {
                shoot(ui, "compose-typed", t); // the light one is the picture in README.md
            }
            fill(ui, "12", "");
            ui.click("sendButton");
            for (Theme t : Theme.values()) {
                shoot(ui, "compose-error", t);
            }
            fill(ui, "09171234567", "Kumusta! Tapos na ang first Java lab ko.");
            ui.click("sendButton");
            assertTrue(FxSupport.waitFor(() -> {
                ui.scene.getRoot().applyCss();
                ui.scene.getRoot().layout();
                return ui.scene.getRoot().lookup("#outcomeBanner") != null;
            }), "the result of the send is on screen");
            for (Theme t : Theme.values()) {
                shoot(ui, "compose-sent", t);
            }
            FxSupport.runFx(() -> {
                var twilio = ui.context.profiles().profiles().get(1);
                ui.context.selectProfile(twilio.id());
                ui.arm(twilio);
            });
            for (Theme t : Theme.values()) {
                shoot(ui, "compose-live", t); // armed, number not on the list: Send is off and says why
            }
            FxSupport.runFx(() -> ui.context.liveMode().allowDestination(ui.context.profiles().selected(), "+639171234567"));
            for (Theme t : Theme.values()) {
                shoot(ui, "compose-live-ready", t);
            }
            ui.show(800, 600);
            ui.go(Destination.COMPOSE);
            FxSupport.runFx(() -> ui.context.liveMode().clearDestinations());
            shoot(ui, "compose-live-800x600", Theme.LIGHT);
            ui.show(1040, 720);
            ui.go(Destination.SETTINGS);
            FxSupport.runFx(() -> {
                ui.scene.getRoot().applyCss();
                ui.scene.getRoot().layout();
                ((TabPane) ui.scene.getRoot().lookup(".tab-pane")).getSelectionModel().select(1);
            });
            ListView<ProviderProfile> list = ui.node("profileList");
            FxSupport.runFx(() -> list.getSelectionModel().select(1));
            for (Theme t : Theme.values()) {
                shoot(ui, "settings-providers", t);
            }
            // The bottom of the form: allowed destinations (and, for Android and Jasmin, the Advanced options).
            for (Theme t : Theme.values()) {
                ui.theme(t);
                FxSupport.runFx(() -> scrollToBottom(ui));
                shoot(ui, "settings-providers-bottom", t);
                FxSupport.runFx(() -> formScroll(ui).setVvalue(0));
            }
            FxSupport.runFx(() -> { // a typed credential about to be replaced by a variable that is not set
                ((TextField) ui.node0("secret-authToken")).setText("synthetic");
                ((javafx.scene.control.CheckBox) ui.node0("useenv-authToken")).setSelected(true);
            });
            for (Theme t : Theme.values()) {
                ui.theme(t);
                FxSupport.runFx(() -> scrollTo(ui, ui.node0("secret-authToken")));
                shoot(ui, "settings-credential-source", t);
            }
            FxSupport.runFx(() -> list.getSelectionModel().select(2)); // My phone (LAN): Android
            for (Theme t : Theme.values()) {
                ui.theme(t);
                FxSupport.runFx(() -> {
                    ((javafx.scene.control.TitledPane) ui.node0("advancedPane")).setExpanded(true);
                    scrollTo(ui, ui.node0("advancedPane"));
                });
                shoot(ui, "settings-providers-android-advanced", t);
            }
            // A real confirmation dialog in each theme: open it, snapshot its own scene, close it (which answers Cancel).
            ui.go(Destination.COMPOSE);
            for (Theme t : Theme.values()) {
                ui.theme(t);
                FxSupport.runFx(() -> Platform.runLater(() -> new FxDialogs().confirmMasked(ui.node0("sendButton"), "Send a real SMS?",
                        "Provider: Twilio (trial)\nTo: +63•••••••567\nParts: 1 (GSM-7)\n\nThis submits the message to a real provider "
                                + "and may cost money. Sinyal cannot confirm delivery.", "Send for real", "+63•••••••567", "+639171234567")));
                assertTrue(FxSupport.waitFor(() -> Window.getWindows().stream().anyMatch(w -> w.isShowing() && w != ui.scene.getWindow())),
                        "the confirmation is open");
                FxSupport.settle();
                var dialog = FxSupport.onFx(() -> Window.getWindows().stream().filter(w -> w.isShowing() && w != ui.scene.getWindow())
                        .findFirst().orElseThrow().getScene());
                ScreenshotMatrixTest.shoot(dialog, OUT.resolve("state-dialog-live-confirm-" + t.name().toLowerCase() + ".png"));
                FxSupport.runFx(() -> Window.getWindows().stream().filter(w -> w != ui.scene.getWindow()).toList().forEach(Window::hide));
            }
            FxSupport.runFx(() -> ui.context.liveMode().allowDestination(ui.context.profiles().selected(), "+639171234567"));
            FxSupport.runFx(() -> { // the focus ring is drawn only in a window that has the focus
                var stage = new javafx.stage.Stage();
                stage.setScene(ui.scene);
                stage.show();
                stage.requestFocus();
            });
            for (Theme t : Theme.values()) {
                for (String id : new String[] {"nav-compose", "recipientField", "templateButton", "clearButton", "sendButton", "modeLink"}) {
                    FxSupport.runFx(() -> ui.node0(id).requestFocus());
                    assertTrue(FxSupport.onFx(() -> ui.node0(id).isFocused()), id);
                    shoot(ui, "focus-" + id, t);
                }
            }
            FxSupport.runFx(() -> {
                ui.context.liveMode().disarm();
                ui.context.selectProfile(ui.context.profiles().profiles().get(0).id());
            });
            for (Theme t : Theme.values()) {
                FxSupport.runFx(() -> ui.node0("sendButton").requestFocus());
                shoot(ui, "focus-simulate", t);
            }
            // Full motion: three moments of one page change. The last must be the settled page.
            FxSupport.runFx(() -> {
                ui.context.prefs().motionProperty().set(io.github.codeexplorer430.sinyal.config.MotionPreference.FULL);
                ui.context.destinationProperty().set(Destination.OVERVIEW);
            });
            for (int ms : new int[] {0, 80, 600}) {
                Thread.sleep(ms);
                ScreenshotMatrixTest.shoot(ui.scene, OUT.resolve("state-motion-full-" + ms + "ms.png"));
            }
            assertTrue(FxSupport.waitFor(() -> ui.scene.getRoot().lookup(".page").getOpacity() == 1.0), "motion settles");
            FxSupport.runFx(() -> ui.scene.getWindow().hide());
            ui.show(800, 600);
            ui.go(Destination.HISTORY);
            FxSupport.runFx(() -> ((javafx.scene.control.TableView<?>) ui.node0("table")).getSelectionModel().select(6));
            for (Theme t : Theme.values()) {
                shoot(ui, "history-narrow-selected", t);
            }
            ui.go(Destination.SETTINGS);
            FxSupport.runFx(() -> {
                ((TabPane) ui.node0("tabs")).getSelectionModel().select(1);
            });
            shoot(ui, "settings-providers-800x600", Theme.LIGHT);
            ui.show(1040, 720);
            FxSupport.runFx(() -> ui.context.prefs().largeTextProperty().set(true));
            ui.go(Destination.COMPOSE);
            for (Theme t : Theme.values()) {
                shoot(ui, "compose-largetext", t);
            }
            ui.go(Destination.SETTINGS);
            shoot(ui, "settings-largetext", Theme.LIGHT);
            FxSupport.runFx(() -> ui.context.openHelp("Twilio Messages"));
            for (Theme t : Theme.values()) {
                shoot(ui, "help-twilio-largetext", t);
            }
            ui.show(800, 600);
            FxSupport.runFx(() -> ui.context.openHelp("Keys"));
            shoot(ui, "help-keys-800x600-largetext", Theme.LIGHT);
            FxSupport.runFx(() -> ui.context.prefs().largeTextProperty().set(false));
            shoot(ui, "help-keys-800x600", Theme.CLASSIC);
        }
        try (UiFixture ui = new UiFixture(empty)) {
            ui.show(1040, 720);
            for (Destination d : new Destination[] {Destination.OVERVIEW, Destination.TEMPLATES, Destination.HISTORY}) {
                ui.go(d);
                for (Theme t : Theme.values()) {
                    shoot(ui, "empty-" + d.name().toLowerCase(), t);
                }
            }
        }
    }

    /** OWN-1 from the real question to the entry in History, in a small window: the longest texts have the least room there. */
    @Test
    void aSendThatIsNotConfirmed(@TempDir Path data) throws Exception {
        CountDownLatch answer = new CountDownLatch(1);
        try (UiFixture ui = new UiFixture(data, true)) {
            ui.allowLive = true;
            ui.live = request -> {
                try {
                    answer.await(FxSupport.LIMIT, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return SendOutcome.unconfirmed(Unconfirmed.NO_ANSWER, "The connection failed or timed out after the request was sent.");
            };
            FxSupport.runFx(() -> {
                ProviderProfile p = ui.twilio("Twilio test");
                ui.context.selectProfile(p.id());
                ui.arm(p);
                ui.context.liveMode().allowDestination(p, "+639171234567");
            });
            ui.show(800, 600);
            fill(ui, "09171234567", "Kumusta!");
            Platform.runLater(() -> ((Button) ui.node0("sendButton")).fire());
            assertTrue(FxSupport.waitFor(() -> InteractionFlowTest.showingDialog() != null));
            FxSupport.runFx(() -> InteractionFlowTest.button(InteractionFlowTest.showingDialog(), ButtonBar.ButtonData.OK_DONE).fire());
            assertTrue(FxSupport.waitFor(() -> ui.context.currentSend().isLive() && InteractionFlowTest.showingDialog() == null));
            for (Theme theme : Theme.values()) {
                ui.theme(theme);
                Platform.runLater(() -> ui.context.readyToClose(ui.scene.getRoot()));
                assertTrue(FxSupport.waitFor(() -> InteractionFlowTest.showingDialog() != null));
                FxSupport.settle();
                DialogPane question = FxSupport.onFx(InteractionFlowTest::showingDialog);
                ScreenshotMatrixTest.shoot(FxSupport.onFx(question::getScene), OUT.resolve("state-closing-question-" + theme.name().toLowerCase() + ".png"));
                FxSupport.runFx(() -> {
                    List<Button> buttons = question.getButtonTypes().stream().map(b -> (Button) question.lookupButton(b)).toList();
                    assertEquals(List.of("Close after the answer", "Close now", "Cancel"), buttons.stream().map(Button::getText).toList());
                    assertTrue(buttons.get(2).isFocused(), "Cancel");
                    for (Button b : buttons) {
                        assertFalse(b.isDefaultButton() && !b.isCancelButton(), b.getText());
                        assertTrue(b.getWidth() >= b.prefWidth(-1) - 1, b.getText() + " is cut");
                    }
                    buttons.get(theme == Theme.CLASSIC ? 0 : 2).fire(); // the last theme waits for the answer
                });
                assertTrue(FxSupport.waitFor(() -> InteractionFlowTest.showingDialog() == null));
            }
            assertTrue(FxSupport.waitFor(() -> ui.context.notices().shown().containsKey("Closing soon")));
            shoot(ui, "closing-waits", Theme.LIGHT);
            answer.countDown();
            assertTrue(FxSupport.waitFor(() -> !ui.context.history().entries().isEmpty()));
            FxSupport.settle();
            for (Theme theme : Theme.values()) {
                shoot(ui, "compose-not-confirmed", theme);
            }
            ui.go(Destination.HISTORY);
            FxSupport.runFx(() -> ((TableView<?>) ui.node0("table")).getSelectionModel().select(0));
            for (Theme theme : Theme.values()) {
                shoot(ui, "history-not-confirmed", theme);
            }
        }
    }
}
