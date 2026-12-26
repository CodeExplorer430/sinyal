package io.github.codeexplorer430.sinyal.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.codeexplorer430.sinyal.config.Theme;
import io.github.codeexplorer430.sinyal.provider.ProviderProfile;
import io.github.codeexplorer430.sinyal.provider.ProviderType;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ComboBoxBase;
import javafx.scene.control.Control;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** SIN-20, SIN-22: keyboard-only use, names for assistive technology, and the provider editor's and History's layout. */
@Tag("display")
class KeyboardAccessTest {

    @TempDir Path data;
    private UiFixture ui;
    private Stage stage;

    @BeforeEach
    void open() throws Exception {
        ui = new UiFixture(data);
        ui.seed();
        show(1040, 720);
    }

    private void show(int width, int height) throws Exception {
        ui.show(width, height);
        FxSupport.runFx(() -> {
            if (stage != null) {
                stage.hide();
            }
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
            if (stage != null) {
                stage.hide();
            }
        });
        ui.close();
    }

    private void press(KeyCode code) throws Exception {
        FxSupport.runFx(() -> {
            Node target = ui.scene.getFocusOwner();
            target.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false));
            target.fireEvent(new KeyEvent(KeyEvent.KEY_RELEASED, "", "", code, false, false, false, false));
        });
    }

    private String focusId() throws Exception {
        return FxSupport.onFx(() -> {
            Node f = ui.scene.getFocusOwner();
            while (f != null && (f.getId() == null || f.getId().isEmpty())) {
                f = f.getParent();
            }
            return f == null ? "(none)" : f.getId();
        });
    }

    private void openProviders(int profile) throws Exception {
        ui.go(Destination.SETTINGS);
        TabPane tabs = ui.node("tabs");
        FxSupport.runFx(() -> tabs.getSelectionModel().select(1));
        ListView<ProviderProfile> list = ui.node("profileList");
        FxSupport.runFx(() -> list.getSelectionModel().select(profile));
        ui.node("providerFormScroll");
    }

    @Test
    void arrowKeysMoveBetweenSettingsTabsAndAnUnsavedDraftSurvives() throws Exception {
        openProviders(1);
        TextField sid = ui.node("field-accountSid");
        FxSupport.runFx(() -> sid.setText("AC" + "b".repeat(32)));
        TabPane tabs = ui.node("tabs");
        FxSupport.runFx(tabs::requestFocus);
        press(KeyCode.RIGHT);
        assertEquals("Messaging", FxSupport.onFx(() -> tabs.getSelectionModel().getSelectedItem().getText()));
        press(KeyCode.LEFT);
        assertEquals("SMS providers", FxSupport.onFx(() -> tabs.getSelectionModel().getSelectedItem().getText()));
        ui.go(Destination.HISTORY);
        ui.go(Destination.SETTINGS);
        assertEquals("AC" + "b".repeat(32), FxSupport.onFx(((TextField) ui.node("field-accountSid"))::getText));
        assertTrue(FxSupport.onFx(() -> ((Label) ui.node0("summaryName")).getText().contains("unsaved")));
        assertTrue(ui.dialogs.asked.isEmpty(), "nothing was discarded, so nothing was asked");
    }

    @Test
    void theProviderFormCanBeFilledAndSavedWithTheKeyboardAlone() throws Exception {
        openProviders(1);
        TextField alias = ui.node("field-alias");
        FxSupport.runFx(() -> {
            alias.requestFocus();
            alias.replaceText(0, alias.getLength(), "Renamed");
        });
        List<String> order = new ArrayList<>();
        for (int i = 0; i < 25 && !"saveProfileButton".equals(focusId()); i++) {
            order.add(focusId());
            press(KeyCode.TAB);
        }
        assertEquals("saveProfileButton", focusId(), "Tab reaches Save: " + order);
        assertTrue(order.indexOf("field-accountSid") < order.indexOf("field-from"), "top to bottom: " + order);
        press(KeyCode.SPACE);
        assertEquals("Renamed", FxSupport.onFx(() -> ui.context.profiles().profiles().get(1).alias()));
    }

    /** Every kind of button draws a ring when it has the focus, in every theme. */
    @Test
    void everyFocusedButtonShowsARing() throws Exception {
        FxSupport.runFx(() -> {
            ProviderProfile twilio = ui.context.profiles().profiles().get(1);
            ui.context.selectProfile(twilio.id());
            ui.arm(twilio);
            ui.context.liveMode().allowDestination(twilio, "+639171234567");
            ui.context.recipientProperty().set("09171234567");
        });
        for (Theme theme : Theme.values()) {
            ui.theme(theme);
            ui.go(Destination.COMPOSE);
            for (String id : List.of("clearButton", "templateButton", "sendButton", "modeLink", "nav-compose")) {
                assertRing(id, theme);
            }
            openProviders(1);
            assertRing("removeProfileButton", theme);
        }
    }

    private void assertRing(String id, Theme theme) throws Exception {
        Region node = ui.node(id);
        FxSupport.runFx(node::requestFocus);
        ui.node(id);
        double best = FxSupport.onFx(() -> !node.isFocused() || node.getBorder() == null ? 0 : node.getBorder().getStrokes().stream()
                .filter(s -> s.getTopStroke() instanceof Color c && c.getOpacity() == 1 && s.getWidths().getTop() >= 2)
                .mapToDouble(s -> ContrastTest.ratio(hex((Color) s.getTopStroke()),
                        hex(behind(s.getInsets().getTop() < 0 ? node.getParent() : node)))).max().orElse(0));
        assertTrue(best >= 3, id + " in " + theme + ": ring contrast " + best);
    }

    /** The nearest solid colour behind a node, starting with its own. */
    static Color behind(Node start) {
        for (Node n = start; n != null; n = n.getParent()) {
            if (n instanceof Region r && r.getBackground() != null) {
                for (int i = r.getBackground().getFills().size() - 1; i >= 0; i--) {
                    if (r.getBackground().getFills().get(i).getFill() instanceof Color c && c.getOpacity() == 1) {
                        return c;
                    }
                }
            }
        }
        throw new AssertionError("no background");
    }

    static String hex(Color c) {
        return "#" + c.toString().substring(2, 8);
    }

    @Test
    void theAllowedListLinkOpensTheProviderInUse() throws Exception {
        openProviders(2); // editing another provider
        FxSupport.runFx(() -> {
            ProviderProfile twilio = ui.context.profiles().profiles().get(1);
            ui.context.selectProfile(twilio.id());
            ui.arm(twilio);
        });
        assertEquals("Allowed destinations for Twilio (trial)", FxSupport.onFx(((Label) ui.node("allowListTitle"))::getText));
        FxSupport.runFx(() -> ui.context.openAllowedDestinations());
        assertEquals("Twilio (trial)", FxSupport.onFx(((Label) ui.node("summaryName"))::getText));
    }

    @Test
    void largeTextKeepsTheMessageButtonsAndTheTabsInside() throws Exception {
        FxSupport.runFx(() -> ui.context.prefs().largeTextProperty().set(true));
        ui.go(Destination.COMPOSE);
        Region area = ui.node("bodyArea");
        Region example = ui.node("exampleButton");
        assertTrue(FxSupport.onFx(() -> example.localToScene(example.getWidth(), 0).getX() <= area.localToScene(area.getWidth(), 0).getX() + 1));
        ui.go(Destination.SETTINGS);
        TabPane tabs = ui.node("tabs");
        assertFalse(FxSupport.onFx(() -> tabs.lookup(".tab-down-button") != null && tabs.lookup(".tab-down-button").isVisible()
                && tabs.lookup(".control-buttons-tab").isVisible()), "every tab fits");
    }

    @Test
    void theHistoryFiltersWorkWithArrowKeys() throws Exception {
        ui.go(Destination.HISTORY);
        ComboBox<String> status = ui.node("statusFilter");
        FxSupport.runFx(status::requestFocus);
        press(KeyCode.DOWN);
        press(KeyCode.DOWN);
        String chosen = FxSupport.onFx(status::getValue);
        assertFalse("All".equals(chosen), "the value moved");
        TableView<?> table = ui.node("table");
        assertTrue(FxSupport.onFx(() -> table.getItems().size()) < FxSupport.onFx(() -> ui.context.history().entries().size()), chosen);
    }

    @Test
    void everythingThatTakesFocusHasAName() throws Exception {
        List<String> unnamed = new ArrayList<>();
        for (Destination d : Destination.values()) {
            ui.go(d);
            unnamed.addAll(unnamed(ui, d.title()));
        }
        for (int profile = 0; profile < 3; profile++) {
            openProviders(profile);
            unnamed.addAll(unnamed(ui, "Settings, profile " + profile));
        }
        TabPane tabs = ui.node("tabs");
        for (int i = 0; i < FxSupport.onFx(() -> tabs.getTabs().size()); i++) {
            int tab = i;
            FxSupport.runFx(() -> tabs.getSelectionModel().select(tab));
            unnamed.addAll(unnamed(ui, "Settings, tab " + i));
        }
        assertEquals(List.of(), unnamed);
    }

    /** REQ-11: the visible label beside a field is tied to it, on every page, tab and form. */
    @Test
    void everyFieldHasALabelThatIsTiedToIt() throws Exception {
        FxSupport.runFx(() -> {
            for (ProviderType type : ProviderType.values()) {
                if (!type.isSimulated()) {
                    ui.context.profiles().add(type, "P" + type.ordinal());
                }
            }
        });
        List<String> loose = new ArrayList<>();
        for (Destination d : Destination.values()) {
            ui.go(d);
            loose.addAll(loose(d.title()));
        }
        for (int profile = 0; profile < FxSupport.onFx(() -> ui.context.profiles().profiles().size()); profile++) {
            openProviders(profile);
            loose.addAll(loose("Settings, profile " + profile));
        }
        TabPane tabs = ui.node("tabs");
        for (int i = 0; i < FxSupport.onFx(() -> tabs.getTabs().size()); i++) {
            int tab = i;
            FxSupport.runFx(() -> tabs.getSelectionModel().select(tab));
            loose.addAll(loose("Settings, tab " + i));
        }
        assertEquals(List.of(), loose);
    }

    /** Fields without a label, and labels right before a field that do not point at it. */
    private List<String> loose(String where) throws Exception {
        return FxSupport.onFx(() -> {
            Parent root = ui.scene.getRoot();
            root.applyCss();
            root.layout();
            List<Node> labelled = root.lookupAll(".label").stream().filter(Label.class::isInstance)
                    .map(n -> ((Label) n).getLabelFor()).filter(java.util.Objects::nonNull).toList();
            List<String> out = new ArrayList<>();
            for (Node n : root.lookupAll("*")) {
                boolean field = (n instanceof TextInputControl || n instanceof ComboBoxBase<?>) && !(n.getParent() instanceof ComboBoxBase<?>);
                if (!field) {
                    continue;
                }
                if (!labelled.contains(n) && !"searchField".equals(n.getId())) { // Search has only its prompt and its name
                    out.add(where + ": no label for " + n.getClass().getSimpleName() + "#" + n.getId());
                }
                List<Node> siblings = n.getParent().getChildrenUnmodifiable();
                int before = siblings.indexOf(n) - 1;
                if (before >= 0 && siblings.get(before) instanceof Label l && l.isVisible() && l.getLabelFor() != n) {
                    out.add(where + ": \"" + l.getText() + "\" is not tied to #" + n.getId());
                }
            }
            return out;
        });
    }

    static List<String> unnamed(UiFixture ui, String where) throws Exception {
        return FxSupport.onFx(() -> {
            Parent root = ui.scene.getRoot();
            root.applyCss();
            root.layout();
            List<Node> labelled = new ArrayList<>();
            root.lookupAll(".label").forEach(n -> {
                if (n instanceof Label l && l.getLabelFor() != null) {
                    labelled.add(l.getLabelFor());
                }
            });
            List<String> out = new ArrayList<>();
            for (Node n : root.lookupAll("*")) {
                if (!(n instanceof Control c) || !c.isFocusTraversable() || c instanceof TabPane || c instanceof ScrollPane) {
                    continue; // tab panes announce their tabs; scroll panes hold named controls
                }
                boolean named = notEmpty(c.getAccessibleText()) || labelled.contains(c)
                        || c instanceof Labeled l && notEmpty(l.getText()); // a prompt is not a name: it goes away
                if (!named) {
                    out.add(where + ": " + c.getClass().getSimpleName() + "#" + c.getId());
                }
            }
            return out;
        });
    }

    private static boolean notEmpty(String s) {
        return s != null && !s.isBlank();
    }

    /** SIN-22: the profile, its server and the live state stay visible while the form scrolls on its own. */
    @Test
    void theProviderSummaryStaysInPlaceWhileTheFormScrolls() throws Exception {
        show(800, 600);
        openProviders(2);
        ScrollPane scroll = ui.node("providerFormScroll");
        double before = FxSupport.onFx(() -> ui.node0("profileSummary").localToScene(0, 0).getY());
        FxSupport.runFx(() -> scroll.setVvalue(1));
        ui.node("providerFormScroll");
        assertEquals(before, FxSupport.onFx(() -> ui.node0("profileSummary").localToScene(0, 0).getY()));
        assertTrue(FxSupport.onFx(() -> scroll.getHeight()) >= 200, "room left for the form at the smallest window");
        double bottom = FxSupport.onFx(() -> scroll.localToScene(0, scroll.getHeight()).getY());
        assertTrue(bottom <= 600, "nothing hangs below the window: " + bottom);
        Label facts = ui.node("summaryFacts");
        assertTrue(FxSupport.onFx(facts::getText).contains("https://192.168.1.20:8080, not trusted yet"), facts.getText());
        assertTrue(FxSupport.onFx(facts::getText).contains("live sending is off"), facts.getText());
        TextField user = ui.node("field-username");
        FxSupport.runFx(() -> user.setText("edited"));
        ui.click("trustOriginButton");
        assertTrue(FxSupport.onFx(facts::getText).contains("trusted for this session"), facts.getText());
        assertEquals("edited", FxSupport.onFx(((TextField) ui.node("field-username"))::getText), "trusting keeps unsaved edits");
    }

    @Test
    void theSummaryFollowsTheProfileAndTheLiveState() throws Exception {
        openProviders(0);
        Label name = ui.node("summaryName");
        Label facts = ui.node("summaryFacts");
        assertTrue(FxSupport.onFx(facts::getText).contains("never sends"));
        openProviders(1);
        assertEquals("Twilio (trial)", FxSupport.onFx(name::getText));
        FxSupport.runFx(() -> {
            ProviderProfile twilio = ui.context.profiles().profiles().get(1);
            ui.context.selectProfile(twilio.id());
            ui.arm(twilio);
        });
        assertTrue(FxSupport.onFx(facts::getText).contains("live sending is ON • in use"), facts.getText());
    }

    /** SIN-20: in a small window the masked number and the whole result fit without sideways scrolling. */
    @Test
    void aNarrowHistoryKeepsNumberAndResultInViewAndTellsTheRest() throws Exception {
        show(800, 600);
        ui.go(Destination.HISTORY);
        FxSupport.settle();
        TableView<?> table = ui.node("table");
        assertEquals(List.of("When", "To", "Result"), visible(table));
        double used = FxSupport.onFx(() -> table.getVisibleLeafColumns().stream().mapToDouble(c -> c.getWidth()).sum());
        assertTrue(used <= FxSupport.onFx(table::getWidth), used + " wide");
        FxSupport.runFx(() -> table.getSelectionModel().select(5));
        Label hint = ui.node("actionHint");
        assertTrue(FxSupport.onFx(hint::getText).contains("Provider: ") && hint.getText().contains("Parts: "), hint.getText());
        ui.node("actionHint");
        double bottom = FxSupport.onFx(() -> ui.node0("clearButton").localToScene(0, ((Region) ui.node0("clearButton")).getHeight()).getY());
        assertTrue(bottom <= 600, "that line is on screen: " + bottom);
        for (String id : List.of("count", "deleteButton", "clearButton")) {
            Region r = (Region) ui.node(id);
            assertTrue(FxSupport.onFx(() -> r.getWidth() >= r.prefWidth(-1) - 1), id + " is not cut");
        }
        show(1040, 720);
        ui.go(Destination.OVERVIEW);
        ui.go(Destination.HISTORY);
        FxSupport.settle();
        assertEquals(List.of("When", "Provider", "To", "Parts", "Result"), visible(ui.node("table")));
    }

    private static List<String> visible(TableView<?> table) throws Exception {
        return FxSupport.onFx(() -> table.getVisibleLeafColumns().stream().map(c -> c.getText()).toList());
    }

    @Test
    void theFormSaysHowFarAProviderWasTested() throws Exception {
        openProviders(1);
        assertTrue(FxSupport.onFx(() -> ((Label) ui.node0("evidenceLabel")).getText()).contains("local fixtures only"));
        FxSupport.runFx(() -> {
            var plain = ui.context.profiles().add(ProviderType.JASMIN, "Old LAN").value();
            ui.context.profiles().replace(new ProviderProfile(plain.id(), plain.alias(), plain.type(),
                    Map.of("baseUrl", "http://192.168.1.30:1401", "username", "me")));
        });
        openProviders(3);
        assertTrue(FxSupport.onFx(() -> ((Label) ui.node0("summaryFacts")).getText()).contains("not allowed"));
        assertFalse(ui.has("trustOriginButton"), "an address that is not allowed cannot be trusted");
    }
}
