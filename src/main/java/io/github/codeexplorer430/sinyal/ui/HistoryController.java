package io.github.codeexplorer430.sinyal.ui;

import io.github.codeexplorer430.sinyal.data.HistoryEntry;
import io.github.codeexplorer430.sinyal.domain.DeliveryStatus;
import io.github.codeexplorer430.sinyal.ui.components.EmptyState;
import io.github.codeexplorer430.sinyal.ui.components.Icons;
import io.github.codeexplorer430.sinyal.ui.components.StatusChip;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Predicate;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;

/** History: minimized records with provider, result and date filters; delete one or clear all (confirmed). */
public final class HistoryController {

    private static final String ALL = "All";

    /** All providers, or one by name. A type of its own, because a provider may be called "All". */
    private record ProviderChoice(String alias) {
        static final ProviderChoice ANY = new ProviderChoice(null);

        String label() {
            return alias == null ? "All providers" : alias;
        }
    }

    /** The five minimum column widths plus the scroll bar. */
    private static final double ALL_COLUMNS = 118 + 100 + 118 + 46 + 290 + 20;
    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("MMM d HH:mm");

    private final AppContext context;
    private FilteredList<HistoryEntry> filtered;
    /** Too narrow for five columns: Provider and Parts move to the line below, so number and result need no scrolling. */
    private final SimpleBooleanProperty narrow = new SimpleBooleanProperty();
    private final Map<String, Duration> dates = new LinkedHashMap<>();

    @FXML private Label lead;
    @FXML private Label providerLabel;
    @FXML private Label statusLabel;
    @FXML private Label dateLabel;
    @FXML private ComboBox<ProviderChoice> providerFilter;
    @FXML private ComboBox<String> statusFilter;
    @FXML private ComboBox<String> dateFilter;
    @FXML private TableView<HistoryEntry> table;
    @FXML private Label count;
    @FXML private Label actionHint;
    @FXML private Button deleteButton;
    @FXML private Button clearButton;

    public HistoryController(AppContext context) {
        this.context = context;
    }

    @FXML
    private void initialize() {
        providerLabel.setLabelFor(providerFilter);
        statusLabel.setLabelFor(statusFilter);
        dateLabel.setLabelFor(dateFilter);
        columns();
        filtered = new FilteredList<>(context.history().entries());
        SortedList<HistoryEntry> sorted = new SortedList<>(filtered); // without a chosen column: as in history, newest first
        sorted.comparatorProperty().bind(table.comparatorProperty());
        table.setItems(sorted);
        Button compose = new Button("Compose a message");
        compose.setOnAction(e -> context.destinationProperty().set(Destination.COMPOSE));
        table.setPlaceholder(new EmptyState(Icons.HISTORY, "Nothing in history",
                "Numbers are masked, and the message text is never kept.", compose));
        providerFilter.setConverter(new LabelConverter<>(ProviderChoice::label));
        providerFilter.getItems().setAll(ProviderChoice.ANY);
        dates.put(ALL, null);
        dates.put("Last 24 hours", Duration.ofHours(24));
        dates.put("Last 7 days", Duration.ofDays(7));
        dates.put("Last 30 days", Duration.ofDays(30));
        dateFilter.getItems().setAll(dates.keySet());
        statusFilter.getItems().add(ALL);
        for (DeliveryStatus s : DeliveryStatus.values()) {
            if (s != DeliveryStatus.SUBMITTING) {
                statusFilter.getItems().add(s.label());
            }
        }
        for (ComboBox<?> box : java.util.List.of(providerFilter, statusFilter, dateFilter)) {
            box.getSelectionModel().selectFirst();
            box.valueProperty().addListener((o, a, b) -> applyFilters());
        }
        context.history().entries().addListener((javafx.collections.ListChangeListener<HistoryEntry>) c -> {
            refreshProviders();
            applyFilters();
        });
        refreshProviders();
        deleteButton.disableProperty().bind(table.getSelectionModel().selectedItemProperty().isNull());
        clearButton.disableProperty().bind(javafx.beans.binding.Bindings.isEmpty(context.history().entries()));
        actionHint.textProperty().bind(javafx.beans.binding.Bindings.createStringBinding(
                () -> context.history().entries().isEmpty()
                        ? "No entries yet. Simulating or sending a message adds one."
                        : table.getSelectionModel().getSelectedItem() == null
                                ? narrow.get() ? "Select a row for its provider and parts, or to delete it."
                                        : "Select a row to delete just that entry."
                                : details(table.getSelectionModel().getSelectedItem()), // a long name is cut in the table
                context.history().entries(), table.getSelectionModel().selectedItemProperty(), narrow));
        actionHint.managedProperty().bind(actionHint.textProperty().isNotEmpty());
        actionHint.visibleProperty().bind(actionHint.managedProperty());
        context.clockTicksProperty().addListener((o, a, b) -> dropAged());
        applyFilters();
        context.prefs().persistHistoryProperty().addListener((o, a, b) -> lead());
        context.prefs().retentionDaysProperty().addListener((o, a, b) -> lead());
        lead();
    }

    private void lead() {
        lead.setText(context.prefs().persistHistoryProperty().get()
                ? "Sends made while saving is on are kept on this device for " + context.prefs().retentionDaysProperty().get()
                        + " days. Numbers are masked, and the message text is never stored."
                : "Kept for this session only and forgotten when Sinyal closes. Turn on saving in Settings, under Privacy.");
    }

    private static String details(HistoryEntry e) {
        return "Provider: " + e.providerAlias() + " • Parts: " + e.segments();
    }

    /** The year appears only when an entry is not from this year, so the common case stays short. */
    static String when(Instant moment, Clock clock) {
        var at = moment.atZone(clock.getZone());
        return at.getYear() == java.time.ZonedDateTime.now(clock).getYear()
                ? WHEN.format(at) : DateTimeFormatter.ofPattern("MMM d, yyyy").format(at);
    }

    private void columns() {
        TableColumn<HistoryEntry, Instant> when = new TableColumn<>("When");
        when.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().at()));
        when.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(Instant at, boolean empty) {
                super.updateItem(at, empty);
                setText(empty || at == null ? null : when(at, context.clock()));
            }
        });
        when.setPrefWidth(118);
        when.setMinWidth(118);
        TableColumn<HistoryEntry, String> provider = new TableColumn<>("Provider");
        provider.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().providerAlias()));
        provider.setPrefWidth(125);
        provider.setMinWidth(100);
        TableColumn<HistoryEntry, String> to = new TableColumn<>("To");
        to.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().maskedRecipient()));
        to.setPrefWidth(118);
        to.setMinWidth(118);
        TableColumn<HistoryEntry, Integer> parts = new TableColumn<>("Parts");
        parts.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().segments()));
        parts.setPrefWidth(60);
        parts.setMinWidth(46);
        TableColumn<HistoryEntry, HistoryEntry> result = new TableColumn<>("Result");
        result.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue()));
        result.setComparator(Comparator.comparing(e -> StatusChip.text(e.status(), e.simulated())));
        result.setPrefWidth(290);
        result.setMinWidth(290); // "Simulated: unknown outcome" chip plus its padding
        result.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(HistoryEntry e, boolean empty) {
                super.updateItem(e, empty);
                setGraphic(empty || e == null ? null : new StatusChip(e.status(), e.simulated()));
                setText(null);
            }
        });
        table.getColumns().add(when);
        table.getColumns().add(provider);
        table.getColumns().add(to);
        table.getColumns().add(parts);
        table.getColumns().add(result);
        // CONSTRAINED_RESIZE_POLICY is deprecated in JavaFX 21 and its replacement is missing in 17, so share the width by weight.
        // The Result column keeps its minimum first; the other four share what is left by weight.
        narrow.bind(table.widthProperty().lessThan(ALL_COLUMNS));
        // A shorter table then, so that the line with those two values stays on screen in a small window.
        table.prefHeightProperty().bind(javafx.beans.binding.Bindings.when(narrow).then(240.0).otherwise(360.0));
        provider.visibleProperty().bind(narrow.not());
        parts.visibleProperty().bind(narrow.not());
        double[] weights = {0.27, 0.34, 0.29, 0.10};
        double resultMin = result.getMinWidth();
        for (int i = 0; i < weights.length; i++) {
            TableColumn<HistoryEntry, ?> col = table.getColumns().get(i);
            double min = col.getMinWidth();
            double weight = weights[i];
            double narrowWeight = i == 0 || i == 2 ? 0.5 : 0;
            col.prefWidthProperty().bind(javafx.beans.binding.Bindings.createDoubleBinding(
                    () -> Math.max(min, (table.getWidth() - 20 - resultMin) * (narrow.get() ? narrowWeight : weight)),
                    table.widthProperty(), narrow));
        }
        result.prefWidthProperty().bind(javafx.beans.binding.Bindings.createDoubleBinding(() -> {
            double others = 0;
            for (int i = 0; i < weights.length; i++) {
                others += table.getColumns().get(i).isVisible() ? table.getColumns().get(i).getPrefWidth() : 0;
            }
            return Math.max(resultMin, table.getWidth() - 20 - others);
        }, table.widthProperty(), narrow, provider.visibleProperty(), parts.visibleProperty()));
    }

    private void refreshProviders() {
        ProviderChoice selected = providerFilter.getValue();
        var names = new java.util.TreeSet<String>();
        context.history().entries().forEach(e -> names.add(e.providerAlias()));
        providerFilter.getItems().setAll(ProviderChoice.ANY);
        names.forEach(name -> providerFilter.getItems().add(new ProviderChoice(name)));
        providerFilter.setValue(providerFilter.getItems().contains(selected) ? selected : ProviderChoice.ANY);
    }

    /** An entry can leave "Last 24 hours" without any change to the list. Nothing is rebuilt while none has. */
    private void dropAged() {
        if (dates.get(dateFilter.getValue()) != null
                && context.history().entries().stream().filter(chosen()).count() != filtered.size()) {
            HistoryEntry selected = table.getSelectionModel().getSelectedItem();
            applyFilters();
            table.getSelectionModel().select(selected != null && filtered.contains(selected) ? selected : null);
        }
    }

    private void applyFilters() {
        filtered.setPredicate(chosen());
        count.setText(filtered.size() + " of " + context.history().entries().size() + " shown");
    }

    private Predicate<HistoryEntry> chosen() {
        ProviderChoice provider = providerFilter.getValue();
        String status = statusFilter.getValue();
        Duration window = dates.get(dateFilter.getValue());
        return e -> (provider == null || provider.alias() == null || e.providerAlias().equals(provider.alias()))
                && (status == null || ALL.equals(status) || e.status().label().equals(status))
                && (window == null || e.at().isAfter(context.clock().instant().minus(window)));
    }

    @FXML
    private void deleteSelected() {
        HistoryEntry selected = table.getSelectionModel().getSelectedItem();
        if (selected != null && context.dialogs().confirm(deleteButton, "Delete this entry?",
                "The entry for " + selected.maskedRecipient() + " is removed from history.", "Delete entry")) {
            context.history().delete(selected.id(), () -> context.toast("Entry deleted"));
        }
    }

    @FXML
    private void clearAll() {
        boolean leftover = context.history().hasLeftoverFile();
        if (context.dialogs().confirm(clearButton, "Clear all history?",
                "Every history entry is removed" + (context.history().isPersistent() ? " from this device" : "")
                        + "." + context.history().hiddenEntriesWarning() + " This cannot be undone."
                        + (leftover ? "\n\nAn older history.json stays in the data folder, because saving is off. "
                                + "Delete it by hand if you do not want to keep it." : ""), "Clear history")) {
            context.history().clear(() -> context.toast(leftover ? "This session's history cleared" : "History cleared"));
        }
    }
}
