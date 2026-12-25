package io.github.codeexplorer430.sinyal.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.codeexplorer430.sinyal.config.Theme;
import io.github.codeexplorer430.sinyal.provider.ProviderProfile;
import io.github.codeexplorer430.sinyal.provider.ProviderType;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.TabPane;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** UI-05, UI-13, UI-14, UI-19, REQ-15: provider states on Overview, the narrow menu and whole buttons. Display lane. */
@Tag("display")
class OverviewAndMenuTest {

    @TempDir Path data;
    private UiFixture ui;

    @BeforeEach
    void open() throws Exception {
        ui = new UiFixture(data);
    }

    @AfterEach
    void close() {
        ui.close();
    }

    private <T extends Labeled> T byText(Class<T> type, String text) throws Exception {
        return FxSupport.onFx(() -> {
            ui.scene.getRoot().applyCss();
            ui.scene.getRoot().layout();
            return ui.scene.getRoot().lookupAll("*").stream().filter(type::isInstance).map(type::cast)
                    .filter(n -> n.getText() != null && n.getText().startsWith(text)).findFirst()
                    .orElseThrow(() -> new AssertionError("not on screen: " + text));
        });
    }

    /** The longest name there may be, once with and once without a place to break the line. */
    @Test
    void theLongestNamesLeaveRoomForTheStates() throws Exception {
        FxSupport.runFx(() -> {
            ui.context.profiles().add(ProviderType.TWILIO, "W".repeat(40));
            var phone = ui.context.profiles().add(ProviderType.JASMIN, "Gateway in the kitchen, old spare phone1").value();
            ui.context.selectProfile(phone.id());
            ui.context.history().record(UiFixture.NOW, "W".repeat(40), ProviderType.TWILIO, "+63•••••••567", 1,
                    io.github.codeexplorer430.sinyal.domain.DeliveryStatus.UNKNOWN);
        });
        for (int[] size : new int[][] {{800, 600}, {1040, 720}, {1366, 768}}) {
            ui.show(size[0], size[1]);
            for (boolean large : new boolean[] {false, true}) {
                FxSupport.runFx(() -> ui.context.prefs().largeTextProperty().set(large));
                for (Destination page : Destination.values()) {
                    ui.go(page);
                    Thread.sleep(150); // a page that was just swapped in is still settling
                    String where = page + " " + size[0] + (large ? " large" : "");
                    assertEquals(List.of(), FxSupport.onFx(() -> ScaledLayoutTest.outsidePanel(ui.scene.getRoot(), where)));
                    assertEquals(List.of(), FxSupport.onFx(() -> ScaledLayoutTest.truncatedTexts(ui.scene.getRoot(), where)).stream()
                            .filter(t -> !t.contains("table-cell")).toList()); // the line under the table tells the whole name
                }
                ui.go(Destination.OVERVIEW);
                Label state = byText(Label.class, "Incomplete");
                assertTrue(FxSupport.onFx(state::getWidth) >= 120, size[0] + ": the state has " + state.getWidth());
            }
        }
    }

    @Test
    void overviewCountsMissingTrustAndApprovalAsTheLiveSwitchDoes() throws Exception {
        FxSupport.runFx(() -> {
            var gammu = ui.context.profiles().add(ProviderType.GAMMU, "Modem").value();
            ui.context.profiles().replace(new ProviderProfile(gammu.id(), gammu.alias(), gammu.type(),
                    Map.of("executable", "gammu-smsd-inject", "timeoutSeconds", "20")));
        });
        ui.show(1040, 720);
        ui.go(Destination.OVERVIEW);
        assertEquals("Incomplete: 1 to fix", FxSupport.onFx(byText(Label.class, "Incomplete")::getText), "the command is not approved");
    }

    @Test
    void manageProvidersOpensTheProvidersTab() throws Exception {
        ui.show(1040, 720);
        ui.settings("Privacy");
        ui.go(Destination.OVERVIEW);
        Button manage = byText(Button.class, "Manage providers");
        FxSupport.runFx(manage::fire);
        assertEquals(Destination.SETTINGS, FxSupport.onFx(() -> ui.context.destinationProperty().get()));
        assertEquals("SMS providers", FxSupport.onFx(((TabPane) ui.node("tabs"))::getSelectionModel).getSelectedItem().getText());
    }

    @Test
    void theNarrowMenuSaysTheStateInWordsOnEveryPageAndInEveryTheme() throws Exception {
        ProviderProfile twilio = FxSupport.onFx(() -> ui.twilio("Twilio"));
        ui.show(800, 600);
        for (boolean large : new boolean[] {false, true}) {
            FxSupport.runFx(() -> ui.context.prefs().largeTextProperty().set(large));
            FxSupport.runFx(() -> ui.context.selectProfile(ProviderProfile.SIMULATOR_ID));
            assertMenuSays("SIM");
            FxSupport.runFx(() -> ui.context.selectProfile(twilio.id()));
            assertMenuSays("OFF");
            FxSupport.runFx(() -> ui.arm(twilio));
            assertMenuSays("LIVE");
        }
        ui.show(1040, 720);
        assertTrue(FxSupport.onFx(() -> ui.node0("modeBox").lookupAll(".label").stream().anyMatch(n -> "LIVE".equals(((Label) n).getText()))));
        ui.click("collapseButton");
        assertMenuSays("LIVE");
    }

    /** The word alone does not say what it is about, and the narrow menu has only the word. */
    @Test
    void theModeIsReadAsAWholeSentenceWhateverTheMenuShows() throws Exception {
        ProviderProfile twilio = FxSupport.onFx(() -> ui.twilio("Twilio"));
        for (int width : new int[] {800, 1040}) {
            ui.show(width, 720);
            FxSupport.runFx(() -> {
                ui.context.selectProfile(ProviderProfile.SIMULATOR_ID);
                assertEquals("Simulation • nothing sent", ui.node0("modeBox").getAccessibleText());
                ui.context.selectProfile(twilio.id());
                assertEquals("Not armed • Twilio", ui.node0("modeBox").getAccessibleText());
                ui.arm(twilio);
                assertEquals("LIVE • Twilio", ui.node0("modeBox").getAccessibleText());
            });
        }
    }

    /** The wide table cuts a long name, so the line under it tells the whole one. */
    @Test
    void theLineUnderTheHistoryTableTellsTheWholeName() throws Exception {
        String name = "Gateway in the kitchen, old spare phone1";
        FxSupport.runFx(() -> ui.context.history().record(UiFixture.NOW, name, ProviderType.TWILIO, "+63•••••••567", 2,
                io.github.codeexplorer430.sinyal.domain.DeliveryStatus.UNKNOWN));
        for (int width : new int[] {800, 1040, 1366}) {
            ui.show(width, 720);
            ui.go(Destination.HISTORY);
            FxSupport.runFx(() -> {
                ((javafx.scene.control.TableView<?>) ui.node0("table")).getSelectionModel().select(0);
                Label line = (Label) ui.node0("actionHint");
                assertTrue(line.isVisible() && line.getText().contains(name), width + ": " + line.getText());
            });
        }
    }

    private void assertMenuSays(String word) throws Exception {
        for (Theme theme : Theme.values()) {
            ui.theme(theme);
            for (Destination page : Destination.values()) {
                ui.go(page);
                FxSupport.runFx(() -> {
                    Label label = (Label) ui.node0("modeBox").lookupAll(".label").iterator().next();
                    assertTrue(label.isVisible() && label.isManaged(), theme + " " + page);
                    assertEquals(word, label.getText(), theme + " " + page);
                    assertEquals(List.of(), ScaledLayoutTest.truncatedTexts(ui.scene.getRoot(), theme + " " + page));
                    double ratio = ContrastTest.ratio(KeyboardAccessTest.hex((Color) label.getTextFill()),
                            KeyboardAccessTest.hex(KeyboardAccessTest.behind(label)));
                    assertTrue(ratio >= 4.5, word + " in " + theme + ": " + ratio);
                    Node box = ui.node0("modeBox");
                    assertTrue(label.localToScene(label.getLayoutBounds()).getMaxX() <= box.localToScene(box.getLayoutBounds()).getMaxX());
                });
            }
        }
    }

    @Test
    void theFirstTemplateButtonIsWhole() throws Exception {
        for (int[] size : new int[][] {{800, 600}, {1040, 720}}) {
            ui.show(size[0], size[1]);
            for (Theme theme : Theme.values()) {
                ui.theme(theme);
                for (boolean large : new boolean[] {false, true}) {
                    FxSupport.runFx(() -> ui.context.prefs().largeTextProperty().set(large));
                    ui.go(Destination.TEMPLATES);
                    Button first = byText(Button.class, "Create a template");
                    String where = size[0] + " " + theme + (large ? " large" : "");
                    Node list = ui.node("list");
                    FxSupport.runFx(() -> {
                        assertTrue(first.getWidth() >= first.prefWidth(-1) - 0.5, where + ": " + first.getWidth() + " of " + first.prefWidth(-1));
                        assertTrue(first.localToScene(first.getLayoutBounds()).getMaxX() <= list.localToScene(list.getLayoutBounds()).getMaxX(), where);
                        assertTrue(first.localToScene(first.getLayoutBounds()).getMinX() >= list.localToScene(list.getLayoutBounds()).getMinX(), where);
                    });
                }
            }
        }
    }

    /** Only the provider in use counts, and every text says so. */
    @Test
    void editingAnotherProviderKeepsLiveOnAndTheTextsDoNotSayOtherwise() throws Exception {
        ProviderProfile inUse = FxSupport.onFx(() -> ui.twilio("Twilio"));
        ui.show(1040, 720);
        FxSupport.runFx(() -> {
            var other = ui.context.profiles().add(ProviderType.VONAGE, "Other").value();
            ui.context.selectProfile(inUse.id());
            ui.arm(inUse);
            ui.context.liveMode().disarm();
            LiveGate.arm(ui.context, new Label());
            ui.context.profiles().replace(new ProviderProfile(other.id(), "Renamed", other.type(), other.settings()));
            assertTrue(ui.context.liveMode().isArmedFor(inUse));
        });
        String question = ui.dialogs.asked.get(0);
        assertTrue(question.contains("edit the one in use"), question);
        ui.go(Destination.SETTINGS);
        String general = FxSupport.onFx(((Label) ui.node("generalLiveState"))::getText);
        assertTrue(general.contains("edit the one in use"), general);
        ui.settings("SMS providers");
        String banner = FxSupport.onFx(() -> ui.scene.getRoot().lookupAll(".banner").stream().map(Node::getAccessibleText)
                .filter(t -> t.contains("Saving does not turn")).findFirst().orElseThrow());
        assertTrue(banner.contains("editing the one in use"), banner);
        assertFalse(banner.contains("always"), banner);
    }
}
