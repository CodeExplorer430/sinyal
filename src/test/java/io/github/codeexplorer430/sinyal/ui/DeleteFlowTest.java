package io.github.codeexplorer430.sinyal.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.codeexplorer430.sinyal.data.HistoryEntry;
import io.github.codeexplorer430.sinyal.data.Template;
import io.github.codeexplorer430.sinyal.domain.DeliveryStatus;
import io.github.codeexplorer430.sinyal.provider.ProviderType;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TableView;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.stage.WindowEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** R7: what asks before it deletes asks in a real dialog, and "deleted" is said when the disk confirms it, not before. Display lane. */
@Tag("display")
class DeleteFlowTest {

    @TempDir Path data;
    private UiFixture ui;
    private Stage stage;

    @BeforeEach
    void open() throws Exception {
        ui = new UiFixture(data, true);
        FxSupport.runFx(() -> {
            ui.context.prefs().persistHistoryProperty().set(true);
            ui.context.templates().add("Late", "Running late");
            ui.context.templates().add("Pickup", "At the gate");
            for (int i = 1; i <= 3; i++) {
                ui.context.history().record(UiFixture.NOW.minusSeconds(60 * i), "entry " + i, ProviderType.SIMULATOR,
                        "+63•••••••567", 1, DeliveryStatus.SIMULATED);
            }
        });
        assertTrue(FxSupport.waitFor(() -> Files.exists(data.resolve("history.json")) && Files.exists(data.resolve("templates.json"))));
        ui.show(1040, 720);
        FxSupport.runFx(() -> {
            stage = new Stage();
            stage.setScene(ui.scene);
            stage.show();
        });
    }

    @AfterEach
    void close() throws Exception {
        if (ui == null) {
            return;
        }
        FxSupport.runFx(() -> {
            List.copyOf(Window.getWindows()).stream().filter(w -> w.isShowing() && w != stage).forEach(Window::hide);
            if (stage != null) {
                stage.hide();
            }
        });
        ui.close();
    }

    /** Presses a button, waits for the real dialog and lets {@code action} answer it. */
    private void press(String id, Consumer<DialogPane> action) throws Exception {
        Platform.runLater(() -> ((Button) ui.node0(id)).fire());
        assertTrue(FxSupport.waitFor(() -> InteractionFlowTest.showingDialog() != null), "no question was asked");
        FxSupport.runFx(() -> action.accept(InteractionFlowTest.showingDialog()));
        assertTrue(FxSupport.waitFor(() -> InteractionFlowTest.showingDialog() == null), "the dialog did not close");
    }

    private static final Consumer<DialogPane> CANCEL = pane -> InteractionFlowTest.button(pane, ButtonData.CANCEL_CLOSE).fire();
    private static final Consumer<DialogPane> CONFIRM = pane -> InteractionFlowTest.button(pane, ButtonData.OK_DONE).fire();
    private static final Consumer<DialogPane> ESCAPE = pane -> Event.fireEvent(pane.getScene().getFocusOwner(),
            new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE, false, false, false, false));
    private static final Consumer<DialogPane> CLOSE = pane -> Event.fireEvent(pane.getScene().getWindow(),
            new WindowEvent(pane.getScene().getWindow(), WindowEvent.WINDOW_CLOSE_REQUEST));

    private boolean said(String message) {
        return ui.scene.getRoot().lookupAll(".toast").stream().anyMatch(n -> message.equals(n.getAccessibleText()));
    }

    private boolean notes(String part) {
        return ui.node0("noticeBox").lookupAll(".label").stream().anyMatch(n -> ((Label) n).getText().contains(part));
    }

    /** From now on the file can be neither written nor deleted. */
    private void block(String name) throws Exception {
        FxSupport.runFx(() -> assertTrue(ui.context.readyToClose(new Label()), "nothing else is waiting to be written"));
        Files.delete(data.resolve(name));
        Files.createDirectories(data.resolve(name).resolve("in-the-way"));
    }

    private void unblock(String name) throws Exception {
        Files.delete(data.resolve(name).resolve("in-the-way"));
        Files.delete(data.resolve(name));
    }

    private void openTemplate(int index) throws Exception {
        ui.go(Destination.TEMPLATES);
        FxSupport.runFx(() -> ui.scene.getRoot().lookupAll(".list-view").stream().map(ListView.class::cast).findFirst().orElseThrow()
                .getSelectionModel().select(index));
    }

    private List<String> templates() throws Exception {
        return FxSupport.onFx(() -> ui.context.templates().items().stream().map(Template::name).toList());
    }

    private void openEntry(int index) throws Exception {
        ui.go(Destination.HISTORY);
        TableView<HistoryEntry> table = ui.node("table");
        FxSupport.runFx(() -> table.getSelectionModel().select(index));
    }

    private List<String> entries() throws Exception {
        return FxSupport.onFx(() -> ui.context.history().entries().stream().map(HistoryEntry::providerAlias).sorted().toList());
    }

    private void restart() throws Exception {
        close();
        ui = new UiFixture(data);
        stage = null;
    }

    @Test
    void anEditedTemplateIsDeletedOnlyByTheActionButton() throws Exception {
        openTemplate(0);
        TextInputControl body = ui.node("bodyArea");
        FxSupport.runFx(() -> body.setText("not saved"));
        for (Consumer<DialogPane> no : List.of(CANCEL, ESCAPE, CLOSE)) {
            press("deleteButton", no);
            assertEquals(List.of("Late", "Pickup"), templates());
        }
        press("deleteButton", CONFIRM);
        assertEquals(List.of("Pickup"), templates());
        assertTrue(FxSupport.waitFor(() -> said("Template deleted")));
        restart();
        assertEquals(List.of("Pickup"), templates());
    }

    /** UI-23: Tab leads from the editor to "Undo", Space presses it, and the focus lands on the list. */
    @Test
    void undoIsReachedWithTheKeyboard() throws Exception {
        openTemplate(0);
        FxSupport.runFx(() -> ui.node0("deleteButton").requestFocus());
        key(KeyCode.SPACE);
        assertTrue(FxSupport.waitFor(() -> said("Template deleted")));
        List<String> way = new java.util.ArrayList<>();
        for (int i = 0; i < 4 && !"toastAction".equals(focus()); i++) {
            way.add(focus());
            key(KeyCode.TAB);
        }
        assertEquals("toastAction", focus(), "from " + way);
        key(KeyCode.SPACE);
        assertEquals(List.of("Late", "Pickup"), templates());
        assertEquals("list", focus());
    }

    /** The message with "Undo" takes the mouse, so the buttons behind it stay usable, also in the smallest window. */
    @Test
    void undoLeavesTheButtonsOfTheEditorUsable() throws Exception {
        FxSupport.runFx(() -> {
            stage.setWidth(800);
            stage.setHeight(600);
        });
        assertTrue(FxSupport.waitFor(() -> ui.scene.getWidth() <= 800 && ui.scene.getHeight() <= 600));
        openTemplate(0);
        ui.click("deleteButton");
        assertTrue(FxSupport.waitFor(() -> said("Template deleted")));
        var undo = ui.node("toastAction");
        for (String id : List.of("saveButton", "useButton", "deleteButton")) {
            var button = ui.node(id);
            assertFalse(FxSupport.onFx(() -> {
                var middle = button.localToScene(button.getLayoutBounds());
                return undo.getParent().localToScene(undo.getParent().getLayoutBounds()).contains(middle.getCenterX(), middle.getCenterY());
            }), id);
        }
    }

    private void key(KeyCode code) throws Exception {
        FxSupport.runFx(() -> {
            for (var type : List.of(KeyEvent.KEY_PRESSED, KeyEvent.KEY_RELEASED)) {
                ui.scene.getFocusOwner().fireEvent(new KeyEvent(type, "", "", code, false, false, false, false));
            }
        });
        FxSupport.runFx(() -> { }); // a control that went away hands the focus on
    }

    private String focus() throws Exception {
        return FxSupport.onFx(() -> ui.scene.getFocusOwner() == null ? "(none)" : ui.scene.getFocusOwner().getId());
    }

    @Test
    void aTemplateThatCouldNotBeDeletedOnDiskIsNotCalledDeleted() throws Exception {
        openTemplate(0);
        block("templates.json");
        ui.click("deleteButton");
        assertTrue(FxSupport.waitFor(() -> notes("may come back")), "says what is not done and what follows");
        assertFalse(FxSupport.onFx(() -> said("Template deleted")));
        unblock("templates.json");
        FxSupport.runFx(() -> assertTrue(ui.context.readyToClose(new Label()), "the retry works"));
        restart();
        assertEquals(List.of("Pickup"), templates());
    }

    @Test
    void aDeletedHistoryEntryIsGoneAfterARestartAndAnUndoneOneIsNot() throws Exception {
        openEntry(1);
        ui.click("deleteButton");
        assertEquals(List.of("entry 1", "entry 3"), entries());
        assertTrue(FxSupport.waitFor(() -> said("Entry deleted")));
        ui.click("toastAction");
        assertEquals(3, entries().size());
        openEntry(2);
        ui.click("deleteButton");
        assertTrue(FxSupport.waitFor(() -> said("Entry deleted")));
        restart();
        assertEquals(List.of("entry 2", "entry 3"), entries());
    }

    @Test
    void anEntryThatCouldNotBeDeletedOnDiskIsNotCalledDeletedUntilItIs() throws Exception {
        openEntry(1);
        block("history.json");
        ui.click("deleteButton");
        assertTrue(FxSupport.waitFor(() -> notes("may come back")));
        assertFalse(FxSupport.onFx(() -> said("Entry deleted")));
        unblock("history.json");
        openEntry(0);
        ui.click("deleteButton"); // the next change writes everything
        assertTrue(FxSupport.waitFor(() -> said("Entry deleted") && !notes("may come back")), "recovered, and the warning is gone");
        restart();
        assertEquals(List.of("entry 1"), entries());
    }

    @Test
    void clearingHistoryAsksAndRemovesTheFile() throws Exception {
        ui.go(Destination.HISTORY);
        for (Consumer<DialogPane> no : List.of(CANCEL, ESCAPE, CLOSE)) {
            press("clearButton", no);
            assertEquals(3, entries().size());
        }
        press("clearButton", CONFIRM);
        assertTrue(FxSupport.waitFor(() -> said("History cleared")));
        assertFalse(Files.exists(data.resolve("history.json")));
        restart();
        assertEquals(List.of(), entries());
    }

    @Test
    void aFileThatCouldNotBeRemovedIsNotCalledCleared() throws Exception {
        ui.go(Destination.HISTORY);
        block("history.json");
        press("clearButton", CONFIRM);
        assertTrue(FxSupport.waitFor(() -> notes("could not be deleted")));
        assertFalse(FxSupport.onFx(() -> said("History cleared")));
        unblock("history.json");
    }

    /** With saving off, clearing touches this session only; a file from before is named, not silently kept. */
    @Test
    void clearingASessionNamesTheOlderFileItLeaves() throws Exception {
        String old = Files.readString(data.resolve("history.json"));
        FxSupport.runFx(() -> ui.context.prefs().persistHistoryProperty().set(false));
        restart();
        ui.close();
        Files.writeString(data.resolve("history.json"), old);
        ui = new UiFixture(data);
        FxSupport.runFx(() -> ui.context.history().record(UiFixture.NOW, "now", ProviderType.SIMULATOR, "+63•••••••567", 1,
                DeliveryStatus.SIMULATED));
        ui.show(1040, 720);
        ui.go(Destination.HISTORY);
        ui.click("clearButton");
        assertTrue(ui.dialogs.asked.get(0).contains("history.json"), ui.dialogs.asked.toString());
        assertEquals(old, Files.readString(data.resolve("history.json")));
    }
}
