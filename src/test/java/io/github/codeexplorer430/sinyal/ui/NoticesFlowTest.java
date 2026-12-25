package io.github.codeexplorer430.sinyal.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.codeexplorer430.sinyal.config.Theme;
import io.github.codeexplorer430.sinyal.provider.ProviderType;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.Region;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** UI-04, UI-06, UI-18: what Sinyal could not save is said above every page, and closing asks about it once. Display lane. */
@Tag("display")
class NoticesFlowTest {

    @TempDir Path data;
    private UiFixture ui;

    private void open() throws Exception {
        ui = new UiFixture(data);
        ui.show(1040, 720);
    }

    @AfterEach
    void close() {
        if (ui != null) {
            ui.close();
        }
    }

    /** The texts of the notices on screen, from top to bottom. */
    private static List<String> notices(UiFixture ui) throws Exception {
        return FxSupport.onFx(() -> {
            ui.scene.getRoot().applyCss();
            ui.scene.getRoot().layout();
            Node box = ui.node0("noticeBox");
            return box == null ? List.of() : box.lookupAll(".banner").stream().map(Node::getAccessibleText).toList();
        });
    }

    /** On the FX thread. */
    private boolean shows(String id) {
        ui.scene.getRoot().applyCss(); // a scroll pane shows what it holds only then
        return ui.node0(id) != null;
    }

    private boolean readyToClose() throws Exception {
        return FxSupport.onFx(() -> ui.context.readyToClose(new Label()));
    }

    private void theme(Theme theme) throws Exception {
        FxSupport.runFx(() -> ui.context.prefs().themeProperty().set(theme));
    }

    /** From now on the file cannot be written. */
    private void block(String name) throws Exception {
        readyToClose(); // everything queued is written
        Files.deleteIfExists(data.resolve(name));
        Files.createDirectories(data.resolve(name).resolve("in-the-way"));
    }

    private void unblock(String name) throws Exception {
        Files.delete(data.resolve(name).resolve("in-the-way"));
        Files.delete(data.resolve(name));
    }

    @Test
    void everyPageShowsTheNoticesOfTheStartOnceAndEachCanBeDismissed() throws Exception {
        Files.writeString(data.resolve("settings.json"), "{\"schema\":2}");
        Files.writeString(data.resolve("templates.json"), "not json");
        open();
        for (Destination page : Destination.values()) {
            ui.go(page);
            List<String> shown = notices(ui);
            assertEquals(2, shown.size(), page + ": " + shown);
            assertTrue(shown.get(0).startsWith("Settings. settings.json was written by a newer Sinyal"), shown.get(0));
            assertTrue(shown.get(1).startsWith("Templates. Ignored a damaged templates.json"), shown.get(1));
            assertEquals(1, FxSupport.onFx(() -> ui.scene.getRoot().lookupAll(".banner.warn").stream()
                    .filter(b -> b.getAccessibleText().contains("templates.json")).count()), page + " says it once");
        }
        Button dismiss = ui.node("dismiss-settings");
        assertEquals("Dismiss: Settings", dismiss.getAccessibleText());
        assertTrue(dismiss.getAccessibleHelp().contains("settings.json"), "the notice is read with the button");
        assertTrue(FxSupport.onFx(dismiss::isFocusTraversable));
        ui.click("dismiss-settings");
        ui.click("dismiss-templates");
        assertEquals(List.of(), notices(ui));
        FxSupport.runFx(() -> assertEquals(720, ((Region) ui.node0("content")).getHeight(), "no empty space is left"));
    }

    @Test
    void aFailedSettingsSaveIsSaidOnceAndGoesAwayWhenALaterOneWorks() throws Exception {
        open();
        theme(Theme.DARK);
        block("settings.json");
        for (Theme t : new Theme[] {Theme.CLASSIC, Theme.LIGHT, Theme.DARK}) {
            theme(t);
            assertTrue(FxSupport.waitFor(() -> shows("dismiss-settings")));
            readyToClose();
            FxSupport.runFx(() -> { });
        }
        assertEquals(1, notices(ui).size(), notices(ui).toString());
        assertTrue(notices(ui).get(0).contains("Settings could not be saved"), notices(ui).toString());
        unblock("settings.json");
        theme(Theme.LIGHT);
        assertTrue(FxSupport.waitFor(() -> !shows("dismiss-settings")), "it was saved now");
    }

    /** The notice about a damaged file may only go once the new file is really there. */
    @Test
    void aNoticeStaysWhileTheNextSaveFails() throws Exception {
        Files.writeString(data.resolve("templates.json"), "not json");
        open();
        Files.createDirectories(data.resolve("templates.json").resolve("in-the-way"));
        FxSupport.runFx(() -> {
            ui.context.templates().add("Late", "Running late.");
            assertTrue(shows("dismiss-templates"), "nothing has been saved yet");
        });
        assertTrue(FxSupport.waitFor(() -> ui.context.templates().noticeProperty().get().contains("could not be saved")));
        assertEquals(1, notices(ui).size(), notices(ui).toString());
        unblock("templates.json");
        FxSupport.runFx(() -> ui.context.templates().add("Home", "I am home."));
        assertTrue(FxSupport.waitFor(() -> !shows("dismiss-templates")));
    }

    /** Many long notices in the smallest window, with large text: the page keeps the larger part of it. */
    @Test
    void manyNoticesLeaveRoomForThePage() throws Exception {
        for (String name : new String[] {"settings.json", "templates.json"}) {
            Files.writeString(data.resolve(name), "{\"schema\":2}");
        }
        Files.writeString(data.resolve("history.json"), "{\"schema\":1}"); // "still in the data folder"
        open();
        ui.show(800, 600);
        FxSupport.runFx(() -> ui.context.prefs().largeTextProperty().set(true));
        assertEquals(3, notices(ui).size());
        double page = FxSupport.onFx(() -> ((Region) ui.node0("content")).getHeight());
        assertTrue(page >= 330, "the page has " + page + " of 600");
        Files.createDirectories(Path.of("target", "screenshots"));
        for (Theme t : Theme.values()) {
            ui.theme(t);
            ScreenshotMatrixTest.shoot(ui, Path.of("target", "screenshots", "state-notices-800x600-large-" + t.name().toLowerCase() + ".png"));
        }
        FxSupport.runFx(() -> ui.context.prefs().largeTextProperty().set(false));
        ui.show(1040, 720);
        for (Theme t : Theme.values()) {
            ui.theme(t);
            ScreenshotMatrixTest.shoot(ui, Path.of("target", "screenshots", "state-notices-1040x720-" + t.name().toLowerCase() + ".png"));
        }
    }

    @Test
    void aSecondWindowSaysThatItSavesNothingAndAsksBeforeLosingChanges() throws Exception {
        open();
        try (UiFixture second = new UiFixture(data)) {
            FxSupport.runFx(() -> {
                assertTrue(second.context.readyToClose(new Label()));
                assertEquals(List.of(), second.dialogs.asked, "nothing was changed");
                second.context.templates().add("Late", "Running late.");
                second.dialogs.answer = false;
                assertFalse(second.context.readyToClose(new Label()));
                assertEquals(1, second.dialogs.asked.size());
                assertTrue(second.dialogs.asked.get(0).contains("templates"), second.dialogs.asked.toString());
                assertFalse(second.dialogs.asked.get(0).contains("settings"), "they were not changed");
            });
            second.show(1040, 720); // sets the motion preference
            second.go(Destination.TEMPLATES);
            assertTrue(notices(second).get(0).contains("Another Sinyal window"), notices(second).toString());
            FxSupport.runFx(() -> {
                second.dialogs.answer = true;
                assertTrue(second.context.readyToClose(new Label()));
                assertTrue(second.dialogs.asked.get(1).contains("settings and templates"), second.dialogs.asked.toString());
            });
        }
    }

    private void editTemplateAndProvider() throws Exception {
        FxSupport.runFx(() -> {
            ui.context.templates().add("Late", "Running late.");
            ui.context.profiles().add(ProviderType.TWILIO, "My Twilio");
        });
        ui.go(Destination.TEMPLATES);
        FxSupport.runFx(() -> ((ListView<?>) ui.node0("list")).getSelectionModel().select(0));
        TextArea body = ui.node("bodyArea");
        FxSupport.runFx(() -> body.setText("Running very late."));
        ui.settings("SMS providers");
        ListView<?> list = ui.node("profileList");
        FxSupport.runFx(() -> list.getSelectionModel().select(1));
        TextField sid = ui.node("field-accountSid");
        FxSupport.runFx(() -> sid.setText("AC1"));
    }

    @Test
    void closingWithUnsavedEditsAsksOnceAndNamesThem() throws Exception {
        open();
        editTemplateAndProvider();
        ui.dialogs.answer = false;
        assertFalse(readyToClose());
        assertEquals(1, ui.dialogs.asked.size(), ui.dialogs.asked.toString());
        assertTrue(ui.dialogs.asked.get(0).contains("the template \"Late\"")
                && ui.dialogs.asked.get(0).contains("the provider \"My Twilio\""), ui.dialogs.asked.get(0));
        assertEquals("AC1", FxSupport.onFx(((TextField) ui.node("field-accountSid"))::getText), "Cancel keeps the edits");
        block("settings.json"); // asks as well
        ui.dialogs.asked.clear();
        theme(Theme.DARK);
        ui.dialogs.answer = true;
        assertTrue(readyToClose());
        assertEquals(1, ui.dialogs.asked.size(), "edits and unwritten files in one question: " + ui.dialogs.asked);
        assertTrue(ui.dialogs.asked.get(0).contains("settings.json") && ui.dialogs.asked.get(0).contains("the template \"Late\""),
                ui.dialogs.asked.get(0));
    }

    @Test
    void closingAsksNothingWhenTheEditsWereSavedOrTakenBack() throws Exception {
        open();
        editTemplateAndProvider();
        ui.click("discardProfileButton");
        ui.go(Destination.TEMPLATES);
        TextArea body = ui.node("bodyArea");
        FxSupport.runFx(() -> body.setText("Running late."));
        ui.dialogs.asked.clear();
        assertTrue(readyToClose());
        assertEquals(List.of(), ui.dialogs.asked, "the text is the saved one again");
        FxSupport.runFx(() -> body.setText("Later."));
        ui.click("saveButton");
        assertTrue(readyToClose());
        ui.click("newButton");
        TextField name = ui.node("nameField");
        FxSupport.runFx(() -> name.setText("Half"));
        assertEquals(List.of(), ui.dialogs.asked);
        assertTrue(readyToClose());
        assertTrue(ui.dialogs.asked.get(0).contains("a new template"), ui.dialogs.asked.toString());
    }
}
