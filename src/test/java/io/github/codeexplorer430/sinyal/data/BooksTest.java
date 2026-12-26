package io.github.codeexplorer430.sinyal.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.codeexplorer430.sinyal.domain.DeliveryStatus;
import io.github.codeexplorer430.sinyal.domain.SendOutcome;
import io.github.codeexplorer430.sinyal.domain.Unconfirmed;
import io.github.codeexplorer430.sinyal.provider.ProviderType;
import io.github.codeexplorer430.sinyal.storage.FileOps;
import io.github.codeexplorer430.sinyal.storage.JsonFileStore;
import io.github.codeexplorer430.sinyal.storage.NioFileOps;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BooksTest {

    static final Instant NOW = Instant.parse("2026-12-23T00:00:00Z");

    static final class MutableClock extends Clock {
        Instant now = NOW;

        @Override
        public java.time.ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    static JsonFileStore file(Path dir, String name, Clock clock) {
        return new JsonFileStore(dir.resolve(name), new NioFileOps(), clock, 1);
    }

    static Supplier<String> ids() {
        AtomicInteger n = new AtomicInteger();
        return () -> "id" + n.incrementAndGet();
    }

    // ------------------------------------------------------------ templates
    @Test
    void templatesValidateAndPreventDuplicates() {
        TemplateBook book = new TemplateBook(null, ids());
        assertTrue(book.add("Late", "Running late").isValid());
        assertFalse(book.add("late", "Another").isValid(), "names are unique ignoring case");
        assertFalse(book.add("  ", "x").isValid());
        assertFalse(book.add("n".repeat(41), "x").isValid());
        assertFalse(book.add("Long", "x".repeat(161)).isValid(), "the 160 limit applies and nothing is truncated");
        assertFalse(book.add("Empty", " ").isValid());
        assertEquals(1, book.items().size());
        assertEquals("Running late", book.items().get(0).body());
    }

    @Test
    void templatesRenameUpdateDeleteAndSearch() {
        TemplateBook book = new TemplateBook(null, ids());
        var a = book.add("Late", "Running late").value();
        book.add("Thanks", "Salamat po");
        assertTrue(book.update(a.id(), "Delayed", "Running late").isValid());
        assertEquals("Delayed", book.items().get(0).name());
        assertFalse(book.update(a.id(), "thanks", "x").isValid(), "rename cannot collide");
        assertTrue(book.update(a.id(), "DELAYED", "Edited").isValid(), "own name may change case");
        assertEquals(1, book.search("salamat").size());
        assertEquals(1, book.search("delayed").size());
        assertEquals(2, book.search("").size());
        assertTrue(book.delete(a.id(), () -> { }).isValid());
        assertFalse(book.delete(a.id(), () -> { }).isValid());
        assertEquals(1, book.items().size());
    }

    /** UI-23: undo is refused where the template would break a rule of the book, and nothing is changed then. */
    @Test
    void aDeletedTemplateGoesBackToItsPlaceUnlessItsNameOrTheRoomIsTaken() {
        TemplateBook book = new TemplateBook(null, ids());
        Template a = book.add("A", "a").value();
        Template b = book.add("B", "b").value();
        Template c = book.add("C", "c").value();
        book.delete(b.id(), () -> { });
        assertTrue(book.putBack(b, 1, () -> { }).isValid());
        assertEquals(List.of(a, b, c), book.items());
        assertFalse(book.putBack(b, 1, () -> { }).isValid(), "it is there already");
        book.delete(c.id(), () -> { });
        book.delete(b.id(), () -> { });
        assertTrue(book.putBack(c, 2, () -> { }).isValid(), "its old place is past the end now");
        assertEquals(List.of(a, c), book.items());
        book.add("b", "other");
        assertFalse(book.putBack(b, 1, () -> { }).isValid());
        assertEquals(3, book.items().size());
        for (int i = 3; i < TemplateBook.MAX_TEMPLATES; i++) {
            book.add("n" + i, "x");
        }
        assertFalse(book.putBack(new Template("t-old", "Old", "x"), 0, () -> { }).isValid());
        assertEquals(TemplateBook.MAX_TEMPLATES, book.items().size());
    }

    @Test
    void templatesSurviveARestartAndSkipDamagedEntries(@TempDir Path dir) throws IOException {
        JsonFileStore f = file(dir, "t.json", Clock.fixed(NOW, ZoneOffset.UTC));
        TemplateBook first = new TemplateBook(f, ids());
        first.add("Late", "Running late");
        first.add("Thanks", "Salamat po 😀");
        TemplateBook second = new TemplateBook(f, ids());
        second.load();
        assertEquals(2, second.items().size());
        assertEquals("Salamat po 😀", second.items().get(1).body());
        Files.writeString(dir.resolve("t.json"), "{\"schema\":1,\"templates\":[{\"id\":\"a\",\"name\":\"ok\",\"body\":\"hi\"},"
                + "{\"id\":\"b\",\"name\":\"\",\"body\":\"no name\"},{\"id\":\"c\",\"name\":\"long\",\"body\":\"" + "x".repeat(200)
                + "\"},{\"id\":\"a\",\"name\":\"dup id\",\"body\":\"y\"},42]}");
        TemplateBook third = new TemplateBook(f, ids());
        third.load();
        assertEquals(1, third.items().size());
    }

    @Test
    void damagedTemplateFileStartsEmptyWithAVisibleNotice(@TempDir Path dir) throws IOException {
        Files.writeString(dir.resolve("t.json"), "garbage");
        TemplateBook book = new TemplateBook(file(dir, "t.json", Clock.fixed(NOW, ZoneOffset.UTC)), ids());
        book.load();
        assertTrue(book.items().isEmpty());
        assertTrue(book.noticeProperty().get().contains("kept as"));
    }

    @Test
    void failedSaveKeepsTheTemplateInMemoryAndSaysSo(@TempDir Path dir) {
        FileOps failing = new FileOps() {
            private final NioFileOps real = new NioFileOps();

            @Override
            public byte[] read(Path f, int max) throws IOException {
                return real.read(f, max);
            }

            @Override
            public void writeAtomically(Path target, byte[] data) throws IOException {
                throw new IOException("read-only");
            }

            @Override
            public void moveAside(Path f, Path d) throws IOException {
                real.moveAside(f, d);
            }

            @Override
            public void deleteIfExists(Path f) throws IOException {
                real.deleteIfExists(f);
            }
        };
        TemplateBook book = new TemplateBook(new JsonFileStore(dir.resolve("t.json"), failing, Clock.fixed(NOW, ZoneOffset.UTC), 1), ids());
        assertTrue(book.add("Late", "Running late").isValid());
        assertEquals(1, book.items().size());
        assertTrue(book.noticeProperty().get().contains("could not be saved"));
    }

    // -------------------------------------------------------------- history
    static HistoryEntry add(HistoryBook h, Instant at, ProviderType type, DeliveryStatus status) {
        return h.record(at, "Fixture", type, "+63•••••••567", 1, status);
    }

    @Test
    void historyIsSessionOnlyByDefaultAndWritesNothing(@TempDir Path dir) throws IOException {
        MutableClock clock = new MutableClock();
        HistoryBook h = new HistoryBook(file(dir, "h.json", clock), clock, ids());
        add(h, NOW, ProviderType.SIMULATOR, DeliveryStatus.SIMULATED);
        assertEquals(1, h.entries().size());
        try (var s = Files.list(dir)) {
            assertEquals(0, s.count(), "nothing is written unless the user opts in");
        }
    }

    @Test
    void persistentHistoryStoresOnlyMinimizedFactsAndRestores(@TempDir Path dir) throws IOException {
        MutableClock clock = new MutableClock();
        HistoryBook h = new HistoryBook(file(dir, "h.json", clock), clock, ids());
        h.configure(true, 30);
        add(h, NOW, ProviderType.TWILIO, DeliveryStatus.ACCEPTED);
        String text = Files.readString(dir.resolve("h.json"));
        assertTrue(text.contains("+63•••••••567"));
        for (String forbidden : new String[] {"body", "text", "password", "token", "secret", "09171234567", "639171234567"}) {
            assertFalse(text.toLowerCase().contains(forbidden), forbidden);
        }
        HistoryBook again = new HistoryBook(file(dir, "h.json", clock), clock, ids());
        again.start(true, 30);
        assertEquals(1, again.entries().size());
        assertEquals(DeliveryStatus.ACCEPTED, again.entries().get(0).status());
    }

    @Test
    void entriesExpireAfterTheRetentionWindow(@TempDir Path dir) {
        MutableClock clock = new MutableClock();
        HistoryBook h = new HistoryBook(file(dir, "h.json", clock), clock, ids());
        h.configure(true, 7);
        add(h, NOW, ProviderType.SIMULATOR, DeliveryStatus.SIMULATED);
        clock.now = NOW.plus(Duration.ofDays(6));
        h.expire();
        assertEquals(1, h.entries().size());
        clock.now = NOW.plus(Duration.ofDays(8));
        h.expire();
        assertEquals(0, h.entries().size());
        HistoryBook reloaded = new HistoryBook(file(dir, "h.json", clock), clock, ids());
        reloaded.start(true, 7);
        assertEquals(0, reloaded.entries().size(), "expiry also persisted");
    }

    @Test
    void optingOutDeletesTheFileAndClearAllRemovesEverything(@TempDir Path dir) {
        MutableClock clock = new MutableClock();
        HistoryBook h = new HistoryBook(file(dir, "h.json", clock), clock, ids());
        h.configure(true, 30);
        var e = add(h, NOW, ProviderType.SIMULATOR, DeliveryStatus.SIMULATED);
        add(h, NOW, ProviderType.SIMULATOR, DeliveryStatus.REJECTED);
        assertTrue(Files.exists(dir.resolve("h.json")));
        assertTrue(h.delete(java.util.List.of(e.id()), undo -> { }));
        assertFalse(h.delete(java.util.List.of(e.id()), undo -> { }));
        assertEquals(1, h.entries().size());
        AtomicInteger cleared = new AtomicInteger();
        h.clear(cleared::incrementAndGet);
        assertEquals(1, cleared.get());
        assertTrue(h.entries().isEmpty());
        assertFalse(Files.exists(dir.resolve("h.json")));
        add(h, NOW, ProviderType.SIMULATOR, DeliveryStatus.SIMULATED);
        h.configure(false, 30);
        assertFalse(Files.exists(dir.resolve("h.json")));
        assertEquals(1, h.entries().size(), "this session's entries stay in memory");
    }

    @Test
    void historyRefusesRecordsThatLookLikeFullNumbersOrJunk(@TempDir Path dir) throws IOException {
        MutableClock clock = new MutableClock();
        Files.writeString(dir.resolve("h.json"), "{\"schema\":1,\"entries\":["
                + "{\"id\":\"1\",\"at\":\"2026-12-22T00:00:00Z\",\"provider\":\"P\",\"type\":\"TWILIO\",\"to\":\"+639171234567\",\"segments\":1,\"status\":\"ACCEPTED\"},"
                + "{\"id\":\"2\",\"at\":\"2026-12-22T00:00:00Z\",\"provider\":\"P\",\"type\":\"NOPE\",\"to\":\"+63•••••••567\",\"segments\":1,\"status\":\"ACCEPTED\"},"
                + "{\"id\":\"3\",\"at\":\"yesterday\",\"provider\":\"P\",\"type\":\"TWILIO\",\"to\":\"+63•••••••567\",\"segments\":1,\"status\":\"ACCEPTED\"},"
                + "{\"id\":\"4\",\"at\":\"2026-12-22T00:00:00Z\",\"provider\":\"P\",\"type\":\"TWILIO\",\"to\":\"+63•••••••567\",\"segments\":1,\"status\":\"ACCEPTED\"}]}");
        HistoryBook h = new HistoryBook(file(dir, "h.json", clock), clock, ids());
        h.start(true, 30);
        assertEquals(1, h.entries().size());
        assertEquals("4", h.entries().get(0).id());
    }

    /** R7: a record is used as written or not at all. */
    @Test
    void historyRecordsWithTheWrongTypesAreSkippedOneByOne(@TempDir Path dir) throws IOException {
        MutableClock clock = new MutableClock();
        String good = "{\"id\":\"ok\",\"at\":\"2026-12-22T00:00:00Z\",\"provider\":\"P\",\"type\":\"TWILIO\",\"to\":\"+63•••••••567\","
                + "\"segments\":2,\"status\":\"ACCEPTED\"}";
        String[] bad = {good.replace("\"ok\"", "7"), good.replace(":2", ":1.9"), good.replace(":2", ":\"2\""), good.replace(":2", ":2e0"),
                good.replace("\"P\"", "true"), good.replace("\"P\"", "[\"P\"]"), good.replace("\"P\"", "\"P\\u0007\""),
                good.replace("\"ok\",", "\"x\",").replace(":2", ":99999999999"), "7", "null", "{}"};
        Files.writeString(dir.resolve("h.json"), "{\"schema\":1,\"entries\":[" + String.join(",", bad) + "," + good + ","
                + good.replace("ACCEPTED", "REJECTED") + "]}");
        HistoryBook h = new HistoryBook(file(dir, "h.json", clock), clock, ids());
        h.start(true, 30);
        assertEquals(java.util.List.of("ok"), h.entries().stream().map(HistoryEntry::id).toList(), "only the sound one, once");
        assertEquals(DeliveryStatus.ACCEPTED, h.entries().get(0).status(), "the first record with an id wins");
        assertTrue(h.noticeProperty().get().startsWith("12 entries in h.json could not be used"), h.noticeProperty().get());
    }

    /** OWN-1: the reason survives the restart; an entry without one, or with one from a later version, is not damaged. */
    @Test
    void theReasonOfAnUnconfirmedSendIsKept(@TempDir Path dir) throws IOException {
        MutableClock clock = new MutableClock();
        HistoryBook h = new HistoryBook(file(dir, "h.json", clock), clock, ids());
        h.start(true, 30);
        for (Unconfirmed why : Unconfirmed.values()) {
            h.record(NOW, "Mine", ProviderType.TWILIO, "+63•••••••567", 1, SendOutcome.unconfirmed(why, "x"));
        }
        h.record(NOW, "Mine", ProviderType.TWILIO, "+63•••••••567", 1, new SendOutcome(DeliveryStatus.ACCEPTED, "x"));
        Path saved = dir.resolve("h.json");
        String text = Files.readString(saved);
        assertTrue(text.contains("closed-early"), text);
        HistoryBook again = new HistoryBook(file(dir, "h.json", clock), clock, ids());
        again.start(true, 30);
        assertEquals(h.entries(), again.entries());
        Files.writeString(saved, text.replace("closed-early", "from-a-later-version").replaceAll(",\\s*\"why\": *\"no-answer\"", ""));
        HistoryBook other = new HistoryBook(file(dir, "h.json", clock), clock, ids());
        other.start(true, 30);
        assertEquals("", other.noticeProperty().get());
        assertEquals(2, other.entries().stream().filter(e -> e.status() == DeliveryStatus.UNKNOWN && e.why() == null).count());
    }

    /** A file as Sinyal writes it: entries id1, id2 and so on, one a second, the first of them at {@code first}. */
    private static void seed(Path dir, int count, Instant first) throws IOException {
        java.util.List<String> entries = new java.util.ArrayList<>();
        for (int i = 1; i <= count; i++) {
            entries.add("{\"id\":\"id" + i + "\",\"at\":\"" + first.plusSeconds(i - 1) + "\",\"provider\":\"P\",\"type\":\"SIMULATOR\","
                    + "\"to\":\"+63•••••••567\",\"segments\":1,\"status\":\"SIMULATED\"}");
        }
        Files.writeString(dir.resolve("h.json"), "{\"schema\":1,\"entries\":[" + String.join(",", entries) + "]}");
    }

    /** CODE-18: pages rebuild on every change of the list, so a whole file is one change, whatever is in it. */
    @Test
    void loadingAFileIsOneChangeOfTheList(@TempDir Path dir) throws IOException {
        MutableClock clock = new MutableClock();
        int aged = 3;
        seed(dir, HistoryBook.MAX_ENTRIES, NOW.minus(Duration.ofDays(30)).minusSeconds(aged));
        HistoryBook atStart = new HistoryBook(file(dir, "h.json", clock), clock, ids());
        AtomicInteger changes = new AtomicInteger();
        atStart.entries().addListener((javafx.collections.ListChangeListener<HistoryEntry>) c -> changes.incrementAndGet());
        atStart.start(true, 40);
        assertEquals(HistoryBook.MAX_ENTRIES, atStart.entries().size());
        assertEquals(1, changes.get(), "at the start");

        HistoryBook later = new HistoryBook(file(dir, "h.json", clock), clock, () -> "session");
        later.start(false, 30);
        add(later, NOW, ProviderType.SIMULATOR, DeliveryStatus.SIMULATED);
        changes.set(0);
        later.entries().addListener((javafx.collections.ListChangeListener<HistoryEntry>) c -> changes.incrementAndGet());
        later.configure(true, 30);
        assertEquals(1, changes.get(), "saving turned on");
        assertEquals("session", later.entries().get(0).id());
        assertEquals("id" + (HistoryBook.MAX_ENTRIES - 1), later.entries().get(1).id(), "newest first; one place was taken");
        assertEquals(HistoryBook.MAX_ENTRIES - aged, later.entries().size(), "without the ones past the age limit");
        assertEquals(HistoryBook.MAX_ENTRIES - aged - 1, saved(dir).size(), "gone from the file too, and nothing reaches back");
    }

    @Test
    void historyKeepsTheNewestThousandAlsoOnDisk(@TempDir Path dir) throws IOException {
        MutableClock clock = new MutableClock();
        seed(dir, HistoryBook.MAX_ENTRIES, NOW.minusSeconds(5000)); // one write instead of a thousand
        AtomicInteger next = new AtomicInteger(HistoryBook.MAX_ENTRIES);
        HistoryBook h = new HistoryBook(file(dir, "h.json", clock), clock, () -> "id" + next.incrementAndGet());
        h.start(true, 30);
        for (int i = 0; i < 25; i++) {
            add(h, NOW.minusSeconds(4000 - i), ProviderType.SIMULATOR, DeliveryStatus.SIMULATED);
        }
        HistoryBook again = new HistoryBook(file(dir, "h.json", clock), clock, ids());
        again.start(true, 30);
        assertEquals(HistoryBook.MAX_ENTRIES, again.entries().size());
        assertEquals("id1025", again.entries().get(0).id());
        assertEquals("id26", again.entries().get(HistoryBook.MAX_ENTRIES - 1).id());
    }

    /** An id is forgotten with its record, so nothing recorded later can be mistaken for a session-only one. */
    @Test
    void removedRecordsLeaveNoSessionOnlyMarkBehind(@TempDir Path dir) throws IOException {
        MutableClock clock = new MutableClock();
        java.util.concurrent.atomic.AtomicReference<String> next = new java.util.concurrent.atomic.AtomicReference<>();
        HistoryBook h = new HistoryBook(file(dir, "h.json", clock), clock, next::get);
        h.start(false, 30);
        next.set("deleted");
        add(h, NOW, ProviderType.SIMULATOR, DeliveryStatus.SIMULATED);
        h.delete(java.util.List.of("deleted"), undo -> { });
        next.set("expired");
        add(h, NOW.minus(Duration.ofDays(29)), ProviderType.SIMULATOR, DeliveryStatus.SIMULATED);
        clock.now = NOW.plus(Duration.ofDays(2));
        h.expire();
        next.set("evicted");
        add(h, clock.now.minusSeconds(9999), ProviderType.SIMULATOR, DeliveryStatus.SIMULATED);
        for (int i = 0; i < HistoryBook.MAX_ENTRIES; i++) {
            next.set("n" + i);
            add(h, clock.now, ProviderType.SIMULATOR, DeliveryStatus.SIMULATED);
        }
        h.configure(true, 30);
        for (String id : new String[] {"deleted", "expired", "evicted"}) {
            next.set(id);
            add(h, clock.now, ProviderType.SIMULATOR, DeliveryStatus.SIMULATED);
        }
        assertEquals(java.util.List.of("evicted", "expired", "deleted"), saved(dir));
    }

    /** SIN-11: opting in is about the future. */
    @Test
    void turningSavingOnNeverReachesBack(@TempDir Path dir) throws IOException {
        MutableClock clock = new MutableClock();
        HistoryBook h = new HistoryBook(file(dir, "h.json", clock), clock, ids());
        h.start(false, 30);
        add(h, NOW, ProviderType.SIMULATOR, DeliveryStatus.SIMULATED); // id1, before consent
        h.configure(true, 30);
        add(h, NOW, ProviderType.SIMULATOR, DeliveryStatus.REJECTED); // id2, with consent
        assertEquals(java.util.List.of("id2"), saved(dir));
        h.configure(true, 7);
        assertEquals(java.util.List.of("id2"), saved(dir), "changing the age limit adds nothing");
        h.configure(false, 7);
        assertFalse(Files.exists(dir.resolve("h.json")));
        h.configure(true, 7);
        add(h, NOW, ProviderType.SIMULATOR, DeliveryStatus.UNKNOWN); // id3
        assertEquals(java.util.List.of("id3"), saved(dir), "what opting out deleted stays deleted");
        assertEquals(3, h.entries().size(), "all of it is still visible in this session");
    }

    static java.util.List<String> saved(Path dir) throws IOException {
        var out = new java.util.ArrayList<String>();
        var root = com.google.gson.JsonParser.parseString(Files.readString(dir.resolve("h.json"))).getAsJsonObject();
        root.getAsJsonArray("entries").forEach(e -> out.add(e.getAsJsonObject().get("id").getAsString()));
        return out;
    }

    @Test
    void aDamagedHistoryFileIsReportedAndSetAsideOnce(@TempDir Path dir) throws IOException {
        Files.writeString(dir.resolve("h.json"), "garbage");
        HistoryBook h = new HistoryBook(file(dir, "h.json", new MutableClock()), new MutableClock(), ids());
        h.start(true, 30);
        assertTrue(h.noticeProperty().get().contains("kept as h.json.corrupt-"), h.noticeProperty().get());
        try (var files = Files.list(dir)) {
            assertEquals(1, files.count(), "the damaged copy only: startup wrote nothing over it");
        }
    }

    @Test
    void aLeftoverFileIsDisclosedAndUsedOnlyAfterOptingIn(@TempDir Path dir) {
        MutableClock clock = new MutableClock();
        HistoryBook first = new HistoryBook(file(dir, "h.json", clock), clock, ids());
        first.start(true, 30);
        add(first, NOW, ProviderType.SIMULATOR, DeliveryStatus.SIMULATED);
        HistoryBook second = new HistoryBook(file(dir, "h.json", clock), clock, ids());
        second.start(false, 30);
        assertTrue(second.entries().isEmpty());
        assertTrue(second.noticeProperty().get().contains("still in the data folder"));
        assertTrue(second.noticeProperty().get().contains("now 30 days, are then deleted"), "says what turning saving on deletes");
        second.configure(true, 30);
        assertEquals(1, second.entries().size());
    }

    /** SIN-09: an attempt is not a submission. */
    @Test
    void onlyAcceptedAndQueuedCountAsTakenByAProvider() {
        HistoryBook h = new HistoryBook(null, new MutableClock(), ids());
        for (DeliveryStatus status : DeliveryStatus.values()) {
            if (status != DeliveryStatus.SUBMITTING && status != DeliveryStatus.SIMULATED) {
                h.record(NOW, "P", ProviderType.TWILIO, "+63•••••••567", 2, status);
            }
        }
        HistoryStats s = new HistoryStats(h.entries(), new MutableClock(), 14);
        assertEquals(5, s.liveTotal());
        assertEquals(4, s.liveSegments());
        assertEquals(1, s.live(DeliveryStatus.UNAVAILABLE));
        assertEquals(1, s.live(DeliveryStatus.UNKNOWN));
        assertEquals(0, s.simulatedTotal());
    }

    @Test
    void statsSeparateSimulatedFromSubmittedAndNeverInventDelivery() {
        MutableClock clock = new MutableClock();
        HistoryBook h = new HistoryBook(null, clock, ids());
        add(h, NOW, ProviderType.SIMULATOR, DeliveryStatus.SIMULATED);
        add(h, NOW, ProviderType.SIMULATOR, DeliveryStatus.UNKNOWN);
        add(h, NOW, ProviderType.JASMIN, DeliveryStatus.QUEUED);
        add(h, NOW.minus(Duration.ofDays(30)), ProviderType.TWILIO, DeliveryStatus.REJECTED);
        HistoryStats s = new HistoryStats(h.entries(), clock, 14);
        assertEquals(2, s.simulatedTotal());
        assertEquals(2, s.liveTotal());
        assertEquals(1, s.live(DeliveryStatus.QUEUED));
        assertEquals(1, s.liveSegments(), "the rejected attempt took no parts");
        assertEquals(14, s.perDay().size());
        assertEquals(3, s.perDay().values().stream().mapToInt(Integer::intValue).sum(), "30-day-old entry is outside the window");
        assertTrue(new HistoryStats(java.util.List.of(), clock, 14).isEmpty());
    }
}
