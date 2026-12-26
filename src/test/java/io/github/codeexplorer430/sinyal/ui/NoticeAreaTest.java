package io.github.codeexplorer430.sinyal.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.codeexplorer430.sinyal.provider.ProviderType;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Region;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** UI-04: the notice area leaves the page usable and can be read and dismissed by keyboard. Display lane. */
@Tag("display")
class NoticeAreaTest {

    /** The subjects in the order they are shown. */
    private static final String[] SUBJECTS = {"settings", "templates", "history"};

    @TempDir Path data;
    private UiFixture ui;
    private Stage stage;

    @AfterEach
    void close() throws Exception {
        FxSupport.runFx(() -> {
            if (stage != null) {
                stage.hide();
            }
        });
        ui.close();
    }

    private void open(int notices) throws Exception {
        String[] files = {"{\"schema\":2}", "{\"schema\":2}", "{\"schema\":1}"}; // two newer ones, one left over while saving is off
        for (int i = 0; i < notices; i++) {
            Files.writeString(data.resolve(SUBJECTS[i] + ".json"), files[i]);
        }
        ui = new UiFixture(data);
        FxSupport.runFx(() -> {
            for (ProviderType type : new ProviderType[] {ProviderType.TWILIO, ProviderType.JASMIN, ProviderType.GAMMU}) {
                ui.context.profiles().add(type, "Gateway in the kitchen, old spare phone" + type.ordinal());
            }
        });
    }

    private void show(int width, int height, boolean large) throws Exception {
        ui.show(width, height);
        FxSupport.runFx(() -> {
            ui.context.prefs().largeTextProperty().set(large);
            if (stage != null) {
                stage.hide();
            }
            stage = new Stage();
            stage.setScene(ui.scene);
            stage.show();
        });
    }

    private void layout() throws Exception {
        for (int i = 0; i < 2; i++) { // a scroll bar that appears makes the texts under it wrap again
            FxSupport.runFx(() -> {
                ui.scene.getRoot().applyCss();
                ui.scene.getRoot().layout();
            });
        }
    }

    private static Bounds onScreen(Node n) {
        return n.localToScene(n.getLayoutBounds());
    }

    private ScrollPane area() {
        return (ScrollPane) ui.node0("noticeBox");
    }

    /** What stands in the providers tab can be scrolled to, whole, with any number of notices above it. */
    @Test
    void theProvidersTabStaysReachableUnderTheNotices() throws Exception {
        List<String> lost = new ArrayList<>();
        for (int notices = 1; notices <= 3; notices++) {
            open(notices);
            for (int[] size : new int[][] {{800, 600}, {1040, 720}}) {
                for (boolean large : new boolean[] {false, true}) {
                    show(size[0], size[1], large);
                    ui.settings("SMS providers");
                    layout();
                    String where = notices + " notices, " + size[0] + (large ? " large: " : ": ");
                    FxSupport.runFx(() -> {
                        assertEquals(size[1], onScreen(ui.node0("content")).getMaxY(), 1, where + "the page ends at the window");
                        ScrollPane tab = (ScrollPane) ui.node0("providersScroll");
                        assertTrue(onScreen(tab).getMaxY() <= size[1] + 1 && tab.getHeight() >= 60, where + onScreen(tab));
                        for (String id : new String[] {"addProfileButton", "duplicateProfileButton", "removeProfileButton"}) {
                            if (!reach(tab, ui.node0(id))) {
                                lost.add(where + id);
                            }
                        }
                        Bounds panel = onScreen(ui.node0("removeProfileButton").getParent().getParent());
                        if (onScreen(ui.node0("removeProfileButton")).getMaxX() > panel.getMaxX() - 10) {
                            lost.add(where + "Remove runs into the edge");
                        }
                        ScrollPane form = (ScrollPane) ui.node0("providerFormScroll");
                        if (form.getContent().getLayoutBounds().getWidth() > form.getViewportBounds().getWidth() + 0.5) {
                            lost.add(where + "the form is " + form.getContent().getLayoutBounds().getWidth() + " wide in "
                                    + form.getViewportBounds().getWidth());
                        }
                        ListView<?> list = (ListView<?>) ui.node0("profileList");
                        double row = list.lookupAll(".list-cell").stream().mapToDouble(c -> ((Region) c).getHeight()).max().orElseThrow();
                        if (list.getHeight() < 2 * row) {
                            lost.add(where + "the list has " + list.getHeight() + " for rows of " + row);
                        }
                    });
                }
            }
            FxSupport.runFx(stage::hide);
            ui.close();
        }
        assertEquals(List.of(), lost);
    }

    /** Scrolls the tab until the node is inside it, as far as that goes. */
    private static boolean reach(ScrollPane tab, Node n) {
        double hidden = tab.getContent().getLayoutBounds().getHeight() - tab.getViewportBounds().getHeight();
        double top = onScreen(n).getMinY() - onScreen(tab.getContent()).getMinY();
        tab.setVvalue(hidden <= 0 ? 0 : Math.min(1, top / hidden));
        tab.layout();
        Bounds view = onScreen(tab);
        return onScreen(n).getMinY() >= view.getMinY() - 1 && onScreen(n).getMaxY() <= view.getMaxY() + 1;
    }

    /** The link in Compose must end at the field, whether the page is new or known and laid out before or after. */
    @Test
    void theLinkToTheAllowedListEndsAtTheField() throws Exception {
        open(3);
        FxSupport.runFx(() -> ui.context.selectProfile(ui.twilio("Twilio").id()));
        for (int[] size : new int[][] {{800, 600}, {1040, 720}}) {
            for (boolean known : new boolean[] {false, true}) {
                for (boolean early : new boolean[] {false, true}) {
                    show(size[0], size[1], true);
                    if (known) {
                        ui.settings("SMS providers");
                        ui.go(Destination.COMPOSE);
                    }
                    FxSupport.runFx(() -> {
                        ui.context.openAllowedDestinations();
                        if (early) {
                            ui.scene.getRoot().applyCss();
                            ui.scene.getRoot().layout();
                        }
                    });
                    layout();
                    FxSupport.runFx(() -> {
                        Bounds field = onScreen(ui.node0("allowNumberField"));
                        for (String around : new String[] {"providersScroll", "providerFormScroll"}) {
                            Bounds view = onScreen(ui.node0(around));
                            assertTrue(field.getMinY() >= view.getMinY() - 1 && field.getMaxY() <= view.getMaxY() + 1,
                                    size[0] + (known ? " known" : " new") + (early ? " early" : " late") + ": " + field + " in " + around + " " + view);
                        }
                        assertEquals(ui.node0("allowNumberField"), ui.scene.getFocusOwner(), size[0] + (known ? " known" : " new"));
                    });
                }
            }
        }
    }

    /** Without a window nothing is drawn, so here the step after the click always comes before the page is on screen. */
    @Test
    void theLinkWaitsUntilThePageIsOnScreen() throws Exception {
        open(3);
        FxSupport.runFx(() -> ui.context.selectProfile(ui.twilio("Twilio").id())); // the simulator has no such list
        ui.show(800, 600);
        FxSupport.runFx(() -> ui.context.openAllowedDestinations());
        FxSupport.runFx(() -> { });
        layout();
        FxSupport.runFx(() -> { });
        FxSupport.runFx(() -> {
            assertEquals(ui.node0("allowNumberField"), ui.scene.getFocusOwner());
            Bounds field = onScreen(ui.node0("allowNumberField"));
            Bounds view = onScreen(ui.node0("providerFormScroll"));
            assertTrue(field.getMinY() >= view.getMinY() - 1 && field.getMaxY() <= view.getMaxY() + 1, field + " in " + view);
        });
    }

    @Test
    void oneNoticeIsWholeAndNeedsNoScrolling() throws Exception {
        open(1);
        for (int[] size : new int[][] {{800, 600}, {1040, 720}}) {
            for (boolean large : new boolean[] {false, true}) {
                show(size[0], size[1], large);
                layout();
                FxSupport.runFx(() -> {
                    String where = size[0] + (large ? " large" : "");
                    assertTrue(area().getViewportBounds().getHeight() >= area().getContent().getLayoutBounds().getHeight() - 0.5,
                            where + ": " + area().getViewportBounds() + " for " + area().getContent().getLayoutBounds());
                    assertFalse(area().lookupAll(".scroll-bar").stream().anyMatch(b -> b.isVisible() && ((ScrollBar) b).getWidth() > 0), where);
                    assertFalse(area().isFocusTraversable(), where + ": nothing to scroll, nothing to stop at");
                    assertEquals(0, area().lookupAll(".notice-count").size(), "one is not counted");
                });
            }
        }
    }

    private void press(KeyCode code) throws Exception {
        FxSupport.runFx(() -> {
            Node target = ui.scene.getFocusOwner();
            target.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false));
            target.fireEvent(new KeyEvent(KeyEvent.KEY_RELEASED, "", "", code, false, false, false, false));
        });
        layout();
    }

    private String focus() throws Exception {
        return FxSupport.onFx(() -> ui.scene.getFocusOwner() == null ? "nothing" : String.valueOf(ui.scene.getFocusOwner().getId()));
    }

    private void assertInSight(String id) throws Exception {
        FxSupport.runFx(() -> {
            Bounds button = onScreen(ui.node0(id));
            Bounds view = onScreen(area());
            assertTrue(button.getMinY() >= view.getMinY() && button.getMaxY() <= view.getMaxY(), id + " " + button + " in " + view);
        });
    }

    /** Several notices in a small window: how many there are is said, and all of it works by keyboard. */
    @Test
    void severalNoticesAreCountedAndReadAndDismissedByKeyboard() throws Exception {
        open(3);
        show(800, 600, true);
        ui.go(Destination.TEMPLATES);
        layout();
        FxSupport.runFx(() -> {
            assertEquals(List.of("1 of 3", "2 of 3", "3 of 3"), area().getContent().lookupAll(".notice-count").stream()
                    .map(n -> ((Label) n).getText()).toList());
            assertTrue(area().isFocusTraversable(), "the arrow keys scroll it");
            ui.node0("collapseButton").requestFocus();
            ui.node0("themeButton").requestFocus(); // the last one of the menu in a narrow window
        });
        press(KeyCode.TAB);
        assertEquals("noticeBox", focus());
        for (String subject : SUBJECTS) {
            press(KeyCode.TAB);
            assertEquals("dismiss-" + subject, focus());
            assertInSight("dismiss-" + subject);
            assertTrue(FxSupport.onFx(() -> ui.scene.getFocusOwner().getAccessibleHelp()).matches("(?s)[123] of 3\\. .+"));
        }
        for (String subject : SUBJECTS) { // also when something else than Tab moves the focus
            FxSupport.runFx(() -> area().setVvalue(subject.equals("history") ? 0 : 1));
            FxSupport.runFx(() -> ui.node0("themeButton").requestFocus());
            FxSupport.runFx(() -> ui.node0("dismiss-" + subject).requestFocus());
            layout();
            assertInSight("dismiss-" + subject);
        }
        FxSupport.runFx(() -> ui.node0("dismiss-templates").requestFocus());
        press(KeyCode.SPACE);
        assertEquals("dismiss-history", focus(), "the next one");
        assertInSight("dismiss-history");
        assertEquals(List.of("1 of 2", "2 of 2"), FxSupport.onFx(() -> area().getContent().lookupAll(".notice-count").stream()
                .map(n -> ((Label) n).getText()).toList()));
        press(KeyCode.SPACE);
        assertEquals("dismiss-settings", focus(), "the one that is left");
        press(KeyCode.SPACE);
        FxSupport.runFx(() -> {
            assertFalse(area().isVisible());
            assertEquals(((javafx.scene.layout.StackPane) ui.node0("content")).getChildren().get(0), ui.scene.getFocusOwner(), "back on the page");
        });
    }

    /** Only the keyboard's own dismissal moves the focus. */
    @Test
    void aNoticeThatGoesWhileTheUserWritesLeavesTheFocusAlone() throws Exception {
        open(2);
        show(1040, 720, false);
        ui.go(Destination.TEMPLATES);
        FxSupport.runFx(() -> {
            ui.node0("nameField").requestFocus();
            ui.context.notices().dismiss("Settings");
        });
        layout();
        assertEquals("nameField", focus());
    }
}
