package io.github.codeexplorer430.sinyal.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.codeexplorer430.sinyal.config.Theme;
import io.github.codeexplorer430.sinyal.domain.DeliveryStatus;
import io.github.codeexplorer430.sinyal.domain.SegmentEstimator;
import io.github.codeexplorer430.sinyal.provider.ProviderProfile;
import io.github.codeexplorer430.sinyal.provider.ProviderType;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import javafx.scene.Node;
import javafx.scene.chart.BarChart;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** R5 and R6: pages that stay loaded show what is true now, with a clock the test moves. Display lane. */
@Tag("display")
class CurrentStateFlowTest {

    @TempDir Path data;
    private UiFixture ui;

    @BeforeEach
    void open() throws Exception {
        ui = new UiFixture(data);
        ui.show(1040, 720);
    }

    @AfterEach
    void close() {
        if (ui != null) {
            ui.close();
        }
    }

    private String text(String id) throws Exception {
        Node node = ui.node(id);
        return FxSupport.onFx(() -> node instanceof Label label ? label.getText() : node.lookupAll(".label").stream()
                .map(n -> ((Label) n).getText()).collect(Collectors.joining("\n")));
    }

    private void record(Instant at, String alias) throws Exception {
        FxSupport.runFx(() -> ui.context.history().record(at, alias, ProviderType.SIMULATOR, "+63•••••••567", 1, DeliveryStatus.SIMULATED));
    }

    private ProviderProfile twilio() throws Exception {
        return FxSupport.onFx(() -> {
            var added = ui.context.profiles().add(ProviderType.TWILIO, "Twilio test").value();
            var p = new ProviderProfile(added.id(), added.alias(), added.type(), Map.of("accountSid", "AC" + "0".repeat(32),
                    "from", "+15005550006"));
            ui.context.profiles().replace(p);
            return p;
        });
    }

    @Test
    void advancedAndGeneralFollowTheProviderAndTheLiveState() throws Exception {
        ui.settings("Advanced");
        assertTrue(text("advancedFacts").contains("Profiles: 1") && text("advancedFacts").contains("not applicable"));
        ProviderProfile p = twilio();
        FxSupport.runFx(() -> {
            ui.context.selectProfile(p.id());
            ui.arm(p);
        });
        assertTrue(text("advancedFacts").contains("Profiles: 2") && text("advancedFacts").contains("ON for this session"), text("advancedFacts"));
        ui.theme(Theme.DARK);
        assertTrue(text("advancedFacts").contains("ON for this session"), "a theme cannot change where a message goes");
        ui.settings("General");
        assertTrue(text("generalLiveState").contains("ON"));
        assertFalse(text("generalLiveState").contains("provider or settings"), "not every setting turns it off: " + text("generalLiveState"));
        FxSupport.runFx(() -> ui.context.liveMode().disarm());
        assertTrue(text("generalLiveState").contains("off"));
        assertTrue(text("advancedFacts").contains("Live sending: off"));
    }

    @Test
    void overviewFollowsTheHistoryChoice() throws Exception {
        ui.go(Destination.OVERVIEW);
        assertTrue(text("signalsPanel").contains("this session only"));
        FxSupport.runFx(() -> ui.context.prefs().persistHistoryProperty().set(true));
        assertTrue(text("signalsPanel").contains("for 30 days"), text("signalsPanel"));
        FxSupport.runFx(() -> ui.context.prefs().setRetentionDays(90));
        assertTrue(text("signalsPanel").contains("for 90 days"), text("signalsPanel"));
        FxSupport.runFx(() -> ui.context.prefs().persistHistoryProperty().set(false));
        assertTrue(text("signalsPanel").contains("this session only"));
    }

    @Test
    void overviewCountsACredentialSavedOnAnotherPage() throws Exception {
        ProviderProfile p = twilio();
        ui.go(Destination.OVERVIEW);
        assertTrue(text("gatewayPanel").contains("Incomplete: 1 to fix"), text("gatewayPanel"));
        ui.go(Destination.SETTINGS);
        ui.secrets.put(p.id(), "authToken", "synthetic".toCharArray());
        ui.go(Destination.OVERVIEW);
        assertTrue(text("gatewayPanel").contains("Settings complete (not tested)"), text("gatewayPanel"));
    }

    @Test
    void aProviderNamedAllIsNotTheSameAsAllProviders() throws Exception {
        record(UiFixture.NOW, "All");
        record(UiFixture.NOW, "Local simulator");
        ui.go(Destination.HISTORY);
        ComboBox<?> filter = ui.node("providerFilter");
        TableView<?> table = ui.node("table");
        assertEquals(2, FxSupport.onFx(() -> table.getItems().size()));
        FxSupport.runFx(() -> filter.getSelectionModel().select(1));
        assertEquals(1, FxSupport.onFx(() -> table.getItems().size()), "only the provider that is called All");
        record(UiFixture.NOW, "Third");
        assertEquals(1, FxSupport.onFx(() -> table.getItems().size()), "a new entry does not move the filter");
        FxSupport.runFx(() -> filter.getSelectionModel().select(0));
        assertEquals(3, FxSupport.onFx(() -> table.getItems().size()));
    }

    @Test
    void theLastDayFilterMovesWithTheClock() throws Exception {
        record(UiFixture.NOW.minus(Duration.ofHours(23)).minusSeconds(3540), "almost a day");
        record(UiFixture.NOW.minusSeconds(60), "just now");
        ui.go(Destination.HISTORY);
        ComboBox<String> date = ui.node("dateFilter");
        TableView<?> table = ui.node("table");
        FxSupport.runFx(() -> {
            date.setValue("Last 24 hours");
            table.getSelectionModel().select(0);
        });
        assertEquals(2, FxSupport.onFx(() -> table.getItems().size()));
        Object selected = FxSupport.onFx(() -> table.getSelectionModel().getSelectedItem());
        ui.now = UiFixture.NOW.plusSeconds(120);
        ui.context.tickEvery(Duration.ofMillis(20));
        assertTrue(FxSupport.waitFor(() -> table.getItems().size() == 1), "it leaves the list without a click");
        assertTrue(text("count").startsWith("1 of 2"), text("count"));
        assertSame(selected, FxSupport.onFx(() -> table.getSelectionModel().getSelectedItem()), "the chosen row stays chosen");
    }

    @Test
    void theChartStartsANewDayAtMidnightAndOtherwiseStaysPut() throws Exception {
        ui.now = Instant.parse("2026-12-23T23:58:00Z");
        record(ui.now, "late");
        ui.go(Destination.OVERVIEW);
        BarChart<?, ?> before = chart();
        assertEquals("23", lastDay(before));
        ui.context.tickEvery(Duration.ofMillis(20));
        ui.now = Instant.parse("2026-12-23T23:59:00Z");
        int ticks = FxSupport.onFx(() -> ui.context.clockTicksProperty().get());
        assertTrue(FxSupport.waitFor(() -> ui.context.clockTicksProperty().get() > ticks + 2), "the page has looked at the clock again");
        assertSame(before, chart(), "nothing is rebuilt while the day is the same, so keyboard focus stays");
        ui.now = Instant.parse("2026-12-24T00:00:01Z");
        assertTrue(FxSupport.waitFor(() -> "24".equals(lastDay(chart0()))));
    }

    private BarChart<?, ?> chart() throws Exception {
        return FxSupport.onFx(this::chart0);
    }

    private BarChart<?, ?> chart0() {
        return (BarChart<?, ?>) ui.node0("chartPanel").lookup(".chart");
    }

    private static String lastDay(BarChart<?, ?> chart) {
        var points = chart.getData().get(0).getData();
        return String.valueOf(points.get(points.size() - 1).getXValue());
    }

    /** The examples on the page are computed, not remembered. */
    @Test
    void theMessagingTabExplainsUnitsWithExamplesThatHold() throws Exception {
        ui.settings("Messaging");
        String page = text("messagingRules");
        var carets = SegmentEstimator.estimate("^".repeat(81));
        var emoji = SegmentEstimator.estimate("😀".repeat(36));
        assertEquals(81, carets.codePoints());
        assertEquals(2, carets.segments());
        assertEquals(36, emoji.codePoints());
        assertEquals(2, emoji.segments());
        assertTrue(page.contains("81 of them") && page.contains("162 units") && page.contains("36 of them") && page.contains("72 units"), page);
        assertTrue(page.contains("0813"), "names the 08 numbers that are accepted: " + page);
        assertFalse(page.contains("Plain text uses GSM-7: 160 characters in one part"), "units, not characters");
    }

    /** REQ-07: no empty last part, and the fill that each part really has. */
    @Test
    void theRulerShowsWhatEachPartHolds() throws Exception {
        ui.go(Destination.COMPOSE);
        assertRuler("€".repeat(153), "Part 1 • 152/153", "Part 2 • 152/153", "Part 3 • 2/153");
        assertRuler("😀".repeat(67), "Part 1 • 66/67", "Part 2 • 66/67", "Part 3 • 2/67");
        assertRuler("a".repeat(160), "Part 1 • 160/160");
        assertRuler("a".repeat(161), "Part 1 • 153/153", "Part 2 • 8/153");
        assertRuler("漢".repeat(70), "Part 1 • 70/70");
        assertRuler("漢".repeat(71), "Part 1 • 67/67", "Part 2 • 4/67");
        assertRuler("");
    }

    private void assertRuler(String text, String... parts) throws Exception {
        FxSupport.runFx(() -> ui.context.bodyProperty().set(text));
        javafx.scene.Parent ruler = (javafx.scene.Parent) FxSupport.onFx(() -> ((javafx.scene.Parent) ui.node0("rulerHost")).getChildrenUnmodifiable().get(0));
        assertEquals(List.of(parts), FxSupport.onFx(() -> ruler.getChildrenUnmodifiable().stream().map(n -> ((Label) n).getText()).toList()));
    }

    /** CODE-12 */
    @Test
    void aboutShowsTheVersionOfTheBuild() throws Exception {
        ui.settings("About");
        String text = FxSupport.onFx(((Label) ui.node("aboutFacts"))::getText);
        String version = io.github.codeexplorer430.sinyal.config.BuildInfo.load().version();
        assertTrue(text.startsWith("Version " + version + (version.endsWith("-SNAPSHOT") ? " (development build)\n" : "\n")), text);
        try (var files = java.nio.file.Files.walk(java.nio.file.Path.of("src", "main", "java"))) {
            for (var file : files.filter(f -> f.toString().endsWith(".java")).toList()) {
                assertFalse(java.nio.file.Files.readString(file).contains("0.1.0"), file + " has a copy of the version");
            }
        }
    }
}
