package io.github.codeexplorer430.sinyal.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.codeexplorer430.sinyal.storage.JsonFileStore;
import io.github.codeexplorer430.sinyal.storage.NioFileOps;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** UI-21: the window's place and the menu in the settings file. */
class WindowSettingsTest {

    @TempDir Path dir;

    private SettingsRepository repo() {
        return new SettingsRepository(new JsonFileStore(dir.resolve("settings.json"), new NioFileOps(), Clock.systemUTC(), 1));
    }

    private Preferences load(String window) throws IOException {
        Files.writeString(dir.resolve("settings.json"), "{\"schema\":1,\"history\":{\"persist\":false,\"retentionDays\":30}" + window + "}");
        Preferences prefs = new Preferences();
        SettingsRepository repo = repo();
        repo.load(prefs, new ProfileBook());
        assertEquals("", repo.notice(), "the window is worth no notice");
        return prefs;
    }

    @Test
    void placeAndMenuComeBack() throws IOException {
        WindowState place = new WindowState(-12.5, 40, 1200, 800, true);
        Preferences prefs = new Preferences();
        prefs.windowProperty().set(place);
        prefs.menuCollapsedProperty().set(true);
        repo().save(prefs, new ProfileBook());
        Preferences again = new Preferences();
        repo().load(again, new ProfileBook());
        assertEquals(place, again.windowProperty().get());
        assertTrue(again.menuCollapsedProperty().get());
    }

    @Test
    void aFileWithoutThemOrWithImpossibleNumbersGivesNoPlace() throws IOException {
        for (String window : new String[] {"", ",\"window\":7", ",\"window\":{}",
            ",\"window\":{\"x\":1,\"y\":1,\"width\":900}", ",\"window\":{\"x\":\"1\",\"y\":1,\"width\":900,\"height\":700}",
            ",\"window\":{\"x\":1e999,\"y\":1,\"width\":900,\"height\":700}", ",\"window\":{\"x\":1,\"y\":40000,\"width\":900,\"height\":700}",
            ",\"window\":{\"x\":1,\"y\":1,\"width\":-900,\"height\":700}", ",\"window\":{\"x\":1,\"y\":1,\"width\":900,\"height\":0}"}) {
            Preferences prefs = load(window);
            assertNull(prefs.windowProperty().get(), window);
            assertFalse(prefs.menuCollapsedProperty().get(), window);
        }
        assertTrue(load(",\"window\":{\"x\":null,\"menuCollapsed\":true}").menuCollapsedProperty().get(), "each part by itself");
    }
}
