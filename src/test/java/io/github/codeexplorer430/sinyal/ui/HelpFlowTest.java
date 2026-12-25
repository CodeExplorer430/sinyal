package io.github.codeexplorer430.sinyal.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.codeexplorer430.sinyal.provider.ProviderField;
import io.github.codeexplorer430.sinyal.provider.ProviderSchema;
import io.github.codeexplorer430.sinyal.provider.ProviderType;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TitledPane;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** UI-10, UI-16: the setup guide and the keys are inside Sinyal, and the keys do what the page says. Display lane. */
@Tag("display")
class HelpFlowTest {

    @TempDir Path data;
    private UiFixture ui;
    private Stage stage;

    @BeforeEach
    void open() throws Exception {
        ui = new UiFixture(data);
        FxSupport.runFx(() -> {
            for (ProviderType type : ProviderType.values()) {
                if (!type.isSimulated()) {
                    ui.context.profiles().add(type, "P" + type.ordinal());
                }
            }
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
        FxSupport.runFx(() -> {
            if (stage != null) {
                stage.hide();
            }
        });
        ui.close();
    }

    private void press(KeyCode code, boolean shift, boolean ctrl) throws Exception {
        FxSupport.runFx(() -> {
            Node target = ui.scene.getFocusOwner() == null ? ui.scene.getRoot() : ui.scene.getFocusOwner();
            target.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, shift, ctrl, false, false));
            target.fireEvent(new KeyEvent(KeyEvent.KEY_RELEASED, "", "", code, shift, ctrl, false, false));
        });
    }

    private String page() throws Exception {
        return FxSupport.onFx(() -> ui.context.destinationProperty().get().name());
    }

    /** The title of the part of the help that is open. */
    private String openPart() throws Exception {
        FxSupport.runFx(() -> { }); // the page moves to the part once it is on screen
        return FxSupport.onFx(() -> {
            ui.scene.getRoot().applyCss();
            ui.scene.getRoot().layout();
            return ui.scene.getRoot().lookupAll(".titled-pane").stream().map(TitledPane.class::cast).filter(TitledPane::isExpanded)
                    .map(TitledPane::getText).collect(Collectors.joining(","));
        });
    }

    @Test
    void f1OpensTheHelpFromEveryPageAndFromAFormAtItsProvider() throws Exception {
        for (Destination from : Destination.values()) {
            ui.go(from);
            press(KeyCode.F1, false, false);
            assertEquals("HELP", page(), "from " + from);
        }
        assertEquals("First steps", openPart());
        ui.settings("SMS providers");
        ListView<?> list = ui.node("profileList");
        for (ProviderType type : ProviderType.values()) {
            ui.settings("SMS providers");
            FxSupport.runFx(() -> list.getSelectionModel().select(type.ordinal()));
            press(KeyCode.F1, false, false);
            assertEquals(type.isSimulated() ? "First steps" : type.displayName(), openPart());
        }
        FxSupport.runFx(() -> {
            TitledPane last = ui.scene.getRoot().lookupAll(".titled-pane").stream().map(TitledPane.class::cast)
                    .filter(TitledPane::isExpanded).findFirst().orElseThrow();
            assertTrue(last.isFocused() && last.localToScene(0, 0).getY() < 720, "the part is on screen and has the focus");
        });
        ui.settings("Privacy");
        press(KeyCode.F1, false, false);
        assertEquals("First steps", openPart(), "another tab is not about a provider");
    }

    @Test
    void everyProviderFormHasALinkToItsPart() throws Exception {
        for (ProviderType type : ProviderType.values()) {
            if (type.isSimulated()) {
                continue;
            }
            ui.settings("SMS providers");
            ListView<?> list = ui.node("profileList");
            FxSupport.runFx(() -> list.getSelectionModel().select(type.ordinal()));
            ui.click("setupHelpLink");
            assertEquals(type.displayName(), openPart());
        }
        assertEquals(List.of(), ui.dialogs.asked);
    }

    @Test
    void theTwilioPartStartsWithTestCredentialsAndTheKeysAreListed() throws Exception {
        ui.go(Destination.valueOf("HELP"));
        List<String> twilio = part("Twilio Messages");
        assertTrue(twilio.get(0).contains("test credentials"), twilio.get(0));
        String keys = String.join("\n", part("Keys"));
        for (String key : new String[] {"F1", "Ctrl+1 to Ctrl+" + Destination.values().length, "Tab", "Esc"}) {
            assertTrue(keys.contains(key), key);
        }
        for (Destination d : Destination.values()) {
            assertTrue(keys.contains(d.title()), d.title());
        }
        assertFalse(keys.contains("- "), "points are drawn, not typed");
        assertTrue(keys.contains("F1 on any page"), "a question does not open the help: " + keys);
    }

    /** Only +15005550006 answers "accepted" for a test account; another one would fail, or belong to somebody. */
    @Test
    void theTextsGiveTheRightNumberVersionAndCosts() throws Exception {
        ui.go(Destination.HELP);
        String twilio = String.join("\n", part("Twilio Messages"));
        assertEquals(List.of("+15005550006"), java.util.regex.Pattern.compile("\\+\\d{6,}").matcher(twilio).results()
                .map(java.util.regex.MatchResult::group).toList());
        assertTrue(String.join("\n", part("First steps")).contains("can cost money"));
        assertTrue(String.join("\n", part("SMS Gateway for Android")).contains("1.39.0 or later"));
        assertTrue(String.join("\n", part("Jasmin")).contains("cost"));
        String results = String.join("\n", part("What the results mean"));
        assertTrue(results.contains("the provider did not take the message") && !results.contains("never got"), results);
    }

    /** Asking again for the part that is already chosen must show it again. */
    @Test
    void theHelpScrollsToThePartAlsoWhenItIsAskedForAgain() throws Exception {
        ui.show(800, 600);
        FxSupport.runFx(() -> {
            stage.setScene(ui.scene);
            ui.context.prefs().largeTextProperty().set(true);
        });
        for (int round = 0; round < 2; round++) {
            FxSupport.runFx(() -> ui.context.openHelp("Keys"));
            assertEquals("Keys", openPart());
            FxSupport.runFx(() -> {
                TitledPane keys = ui.scene.getRoot().lookupAll(".titled-pane").stream().map(TitledPane.class::cast)
                        .filter(TitledPane::isExpanded).findFirst().orElseThrow();
                double top = keys.localToScene(0, 0).getY();
                assertTrue(top >= 0 && top < 300, "the title is in sight: " + top);
                assertEquals(keys, ui.scene.getFocusOwner());
                keys.setExpanded(false); // the user closes it, scrolls up and asks again
                ((ScrollPane) ((javafx.scene.layout.StackPane) ui.node0("content")).getChildren().get(0)).setVvalue(0);
                ui.node0("nav-help").requestFocus();
            });
        }
    }

    private List<String> part(String title) throws Exception {
        return FxSupport.onFx(() -> {
            ui.scene.getRoot().applyCss();
            TitledPane pane = ui.scene.getRoot().lookupAll(".titled-pane").stream().map(TitledPane.class::cast)
                    .filter(p -> p.getText().equals(title)).findFirst().orElseThrow();
            return ((javafx.scene.Parent) pane.getContent()).getChildrenUnmodifiable().stream().map(n -> ((Label) n).getText()).toList();
        });
    }

    @Test
    void ctrlAndANumberOpensEachPage() throws Exception {
        for (Destination d : Destination.values()) {
            press(KeyCode.getKeyCode(String.valueOf(d.ordinal() + 1)), false, true);
            assertEquals(d.name(), page());
        }
        assertEquals(6, Destination.values().length);
    }

    /** A user of an installed Sinyal has no docs folder and no scripts. */
    @Test
    void noTextInTheProgramSendsTheUserToAFileTheyDoNotHave() throws Exception {
        for (ProviderType type : ProviderType.values()) {
            for (ProviderField field : ProviderSchema.fields(type)) {
                assertFalse(field.hint().contains("setup guide"), field.hint());
            }
        }
        List<String> found = new ArrayList<>();
        try (var files = Files.walk(Path.of("src", "main"))) {
            for (Path file : files.filter(f -> f.toString().matches(".*\\.(java|fxml|md)")).toList()) {
                String text = Files.readString(file);
                for (String word : new String[] {"docs/", ".md\"", "scripts/", "setup guide"}) {
                    if (text.contains(word)) {
                        found.add(file.getFileName() + ": " + word);
                    }
                }
            }
        }
        found.remove("HelpController.java: .md\""); // loads the text
        assertEquals(List.of(), found);
    }

    @Test
    void tabLeavesBothMessageFieldsInBothDirections() throws Exception {
        FxSupport.runFx(() -> ui.context.templates().add("Late", "Running late."));
        ui.go(Destination.TEMPLATES);
        FxSupport.runFx(() -> ((ListView<?>) ui.node0("list")).getSelectionModel().select(0)); // its buttons are on now
        assertTabLeaves("nameField", "deleteButton");
        ui.go(Destination.COMPOSE);
        assertTabLeaves("exampleButton", "clearButton");
        FxSupport.runFx(() -> { // Send is blocked: the link that says why comes next
            var twilio = ui.twilio("Twilio");
            ui.context.selectProfile(twilio.id());
            ui.arm(twilio);
        });
        assertTabLeaves("exampleButton", "allowLink");
    }

    private void assertTabLeaves(String before, String after) throws Exception {
        TextArea area = ui.node("bodyArea");
        String text = FxSupport.onFx(area::getText);
        FxSupport.runFx(area::requestFocus);
        press(KeyCode.TAB, false, false);
        assertEquals(after, FxSupport.onFx(() -> ui.scene.getFocusOwner().getId()));
        FxSupport.runFx(area::requestFocus);
        press(KeyCode.TAB, true, false);
        assertEquals(before, FxSupport.onFx(() -> ui.scene.getFocusOwner().getId()));
        assertEquals(text, FxSupport.onFx(area::getText));
    }

    @Test
    void fromTheMenuTheHelpOpensAtTheTopWithTheFocusOnThePage() throws Exception {
        FxSupport.runFx(() -> {
            stage.setWidth(800);
            stage.setHeight(600);
        });
        Node entry = ui.node("nav-help");
        FxSupport.runFx(entry::requestFocus);
        ui.click("nav-help");
        assertEquals("First steps", openPart());
        assertTop();
        assertEquals("page", FxSupport.onFx(() -> ui.scene.getFocusOwner().getId()), "as on every other page");
        press(KeyCode.F1, false, false);
        assertEquals("First steps", openPart());
        assertTop();
    }

    private void assertTop() throws Exception {
        assertEquals(0.0, FxSupport.onFx(() -> {
            Node n = ui.node0("helpParts");
            while (!(n instanceof ScrollPane)) {
                n = n.getParent();
            }
            return ((ScrollPane) n).getVvalue();
        }), "the title of the page is in sight");
    }

    /** Behind another window the page is surely not laid out yet when the part asks for the focus. */
    @Test
    void theFocusGoesToThePartAlsoBeforeThePageWasDrawn() throws Exception {
        Stage other = FxSupport.onFx(() -> {
            Stage front = new Stage();
            front.setScene(new Scene(new Group(), 50, 50));
            front.show();
            front.requestFocus();
            return front;
        });
        assertTrue(FxSupport.waitFor(() -> !stage.isFocused()));
        press(KeyCode.F1, false, false);
        assertEquals("First steps", FxSupport.onFx(() -> ui.scene.getFocusOwner() instanceof TitledPane part ? part.getText() : "not a part"));
        FxSupport.runFx(other::hide);
    }

    /** The page says so under Keys. */
    @Test
    void arrowKeysMoveBetweenThePartsAndSpaceOpensOne() throws Exception {
        assertTrue(FxSupport.waitFor(stage::isFocused), "JavaFX moves between the parts only in the active window");
        press(KeyCode.F1, false, false);
        assertEquals("First steps", openPart());
        press(KeyCode.DOWN, false, false);
        press(KeyCode.SPACE, false, false);
        assertEquals(ProviderType.GAMMU.displayName(), openPart());
    }

    @Test
    void theHelpKeepsWhatIsBeingEdited() throws Exception {
        ui.settings("SMS providers");
        ListView<?> list = ui.node("profileList");
        FxSupport.runFx(() -> list.getSelectionModel().select(ProviderType.TWILIO.ordinal()));
        TextField sid = ui.node("field-accountSid");
        FxSupport.runFx(() -> sid.setText("AC1"));
        press(KeyCode.F1, false, false);
        ui.go(Destination.SETTINGS);
        assertEquals("AC1", FxSupport.onFx(((TextField) ui.node("field-accountSid"))::getText));
        assertNotNull(FxSupport.onFx(() -> (ScrollPane) ui.node0("providerFormScroll")));
        assertEquals(List.of(), ui.dialogs.asked);
    }
}
