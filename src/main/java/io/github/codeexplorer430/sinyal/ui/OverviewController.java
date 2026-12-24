package io.github.codeexplorer430.sinyal.ui;

import io.github.codeexplorer430.sinyal.data.HistoryEntry;
import io.github.codeexplorer430.sinyal.data.HistoryStats;
import io.github.codeexplorer430.sinyal.domain.DeliveryStatus;
import io.github.codeexplorer430.sinyal.provider.ProviderField;
import io.github.codeexplorer430.sinyal.provider.ProviderProfile;
import io.github.codeexplorer430.sinyal.provider.ProviderSchema;
import io.github.codeexplorer430.sinyal.ui.components.Banner;
import io.github.codeexplorer430.sinyal.ui.components.EmptyState;
import io.github.codeexplorer430.sinyal.ui.components.Icons;
import io.github.codeexplorer430.sinyal.ui.components.StageBar;
import io.github.codeexplorer430.sinyal.ui.components.StatusChip;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javafx.collections.ListChangeListener;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/** Overview: counts and recent activity computed only from local history. Never claims delivery. */
public final class OverviewController {

    private static final int DAYS = 14;
    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("MMM d, HH:mm");

    private final AppContext context;
    private LocalDate shownDay;

    @FXML private VBox noticeBox;
    @FXML private VBox signalsPanel;
    @FXML private FlowPane row;
    @FXML private VBox chartPanel;
    @FXML private VBox gatewayPanel;
    @FXML private VBox recentPanel;

    public OverviewController(AppContext context) {
        this.context = context;
    }

    @FXML
    private void initialize() {
        // Two columns when there is room, one column below ~700 px so nothing is clipped at 800x600.
        row.widthProperty().addListener((o, a, w) -> {
            double each = w.doubleValue() >= 700 ? Math.floor((w.doubleValue() - row.getHgap()) / 2) - 1 : w.doubleValue();
            chartPanel.setPrefWidth(each);
            gatewayPanel.setPrefWidth(each);
        });
        context.history().entries().addListener((ListChangeListener<HistoryEntry>) c -> refresh());
        context.profiles().profiles().addListener((ListChangeListener<ProviderProfile>) c -> refresh());
        context.profiles().selectedProperty().addListener((o, a, b) -> refresh());
        context.liveMode().armedProfileIdProperty().addListener((o, a, b) -> refresh());
        context.notices().addListener((ListChangeListener<String>) c -> refresh());
        context.prefs().persistHistoryProperty().addListener((o, a, b) -> refresh());
        context.prefs().retentionDaysProperty().addListener((o, a, b) -> refresh());
        context.destinationProperty().addListener((o, a, now) -> {
            if (now == Destination.OVERVIEW) {
                refresh(); // credentials have no listener: they may have been set on another page
            }
        });
        context.clockTicksProperty().addListener((o, a, b) -> {
            if (!LocalDate.now(context.clock()).equals(shownDay)) { // only then: a rebuild takes the keyboard focus away
                refresh();
            }
        });
        refresh();
    }

    private void refresh() {
        shownDay = LocalDate.now(context.clock());
        HistoryStats stats = new HistoryStats(context.history().entries(), context.clock(), DAYS);
        notices();
        signals(stats);
        chart(stats);
        gateways();
        recent();
    }

    private void notices() {
        noticeBox.getChildren().clear();
        for (String note : context.notices()) {
            noticeBox.getChildren().add(new Banner(Banner.Tone.WARN, "Storage", note));
        }
        noticeBox.setManaged(!context.notices().isEmpty());
    }

    private void signals(HistoryStats stats) {
        signalsPanel.getChildren().clear();
        Label title = new Label("Signals");
        title.getStyleClass().add("section-title");
        String keep = context.history().isPersistent()
                ? "History is kept on this device for " + context.history().retentionDays() + " days."
                : "History lasts for this session only.";
        Label scope = new Label(keep + " Delivery is never counted because Sinyal cannot confirm it.");
        scope.getStyleClass().add("hint");
        scope.setWrapText(true);
        signalsPanel.getChildren().addAll(title, scope);
        if (stats.isEmpty()) {
            Button compose = new Button("Compose a message");
            compose.setOnAction(e -> context.destinationProperty().set(Destination.COMPOSE));
            signalsPanel.getChildren().add(new EmptyState(Icons.COMPOSE, "No sends yet",
                    "Simulate your first message to see the counts here.", compose));
            return;
        }
        signalsPanel.getChildren().addAll(
                track("Simulated", "Nothing left this device", stats.simulatedTotal(),
                        List.of("stage-sim", "stage-sim-bad", "stage-sim-unsure", "stage-sim-unavailable"),
                        List.of(stats.simulated(DeliveryStatus.SIMULATED), stats.simulated(DeliveryStatus.REJECTED),
                                stats.simulated(DeliveryStatus.UNKNOWN), stats.simulated(DeliveryStatus.UNAVAILABLE)),
                        List.of("Simulated success", "Simulated rejection", "Simulated unknown", "Simulated outage")),
                track("Live attempts", stats.liveTotal() == 0 ? "None yet"
                                : "Accepted or queued: about " + stats.liveSegments() + (stats.liveSegments() == 1 ? " part" : " parts"),
                        stats.liveTotal(), List.of("stage-ok", "stage-bad", "stage-unsure", "stage-unavailable"),
                        List.of(stats.live(DeliveryStatus.ACCEPTED) + stats.live(DeliveryStatus.QUEUED),
                                stats.live(DeliveryStatus.REJECTED), stats.live(DeliveryStatus.UNKNOWN),
                                stats.live(DeliveryStatus.UNAVAILABLE)),
                        List.of("Accepted or queued", "Rejected", "Unknown outcome", "Not sent (unavailable)")));
    }

    private VBox track(String name, String sub, int total, List<String> styles, List<Integer> values, List<String> labels) {
        StageBar bar = new StageBar();
        bar.set(styles, values);
        HBox head = new HBox(8, new Label(name + " • " + total), spacer(), subLabel(sub));
        ((Label) head.getChildren().get(0)).getStyleClass().add("field-label");
        FlowLegend legend = new FlowLegend();
        for (int i = 0; i < labels.size(); i++) {
            legend.add(styles.get(i), labels.get(i) + " " + values.get(i));
        }
        VBox box = new VBox(6, head, bar, legend);
        box.setAccessibleText(name + ": " + total + " total. " + legend.summary());
        return box;
    }

    private static Label subLabel(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("hint");
        return l;
    }

    private static Region spacer() {
        Region r = new Region();
        HBox.setHgrow(r, Priority.ALWAYS);
        return r;
    }

    private void chart(HistoryStats stats) {
        chartPanel.getChildren().clear();
        Label title = new Label("Attempts per day (simulated and live), last " + DAYS + " days");
        title.getStyleClass().add("section-title");
        title.setWrapText(true);
        title.setMinHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
        chartPanel.getChildren().add(title);
        if (stats.isEmpty()) {
            Label none = new Label("A chart appears after your first send.");
            none.getStyleClass().add("hint");
            chartPanel.getChildren().add(none);
            return;
        }
        CategoryAxis x = new CategoryAxis();
        NumberAxis y = new NumberAxis();
        y.setMinorTickVisible(false);
        y.setForceZeroInRange(true);
        y.setTickUnit(1);
        x.setTickLabelRotation(0);
        BarChart<String, Number> chart = new BarChart<>(x, y);
        chart.setVerticalGridLinesVisible(false);
        chart.setLegendVisible(false);
        chart.setAnimated(false);
        chart.setCategoryGap(6);
        chart.setBarGap(0);
        chart.setPrefHeight(190);
        chart.setMinHeight(170);
        XYChart.Series<String, Number> series = new XYChart.Series<>();
        DateTimeFormatter day = DateTimeFormatter.ofPattern("d MMM");
        StringBuilder spoken = new StringBuilder();
        for (Map.Entry<LocalDate, Integer> e : stats.perDay().entrySet()) {
            series.getData().add(new XYChart.Data<>(String.valueOf(e.getKey().getDayOfMonth()), e.getValue()));
            if (e.getValue() > 0) {
                spoken.append(e.getKey().format(day)).append(": ").append(e.getValue()).append(". ");
            }
        }
        chart.getData().add(series);
        chart.setAccessibleText("Bar chart of attempts per day. " + spoken);
        chartPanel.getChildren().add(chart);
    }

    private void gateways() {
        gatewayPanel.getChildren().clear();
        Label title = new Label("Gateways");
        title.getStyleClass().add("section-title");
        Label note = new Label("Local checks only. Sinyal does not test connections or credentials here.");
        note.getStyleClass().add("hint");
        note.setWrapText(true);
        gatewayPanel.getChildren().addAll(title, note);
        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(8);
        int row = 0;
        for (ProviderProfile p : context.profiles().profiles()) {
            Label name = new Label(p.alias() + (p.equals(context.profiles().selected()) ? "  (selected)" : ""));
            name.getStyleClass().add("field-label");
            name.setMinWidth(Region.USE_PREF_SIZE);
            Label state = new Label(localState(p));
            state.setWrapText(true);
            state.getStyleClass().add("muted");
            grid.add(name, 0, row);
            grid.add(state, 1, row++);
        }
        gatewayPanel.getChildren().add(grid);
        Button settings = new Button("Manage providers");
        settings.getStyleClass().add("quiet");
        settings.setOnAction(e -> context.destinationProperty().set(Destination.SETTINGS));
        gatewayPanel.getChildren().add(settings);
    }

    private String localState(ProviderProfile p) {
        if (p.type().isSimulated()) {
            return "Always available • never connects";
        }
        List<String> problems = new ArrayList<>(ProviderSchema.validate(p.type(), p.settings()));
        for (ProviderField f : ProviderSchema.fields(p.type())) {
            if (f.secret() && !context.secrets().isPresent(p, f)) {
                problems.add(f.label() + " not set");
            }
        }
        String live = context.liveMode().isArmedFor(p) ? " • LIVE" : "";
        return problems.isEmpty() ? "Settings complete (not tested)" + live : "Incomplete: " + problems.size() + " to fix";
    }

    private void recent() {
        recentPanel.getChildren().clear();
        Label title = new Label("Recent activity");
        title.getStyleClass().add("section-title");
        recentPanel.getChildren().add(title);
        var entries = context.history().entries();
        if (entries.isEmpty()) {
            Label none = new Label("Nothing yet.");
            none.getStyleClass().add("hint");
            recentPanel.getChildren().add(none);
            return;
        }
        ZoneId zone = context.clock().getZone();
        VBox rows = new VBox(8);
        for (HistoryEntry e : entries.subList(0, Math.min(6, entries.size()))) {
            Label when = new Label(WHEN.format(e.at().atZone(zone)));
            when.getStyleClass().add("muted");
            when.setMinWidth(110);
            Label who = new Label(e.providerAlias() + " • " + e.maskedRecipient());
            HBox row = new HBox(12, when, who, spacer(), new StatusChip(e.status(), e.simulated()));
            row.setAlignment(Pos.CENTER_LEFT);
            row.setPadding(new Insets(2, 0, 2, 0));
            rows.getChildren().add(row);
        }
        Button all = new Button("Open history");
        all.getStyleClass().add("quiet");
        all.setOnAction(e -> context.destinationProperty().set(Destination.HISTORY));
        recentPanel.getChildren().addAll(rows, all);
    }

    /** Legend rows that wrap; each item is a colour swatch (matching the bar) plus the count in words. */
    private static final class FlowLegend extends javafx.scene.layout.FlowPane {
        private final StringBuilder summary = new StringBuilder();

        FlowLegend() {
            super(16, 4);
        }

        void add(String style, String text) {
            Region swatch = new Region();
            swatch.getStyleClass().addAll("legend-swatch", style);
            Label label = new Label(text);
            label.getStyleClass().add("hint");
            HBox item = new HBox(6, swatch, label);
            item.setAlignment(Pos.CENTER_LEFT);
            getChildren().add(item);
            summary.append(text).append(". ");
        }

        String summary() {
            return summary.toString();
        }
    }
}
