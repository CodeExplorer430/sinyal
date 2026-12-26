package io.github.codeexplorer430.sinyal.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.codeexplorer430.sinyal.data.HistoryEntry;
import io.github.codeexplorer430.sinyal.domain.DeliveryStatus;
import io.github.codeexplorer430.sinyal.net.TestPermissions;
import io.github.codeexplorer430.sinyal.provider.ProviderType;
import io.github.codeexplorer430.sinyal.ui.components.Copying;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Instant;
import java.util.List;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.input.Clipboard;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The History page: sort, select, copy, export, delete and undo (UI-11, UI-22, UI-23). Display lane. */
@Tag("display")
class HistoryFlowTest {

    @TempDir Path data;
    private UiFixture ui;
    private TableView<HistoryEntry> table;

    @BeforeEach
    void open() throws Exception {
        ui = new UiFixture(data);
        FxSupport.runFx(() -> {
            add("Beta", "2026-12-09T14:00:00Z", 2, DeliveryStatus.REJECTED);
            add("Delta", "2026-12-20T09:00:00Z", 1, DeliveryStatus.UNAVAILABLE);
            add("Alpha", "2026-11-30T08:00:00Z", 10, DeliveryStatus.QUEUED);
            add("Gamma", "2026-12-01T07:00:00Z", 1, DeliveryStatus.ACCEPTED);
        });
        ui.show(1040, 720);
        ui.go(Destination.HISTORY);
        table = ui.node("table");
    }

    @AfterEach
    void close() {
        ui.close();
    }

    private void add(String alias, String at, int parts, DeliveryStatus status) {
        ui.context.history().record(Instant.parse(at), alias, ProviderType.TWILIO, "+63•••••••" + (560 + alias.charAt(0) - 'A'), parts, status);
    }

    private List<String> rows() throws Exception {
        return FxSupport.onFx(() -> table.getItems().stream().map(HistoryEntry::providerAlias).toList());
    }

    private void sort(String column, TableColumn.SortType type) throws Exception {
        FxSupport.runFx(() -> {
            table.getSortOrder().clear();
            if (type != null) {
                var c = table.getColumns().stream().filter(x -> x.getText().equals(column)).findFirst().orElseThrow();
                c.setSortType(type);
                table.getSortOrder().add(c);
            }
        });
    }

    /** UI-11: by time, not by the name of the month; by number, not by its first digit; by the words of the result. */
    @Test
    void everyColumnSortsByWhatItMeans() throws Exception {
        List<String> before = rows();
        assertEquals(List.of("Gamma", "Alpha", "Delta", "Beta"), before, "the order of recording, newest first");
        sort("When", TableColumn.SortType.ASCENDING);
        assertEquals(List.of("Alpha", "Gamma", "Beta", "Delta"), rows());
        sort("When", TableColumn.SortType.DESCENDING);
        assertEquals(List.of("Delta", "Beta", "Gamma", "Alpha"), rows());
        sort("Provider", TableColumn.SortType.ASCENDING);
        assertEquals(List.of("Alpha", "Beta", "Delta", "Gamma"), rows());
        sort("To", TableColumn.SortType.DESCENDING);
        assertEquals(List.of("Gamma", "Delta", "Beta", "Alpha"), rows());
        sort("Parts", TableColumn.SortType.DESCENDING);
        assertEquals(List.of("Alpha", "Beta"), rows().subList(0, 2));
        sort("Result", TableColumn.SortType.ASCENDING);
        assertEquals(List.of("Gamma", "Alpha", "Beta", "Delta"), rows(), "Accepted, Queued, Rejected, Unavailable");
        sort(null, null);
        assertEquals(before, rows());
    }

    @Test
    void theOrderHoldsForFiltersAndNewEntriesAndTheSelectionFollows() throws Exception {
        FxSupport.runFx(() -> table.getSelectionModel().select(3));
        sort("Provider", TableColumn.SortType.ASCENDING);
        assertEquals("Beta", FxSupport.onFx(() -> table.getSelectionModel().getSelectedItem().providerAlias()));
        FxSupport.runFx(() -> add("Bravo", "2026-12-21T00:00:00Z", 1, DeliveryStatus.QUEUED));
        assertEquals(List.of("Alpha", "Beta", "Bravo", "Delta", "Gamma"), rows());
        ComboBox<String> result = ui.node("statusFilter");
        FxSupport.runFx(() -> result.setValue(DeliveryStatus.QUEUED.label()));
        assertEquals(List.of("Alpha", "Bravo"), rows());
    }

    private void press(KeyCode code) throws Exception {
        boolean mac = System.getProperty("os.name").startsWith("Mac");
        FxSupport.runFx(() -> table.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, !mac, false, mac)));
    }

    private static String clipboard() throws Exception {
        return FxSupport.onFx(() -> Clipboard.getSystemClipboard().getString());
    }

    private static void emptyClipboard() throws Exception {
        FxSupport.runFx(() -> Copying.text("nothing yet"));
    }

    /** UI-22: with the key and with the button, in the order on screen. */
    @Test
    void selectedRowsAreCopiedWithAHeader() throws Exception {
        emptyClipboard();
        assertTrue(FxSupport.onFx(() -> ui.node0("copyButton").isDisabled()));
        press(KeyCode.C);
        assertEquals("nothing yet", clipboard(), "no row is chosen");
        sort("When", TableColumn.SortType.ASCENDING);
        FxSupport.runFx(() -> table.getSelectionModel().selectIndices(3, 0));
        String expected = "When (Z)\tProvider\tTo (masked, without +)\tParts\tResult\tReason\n"
                + "2026-11-30 08:00:00\tAlpha\t63•••••••560\t10\tQueued\t\n"
                + "2026-12-20 09:00:00\tDelta\t63•••••••563\t1\tUnavailable\t";
        press(KeyCode.C);
        assertEquals(expected, clipboard());
        emptyClipboard();
        ui.click("copyButton");
        assertEquals(expected, clipboard());
        assertEquals("2 entries selected.", FxSupport.onFx(() -> ((Label) ui.node0("actionHint")).getText()));
    }

    /** Only what is shown, in that order. A folder that somebody shares keeps its rights, and no other file stays behind. */
    @Test
    void theExportHoldsWhatTheFiltersShow() throws Exception {
        Path folder = Files.createDirectories(data.resolve("shared"));
        TestPermissions.set(folder, "rwxr-xr-x");
        Path target = folder.resolve("out.csv");
        ComboBox<String> dates = ui.node("dateFilter");
        FxSupport.runFx(() -> dates.setValue("Last 30 days")); // since 23 November
        ComboBox<String> result = ui.node("statusFilter");
        FxSupport.runFx(() -> result.setValue(DeliveryStatus.QUEUED.label()));

        ui.click("exportButton");
        assertEquals(List.of("FILE Export the entries shown | sinyal-history.csv"), ui.dialogs.asked);
        assertFalse(Files.exists(target), "no file was chosen");

        ui.dialogs.chosenFile = target;
        ui.click("exportButton");
        String one = Files.readString(target);
        assertEquals(2, one.lines().count(), one);
        assertTrue(one.contains("\"Alpha\",\"63•••••••560\",\"10\",\"Queued\",\"\"\r\n"), one);
        FxSupport.runFx(() -> result.setValue("All"));
        sort("Provider", TableColumn.SortType.ASCENDING);
        ui.click("exportButton");
        assertEquals(List.of("Alpha", "Beta", "Delta", "Gamma"), Files.readString(target).lines().skip(1)
                .map(line -> line.split("\",\"")[1]).toList());
        assertEquals(List.of(target), files(folder));
        if (TestPermissions.POSIX) {
            assertEquals("rwxr-xr-x", PosixFilePermissions.toString(Files.getPosixFilePermissions(folder)));
        }

        FxSupport.runFx(() -> dates.setValue("Last 24 hours"));
        assertTrue(FxSupport.onFx(() -> ui.node0("exportButton").isDisabled()), "nothing is shown");
    }

    @Test
    void anExportThatFailsSaysSoAndLeavesNothing() throws Exception {
        Path blocked = Files.createDirectories(data.resolve("shared/out.csv/in-the-way")).getParent();
        ui.dialogs.chosenFile = blocked;
        ui.click("exportButton");
        assertTrue(ui.dialogs.asked.get(1).startsWith("INFO The file could not be written"), ui.dialogs.asked.toString());
        assertEquals(List.of(blocked), files(blocked.getParent()));
    }

    private static List<Path> files(Path folder) throws Exception {
        try (var s = Files.list(folder)) {
            return s.toList();
        }
    }

    /** UI-23: no question; Undo brings back the same entries, and nothing else is chosen that a second key press would delete. */
    @Test
    void selectedRowsAreDeletedTogetherAndComeBack() throws Exception {
        List<HistoryEntry> before = FxSupport.onFx(() -> List.copyOf(ui.context.history().entries()));
        FxSupport.runFx(() -> table.getSelectionModel().selectIndices(0, 2, 3));
        ui.click("deleteButton");
        assertEquals(List.of("Alpha"), rows());
        assertEquals(List.of(), ui.dialogs.asked);
        assertTrue(FxSupport.onFx(() -> table.getSelectionModel().getSelectedItems().isEmpty()));
        assertEquals("table", FxSupport.onFx(() -> ui.scene.getFocusOwner().getId()));
        assertTrue(FxSupport.waitFor(() -> ui.node0("toastAction") != null));
        assertEquals("3 entries deleted", FxSupport.onFx(() -> ui.node0("toastAction").getAccessibleHelp()));
        ui.click("toastAction");
        assertEquals(java.util.Set.copyOf(before), FxSupport.onFx(() -> java.util.Set.copyOf(ui.context.history().entries())));
        assertEquals("table", FxSupport.onFx(() -> ui.scene.getFocusOwner().getId()));
        FxSupport.runFx(() -> table.getSelectionModel().select(0));
        ui.click("deleteButton");
        assertTrue(FxSupport.waitFor(() -> "Entry deleted".equals(ui.node0("toastAction") == null ? "" : ui.node0("toastAction").getAccessibleHelp())));
    }

    /** An error text can be passed on without typing it again. */
    @Test
    void aResultOnComposeCanBeCopied() throws Exception {
        emptyClipboard();
        ui.go(Destination.COMPOSE);
        FxSupport.runFx(() -> {
            ui.context.recipientProperty().set("+639171234567");
            ui.context.bodyProperty().set("Hello");
        });
        ui.click("sendButton");
        assertTrue(FxSupport.waitFor(() -> ui.node0("outcomeBanner") != null));
        ui.click("copyBannerButton");
        String said = FxSupport.onFx(() -> ui.node0("outcomeBanner").getAccessibleText());
        assertEquals(said, clipboard().replaceFirst("\n", ". "));
        assertTrue(said.contains("+63•••••••567") && !said.contains("+639171234567"), said);
        assertEquals("Copied", FxSupport.onFx(() -> ((Button) ui.node0("copyBannerButton")).getText()));
    }
}
