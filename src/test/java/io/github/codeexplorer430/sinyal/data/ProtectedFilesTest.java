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
import io.github.codeexplorer430.sinyal.storage.OrderedWriter;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** CODE-11 and CODE-03: what the books do with entries and files they cannot use. */
class ProtectedFilesTest {

    /** Real files, except that no copy with ".corrupt-" in its name can be written. */
    private static FileOps noCopies() {
        return noCopies(() -> { });
    }

    private static FileOps noCopies(Runnable beforeFailing) {
        NioFileOps real = new NioFileOps();
        return (FileOps) Proxy.newProxyInstance(FileOps.class.getClassLoader(), new Class<?>[] {FileOps.class},
                (proxy, method, args) -> {
                    if ("writeAtomically".equals(method.getName()) && args[0].toString().contains(".corrupt-")) {
                        beforeFailing.run();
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

    /** Turning saving on reads the file and writes it at once; what was found must still be said afterwards. */
    @Test
    void turningHistoryOnKeepsTheNoticeAboutDamage(@TempDir Path dir) throws IOException {
        for (String[] c : new String[][] {{"not json", "h.json.corrupt-"}, {"{\"schema\":1,\"entries\":[42]}", "1 entry in h.json"}}) {
            Files.writeString(dir.resolve("h.json"), c[0]);
            MutableClock clock = new MutableClock();
            HistoryBook h = new HistoryBook(file(dir, "h.json", clock), clock, ids());
            h.start(false, 30);
            assertTrue(h.noticeProperty().get().contains("saving is off"), h.noticeProperty().get());
            h.configure(true, 30);
            assertTrue(h.noticeProperty().get().contains(c[1]), h.noticeProperty().get());
            assertFalse(h.noticeProperty().get().contains("saving is off"), "that is no longer true");
            h.configure(true, 60);
            assertTrue(h.noticeProperty().get().contains(c[1]), "after another save: " + h.noticeProperty().get());
            h.clear(() -> { });
            assertEquals(c[0].equals("not json"), h.noticeProperty().get().contains(c[1]), "a copy set aside is still there");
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
            noCopy.saveLater(new Preferences(), new ProfileBook());
            assertTrue(noCopy.notice().contains(c[1]) && noCopy.notice().contains("could not be copied"),
                    "a failed save says more, not less: " + noCopy.notice());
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

    /** A copy fails slowly while the user turns saving off and on again: the user gave the old file up. */
    @Test
    void aCopyThatFailsAfterTheUserDeletedTheFileProtectsNothing(@TempDir Path dir) throws Exception {
        Files.writeString(dir.resolve("h.json"), "{\"schema\":1,\"entries\":[42," + savedEntry("old", NOW, "+63•••••••567") + "]}");
        CountDownLatch copying = new CountDownLatch(1);
        CountDownLatch fail = new CountDownLatch(1);
        FileOps ops = noCopies(() -> {
            copying.countDown();
            try {
                fail.await(20, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        MutableClock clock = new MutableClock();
        try (OrderedWriter w = new OrderedWriter(Runnable::run, () -> { })) {
            HistoryBook h = new HistoryBook(new JsonFileStore(dir.resolve("h.json"), ops, clock, 1, w), clock, ids());
            h.start(true, 30);
            add(h, NOW, ProviderType.SIMULATOR, DeliveryStatus.SIMULATED);
            assertTrue(copying.await(20, TimeUnit.SECONDS));
            h.configure(false, 30);
            h.configure(true, 30);
            fail.countDown();
            assertEquals(List.of(), w.unsaved(Duration.ofSeconds(5)));
            assertEquals("", h.noticeProperty().get());
        }
        assertEquals(List.of(), saved(dir), "what was deleted is gone");
    }

    @Test
    void anEarlierCopyIsNeverOverwritten(@TempDir Path dir) throws IOException {
        Path earlier = dir.resolve("t.json.corrupt-" + NOW.toEpochMilli());
        Files.writeString(earlier, "EARLIER");
        Files.writeString(dir.resolve("t.json"), TWO_BAD_TEMPLATES);
        TemplateBook book = new TemplateBook(file(dir, "t.json", new MutableClock()), ids());
        book.load();
        book.add("New", "text");
        assertEquals("EARLIER", Files.readString(earlier));
        assertEquals(TWO_BAD_TEMPLATES, Files.readString(dir.resolve(earlier.getFileName() + "-1")));
        assertEquals(2, copies(dir).size());
    }

    /** Sinyal never writes more than the maximum, so somebody added them by hand. */
    @Test
    void templatesOverTheMaximumAreCopiedToo(@TempDir Path dir) throws IOException {
        var list = new ArrayList<String>();
        for (int i = 0; i < TemplateBook.MAX_TEMPLATES + 3; i++) {
            list.add("{\"id\":\"i" + i + "\",\"name\":\"n" + i + "\",\"body\":\"b\"}");
        }
        String text = "{\"schema\":1,\"templates\":[" + String.join(",", list) + "]}";
        Files.writeString(dir.resolve("t.json"), text);
        TemplateBook book = new TemplateBook(file(dir, "t.json", new MutableClock()), ids());
        book.load();
        assertEquals(TemplateBook.MAX_TEMPLATES, book.items().size());
        assertTrue(book.noticeProperty().get().startsWith("3 entries in t.json"), book.noticeProperty().get());
        book.delete("i0", () -> { });
        assertEquals(text, Files.readString(copies(dir).get(0)));
    }

    @Test
    void anEntriesValueThatIsNoListCountsAndDeletingItIsAnnouncedUntilItIsCopied(@TempDir Path dir) throws IOException {
        Files.writeString(dir.resolve("h.json"), "{\"schema\":1,\"entries\":{\"id\":\"a\"}}");
        MutableClock clock = new MutableClock();
        HistoryBook h = new HistoryBook(file(dir, "h.json", clock), clock, ids());
        h.start(true, 30);
        assertTrue(h.noticeProperty().get().startsWith("1 entry in h.json"), h.noticeProperty().get());
        assertTrue(h.hiddenEntriesWarning().contains("h.json"), "nothing is copied yet");
        add(h, NOW, ProviderType.SIMULATOR, DeliveryStatus.SIMULATED);
        assertEquals(1, copies(dir).size());
        assertEquals("", h.hiddenEntriesWarning());
    }

    /** The question names saved entries only. */
    @Test
    void entriesOfThisSessionDoNotCountAsSaved(@TempDir Path dir) {
        MutableClock clock = new MutableClock();
        HistoryBook h = new HistoryBook(file(dir, "h.json", clock), clock, ids());
        h.start(false, 30);
        add(h, NOW.minus(Duration.ofDays(20)), ProviderType.SIMULATOR, DeliveryStatus.SIMULATED);
        h.configure(true, 30);
        assertEquals(0, h.savedOlderThan(7));
        add(h, NOW.minus(Duration.ofDays(20)), ProviderType.SIMULATOR, DeliveryStatus.SIMULATED);
        assertEquals(1, h.savedOlderThan(7));
    }

    /** UI-02: the question before quitting must not count on a file that takes nothing. */
    @Test
    void historyIsSavingOnlyWhileItsFileTakesEntries(@TempDir Path dir) throws IOException {
        MutableClock clock = new MutableClock();
        HistoryBook h = new HistoryBook(file(dir, "h.json", clock), clock, ids());
        assertFalse(h.isSaving(), "off");
        h.configure(true, 30);
        assertTrue(h.isSaving());

        Files.delete(dir.resolve("h.json"));
        Files.createDirectories(dir.resolve("h.json").resolve("in-the-way"));
        add(h, NOW, ProviderType.TWILIO, DeliveryStatus.ACCEPTED);
        assertFalse(h.isSaving(), "the last write failed");

        Files.delete(dir.resolve("h.json").resolve("in-the-way"));
        Files.delete(dir.resolve("h.json"));
        assertFalse(h.isSaving(), "nothing has shown yet that it works again");
        add(h, NOW, ProviderType.TWILIO, DeliveryStatus.ACCEPTED);
        assertTrue(h.isSaving(), "a later write worked");
    }

    /** A retry that is still waiting repairs nothing. */
    @Test
    void aWaitingRetryDoesNotCountAsSaving(@TempDir Path dir) throws Exception {
        MutableClock clock = new MutableClock();
        List<Runnable> screen = new ArrayList<>(); // what would run on the FX thread
        try (OrderedWriter writer = new OrderedWriter(screen::add, () -> { })) {
            HistoryBook h = new HistoryBook(new JsonFileStore(dir.resolve("h.json"), new NioFileOps(), clock, 1, writer), clock, ids());
            h.configure(true, 30);
            writer.unsaved(Duration.ofSeconds(5));
            Files.delete(dir.resolve("h.json"));
            Files.createDirectories(dir.resolve("h.json").resolve("in-the-way"));
            add(h, NOW, ProviderType.TWILIO, DeliveryStatus.ACCEPTED);
            writer.unsaved(Duration.ofSeconds(5));
            List.copyOf(screen).forEach(Runnable::run);
            assertFalse(h.isSaving(), "failed");
            add(h, NOW, ProviderType.TWILIO, DeliveryStatus.ACCEPTED);
            assertFalse(h.isSaving(), "queued, not written");
        }
    }

    @Test
    void historyIsNotSavingToAFileOfANewerSinyal(@TempDir Path dir) throws IOException {
        Files.writeString(dir.resolve("h.json"), "{\"schema\":2,\"entries\":[]}");
        MutableClock clock = new MutableClock();
        HistoryBook h = new HistoryBook(file(dir, "h.json", clock), clock, ids());
        h.start(true, 30);
        assertFalse(h.isSaving());
    }
}
