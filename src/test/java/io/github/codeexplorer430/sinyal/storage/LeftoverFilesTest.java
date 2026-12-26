package io.github.codeexplorer430.sinyal.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** UI-17: only the exact files that Sinyal leaves behind. */
class LeftoverFilesTest {

    @TempDir Path dir;

    private Path file(String name) throws IOException {
        return Files.writeString(dir.resolve(name), "x");
    }

    private static List<String> names(List<Path> files) {
        return files.stream().map(f -> f.getFileName().toString()).toList();
    }

    @Test
    void findsTheCopiesAndNothingElse() throws IOException {
        List<String> copies = List.of("history.json.corrupt-1766462400000", "settings.json.corrupt-1766462400000",
                "templates.json.corrupt-1766462400000", "templates.json.corrupt-1766462400000-2");
        for (String name : copies) {
            file(name);
        }
        for (String name : List.of("settings.json", "templates.json", "history.json", "sinyal.lock", "error.log", "error.1.log",
                "notes.json.corrupt-1", "history.json.corrupt-", "history.json.corrupt-mine", "history.json.corrupt-1.txt",
                "my history.json.corrupt-1", "history.json.corrupt-1-2-3", "history.json.bak")) {
            file(name);
        }
        Files.createDirectory(dir.resolve("history.json.corrupt-5"));
        assertEquals(copies, names(LeftoverFiles.find(dir, false)));
        assertEquals("history.json", names(LeftoverFiles.find(dir, true)).get(0), "only when saving is off");
        assertEquals(5, LeftoverFiles.find(dir, true).size());
    }

    @Test
    void aLinkIsNoLeftover() throws IOException {
        Path own = file("important.txt");
        try {
            Files.createSymbolicLink(dir.resolve("history.json.corrupt-1"), own);
            Files.createSymbolicLink(dir.resolve("history.json"), own);
        } catch (IOException | UnsupportedOperationException e) {
            return; // Windows without the right to make links: nothing to test
        }
        assertEquals(List.of(), LeftoverFiles.find(dir, true));
        assertEquals(List.of(), LeftoverFiles.delete(List.of(dir.resolve("history.json"))), "it took the place of a file after the question");
        assertTrue(Files.exists(own), "what it leads to stays");
    }

    @Test
    void saysWhatIsStillThere() throws IOException {
        Path gone = file("history.json.corrupt-1");
        Path stays = Files.createDirectories(dir.resolve("history.json.corrupt-2/in-the-way")).getParent();
        assertEquals(List.of(stays), LeftoverFiles.delete(List.of(gone, stays, dir.resolve("history.json.corrupt-3"))));
        assertTrue(Files.notExists(gone));
    }
}
