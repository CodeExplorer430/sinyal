package io.github.codeexplorer430.sinyal.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import io.github.codeexplorer430.sinyal.domain.DeliveryStatus;
import io.github.codeexplorer430.sinyal.provider.ProviderType;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.skin.ComboBoxListViewSkin;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** UI-01, CODE-10, REQ-09: what the Privacy tab deletes, shows and says. Display lane. */
@Tag("display")
class PrivacyFlowTest {

    @TempDir Path data;
    private UiFixture ui;
    private Stage stage;

    /** Saved entries of 0, 20 and 100 days and a limit of 365 days. */
    private ComboBox<Integer> open(boolean realDialogs) throws Exception {
        ui = new UiFixture(data, realDialogs);
        FxSupport.runFx(() -> {
            ui.context.prefs().persistHistoryProperty().set(true);
            ui.context.prefs().setRetentionDays(365);
            for (int days : new int[] {100, 20, 0}) {
                ui.context.history().record(UiFixture.NOW.minusSeconds(86400L * days), "P", ProviderType.SIMULATOR,
                        "+63•••••••567", 1, DeliveryStatus.SIMULATED);
            }
        });
        ui.show(1040, 720);
        FxSupport.runFx(() -> {
            stage = new Stage();
            stage.setScene(ui.scene);
            stage.show();
        });
        ui.settings("Privacy");
        return ui.node("retentionCombo");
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

    private void assertState(ComboBox<Integer> box, int limit, int entries) throws Exception {
        FxSupport.runFx(() -> { });
        FxSupport.runFx(() -> {
            assertEquals(limit, box.getValue());
            assertEquals(limit, box.getSelectionModel().getSelectedItem());
            assertEquals(limit, ui.context.prefs().retentionDaysProperty().get());
            assertEquals(entries, ui.context.history().entries().size());
        });
    }

    @Test
    void aShorterLimitAsksWithTheNumberOfSavedEntriesItDeletes() throws Exception {
        ComboBox<Integer> box = open(false);
        ui.dialogs.answer = false;
        FxSupport.runFx(() -> box.setValue(30));
        assertState(box, 365, 3);
        assertEquals(1, ui.dialogs.asked.size(), "Cancel asks nothing more: " + ui.dialogs.asked);
        assertTrue(ui.dialogs.asked.get(0).contains("1 saved entry is older than 30 days"), ui.dialogs.asked.toString());
        FxSupport.runFx(() -> box.setValue(7));
        assertState(box, 365, 3);
        assertTrue(ui.dialogs.asked.get(1).contains("2 saved entries are older than 7 days"), ui.dialogs.asked.toString());
        ui.dialogs.answer = true;
        FxSupport.runFx(() -> box.setValue(30));
        assertState(box, 30, 2);
        assertEquals(3, ui.dialogs.asked.size());
    }

    @Test
    void aLimitThatDeletesNothingAsksNothing() throws Exception {
        ComboBox<Integer> box = open(false);
        FxSupport.runFx(() -> box.setValue(180));
        assertState(box, 180, 3);
        FxSupport.runFx(() -> box.setValue(365));
        assertState(box, 365, 3);
        assertEquals(List.of(), ui.dialogs.asked);
    }

    private void answer(ButtonData button) throws Exception {
        assertTrue(FxSupport.waitFor(() -> InteractionFlowTest.showingDialog() != null), "no question was asked");
        FxSupport.runFx(() -> {
            DialogPane pane = InteractionFlowTest.showingDialog();
            InteractionFlowTest.button(pane, button).fire();
        });
        assertTrue(FxSupport.waitFor(() -> InteractionFlowTest.showingDialog() == null), "the dialog did not close");
    }

    private static void key(Node node, KeyCode code) {
        Event.fireEvent(node, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false));
    }

    /** The case of the audit: every Up key on the closed box is a new value. */
    @Test
    void theUpKeyOnTheClosedBoxAsksInARealDialog() throws Exception {
        ComboBox<Integer> box = open(true);
        for (int i = 0; i < 2; i++) { // 180 and 90 days
            FxSupport.runFx(() -> {
                box.requestFocus();
                key(box, KeyCode.UP);
            });
        }
        answer(ButtonData.CANCEL_CLOSE);
        assertState(box, 180, 3);
        FxSupport.runFx(() -> key(box, KeyCode.UP));
        answer(ButtonData.OK_DONE);
        assertState(box, 90, 2);
    }

    @Test
    void aSecondKeyRightBehindTheFirstOpensNoSecondQuestion() throws Exception {
        ComboBox<Integer> box = open(true);
        FxSupport.runFx(() -> List.of(180, 90, 30).forEach(box::setValue));
        answer(ButtonData.CANCEL_CLOSE);
        assertState(box, 365, 3);
    }

    @SuppressWarnings("unchecked")
    private static ListView<Integer> list(ComboBox<Integer> box) {
        return (ListView<Integer>) ((ComboBoxListViewSkin<Integer>) box.getSkin()).getPopupContent();
    }

    /** With the list open, the value follows the arrow keys; the question waits until the list is closed. */
    @Test
    void theOpenListAsksOnceWhenItIsClosed() throws Exception {
        ComboBox<Integer> box = open(true);
        FxSupport.runFx(box::show);
        for (int i = 0; i < 4; i++) { // 180, 90, 30, 7
            FxSupport.runFx(() -> key(list(box), KeyCode.UP));
        }
        FxSupport.runFx(() -> assertTrue(box.isShowing() && InteractionFlowTest.showingDialog() == null));
        FxSupport.runFx(() -> key(list(box), KeyCode.ENTER));
        answer(ButtonData.CANCEL_CLOSE);
        assertState(box, 365, 3);
        FxSupport.runFx(() -> assertEquals(5, list(box).getSelectionModel().getSelectedIndex(), "the list agrees with the box"));
    }

    @Test
    void aMouseChoiceAsksOnceAndCancelKeepsTheLimit() throws Exception {
        ComboBox<Integer> box = open(true);
        FxSupport.runFx(box::show);
        for (var type : List.of(MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_RELEASED)) {
            javafx.application.Platform.runLater(() -> {
                Predicate<Node> seven = n -> n instanceof ListCell<?> c && Integer.valueOf(7).equals(c.getItem());
                Node cell = list(box).lookupAll(".list-cell").stream().filter(seven).findFirst().orElseThrow();
                var at = cell.localToScene(5, 5);
                Event.fireEvent(cell, new MouseEvent(type, at.getX(), at.getY(), at.getX(), at.getY(), MouseButton.PRIMARY, 1, false, false, false, false,
                        type == MouseEvent.MOUSE_PRESSED, false, false, false, false, true, null));
            });
        }
        answer(ButtonData.CANCEL_CLOSE);
        assertState(box, 365, 3);
        FxSupport.runFx(() -> assertFalse(box.isShowing()));
    }

    @Test
    void aLimitThatIsNotInTheListIsShownAsItIs() throws Exception {
        Files.writeString(data.resolve("settings.json"), "{\"schema\":1,\"history\":{\"persist\":true,\"retentionDays\":45}}");
        ui = new UiFixture(data).show(1040, 720);
        ui.settings("Privacy");
        ComboBox<Integer> box = ui.node("retentionCombo");
        assertState(box, 45, 0);
        assertEquals(List.of(1, 7, 30, 45, 90, 180, 365), FxSupport.onFx(() -> List.copyOf(box.getItems())));
        FxSupport.runFx(() -> box.setValue(30));
        assertState(box, 30, 0);
    }

    /** Whoever adds a field to a saved entry must also name it on the Privacy tab and in the privacy page. */
    @Test
    void aLongerLimitCanBeChosenBeforeALeftoverFileIsUsedAgain() throws Exception {
        Files.writeString(data.resolve("history.json"), "{\"schema\":1,\"entries\":[{\"id\":\"old\",\"at\":\""
                + UiFixture.NOW.minusSeconds(86400L * 100) + "\",\"provider\":\"P\",\"type\":\"SIMULATOR\","
                + "\"to\":\"+63•••••••567\",\"segments\":1,\"status\":\"SIMULATED\"}]}");
        ui = new UiFixture(data).show(1040, 720);
        FxSupport.runFx(() -> assertTrue(ui.context.history().noticeProperty().get().contains("30 days")));
        ui.settings("Privacy");
        ComboBox<Integer> box = ui.node("retentionCombo");
        assertFalse(box.isDisabled());
        FxSupport.runFx(() -> box.setValue(365));
        assertState(box, 365, 0);
        CheckBox keep = ui.node("keepHistoryCheck");
        FxSupport.runFx(keep::fire);
        assertState(box, 365, 1);
    }

    @Test
    void theTabNamesEverythingASavedEntryHolds() throws Exception {
        open(false);
        FxSupport.runFx(() -> assertTrue(ui.context.readyToClose(new Label())));
        var entry = JsonParser.parseString(Files.readString(data.resolve("history.json"))).getAsJsonObject()
                .getAsJsonArray("entries").get(0).getAsJsonObject();
        assertEquals(Set.of("id", "at", "provider", "type", "to", "segments", "status"), entry.keySet());
        String named = "an internal id, the time, provider name and type, masked number, "
                + "number of parts, result and, if it was not confirmed, why";
        assertTrue(FxSupport.onFx(() -> ui.scene.getRoot().lookupAll(".hint").stream()
                .anyMatch(n -> n instanceof Label l && l.getText().contains(named))));
        assertTrue(Files.readString(Path.of("docs", "privacy-and-recovery.md")).contains("an internal id, the time, provider name "
                + "and type, **masked** number, number of parts, result and, if it was not confirmed, why"));
    }

    /** CODE-06: whoever looks here finds the log, what is not in it, and that it may be deleted. */
    @Test
    void theTabNamesTheErrorLog() throws Exception {
        open(false);
        String text = ((Label) ui.node("errorLogHint")).getText();
        assertTrue(text.contains("error.log") && text.contains("never numbers, texts") && text.contains("delete them"), text);
        assertTrue(Files.exists(data.resolve("error.log")));
    }

    /** The question before deleting says so when the file holds more than the screen shows. */
    @Test
    void deletingAFileThatCouldNotBeUsedSaysSo() throws Exception {
        Files.writeString(data.resolve("settings.json"), "{\"schema\":1,\"history\":{\"persist\":true,\"retentionDays\":30}}");
        Files.writeString(data.resolve("history.json"), "{\"schema\":2}");
        ui = new UiFixture(data).show(1040, 720);
        FxSupport.runFx(() -> ui.context.history().record(UiFixture.NOW, "P", ProviderType.SIMULATOR, "+63•••••••567", 1,
                DeliveryStatus.SIMULATED));
        ui.dialogs.answer = false;
        ui.go(Destination.HISTORY);
        ui.click("clearButton");
        ui.settings("Privacy");
        CheckBox keep = ui.node("keepHistoryCheck");
        FxSupport.runFx(keep::fire);
        assertEquals(2, ui.dialogs.asked.size());
        for (String asked : ui.dialogs.asked) {
            assertTrue(asked.contains("also deletes what history.json holds and Sinyal cannot show"), asked);
        }
        assertTrue(Files.exists(data.resolve("history.json")));
    }
}
