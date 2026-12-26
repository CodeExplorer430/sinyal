package io.github.codeexplorer430.sinyal.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.codeexplorer430.sinyal.net.TestPermissions;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import javafx.scene.input.Clipboard;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** UI-17: Settings, Privacy opens the data folder, copies its path and deletes what Sinyal left there. Display lane. */
@Tag("display")
class DataFolderFlowTest {

    @TempDir Path data;
    private UiFixture ui;

    private void open(Path folder) throws Exception {
        ui = new UiFixture(folder).show(1040, 720);
        ui.settings("Privacy");
    }

    @AfterEach
    void close() {
        if (ui != null) {
            ui.close();
        }
    }

    private boolean said(String message) throws Exception {
        return FxSupport.onFx(() -> ui.scene.getRoot().lookupAll(".toast").stream().anyMatch(n -> n.getAccessibleText().startsWith(message)));
    }

    private boolean notes(String part) throws Exception {
        return FxSupport.onFx(() -> ui.context.notices().shown().values().stream().anyMatch(n -> n.contains(part)));
    }

    @Test
    void theFolderIsOpenedAndItsPathCopied() throws Exception {
        open(data);
        ui.click("openFolderButton");
        assertEquals(List.of("OPEN " + data.toAbsolutePath()), ui.dialogs.asked);
        assertFalse(said("The folder could not be opened"));
        ui.dialogs.answer = false; // no file manager
        ui.click("openFolderButton");
        assertTrue(said("The folder could not be opened. Copy its path"));
        ui.click("copyPathButton");
        assertEquals(data.toAbsolutePath().toString(), FxSupport.onFx(() -> Clipboard.getSystemClipboard().getString()));
    }

    /** With saving off, a damaged settings file and a history from before: named, asked once, then gone together with their notices. */
    @Test
    void leftoversAreNamedAndDeletedOnlyAfterYes() throws Exception {
        Files.writeString(data.resolve("settings.json"), "garbage");
        Files.writeString(data.resolve("history.json"), "{\"schema\":1,\"entries\":[]}");
        open(data);
        String copy = "settings.json.corrupt-" + UiFixture.NOW.toEpochMilli();
        assertTrue(notes(copy) && notes("Delete leftover files"), "the notices name the way");

        ui.dialogs.answer = false;
        ui.click("deleteLeftoversButton");
        String asked = ui.dialogs.asked.get(0);
        assertTrue(asked.startsWith("Delete 2 leftover files?") && asked.contains(copy) && asked.contains("history.json\n"), asked);
        assertTrue(Files.exists(data.resolve(copy)) && Files.exists(data.resolve("history.json")), "No changes nothing");

        ui.dialogs.answer = true;
        ui.click("deleteLeftoversButton");
        assertTrue(said("2 leftover files deleted"));
        assertFalse(Files.exists(data.resolve(copy)) || Files.exists(data.resolve("history.json")));
        assertFalse(notes("corrupt-") || notes("history.json"), "nothing is said about files that are gone");
        ui.click("deleteLeftoversButton");
        assertTrue(said("There are no leftover files"));
        assertEquals(2, ui.dialogs.asked.size(), "nothing to ask");
    }

    @Test
    void theHistoryInUseIsNoLeftover() throws Exception {
        open(data);
        FxSupport.runFx(() -> ui.context.prefs().persistHistoryProperty().set(true));
        assertTrue(FxSupport.waitFor(() -> Files.exists(data.resolve("history.json"))));
        ui.click("deleteLeftoversButton");
        assertEquals(List.of(), ui.dialogs.asked);
        assertTrue(Files.exists(data.resolve("history.json")));
    }

    @Test
    void aFileThatCannotBeDeletedIsNamed() throws Exception {
        Files.writeString(data.resolve("settings.json.corrupt-7"), "x");
        open(data);
        Path file = data.resolve("settings.json.corrupt-7");
        ui.dialogs.whileOpen = () -> { // something takes its place that cannot be deleted
            try {
                Files.deleteIfExists(file);
                Files.createDirectories(file.resolve("in-the-way"));
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        };
        ui.click("deleteLeftoversButton");
        String last = ui.dialogs.asked.get(1);
        assertTrue(last.startsWith("INFO 1 leftover file could not be deleted") && last.contains(file.getFileName().toString()), last);
        assertFalse(said("1 leftover file deleted"));
    }

    @Test
    void withoutAFolderThereIsNothingToOpen() throws Exception {
        open(null);
        assertFalse(ui.has("openFolderButton") || ui.has("deleteLeftoversButton"));
    }

    /** Stand-ins for the file manager: none, one that fails, one that works. */
    @Test
    void aFileManagerThatDoesNotWorkIsNoticed() throws Exception {
        FxSupport.requireDisplay();
        AtomicInteger failures = new AtomicInteger();
        FxDialogs.start(List.of(data.resolve("no-such-program").toString()), true, failures::incrementAndGet);
        assertEquals(1, failures.get());
        if (!TestPermissions.POSIX) {
            return; // the stand-ins are shell scripts
        }
        Path done = data.resolve("done");
        for (int code : new int[] {3, 0}) {
            Path script = Files.writeString(data.resolve("opener" + code), "#!/bin/sh\ntouch \"$1" + code + "\"\nexit " + code + "\n");
            Files.setPosixFilePermissions(script, PosixFilePermissions.fromString("rwx------"));
            FxDialogs.start(List.of(script.toString(), done.toString()), true, failures::incrementAndGet);
            assertTrue(FxSupport.waitFor(() -> Files.exists(data.resolve("done" + code))));
        }
        assertTrue(FxSupport.waitFor(() -> failures.get() == 2), "the one that failed");
    }
}
