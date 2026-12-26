package io.github.codeexplorer430.sinyal.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.codeexplorer430.sinyal.config.Theme;
import io.github.codeexplorer430.sinyal.domain.DeliveryStatus;
import io.github.codeexplorer430.sinyal.net.HttpCall;
import io.github.codeexplorer430.sinyal.net.HttpReply;
import io.github.codeexplorer430.sinyal.net.HttpTransport;
import io.github.codeexplorer430.sinyal.net.TestPermissions;
import io.github.codeexplorer430.sinyal.provider.ProviderProfile;
import io.github.codeexplorer430.sinyal.provider.ProviderType;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ListView;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * TEST-12: "No" to any question changes nothing. One row for each question; a row fails when its question is not asked. The
 * questions before closing have {@link ClosingFlowTest}. Display lane.
 */
@Tag("display")
class AnswerNoTest {

    private static final String NUMBER = "+639171234567";

    private interface Step {
        void run(AnswerNoTest t) throws Exception;
    }

    /** @param question how it starts; {@code change} leads to it, everything in {@code before} happens before the state is noted */
    private record Row(String question, Step before, Step change) {
        @Override
        public String toString() {
            return question;
        }
    }

    static Stream<Row> questions() {
        return Stream.of(
                // Compose
                new Row("Clear this draft?", t -> t.draft("Hello"), t -> t.ui.click("clearButton")), // CC8
                new Row("Replace your message?", t -> t.draft("Hello"), t -> t.ui.click("exampleButton")), // CC9
                new Row("Replace the selected text?", t -> t.draft("Hello"), AnswerNoTest::insertOverSelection), // CC10
                new Row("Enable live sending?", t -> t.use(t.twilio), t -> {
                    t.ui.go(Destination.COMPOSE);
                    t.ui.click("modeLink");
                }),
                new Row("Send a real SMS?", t -> {
                    t.live();
                    t.draft("Hello");
                }, t -> t.ui.click("sendButton")),
                // Templates
                new Row("Discard your edits?", t -> t.editTemplate(), t -> t.select("list", 1)),
                new Row("Discard your edits?", t -> t.editTemplate(), t -> t.ui.click("newButton")),
                new Row("Delete \"One\"?", t -> t.editTemplate(), t -> t.ui.click("deleteButton")),
                new Row("Replace your draft?", t -> {
                    t.draft("Hello");
                    t.editTemplate();
                }, t -> t.ui.click("useButton")),
                // History
                new Row("Clear all history?", t -> t.ui.go(Destination.HISTORY), t -> t.ui.click("clearButton")),
                // Settings, providers
                new Row("Send credentials to this server?", t -> {
                    t.form(t.phone);
                    t.type("field-baseUrl", "https://10.0.0.9:8080");
                }, t -> t.ui.click("saveProfileButton")), // PF1
                new Row("Send credentials to this server?", t -> t.form(t.phone), t -> t.ui.click("trustOriginButton")), // PF2
                new Row("Remove \"My phone\"?", t -> t.form(t.phone), t -> t.ui.click("removeProfileButton")), // PP2
                new Row("Discard your changes?", t -> t.editTwilio(), t -> t.ui.click("discardProfileButton")),
                new Row("Discard your changes?", t -> t.editTwilio(), t -> t.select("profileList", 0)),
                new Row("Discard your changes?", t -> t.editTwilio(), t -> t.ui.click("duplicateProfileButton")),
                new Row("Contact the provider?", t -> t.form(t.twilio), t -> {
                    t.ui.click("testConnectionButton");
                    Thread.sleep(200); // it would be asked in the background
                }),
                new Row("Allow Sinyal to run this command?", t -> t.form(t.gammu), t -> t.ui.click("approveCommandButton")),
                new Row("Clear allowed destinations?", t -> {
                    t.live();
                    t.form(t.twilio);
                }, t -> t.ui.click("allowClearButton")),
                // Settings, the other tabs
                new Row("Reset appearance and providers?", t -> t.ui.settings("General"), t -> t.ui.click("resetAllButton")),
                new Row("Stop keeping history?", t -> t.ui.settings("Privacy"), t -> t.ui.click("keepHistoryCheck")),
                new Row("Delete older history?", t -> t.ui.settings("Privacy"), t -> {
                    ComboBox<Integer> limit = t.ui.node("retentionCombo");
                    FxSupport.runFx(() -> limit.setValue(1));
                    FxSupport.runFx(() -> { }); // the question comes after the box has changed
                }),
                new Row("Delete 1 leftover file?", t -> t.ui.settings("Privacy"), t -> t.ui.click("deleteLeftoversButton")));
    }

    @TempDir Path data;
    private final AtomicInteger requests = new AtomicInteger();
    private UiFixture ui;
    private Stage stage;
    private ProviderProfile twilio;
    private ProviderProfile phone;
    private ProviderProfile gammu;

    @BeforeEach
    void open() throws Exception {
        TestPermissions.set(data, "rwx------");
        Path script = Files.writeString(data.resolve("inject"), "#!/bin/sh\nexit 1\n");
        TestPermissions.set(script, "rwx------");
        Files.writeString(data.resolve("settings.json.corrupt-1"), "x");
        ui = new UiFixture(data, false, new HttpTransport() {
            @Override
            public HttpReply post(HttpCall call) throws IOException {
                return get(call);
            }

            @Override
            public HttpReply get(HttpCall call) throws IOException {
                requests.incrementAndGet();
                throw new IOException("a double");
            }
        });
        ui.allowLive = true;
        FxSupport.runFx(() -> {
            twilio = ui.twilio("Twilio test");
            ui.secrets.put(twilio.id(), "authToken", "synthetic".toCharArray());
            phone = add(ProviderType.ANDROID_GATEWAY, "My phone", Map.of("baseUrl", "https://10.0.0.2:8080", "username", "me"));
            ui.secrets.put(phone.id(), "password", "synthetic".toCharArray());
            gammu = add(ProviderType.GAMMU, "My modem", Map.of("executable", script.toString(), "timeoutSeconds", "5"));
            ui.context.templates().add("One", "first");
            ui.context.templates().add("Two", "second");
            ui.context.prefs().themeProperty().set(Theme.DARK);
            ui.context.prefs().persistHistoryProperty().set(true);
            ui.context.history().record(UiFixture.NOW.minusSeconds(86400 * 5), "Twilio test", ProviderType.TWILIO, "+63•••••••567", 1,
                    DeliveryStatus.ACCEPTED);
        });
        ui.show(1040, 720);
        FxSupport.runFx(() -> {
            stage = new Stage();
            stage.setScene(ui.scene);
            stage.show();
        });
    }

    @AfterEach
    void close() throws Exception {
        FxSupport.runFx(stage::hide);
        ui.close();
    }

    @ParameterizedTest(name = "{index} {0}")
    @MethodSource("questions")
    void noChangesNothing(Row row) throws Exception {
        row.before().run(this);
        Map<String, Object> before = state();
        ui.dialogs.asked.clear();
        ui.dialogs.answer = false;
        row.change().run(this);
        assertEquals(before, state());
        assertEquals(1, ui.dialogs.asked.size(), ui.dialogs.asked.toString());
        assertTrue(ui.dialogs.asked.get(0).startsWith(row.question()), ui.dialogs.asked.toString());
    }

    /** Everything an answer could change, on the page and behind it. */
    private Map<String, Object> state() throws Exception {
        return FxSupport.onFx(() -> {
            AppContext c = ui.context;
            Map<String, Object> state = new LinkedHashMap<>();
            state.put("draft", c.recipientProperty().get() + " " + c.bodyProperty().get());
            state.put("typed", typed());
            state.put("templates", c.templates().items().stream().map(one -> one.name() + ": " + one.body()).toList());
            state.put("history", c.history().entries().toString());
            state.put("look", c.prefs().themeProperty().get() + " " + c.prefs().persistHistoryProperty().get() + " "
                    + c.prefs().retentionDaysProperty().get());
            state.put("providers", c.profiles().profiles().stream().map(p -> p.alias() + p.settings()).toList());
            state.put("in use", c.profiles().selected().alias() + c.liveMode().isArmedFor(c.profiles().selected()));
            state.put("allowed", c.liveMode().allowedDestinations(c.profiles().selected()));
            state.put("trusted", ui.secrets.isOriginTrusted(phone));
            state.put("approved", ui.secrets.processTrust().isApproved(gammu.id(), gammu.settings().get("executable"), ""));
            state.put("credentials", ui.secrets.hasStored(phone.id(), "password") + " " + ui.secrets.hasStored(twilio.id(), "authToken"));
            state.put("sent", ui.liveCalls.get() + " " + c.sendingProperty().get());
            state.put("requests", requests.get());
            state.put("page", c.destinationProperty().get());
            state.put("leftover", Files.exists(data.resolve("settings.json.corrupt-1")));
            return state;
        });
    }

    private Map<String, String> typed() {
        Map<String, String> texts = new TreeMap<>();
        ui.scene.getRoot().lookupAll(".text-input").stream().map(TextInputControl.class::cast)
                .filter(field -> !field.getText().isEmpty()) // an empty one may join the page only with the next layout
                .forEach(field -> texts.put(field.getId(), field.getText()));
        return texts;
    }

    private ProviderProfile add(ProviderType type, String alias, Map<String, String> settings) {
        var added = ui.context.profiles().add(type, alias).value();
        var filled = new ProviderProfile(added.id(), alias, type, settings);
        ui.context.profiles().replace(filled);
        return filled;
    }

    private void draft(String text) throws Exception {
        ui.go(Destination.COMPOSE);
        FxSupport.runFx(() -> {
            ui.context.recipientProperty().set(NUMBER);
            ui.context.bodyProperty().set(text);
        });
    }

    private void insertOverSelection() throws Exception {
        TextInputControl body = ui.node("bodyArea");
        FxSupport.runFx(() -> { // in one turn: without a window manager the list may close between turns
            body.selectAll();
            ((ButtonBase) ui.node0("templateButton")).fire();
            Window.getWindows().stream().filter(w -> w.isShowing() && w != stage).map(w -> w.getScene().getRoot().lookup(".text-field"))
                    .filter(Objects::nonNull).findFirst().orElseThrow()
                    .fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false));
        });
    }

    private void use(ProviderProfile p) throws Exception {
        FxSupport.runFx(() -> ui.context.selectProfile(p.id()));
    }

    private void live() throws Exception {
        use(twilio);
        FxSupport.runFx(() -> {
            ui.arm(twilio);
            ui.context.liveMode().allowDestination(twilio, NUMBER);
        });
    }

    private void editTemplate() throws Exception {
        ui.go(Destination.TEMPLATES);
        select("list", 0);
        type("bodyArea", "edited");
    }

    private void editTwilio() throws Exception {
        form(twilio);
        type("field-from", "Sinyal");
    }

    private void form(ProviderProfile p) throws Exception {
        ui.settings("SMS providers");
        ListView<ProviderProfile> list = ui.node("profileList");
        FxSupport.runFx(() -> list.getSelectionModel().select(p));
    }

    private void select(String list, int index) throws Exception {
        ListView<?> view = ui.node(list);
        FxSupport.runFx(() -> view.getSelectionModel().select(index));
    }

    private void type(String id, String text) throws Exception {
        TextInputControl field = ui.node(id);
        FxSupport.runFx(() -> field.setText(text));
    }
}
