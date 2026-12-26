package io.github.codeexplorer430.sinyal.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.codeexplorer430.sinyal.data.Template;
import java.nio.file.Path;
import java.util.List;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** TEST-03, CODE-08: writing, changing, deleting and using templates with the real buttons and dialogs. Display lane. */
@Tag("display")
class TemplatesFlowTest {

    @TempDir Path data;
    private UiFixture ui;
    private RealDialogs answer;

    @BeforeEach
    void open() throws Exception {
        ui = new UiFixture(data, true);
        ui.show(1040, 720);
        answer = new RealDialogs(ui);
        ui.go(Destination.TEMPLATES);
    }

    @AfterEach
    void close() throws Exception {
        answer.closeAll();
        ui.close();
    }

    private void type(String name, String body) throws Exception {
        TextField nameField = ui.node("nameField");
        TextArea bodyArea = ui.node("bodyArea");
        FxSupport.runFx(() -> {
            nameField.setText(name);
            bodyArea.setText(body);
        });
    }

    private List<Template> templates() throws Exception {
        return FxSupport.onFx(() -> List.copyOf(ui.context.templates().items()));
    }

    private String shown() throws Exception {
        return FxSupport.onFx(() -> ((TextField) ui.node0("nameField")).getText() + "|" + ((TextArea) ui.node0("bodyArea")).getText());
    }

    private void select(int index) throws Exception {
        ListView<?> list = ui.node("list");
        FxSupport.runFx(() -> list.getSelectionModel().select(index));
    }

    private void add(String name, String body) throws Exception {
        ui.click("newButton");
        type(name, body);
        ui.click("saveButton");
    }

    private boolean visible(String id) throws Exception {
        return FxSupport.onFx(() -> ui.node0(id).isVisible());
    }

    @Test
    void savingAddsThenChangesTheSameTemplateAndABadOneIsNotSaved() throws Exception {
        type("", "Hello");
        ui.click("saveButton");
        assertTrue(visible("nameError"));
        type("Late", " ");
        ui.click("saveButton");
        assertFalse(visible("nameError"));
        assertTrue(visible("bodyError"));
        assertEquals(List.of(), templates());
        type("Late", "Running late.");
        ui.click("saveButton");
        assertFalse(visible("bodyError"));
        String id = templates().get(0).id();
        type("Very late", "Running very late.");
        ui.click("saveButton");
        assertEquals(List.of(new Template(id, "Very late", "Running very late.")), templates());
        assertEquals("Edit template", FxSupport.onFx(((Label) ui.node("editorTitle"))::getText));
    }

    @Test
    void leavingAnEditAsksAndBothAnswersAreKept() throws Exception {
        add("Late", "Running late.");
        add("Home", "I am home.");
        type("Home", "Half a sen");
        ListView<?> list = ui.node("list");
        answer.to(() -> list.getSelectionModel().select(0), false);
        assertEquals("Home|Half a sen", shown());
        assertEquals(1, FxSupport.onFx(() -> list.getSelectionModel().getSelectedIndex()), "the list still marks what is edited");
        answer.click("newButton", false);
        assertEquals("Home|Half a sen", shown());
        answer.to(() -> list.getSelectionModel().select(0), true);
        assertEquals("Late|Running late.", shown());
        assertEquals("I am home.", templates().get(1).body(), "the discarded edit was not saved");
        select(1); // nothing edited, nothing asked
        type("Home", "x");
        answer.click("newButton", true);
        assertEquals("|", shown());
    }

    /** What the short message at the bottom offers; waits, because it comes after the write. */
    private void undo(String message) throws Exception {
        assertTrue(FxSupport.waitFor(() -> ui.node0("toastAction") != null
                && ui.node0("toastAction").getParent().getAccessibleText().equals(message)), "no button with: " + message);
        ui.click("toastAction");
    }

    @Test
    void deletingAsksNothingAndUndoPutsTheSameTemplateBackInItsPlace() throws Exception {
        add("Late", "Running late.");
        add("Home", "I am home.");
        add("Lunch", "Lunch?");
        List<Template> before = templates();
        select(1);
        ui.click("deleteButton");
        assertEquals(List.of(before.get(0), before.get(2)), templates());
        assertEquals("|", shown());
        assertTrue(FxSupport.onFx(() -> ui.node0("deleteButton").isDisabled() && ui.node0("useButton").isDisabled()));
        undo("Template deleted");
        assertEquals(before, templates(), "same id, same place");
        assertEquals("Home|I am home.", shown());
        assertFalse(ui.has("toastAction"));
        try (UiFixture later = reopened()) {
            assertEquals(before, FxSupport.onFx(() -> List.copyOf(later.context.templates().items())), "on disk too");
        }
    }

    @Test
    void aDeletedTemplateIsGoneOnDiskAndOnlyTheLastDeletionCanBeUndone() throws Exception {
        add("Late", "Running late.");
        add("Home", "I am home.");
        Template home = templates().get(1);
        select(0);
        ui.click("deleteButton");
        assertTrue(FxSupport.waitFor(() -> ui.node0("toastAction") != null));
        var first = ui.node("toastAction");
        select(0);
        ui.click("deleteButton");
        assertTrue(FxSupport.waitFor(() -> ui.node0("toastAction") != null && ui.node0("toastAction") != first));
        assertEquals(1, FxSupport.onFx(() -> ui.scene.getRoot().lookupAll("#toastAction").size()));
        undo("Template deleted");
        assertEquals(List.of(home), templates());
        try (UiFixture later = reopened()) {
            assertEquals(List.of(home), FxSupport.onFx(() -> List.copyOf(later.context.templates().items())));
        }
    }

    @Test
    void deletingATemplateWithUnsavedEditsAsksOneQuestionThatNamesBoth() throws Exception {
        add("Home", "I am home.");
        add("Late", "Running late.");
        type("Late", "an edit that goes with it");
        String question = answer.click("deleteButton", false);
        assertTrue(question.contains("Delete \"Late\"") && question.contains("not saved"), question);
        assertEquals(2, templates().size());
        assertEquals("Late|an edit that goes with it", shown());
        Template late = templates().get(1);
        answer.click("deleteButton", true);
        assertTrue(FxSupport.onFx(() -> InteractionFlowTest.showingDialog() == null), "one question");
        assertEquals(1, templates().size());
        assertEquals("|", shown());
        undo("Template deleted");
        assertEquals(late, templates().get(1), "the saved text, not the edit");
    }

    @Test
    void undoLeavesANewEditAloneAndKeepsTheTextWhenTheNameWasTaken() throws Exception {
        add("Late", "Running late.");
        Template late = templates().get(0);
        ui.click("deleteButton");
        assertTrue(FxSupport.waitFor(() -> ui.node0("toastAction") != null));
        type("Late", "Another text.");
        ui.click("saveButton");
        type("Late", "Half a sen");
        undo("Template deleted");
        assertEquals(1, templates().size());
        assertEquals("Late|Half a sen", shown());
        type("Later", "Half a sen");
        ui.click("saveButton");
        undo("Not restored. A template named \"Late\" already exists.");
        assertEquals(late, templates().get(0));
        assertEquals("Later|Half a sen", shown());
    }

    private UiFixture reopened() throws Exception {
        ui.close();
        return new UiFixture(data);
    }

    @Test
    void useInComposeTakesExactlyTheTextOnScreen() throws Exception {
        add("Late", "old text");
        type("Late", "new text ");
        ui.click("useButton");
        assertEquals("new text ", FxSupport.onFx(() -> ui.context.bodyProperty().get()));
        assertEquals(Destination.COMPOSE, FxSupport.onFx(() -> ui.context.destinationProperty().get()));
        assertEquals("old text", templates().get(0).body(), "using is not saving");
    }

    @Test
    void useInComposeRefusesATextThatCannotBeSent() throws Exception {
        add("Late", "old text");
        for (String bad : new String[] {"  ", "a".repeat(161)}) {
            type("Late", bad);
            ui.click("useButton");
            assertTrue(visible("bodyError"));
            assertEquals("", FxSupport.onFx(() -> ui.context.bodyProperty().get()));
            assertEquals(Destination.TEMPLATES, FxSupport.onFx(() -> ui.context.destinationProperty().get()));
        }
        type("Late", "fine");
        ui.click("useButton");
        assertEquals("fine", FxSupport.onFx(() -> ui.context.bodyProperty().get()));
        ui.go(Destination.TEMPLATES);
        assertFalse(visible("bodyError"), "the old error is gone");
    }

    @Test
    void useInComposeAsksBeforeItReplacesADraft() throws Exception {
        add("Late", "Running late.");
        FxSupport.runFx(() -> ui.context.bodyProperty().set("My draft"));
        answer.click("useButton", false);
        assertEquals("My draft", FxSupport.onFx(() -> ui.context.bodyProperty().get()));
        assertEquals(Destination.TEMPLATES, FxSupport.onFx(() -> ui.context.destinationProperty().get()));
        answer.click("useButton", true);
        assertEquals("Running late.", FxSupport.onFx(() -> ui.context.bodyProperty().get()));
    }

    /** UI-15 */
    @Test
    void theReasonIsPartOfTheFieldsHelpWhileItApplies() throws Exception {
        String bodyHelp = FxSupport.onFx(() -> ui.node0("bodyArea").getAccessibleHelp());
        type("", "Hello");
        ui.click("saveButton");
        assertEquals("Give the template a name of 1-40 characters.", FxSupport.onFx(() -> ui.node0("nameField").getAccessibleHelp()));
        type("Late", " ");
        ui.click("saveButton");
        assertEquals(null, FxSupport.onFx(() -> ui.node0("nameField").getAccessibleHelp()), "it has no other help");
        assertEquals("Enter a message. " + bodyHelp, FxSupport.onFx(() -> ui.node0("bodyArea").getAccessibleHelp()));
        type("Late", "Running late.");
        ui.click("saveButton");
        assertEquals(bodyHelp, FxSupport.onFx(() -> ui.node0("bodyArea").getAccessibleHelp()));
    }
}
