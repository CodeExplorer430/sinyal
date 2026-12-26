package io.github.codeexplorer430.sinyal.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.codeexplorer430.sinyal.config.Theme;
import java.nio.file.Path;
import java.util.List;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.Labeled;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** What the Compose page promises while a message is written (CODE-09, CODE-21, REQ-13, UI-15, UI-20). Display lane. */
@Tag("display")
class ComposeFlowTest {

    @TempDir Path data;
    private UiFixture ui;
    private Stage stage;
    private TextField to;
    private TextArea body;

    @BeforeEach
    void open() throws Exception {
        ui = new UiFixture(data);
        ui.show(1040, 720);
        to = ui.node("recipientField");
        body = ui.node("bodyArea");
        FxSupport.runFx(() -> {
            stage = new Stage();
            stage.setScene(ui.scene);
            stage.show();
        });
    }

    @AfterEach
    void close() throws Exception {
        if (ui != null) {
            FxSupport.runFx(() -> List.copyOf(Window.getWindows()).forEach(Window::hide));
            ui.close();
        }
    }

    /** Opens the template list and returns its content. Use it in the same FX turn: without a window manager it may close by itself. */
    private Parent openPicker() {
        ((ButtonBase) ui.node0("templateButton")).fire();
        return Window.getWindows().stream().filter(w -> w.isShowing() && w != stage).map(w -> w.getScene().getRoot().lookup(".panel"))
                .map(Parent.class::cast).findFirst().orElseThrow();
    }

    private void write(String recipient, String text) throws Exception {
        FxSupport.runFx(() -> {
            to.setText(recipient);
            body.setText(text);
        });
    }

    private List<String> parts() throws Exception {
        return FxSupport.onFx(() -> ruler().getChildrenUnmodifiable().stream().map(n -> ((Labeled) n).getText()).toList());
    }

    private Parent ruler() {
        return (Parent) ((Parent) ui.node0("rulerHost")).getChildrenUnmodifiable().get(0);
    }

    @Test
    void aHugeTextDrawsTenPartsAndSaysHowManyMoreThereAre() throws Exception {
        write("", "a".repeat(1530));
        assertEquals(10, parts().size());
        assertEquals("Part 10 • 153/153", parts().get(9));
        write("", "a".repeat(1531));
        assertEquals(11, parts().size());
        assertEquals("+1 more", parts().get(10));
        write("", "a".repeat(500_000));
        assertEquals(11, parts().size());
        assertEquals("+3258 more", parts().get(10));
        assertEquals("3268 parts, GSM-7", FxSupport.onFx(() -> ruler().getAccessibleText()));
        assertEquals("3268", FxSupport.onFx(() -> ((Labeled) ((Parent) ui.node0("facts")).getChildrenUnmodifiable().get(9)).getText()));
        assertEquals(500_000, FxSupport.onFx(() -> ui.context.bodyProperty().get().length()), "nothing is cut");
    }

    @Test
    void theTemplateListFollowsAThemeChange() throws Exception {
        FxSupport.runFx(() -> ui.context.templates().add("Late", "Running late."));
        for (Theme theme : List.of(Theme.CLASSIC, Theme.DARK, Theme.LIGHT)) {
            ui.theme(theme);
            FxSupport.runFx(() -> {
                Parent list = openPicker();
                assertEquals(List.of("theme-" + theme.name().toLowerCase(java.util.Locale.ROOT)),
                        list.getStyleClass().stream().filter(c -> c.startsWith("theme-")).toList());
                assertTrue(list.getStyleClass().contains("panel"));
                assertFalse(list.getStyleClass().contains("shell"));
                assertEquals(list.getStyleClass().size(), list.getStyleClass().stream().distinct().count(), "nothing twice");
                ((ButtonBase) ui.node0("templateButton")).fire();
            });
        }
    }

    private String draft() throws Exception {
        return FxSupport.onFx(() -> to.getText() + "|" + body.getText());
    }

    private static void press(Node field, KeyCode code) {
        field.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false));
        field.fireEvent(new KeyEvent(KeyEvent.KEY_RELEASED, "", "", code, false, false, false, false));
    }

    @Test
    void enterInAFieldNeverSends() throws Exception {
        write("09171234567", "Hello");
        for (Node field : List.of(to, body)) {
            FxSupport.runFx(() -> {
                field.requestFocus();
                press(field, KeyCode.ENTER);
                assertFalse(ui.context.sendingProperty().get(), "Enter in " + field.getId());
            });
        }
        assertEquals(0, ui.simulatorCalls.get());
        FxSupport.runFx(() -> {
            ui.node0("sendButton").requestFocus();
            press(ui.node0("sendButton"), KeyCode.SPACE);
            assertTrue(ui.context.sendingProperty().get(), "this message could have been sent");
        });
        assertTrue(FxSupport.waitFor(() -> !ui.context.sendingProperty().get()), "its result comes before the window goes");
    }

    @Test
    void theDraftSurvivesAChangeOfTheProvider() throws Exception {
        write("09171234567", "Hello");
        String twilio = FxSupport.onFx(() -> ui.twilio("Twilio test").id());
        String simulator = FxSupport.onFx(() -> ui.context.profiles().selected().id());
        for (String provider : List.of(twilio, simulator)) {
            FxSupport.runFx(() -> ui.context.selectProfile(provider));
            assertEquals("09171234567|Hello", draft());
        }
    }

    @Test
    void clearingADraftAsksAndNoKeepsIt() throws Exception {
        write("09171234567", "Hello");
        ui.dialogs.answer = false;
        ui.click("clearButton");
        assertEquals(1, ui.dialogs.asked.size());
        assertTrue(ui.dialogs.asked.get(0).startsWith("Clear this draft?"), ui.dialogs.asked.toString());
        assertEquals("09171234567|Hello", draft());
        ui.dialogs.answer = true;
        ui.click("clearButton");
        assertEquals("|", draft());
        ui.click("clearButton");
        assertEquals(2, ui.dialogs.asked.size(), "nothing to lose, nothing asked");
    }

    @Test
    void theExampleAsksBeforeItReplacesAText() throws Exception {
        write("", "My own words");
        ui.dialogs.answer = false;
        ui.click("exampleButton");
        assertEquals(1, ui.dialogs.asked.size());
        assertTrue(ui.dialogs.asked.get(0).startsWith("Replace your message?"), ui.dialogs.asked.toString());
        assertEquals("|My own words", draft());
        ui.dialogs.answer = true;
        ui.click("exampleButton");
        assertEquals("|" + ComposeController.EXAMPLE, draft());
        ui.click("exampleButton");
        write("", "");
        ui.click("exampleButton");
        assertEquals(2, ui.dialogs.asked.size(), "nothing to lose, nothing asked");
    }

    @Test
    void theReasonIsPartOfTheFieldsHelpWhileItApplies() throws Exception {
        String toHelp = FxSupport.onFx(to::getAccessibleHelp);
        String bodyHelp = FxSupport.onFx(body::getAccessibleHelp);
        write("12", "");
        ui.click("sendButton");
        for (String[] pair : new String[][] {{"recipientError", "recipientField", toHelp}, {"bodyError", "bodyArea", bodyHelp}}) {
            String error = FxSupport.onFx(() -> ((Labeled) ui.node0(pair[0])).getText());
            assertFalse(error.isEmpty());
            assertEquals(error + " " + pair[2], FxSupport.onFx(() -> ui.node0(pair[1]).getAccessibleHelp()));
        }
        write("12", "Hello");
        assertEquals(bodyHelp, FxSupport.onFx(body::getAccessibleHelp), "right now");
        assertFalse(toHelp.equals(FxSupport.onFx(to::getAccessibleHelp)), "still wrong");
        ui.click("clearButton");
        assertEquals(toHelp, FxSupport.onFx(to::getAccessibleHelp));
    }

    @Test
    void theRecipientHasTheFocusAtTheStart() throws Exception {
        assertEquals(to, FxSupport.onFx(() -> ui.scene.getFocusOwner()));
    }

    @Test
    void oneClickOrEnterInsertsATemplate() throws Exception {
        FxSupport.runFx(() -> {
            ui.context.templates().add("Late", "<LATE>");
            ui.context.templates().add("Home", "<HOME>");
            Parent list = openPicker();
            click(cell(list, 1));
        });
        assertEquals("<HOME>", FxSupport.onFx(body::getText));
        FxSupport.runFx(() -> {
            body.clear();
            Parent picker = openPicker();
            Node list = picker.lookup(".list-view");
            press(picker.lookup(".text-field"), KeyCode.DOWN);
            press(list, KeyCode.ENTER);
        });
        assertEquals("<LATE>", FxSupport.onFx(body::getText));
        FxSupport.runFx(() -> {
            click(cell(openPicker(), 2)); // an empty row, with "Late" still selected
            assertEquals("<LATE>", body.getText());
        });
    }

    @Test
    void withoutTemplatesTheListOffersToCreateOne() throws Exception {
        FxSupport.runFx(() -> {
            assertFalse(ui.node0("templateButton").isDisabled());
            Parent list = openPicker();
            ButtonBase create = (ButtonBase) list.lookup("#createTemplate");
            assertEquals("Create a template", create.getText());
            assertEquals(create, create.getScene().getFocusOwner());
            create.fire();
            assertEquals(Destination.TEMPLATES, ui.context.destinationProperty().get());
            assertEquals(1, Window.getWindows().stream().filter(Window::isShowing).count(), "the list is closed");
            ui.context.destinationProperty().set(Destination.COMPOSE);
            ui.context.templates().add("Late", "Running late.");
            Parent now = openPicker();
            ((TextField) now.lookup(".text-field")).setText("zzz");
            now.applyCss();
            now.layout();
            assertEquals(null, now.lookup("#createTemplate"), "there are templates, only none that match");
        });
    }

    private static Node cell(Parent picker, int index) {
        picker.applyCss();
        picker.layout();
        return picker.lookupAll(".list-cell").stream().filter(n -> ((javafx.scene.control.ListCell<?>) n).getIndex() == index)
                .findFirst().orElseThrow();
    }

    private static void click(Node node) {
        for (var type : List.of(MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_RELEASED, MouseEvent.MOUSE_CLICKED)) {
            node.fireEvent(new MouseEvent(type, 2, 2, 2, 2, MouseButton.PRIMARY, 1, false, false, false, false,
                    type == MouseEvent.MOUSE_PRESSED, false, false, true, false, true, null));
        }
    }
}
