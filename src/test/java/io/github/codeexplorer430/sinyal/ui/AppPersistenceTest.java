package io.github.codeexplorer430.sinyal.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.codeexplorer430.sinyal.config.Theme;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Changes reach disk through the background writer, and closing the app writes the last one. Display lane. */
@Tag("display")
class AppPersistenceTest {

    @TempDir Path data;

    @Test
    void lastChangesSurviveCloseAndRestart() throws Exception {
        try (UiFixture first = new UiFixture(data)) {
            FxSupport.runFx(() -> {
                first.context.prefs().themeProperty().set(Theme.DARK);
                first.context.prefs().themeProperty().set(Theme.CLASSIC);
                first.context.templates().add("Pickup", "I'll pick you up at 6 PM.");
                first.context.templates().add("Late", "Running late.");
            });
        }
        try (UiFixture second = new UiFixture(data)) {
            assertEquals(Theme.CLASSIC, FxSupport.onFx(() -> second.context.prefs().themeProperty().get()));
            assertEquals(2, FxSupport.onFx(() -> second.context.templates().items().size()));
        }
        assertTrue(Files.readString(data.resolve("settings.json")).contains("CLASSIC"));
        assertFalse(Files.readString(data.resolve("settings.json")).contains("DARK"));
    }

    /** SIN-12: the window does not close over unsaved work without asking. */
    @Test
    void closingAsksWhenTheLastChangeCannotBeWritten() throws Exception {
        try (UiFixture ui = new UiFixture(data)) {
            Path blocker = data.resolve("settings.json").resolve("in-the-way");
            Files.createDirectories(blocker);
            FxSupport.runFx(() -> {
                ui.context.prefs().themeProperty().set(Theme.DARK);
                ui.dialogs.answer = false;
                assertFalse(ui.context.readyToClose(new javafx.scene.control.Label()), "Cancel keeps Sinyal open");
                assertTrue(ui.dialogs.asked.get(0).contains("settings.json"), ui.dialogs.asked.toString());
            });
            Files.delete(blocker);
            Files.delete(blocker.getParent());
            FxSupport.runFx(() -> assertTrue(ui.context.readyToClose(new javafx.scene.control.Label()), "retried and saved"));
            assertEquals(1, ui.dialogs.asked.size());
        }
        assertTrue(Files.readString(data.resolve("settings.json")).contains("DARK"));
    }

    /** UI-21: a write that nobody asked for must not remove what a notice is about, and a second window writes nothing. */
    @Test
    void theWindowPlaceIsWrittenOnlyWhereNothingCanBeLost() throws Exception {
        Path settings = data.resolve("settings.json");
        String odd = "{\"schema\":1,\"history\":{\"persist\":false,\"retentionDays\":\"many\"}}";
        Files.writeString(settings, odd);
        try (UiFixture ui = new UiFixture(data)) {
            FxSupport.runFx(() -> ui.context.prefs().menuCollapsedProperty().set(true));
            FxSupport.runFx(ui.context::saveWindow);
        }
        assertEquals(odd, Files.readString(settings), "the notice about the age limit comes again");
        try (UiFixture ui = new UiFixture(data); UiFixture second = new UiFixture(data)) {
            FxSupport.runFx(() -> {
                second.context.prefs().menuCollapsedProperty().set(true);
                second.context.saveWindow();
                assertTrue(second.context.readyToClose(new javafx.scene.control.Label()));
                assertEquals(java.util.List.of(), second.dialogs.asked, "the window is not worth a question");
                ui.context.notices().dismiss("Settings");
                ui.context.saveWindow();
            });
        }
        assertTrue(Files.readString(settings).replaceAll("\\s", "").contains("\"window\":{\"menuCollapsed\":false}"), Files.readString(settings));
    }

    /** SIN-11: retention applies while the window stays open, not only at the next start. */
    @Test
    void oldEntriesExpireWithoutAnyActivity() throws Exception {
        try (UiFixture ui = new UiFixture(data)) {
            FxSupport.runFx(() -> {
                ui.context.prefs().setRetentionDays(1);
                ui.context.history().entries().add(new io.github.codeexplorer430.sinyal.data.HistoryEntry("old",
                        UiFixture.NOW.minusSeconds(2 * 86400L), "P", io.github.codeexplorer430.sinyal.provider.ProviderType.SIMULATOR,
                        "+63•••••••567", 1, io.github.codeexplorer430.sinyal.domain.DeliveryStatus.SIMULATED, null));
                ui.context.tickEvery(java.time.Duration.ofMillis(20));
            });
            assertTrue(FxSupport.waitFor(() -> ui.context.history().entries().isEmpty()));
        }
    }

    /** CODE-03, CODE-04: one notice per file, no question for a start alone, and no change is passed off as saved. */
    @Test
    void filesOfANewerSinyalAreNamedOnceAndAskedAboutOnlyAfterAChange() throws Exception {
        String newer = "{\"schema\":2}";
        for (String name : new String[] {"settings.json", "templates.json"}) {
            Files.writeString(data.resolve(name), newer);
        }
        try (UiFixture ui = new UiFixture(data)) {
            FxSupport.runFx(() -> {
                assertTrue(ui.context.readyToClose(new javafx.scene.control.Label()));
                assertEquals(java.util.List.of(), ui.dialogs.asked);
                ui.context.prefs().themeProperty().set(Theme.DARK);
                ui.context.prefs().themeProperty().set(Theme.CLASSIC);
                ui.context.templates().add("Late", "Running late.");
                ui.dialogs.answer = false;
                assertFalse(ui.context.readyToClose(new javafx.scene.control.Label()));
            });
            assertTrue(ui.dialogs.asked.get(0).contains("settings.json, templates.json"), ui.dialogs.asked.toString());
            FxSupport.runFx(() -> assertEquals(2, ui.context.notices().shown().size(), ui.context.notices().shown().toString()));
        }
        assertEquals(newer, Files.readString(data.resolve("settings.json")));
        assertEquals(newer, Files.readString(data.resolve("templates.json")));
    }

    /** The limit in the file is unknown, so it must not be guessed short: that would delete. */
    @Test
    void savingTurnedOnWithUnusableSettingsDeletesNoHistory() throws Exception {
        Files.writeString(data.resolve("settings.json"), "{\"schema\":2}");
        var entries = java.util.stream.Stream.of(1, 100, 200).map(days -> "{\"id\":\"d" + days + "\",\"at\":\""
                + UiFixture.NOW.minusSeconds(days * 86400L) + "\",\"provider\":\"P\",\"type\":\"SIMULATOR\",\"to\":\"+63•••••••567\","
                + "\"segments\":1,\"status\":\"SIMULATED\"}").collect(java.util.stream.Collectors.joining(","));
        Files.writeString(data.resolve("history.json"), "{\"schema\":1,\"entries\":[" + entries + "]}");
        try (UiFixture ui = new UiFixture(data)) {
            FxSupport.runFx(() -> ui.context.prefs().persistHistoryProperty().set(true));
        }
        String saved = Files.readString(data.resolve("history.json"));
        for (String id : new String[] {"d1", "d100", "d200"}) {
            assertTrue(saved.contains("\"" + id + "\""), saved);
        }
    }

    /** CODE-11: starting saves no settings, so the file stays as it is until the first change; then it is copied. */
    @Test
    void settingsWithAnUnusableProviderAreCopiedAtTheFirstChangeNotAtTheStart() throws Exception {
        String text = "{\"schema\":1, \"theme\":\"DARK\", \"profiles\":[{\"type\":\"BOGUS\"}]}";
        Files.writeString(data.resolve("settings.json"), text);
        try (UiFixture ui = new UiFixture(data)) {
            FxSupport.runFx(() -> assertTrue(ui.context.readyToClose(new javafx.scene.control.Label())));
            assertEquals(java.util.List.of(), settingsCopies());
            assertEquals(text, Files.readString(data.resolve("settings.json")));
            FxSupport.runFx(() -> {
                assertEquals(1, ui.context.notices().shown().size(), ui.context.notices().shown().toString());
                ui.context.prefs().themeProperty().set(Theme.CLASSIC);
                assertTrue(ui.context.readyToClose(new javafx.scene.control.Label()));
            });
        }
        assertEquals(1, settingsCopies().size());
        assertEquals(text, Files.readString(settingsCopies().get(0)));
        assertTrue(Files.readString(data.resolve("settings.json")).contains("CLASSIC"));
    }

    private java.util.List<Path> settingsCopies() throws java.io.IOException {
        try (var files = Files.list(data)) {
            return files.filter(p -> p.getFileName().toString().startsWith("settings.json.corrupt-")).toList();
        }
    }

    @Test
    void aDamagedHistoryFileIsAnnouncedAtStartup() throws Exception {
        try (UiFixture first = new UiFixture(data)) {
            FxSupport.runFx(() -> first.context.prefs().persistHistoryProperty().set(true));
        }
        Files.writeString(data.resolve("history.json"), "garbage");
        try (UiFixture second = new UiFixture(data)) {
            assertTrue(FxSupport.onFx(() -> second.context.notices().shown().values().stream().anyMatch(n -> n.contains("history.json.corrupt-"))));
        }
    }

    @Test
    void historyOptOutDeletesTheFileAndItStaysDeletedAfterRestart() throws Exception {
        try (UiFixture first = new UiFixture(data)) {
            FxSupport.runFx(() -> {
                first.context.prefs().persistHistoryProperty().set(true);
                first.context.history().record(UiFixture.NOW, "Local simulator",
                        io.github.codeexplorer430.sinyal.provider.ProviderType.SIMULATOR, "+63•••••••567", 1,
                        io.github.codeexplorer430.sinyal.domain.DeliveryStatus.SIMULATED);
            });
        }
        assertTrue(Files.exists(data.resolve("history.json")));
        try (UiFixture second = new UiFixture(data)) {
            assertEquals(1, FxSupport.onFx(() -> second.context.history().entries().size()));
            FxSupport.runFx(() -> second.context.prefs().persistHistoryProperty().set(false));
        }
        assertFalse(Files.exists(data.resolve("history.json")), "opt-out removed the saved file");
        try (UiFixture third = new UiFixture(data)) {
            assertEquals(0, FxSupport.onFx(() -> third.context.history().entries().size()));
        }
    }
}
