package io.github.codeexplorer430.sinyal.data;

import static io.github.codeexplorer430.sinyal.data.BooksTest.NOW;
import static io.github.codeexplorer430.sinyal.data.BooksTest.add;
import static io.github.codeexplorer430.sinyal.data.BooksTest.file;
import static io.github.codeexplorer430.sinyal.data.BooksTest.ids;
import static io.github.codeexplorer430.sinyal.data.BooksTest.saved;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.codeexplorer430.sinyal.config.Preferences;
import io.github.codeexplorer430.sinyal.config.ProfileBook;
import io.github.codeexplorer430.sinyal.config.SettingsRepository;
import io.github.codeexplorer430.sinyal.data.BooksTest.MutableClock;
import io.github.codeexplorer430.sinyal.domain.DeliveryStatus;
import io.github.codeexplorer430.sinyal.provider.ProviderType;
import io.github.codeexplorer430.sinyal.storage.FileOps;
import io.github.codeexplorer430.sinyal.storage.JsonFileStore;
import io.github.codeexplorer430.sinyal.storage.NioFileOps;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** CODE-11 and CODE-03: what the books do with entries and files they cannot use. */
class ProtectedFilesTest {

    /** Real files, except that no copy with ".corrupt-" in its name can be written. */
    private static FileOps noCopies() {
        NioFileOps real = new NioFileOps();
        return (FileOps) Proxy.newProxyInstance(FileOps.class.getClassLoader(), new Class<?>[] {FileOps.class},
                (proxy, method, args) -> {
                    if ("writeAtomically".equals(method.getName()) && args[0].toString().contains(".corrupt-")) {
                        throw new IOException("disk full");
                    }
                    try {
                        return method.invoke(real, args);
                    } catch (InvocationTargetException e) {
                        throw e.getCause();
                    }
                });
    }

    private static List<Path> copies(Path dir) throws IOException {
        try (var s = Files.list(dir)) {
            return s.filter(p -> p.getFileName().toString().contains(".corrupt-")).toList();
        }
    }

    private static final String TWO_BAD_TEMPLATES = "{\"schema\":1, \"templates\":[{\"id\":\"a\",\"name\":\"ok\",\"body\":\"hi\"},"
            + "{\"id\":\"b\",\"name\":\"long\",\"body\":\"" + "x".repeat(161) + "\"},42]}";

    @Test
    void damagedTemplatesAreCountedAndTheFileIsCopiedBeforeTheFirstSave(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("t.json");
        Files.writeString(file, TWO_BAD_TEMPLATES);
        MutableClock clock = new MutableClock();
        TemplateBook book = new TemplateBook(file(dir, "t.json", clock), ids());
        book.load();
        assertTrue(book.noticeProperty().get().startsWith("2 entries in t.json could not be used"), book.noticeProperty().get());
        assertEquals(List.of(), copies(dir), "looking changes nothing");
        assertEquals(TWO_BAD_TEMPLATES, Files.readString(file));
        book.add("New", "text");
        clock.now = NOW.plusSeconds(1);
        book.add("Newer", "text");
        assertEquals(List.of(dir.resolve("t.json.corrupt-" + NOW.toEpochMilli())), copies(dir), "one copy, once");
        assertEquals(TWO_BAD_TEMPLATES, Files.readString(copies(dir).get(0)));
        TemplateBook again = new TemplateBook(file(dir, "t.json", clock), ids());
        again.load();
        assertEquals(3, again.items().size());
        assertEquals("", again.noticeProperty().get());
    }

    @Test
    void withoutACopyNothingIsSaved(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("t.json");
        Files.writeString(file, TWO_BAD_TEMPLATES);
        TemplateBook book = new TemplateBook(new JsonFileStore(file, noCopies(), new MutableClock(), 1), ids());
        book.load();
        for (String name : new String[] {"One", "Two"}) {
            book.add(name, "text");
            assertEquals(TWO_BAD_TEMPLATES, Files.readString(file));
            assertTrue(book.noticeProperty().get().contains("t.json"), book.noticeProperty().get());
        }
        assertEquals(3, book.items().size(), "kept for this session");
    }

    @Test
    void aListThatIsNoListIsCopiedToo(@TempDir Path dir) throws IOException {
        Files.writeString(dir.resolve("t.json"), "{\"schema\":1,\"templates\":{\"id\":\"a\"}}");
        TemplateBook book = new TemplateBook(file(dir, "t.json", new MutableClock()), ids());
        book.load();
        assertTrue(book.noticeProperty().get().startsWith("1 entry in t.json"), book.noticeProperty().get());
        book.add("New", "text");
        assertEquals(1, copies(dir).size());
    }

    private static String savedEntry(String id, Instant at, String to) {
        return "{\"id\":\"" + id + "\",\"at\":\"" + at + "\",\"provider\":\"P\",\"type\":\"TWILIO\",\"to\":\"" + to
                + "\",\"segments\":1,\"status\":\"ACCEPTED\"}";
    }

    /** Expiry saves right at the start, so the copy must be made then. Expired is not damaged. */
    @Test
    void damagedHistoryEntriesAreCopiedAlsoWhenExpirySavesAtOnce(@TempDir Path dir) throws IOException {
        String text = "{\"schema\":1,\"entries\":[" + savedEntry("ok", NOW, "+63•••••••567") + ","
                + savedEntry("old", NOW.minus(Duration.ofDays(31)), "+63•••••••567") + "," + savedEntry("bad", NOW, "junk") + "]}";
        Files.writeString(dir.resolve("h.json"), text);
        MutableClock clock = new MutableClock();
        HistoryBook h = new HistoryBook(file(dir, "h.json", clock), clock, ids());
        h.start(true, 30);
        assertTrue(h.noticeProperty().get().startsWith("1 entry in h.json could not be used"), h.noticeProperty().get());
        assertEquals(List.of("ok"), saved(dir));
        assertEquals(1, copies(dir).size());
        assertEquals(text, Files.readString(copies(dir).get(0)));
    }

    @Test
    void entriesOverTheMaximumAreNotDamagedButADamagedOneAfterThemIs(@TempDir Path dir) throws IOException {
        var list = new ArrayList<String>();
        for (int i = 0; i <= HistoryBook.MAX_ENTRIES; i++) {
            list.add(savedEntry("e" + i, NOW, "+63•••••••567"));
        }
        for (String expected : new String[] {"", "1 entry in h.json"}) {
            Files.writeString(dir.resolve("h.json"), "{\"schema\":1,\"entries\":[" + String.join(",", list) + "]}");
            MutableClock clock = new MutableClock();
            HistoryBook h = new HistoryBook(file(dir, "h.json", clock), clock, ids());
            h.start(true, 30);
            assertEquals(HistoryBook.MAX_ENTRIES, h.entries().size());
            assertTrue(expected.isEmpty() ? h.noticeProperty().get().isEmpty() : h.noticeProperty().get().startsWith(expected),
                    h.noticeProperty().get());
            list.add("42");
        }
    }

    /** CODE-03 for history: nothing is lost, and only an explicit deletion touches the file. */
    @Test
    void historyOfANewerSinyalIsLeftAloneUntilTheUserDeletesIt(@TempDir Path dir) throws IOException {
        String newer = "{\"schema\":2,\"entries\":[]}";
        Files.writeString(dir.resolve("h.json"), newer);
        MutableClock clock = new MutableClock();
        HistoryBook h = new HistoryBook(file(dir, "h.json", clock), clock, ids());
        h.start(true, 30);
        assertTrue(h.noticeProperty().get().contains("newer Sinyal"), h.noticeProperty().get());
        add(h, NOW, ProviderType.SIMULATOR, DeliveryStatus.SIMULATED);
        h.configure(true, 7);
        assertEquals(newer, Files.readString(dir.resolve("h.json")));
        assertTrue(h.noticeProperty().get().contains("newer Sinyal"), "still said after a change");
        assertEquals(1, h.entries().size());
        h.configure(false, 7);
        assertFalse(Files.exists(dir.resolve("h.json")));
    }

    /** The same for providers in settings.json. */
    @Test
    void providersThatCannotBeUsedAreCopiedBeforeTheFirstSaveOrNothingIsSaved(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("settings.json");
        for (String[] c : new String[][] {{"[{\"type\":\"BOGUS\", \"alias\":\"Mine\"},5]", "2 entries in settings.json"},
                {"{\"id\":\"p\"}", "1 entry in settings.json"}}) {
            String text = "{\"schema\":1, \"profiles\":" + c[0] + "}";
            Files.writeString(file, text);
            SettingsRepository noCopy = new SettingsRepository(new JsonFileStore(file, noCopies(), new MutableClock(), 1));
            noCopy.load(new Preferences(), new ProfileBook());
            assertTrue(noCopy.notice().contains("saved providers") && noCopy.notice().contains(c[1]), noCopy.notice());
            assertThrows(IOException.class, () -> noCopy.save(new Preferences(), new ProfileBook()));
            assertEquals(text, Files.readString(file), "no copy, no save");

            SettingsRepository settings = new SettingsRepository(file(dir, "settings.json", new MutableClock()));
            settings.load(new Preferences(), new ProfileBook());
            assertEquals(List.of(), copies(dir));
            settings.save(new Preferences(), new ProfileBook());
            assertEquals(text, Files.readString(copies(dir).get(0)), "byte for byte");
            assertFalse(Files.readString(file).equals(text));
            Files.delete(copies(dir).get(0));
        }
    }
}
