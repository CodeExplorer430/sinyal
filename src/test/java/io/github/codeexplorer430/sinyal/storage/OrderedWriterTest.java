package io.github.codeexplorer430.sinyal.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import io.github.codeexplorer430.sinyal.data.HistoryBook;
import io.github.codeexplorer430.sinyal.domain.DeliveryStatus;
import io.github.codeexplorer430.sinyal.provider.ProviderType;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class OrderedWriterTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-23T00:00:00Z"), ZoneOffset.UTC);

    /** Real writes, but the first one can be held open and every write is logged with its thread. */
    private static final class GatedOps implements FileOps {
        final NioFileOps real = new NioFileOps();
        final CountDownLatch firstStarted = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);
        final List<String> log = new CopyOnWriteArrayList<>();
        final List<String> threads = new CopyOnWriteArrayList<>();
        volatile boolean gate = true;
        volatile boolean gateDeletes;
        volatile boolean fail;

        @Override
        public byte[] read(Path file, int maxBytes) throws IOException {
            return real.read(file, maxBytes);
        }

        @Override
        public void writeAtomically(Path target, byte[] data) throws IOException {
            threads.add(Thread.currentThread().getName());
            if (gate) {
                hold();
            }
            if (fail) {
                throw new IOException("disk full");
            }
            log.add("write:" + new String(data, StandardCharsets.UTF_8).replaceAll("\\s", ""));
            real.writeAtomically(target, data);
        }

        private void hold() {
            gate = false;
            firstStarted.countDown();
            try {
                release.await(20, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }

        @Override
        public void moveAside(Path file, Path destination) throws IOException {
            real.moveAside(file, destination);
        }

        @Override
        public void deleteIfExists(Path file) throws IOException {
            if (gate && gateDeletes) {
                hold();
            }
            log.add("delete");
            real.deleteIfExists(file);
        }
    }

    private static JsonObject json(String v) {
        JsonObject o = new JsonObject();
        o.addProperty("v", v);
        return o;
    }

    private static JsonFileStore store(Path dir, GatedOps ops, OrderedWriter w) {
        return new JsonFileStore(dir.resolve("f.json"), ops, CLOCK, 1, w);
    }

    @Test
    void writesHappenOffTheCallingThreadAndOnlyTheNewestPendingSnapshotIsWritten(@TempDir Path dir) throws Exception {
        GatedOps ops = new GatedOps();
        try (OrderedWriter w = new OrderedWriter(Runnable::run, () -> { })) {
            JsonFileStore s = store(dir, ops, w);
            s.saveLater(json("A"), e -> { });
            assertTrue(ops.firstStarted.await(20, TimeUnit.SECONDS));
            s.saveLater(json("B"), e -> { });
            s.saveLater(json("C"), e -> { });
            ops.release.countDown();
            assertTrue(w.flush(Duration.ofSeconds(5)));
            assertEquals(2, ops.log.size(), ops.log.toString());
            assertTrue(ops.log.get(0).contains("\"v\":\"A\""));
            assertTrue(ops.log.get(1).contains("\"v\":\"C\""), "B was stale and never written");
            assertTrue(Files.readString(dir.resolve("f.json")).contains("\"C\""));
            assertEquals(List.of("sinyal-writer", "sinyal-writer"), ops.threads);
        }
    }

    @Test
    void aDeleteReplacesAPendingSaveSoNothingQueuedEarlierComesBack(@TempDir Path dir) throws Exception {
        GatedOps ops = new GatedOps();
        try (OrderedWriter w = new OrderedWriter(Runnable::run, () -> { })) {
            JsonFileStore s = store(dir, ops, w);
            s.saveLater(json("A"), e -> { });
            assertTrue(ops.firstStarted.await(20, TimeUnit.SECONDS));
            s.saveLater(json("B"), e -> { });
            s.deleteLater(() -> { }, e -> { });
            ops.release.countDown();
            assertTrue(w.flush(Duration.ofSeconds(5)));
            assertEquals(List.of(ops.log.get(0), "delete"), ops.log);
            assertFalse(Files.exists(dir.resolve("f.json")), "the file is gone and stays gone");
        }
    }

    @Test
    void failuresReachTheCallbackAndLaterWritesStillWork(@TempDir Path dir) throws Exception {
        GatedOps ops = new GatedOps();
        ops.gate = false;
        ops.fail = true;
        AtomicReference<IOException> seen = new AtomicReference<>();
        try (OrderedWriter w = new OrderedWriter(Runnable::run, () -> { })) {
            JsonFileStore s = store(dir, ops, w);
            s.saveLater(json("A"), seen::set);
            assertTrue(w.flush(Duration.ofSeconds(5)));
            assertEquals("disk full", seen.get().getMessage());
            ops.fail = false;
            s.saveLater(json("B"), e -> { });
            assertTrue(w.flush(Duration.ofSeconds(5)));
            assertTrue(Files.readString(dir.resolve("f.json")).contains("\"B\""));
        }
    }

    @Test
    void closingWritesTheLastChangeBeforeStopping(@TempDir Path dir) throws Exception {
        GatedOps ops = new GatedOps();
        ops.gate = false;
        OrderedWriter w = new OrderedWriter(Runnable::run, () -> { });
        JsonFileStore s = store(dir, ops, w);
        for (int i = 0; i < 20; i++) {
            s.saveLater(json("v" + i), e -> { });
        }
        w.close();
        assertTrue(Files.readString(dir.resolve("f.json")).contains("\"v19\""));
        AtomicReference<IOException> late = new AtomicReference<>();
        s.saveLater(json("after-close"), late::set);
        assertTrue(late.get() != null, "a write after close is reported, not silently lost");
    }

    /** SIN-12: closing gives up waiting, but the folder stays ours until the slow write is really over. */
    @Test
    void theFolderIsHandedOverOnlyAfterTheLastWrite(@TempDir Path dir) throws Exception {
        GatedOps ops = new GatedOps();
        DataDirLock lock = DataDirLock.tryAcquire(dir).orElseThrow();
        CountDownLatch handedOver = new CountDownLatch(1);
        OrderedWriter w = new OrderedWriter(Runnable::run, () -> {
            ops.log.add("handover");
            try {
                lock.close();
            } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
            handedOver.countDown();
        });
        JsonFileStore s = store(dir, ops, w);
        AtomicReference<IOException> dropped = new AtomicReference<>();
        s.saveLater(json("slow"), e -> { });
        assertTrue(ops.firstStarted.await(20, TimeUnit.SECONDS));
        s.saveLater(json("waiting"), dropped::set);
        assertEquals(List.of("f.json"), w.unsaved(Duration.ofMillis(100)), "the operator can be told what is not saved");
        w.close();
        assertTrue(DataDirLock.tryAcquire(dir).isEmpty(), "still writing: no other Sinyal may take the folder");
        assertTrue(dropped.get() != null, "the waiting change is reported as lost");
        ops.release.countDown();
        assertTrue(handedOver.await(20, TimeUnit.SECONDS));
        DataDirLock next = DataDirLock.tryAcquire(dir).orElseThrow();
        assertEquals("handover", ops.log.get(ops.log.size() - 1), "nothing is written after the handover: " + ops.log);
        next.close();
    }

    @Test
    void aFailedChangeStaysReportedUntilARetrySucceeds(@TempDir Path dir) {
        GatedOps ops = new GatedOps();
        ops.gate = false;
        ops.fail = true;
        try (OrderedWriter w = new OrderedWriter(Runnable::run, () -> { })) {
            store(dir, ops, w).saveLater(json("A"), e -> { });
            assertEquals(List.of("f.json"), w.unsaved(Duration.ofSeconds(5)));
            ops.fail = false;
            assertEquals(List.of(), w.unsaved(Duration.ofSeconds(5)), "tried again and written");
            assertTrue(ops.log.get(0).contains("\"A\""));
        }
    }

    @Test
    void aDeleteReportsSuccessOnlyWhenTheFileIsGone(@TempDir Path dir) throws Exception {
        Files.createDirectories(dir.resolve("f.json").resolve("in-the-way")); // a delete of this fails
        List<String> seen = new CopyOnWriteArrayList<>();
        try (OrderedWriter w = new OrderedWriter(Runnable::run, () -> { })) {
            JsonFileStore s = store(dir, new GatedOps(), w);
            s.deleteLater(() -> seen.add("deleted"), e -> seen.add("failed"));
            assertTrue(w.flush(Duration.ofSeconds(5)));
            assertEquals(List.of("failed"), seen);
            Files.delete(dir.resolve("f.json").resolve("in-the-way"));
            assertEquals(List.of(), w.unsaved(Duration.ofSeconds(5)));
            assertEquals(List.of("failed", "deleted"), seen);
        }
    }

    @Test
    void optingOutOfHistoryAndBackInCannotResurrectDeletedRecords(@TempDir Path dir) throws Exception {
        GatedOps ops = new GatedOps();
        ops.gate = false;
        try (OrderedWriter w = new OrderedWriter(Runnable::run, () -> { })) {
            HistoryBook book = new HistoryBook(store(dir, ops, w), CLOCK);
            book.configure(true, 30);
            book.record(CLOCK.instant(), "Local simulator", ProviderType.SIMULATOR, "+63•••••••567", 1, DeliveryStatus.SIMULATED);
            assertTrue(w.flush(Duration.ofSeconds(5)));
            assertTrue(Files.exists(dir.resolve("f.json")));
            book.configure(false, 30);
            book.entries().clear();
            book.configure(true, 30); // immediately, while the delete may still be queued
            assertTrue(w.flush(Duration.ofSeconds(5)));
            assertTrue(book.entries().isEmpty(), "deleted records were not read back");
            HistoryBook restarted = new HistoryBook(store(dir, ops, w), CLOCK);
            restarted.start(true, 30);
            assertTrue(restarted.entries().isEmpty(), "and a restart does not find them either");
        }
    }

    /** R7: "deleted" may be promised to a job that a newer one replaces. The newer file settles both, after it is written. */
    @Test
    void aReplacedJobIsToldWhenTheNewerOneIsOnDisk(@TempDir Path dir) throws Exception {
        GatedOps ops = new GatedOps();
        List<String> told = new CopyOnWriteArrayList<>();
        try (OrderedWriter w = new OrderedWriter(Runnable::run, () -> { })) {
            JsonFileStore s = store(dir, ops, w);
            s.saveLater(json("A"), e -> { });
            assertTrue(ops.firstStarted.await(20, TimeUnit.SECONDS));
            s.saveLater(json("B"), List.of(() -> told.add("B " + ops.log.size())), e -> { });
            s.saveLater(json("C"), List.of(() -> told.add("C " + ops.log.size())), e -> { });
            assertEquals(List.of(), told, "nothing is on disk yet");
            ops.release.countDown();
            assertTrue(w.flush(Duration.ofSeconds(5)));
        }
        assertEquals(List.of("B 2", "C 2"), told, "both, in order, after A and C were written");
        assertTrue(Files.readString(dir.resolve("f.json")).contains("\"C\""));
    }

    /** CODE-01: a write failed, a newer change of the same file is running, and the window closes. */
    private static List<String> closeWhileTheNewerOneRuns(GatedOps ops, OrderedWriter w, JsonFileStore s, Runnable newer)
            throws Exception {
        List<String> told = new CopyOnWriteArrayList<>();
        ops.gate = false;
        ops.fail = true;
        s.saveLater(json("OLD"), List.of(() -> told.add("old")), e -> { });
        assertTrue(w.flush(Duration.ofSeconds(5)));
        ops.fail = false;
        ops.gate = true;
        ops.gateDeletes = true;
        newer.run();
        assertTrue(ops.firstStarted.await(20, TimeUnit.SECONDS));
        assertEquals(List.of("f.json"), w.unsaved(Duration.ofMillis(100)), "TEST-08: a running write is not saved yet");
        ops.release.countDown();
        assertEquals(List.of(), w.unsaved(Duration.ofSeconds(5)));
        w.close();
        return told;
    }

    @Test
    void closingNeverPutsAnOlderVersionOverANewerOne(@TempDir Path dir) throws Exception {
        GatedOps ops = new GatedOps();
        OrderedWriter w = new OrderedWriter(Runnable::run, () -> { });
        JsonFileStore s = store(dir, ops, w);
        List<String> told = closeWhileTheNewerOneRuns(ops, w, s, () -> s.saveLater(json("NEW"), e -> { }));
        assertTrue(Files.readString(dir.resolve("f.json")).contains("\"NEW\""), ops.log.toString());
        assertEquals(1, ops.log.size(), ops.log.toString());
        assertEquals(List.of("old"), told, "the newer file settles what the older one was asked to do");
    }

    @Test
    void closingNeverBringsBackADeletedFile(@TempDir Path dir) throws Exception {
        Files.writeString(dir.resolve("f.json"), "{}");
        GatedOps ops = new GatedOps();
        OrderedWriter w = new OrderedWriter(Runnable::run, () -> { });
        JsonFileStore s = store(dir, ops, w);
        List<String> told = closeWhileTheNewerOneRuns(ops, w, s, () -> s.deleteLater(() -> { }, e -> { }));
        assertFalse(Files.exists(dir.resolve("f.json")), "deleted stays deleted: " + ops.log);
        assertEquals(List.of("old"), told);
    }

    /** The other order: the older one fails only after the newer one was queued. */
    @Test
    void whoWaitedOnAFailedWriteIsToldByTheOneAlreadyWaiting(@TempDir Path dir) throws Exception {
        GatedOps ops = new GatedOps();
        List<String> told = new CopyOnWriteArrayList<>();
        try (OrderedWriter w = new OrderedWriter(Runnable::run, () -> { })) {
            JsonFileStore s = store(dir, ops, w);
            ops.fail = true;
            s.saveLater(json("A"), List.of(() -> told.add("A")), e -> {
                told.add("A failed");
                ops.fail = false;
            });
            assertTrue(ops.firstStarted.await(20, TimeUnit.SECONDS));
            s.saveLater(json("B"), List.of(() -> told.add("B")), e -> { });
            ops.release.countDown();
            assertEquals(List.of(), w.unsaved(Duration.ofSeconds(5)));
        }
        assertEquals(List.of("A failed", "A", "B"), told);
        assertEquals(1, ops.log.size(), "A is never tried again: " + ops.log);
    }

    /** TEST-08 */
    @Test
    void anUnexpectedExceptionIsReportedAndDoesNotEndTheWriter(@TempDir Path dir) throws Exception {
        AtomicReference<IOException> seen = new AtomicReference<>();
        NioFileOps real = new NioFileOps();
        FileOps broken = (FileOps) java.lang.reflect.Proxy.newProxyInstance(FileOps.class.getClassLoader(),
                new Class<?>[] {FileOps.class}, (p, m, a) -> {
                    throw new IllegalStateException("private detail");
                });
        try (OrderedWriter w = new OrderedWriter(Runnable::run, () -> { })) {
            new JsonFileStore(dir.resolve("f.json"), broken, CLOCK, 1, w).saveLater(json("A"), seen::set);
            assertTrue(w.flush(Duration.ofSeconds(5)));
            assertEquals("Write failed.", seen.get().getMessage(), "without the foreign text");
            new JsonFileStore(dir.resolve("f.json"), real, CLOCK, 1, w).saveLater(json("B"), e -> { });
            assertEquals(List.of(), w.unsaved(Duration.ofSeconds(5)));
            assertTrue(Files.readString(dir.resolve("f.json")).contains("\"B\""));
        }
    }

    /** CODE-03: loading alone gives nothing to ask about at closing; a change that cannot be saved does. */
    @Test
    void aProtectedFileCountsAsUnsavedOnlyAfterAChange(@TempDir Path dir) throws Exception {
        String newer = "{\"schema\":2}";
        Files.writeString(dir.resolve("f.json"), newer);
        try (OrderedWriter w = new OrderedWriter(Runnable::run, () -> { })) {
            JsonFileStore s = store(dir, new GatedOps(), w);
            s.load();
            assertEquals(List.of(), w.unsaved(Duration.ofSeconds(5)));
            s.saveLater(json("A"), e -> { });
            assertEquals(List.of("f.json"), w.unsaved(Duration.ofSeconds(5)));
        }
        assertEquals(newer, Files.readString(dir.resolve("f.json")));
    }

    /** A save may replace the deletion in the queue. It must then be allowed to write over the file that was to go. */
    @Test
    void aSaveRightAfterAnExplicitDeletionReplacesAProtectedFile(@TempDir Path dir) throws Exception {
        Files.writeString(dir.resolve("f.json"), "{\"schema\":2}");
        GatedOps ops = new GatedOps();
        try (OrderedWriter w = new OrderedWriter(Runnable::run, () -> { })) {
            JsonFileStore s = store(dir, ops, w);
            s.load();
            new JsonFileStore(dir.resolve("other.json"), ops, CLOCK, 1, w).saveLater(json("busy"), e -> { });
            assertTrue(ops.firstStarted.await(20, TimeUnit.SECONDS));
            s.deleteLater(() -> { }, e -> { });
            s.saveLater(json("NEW"), e -> { });
            ops.release.countDown();
            assertEquals(List.of(), w.unsaved(Duration.ofSeconds(5)));
        }
        assertFalse(ops.log.contains("delete"), "the save took its place: " + ops.log);
        assertTrue(Files.readString(dir.resolve("f.json")).contains("\"NEW\""));
    }
}
