package io.github.codeexplorer430.sinyal.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.codeexplorer430.sinyal.data.HistoryEntry;
import io.github.codeexplorer430.sinyal.domain.DeliveryStatus;
import io.github.codeexplorer430.sinyal.provider.ProviderType;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import javafx.scene.control.ComboBox;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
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
}
