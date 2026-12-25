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

    @Test
    void deletingAsksAndBothAnswersAreKept() throws Exception {
        add("Late", "Running late.");
        answer.click("deleteButton", false);
        assertEquals(1, templates().size());
        type("Late", "an edit that goes with it");
        answer.click("deleteButton", true);
        assertEquals(List.of(), templates());
        assertEquals("|", shown());
        assertTrue(FxSupport.onFx(() -> ui.node0("deleteButton").isDisabled() && ui.node0("useButton").isDisabled()));
        try (UiFixture later = reopened()) {
            assertEquals(List.of(), FxSupport.onFx(() -> List.copyOf(later.context.templates().items())), "gone on disk too");
        }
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
}
