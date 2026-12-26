package io.github.codeexplorer430.sinyal.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import io.github.codeexplorer430.sinyal.net.TestPermissions;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class StorageTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-23T00:00:00Z"), ZoneOffset.UTC);

    /** Delegates to the real thing but can fail one step, as a full disk, a lock or a crash would. */
    static final class FlakyOps implements FileOps {
        final NioFileOps real = new NioFileOps();
        boolean failWrites;
        boolean failReads;
        boolean failMoves;

        @Override
        public byte[] read(Path file, int maxBytes) throws IOException {
            if (failReads) {
                throw new IOException("locked");
            }
            return real.read(file, maxBytes);
        }

        @Override
        public void writeAtomically(Path target, byte[] data) throws IOException {
            if (failWrites) {
                throw new IOException("disk full");
            }
            real.writeAtomically(target, data);
        }

        @Override
        public void moveAside(Path file, Path destination) throws IOException {
            if (failMoves) {
                throw new IOException("locked");
            }
            real.moveAside(file, destination);
        }

        @Override
        public void deleteIfExists(Path file) throws IOException {
            real.deleteIfExists(file);
        }
    }

    private static JsonFileStore store(Path dir, FileOps ops) {
        return new JsonFileStore(dir.resolve("x.json"), ops, CLOCK, 1);
    }

    private static long asideCount(Path dir) throws IOException {
        try (Stream<Path> s = Files.list(dir)) {
            return s.filter(p -> p.getFileName().toString().contains(".corrupt-")).count();
        }
    }

    @Test
    void missingFileIsMissingNotAnError(@TempDir Path dir) {
        assertEquals(LoadResult.Status.MISSING, store(dir, new NioFileOps()).load().status());
    }

    @Test
    void roundTripKeepsDataAndAddsSchema(@TempDir Path dir) throws IOException {
        JsonFileStore s = store(dir, new NioFileOps());
        JsonObject o = new JsonObject();
        o.addProperty("name", "Kumusta ñ 😀");
        s.save(o);
        LoadResult r = s.load();
        assertEquals(LoadResult.Status.OK, r.status());
        assertEquals("Kumusta ñ 😀", r.data().get("name").getAsString());
        assertEquals(1, r.data().get("schema").getAsInt());
    }

    @Test
    void damagedFilesAreKeptAsideAndReportedNotDeletedNorCrashed(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("x.json");
        String[] bad = {"{not json", "[1,2,3]", "\"text\"", "", "{\"schema\":\"1\"}", "{\"schema\":1.9}", "{\"schema\":1e0}",
            "{\"schema\":0}", "{\"schema\":true}", "{\"schema\":null}", "{\"schema\":[1]}", "{}", "null",
            "{\"schema\":1} // mine", "{'schema':1}", "{schema:1}", "{\"schema\":1}{}", "{\"schema\":1,\"v\":1,\"v\":2}",
            "{\"schema\":1,\"list\":[{\"id\":\"a\",\"id\":\"b\"}]}"}; // REQ-08
        for (int i = 0; i < bad.length; i++) {
            String content = bad[i];
            Files.writeString(file, content);
            LoadResult r = store(dir, new NioFileOps()).load();
            assertEquals(LoadResult.Status.RECOVERED, r.status(), content);
            assertFalse(Files.exists(file), "damaged file must be moved away: " + content);
            assertTrue(r.note().contains("kept as"));
            String kept = "x.json.corrupt-" + CLOCK.millis() + (i == 0 ? "" : "-" + i);
            assertTrue(r.note().contains("kept as " + kept + "."), r.note());
            assertEquals(content, Files.readString(dir.resolve(kept)), "byte for byte");
        }
        assertEquals(bad.length, asideCount(dir), "no kept file replaces another, also not within one millisecond");
    }

    @Test
    void invalidUtf8AndOversizedFilesAreRecovered(@TempDir Path dir) throws IOException {
        Files.write(dir.resolve("x.json"), new byte[] {'{', (byte) 0xC3, (byte) 0x28, '}'});
        assertEquals(LoadResult.Status.RECOVERED, store(dir, new NioFileOps()).load().status());
        Files.write(dir.resolve("x.json"), ("{\"schema\":1,\"pad\":\"" + "a".repeat(JsonFileStore.MAX_BYTES) + "\"}")
                .getBytes(StandardCharsets.UTF_8));
        assertEquals(LoadResult.Status.RECOVERED, store(dir, new NioFileOps()).load().status());
    }

    @Test
    void truncatedFileFromACrashIsRecovered(@TempDir Path dir) throws IOException {
        JsonFileStore s = store(dir, new NioFileOps());
        JsonObject o = new JsonObject();
        o.addProperty("a", "b".repeat(200));
        s.save(o);
        byte[] whole = Files.readAllBytes(dir.resolve("x.json"));
        Files.write(dir.resolve("x.json"), java.util.Arrays.copyOf(whole, whole.length / 2));
        assertEquals(LoadResult.Status.RECOVERED, s.load().status());
    }

    @Test
    void failedWriteLeavesThePreviousFileIntactAndNoTempFiles(@TempDir Path dir) throws IOException {
        FlakyOps ops = new FlakyOps();
        JsonFileStore s = store(dir, ops);
        JsonObject first = new JsonObject();
        first.addProperty("v", 1);
        s.save(first);
        ops.failWrites = true;
        JsonObject second = new JsonObject();
        second.addProperty("v", 2);
        assertThrows(IOException.class, () -> s.save(second));
        ops.failWrites = false;
        assertEquals(1, s.load().data().get("v").getAsInt());
    }

    /** R7: what could not be read back is never written, and the file from before stays. */
    @Test
    void aFileOverTheReadLimitIsRefusedAndTheOldOneStays(@TempDir Path dir) throws IOException {
        JsonFileStore s = store(dir, new NioFileOps());
        JsonObject small = new JsonObject();
        small.addProperty("v", "");
        s.save(small);
        int overhead = (int) Files.size(dir.resolve("x.json"));
        JsonObject full = new JsonObject();
        full.addProperty("v", "ñ".repeat((JsonFileStore.MAX_BYTES - overhead) / 2)); // two bytes each: the limit counts bytes
        s.save(full);
        assertEquals(LoadResult.Status.OK, s.load().status(), "the largest file that is written can be read");
        JsonObject over = new JsonObject();
        over.addProperty("v", full.get("v").getAsString() + "ñ");
        assertThrows(IOException.class, () -> s.save(over));
        assertEquals(full.get("v"), s.load().data().get("v"));
    }

    @Test
    void realAtomicWriteCleansUpAndRestrictsPermissions(@TempDir Path dir) throws IOException {
        Path target = dir.resolve("sub").resolve("f.json");
        new NioFileOps().writeAtomically(target, "{}".getBytes(StandardCharsets.UTF_8));
        try (Stream<Path> s = Files.list(target.getParent())) {
            assertEquals(1, s.count(), "only the target remains");
        }
        if (Files.getFileStore(target).supportsFileAttributeView("posix")) {
            assertEquals(Set.of(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE),
                    Files.getPosixFilePermissions(target));
        }
    }

    private static String rights(Path path) throws IOException {
        return PosixFilePermissions.toString(Files.getPosixFilePermissions(path));
    }

    /** CODE-16: a folder that was there before Sinyal belongs to the user, who may share it. The files in it stay private. */
    @Test
    void aFolderThatWasThereKeepsItsRightsAndTheFilesAreOwnerOnly(@TempDir Path dir) throws IOException {
        Path chosen = Files.createDirectory(dir.resolve("chosen"));
        TestPermissions.set(chosen, "rwxrwxr-x");
        DataDirLock.tryAcquire(chosen).orElseThrow().close();
        try (ErrorLog log = ErrorLog.open(chosen).orElseThrow()) {
            store(chosen, new NioFileOps()).save(json(1));
            log.record(ErrorLog.Event.UNEXPECTED, new IOException());
        }
        if (TestPermissions.POSIX) {
            assertEquals("rwxrwxr-x", rights(chosen));
            for (String file : List.of("x.json", "sinyal.lock", ErrorLog.NAME)) {
                assertEquals("rw-------", rights(chosen.resolve(file)), file);
            }
        }
    }

    /** CODE-16: only the data folder itself, not the ones above it, which other programs use too. */
    @Test
    void aFolderThatSinyalMakesIsOwnerOnly(@TempDir Path dir) throws IOException {
        Path viaLock = dir.resolve("share").resolve("sinyal");
        DataDirLock.tryAcquire(viaLock).orElseThrow().close();
        Path viaWrite = dir.resolve("other").resolve("sinyal");
        store(viaWrite, new NioFileOps()).save(json(1));
        if (TestPermissions.POSIX) {
            String usual = rights(Files.createDirectory(dir.resolve("usual")));
            for (Path made : List.of(viaLock, viaWrite)) {
                assertEquals("rwx------", rights(made));
                assertEquals(usual, rights(made.getParent()));
            }
        }
    }

    @Test
    void secondWriterIsRefusedUntilTheFirstLetsGo(@TempDir Path dir) throws IOException {
        var first = DataDirLock.tryAcquire(dir);
        assertTrue(first.isPresent());
        assertTrue(DataDirLock.tryAcquire(dir).isEmpty());
        first.get().close();
        var again = DataDirLock.tryAcquire(dir);
        assertTrue(again.isPresent());
        again.get().close();
    }

    @Test
    void dataFolderFollowsEachOperatingSystemsConvention() {
        Properties linux = new Properties();
        linux.setProperty("os.name", "Linux");
        linux.setProperty("user.home", "/home/u");
        assertEquals(Path.of("/home/u/.local/share/sinyal"), AppDataDir.resolve(Map.of(), linux, ""));
        assertEquals(Path.of("/x/sinyal"), AppDataDir.resolve(Map.of("XDG_DATA_HOME", "/x"), linux, ""));
        Properties win = new Properties();
        win.setProperty("os.name", "Windows 11");
        win.setProperty("user.home", "C:/Users/u");
        assertEquals(Path.of("C:/Users/u/AppData/Roaming/Sinyal"), AppDataDir.resolve(Map.of(), win, ""));
        assertEquals(Path.of("D:/Roam/Sinyal"), AppDataDir.resolve(Map.of("APPDATA", "D:/Roam"), win, ""));
        Properties mac = new Properties();
        mac.setProperty("os.name", "Mac OS X");
        mac.setProperty("user.home", "/Users/u");
        assertEquals(Path.of("/Users/u/Library/Application Support/Sinyal"), AppDataDir.resolve(Map.of(), mac, ""));
        assertEquals(Path.of("/home/u/.local/share/sinyal-replay"), AppDataDir.resolve(Map.of(), linux, "-replay"));
        linux.setProperty(AppDataDir.OVERRIDE_PROPERTY, "/custom");
        assertEquals(Path.of("/custom"), AppDataDir.resolve(Map.of(), linux, ""));
    }

    private static JsonObject json(int v) {
        JsonObject o = new JsonObject();
        o.addProperty("v", v);
        return o;
    }

    /** Loads a file that must not be touched, and tries to write it in every way a book can. */
    private static JsonFileStore assertLeftAlone(Path dir, FileOps ops, String content, String why) throws IOException {
        Path file = dir.resolve("x.json");
        Files.writeString(file, content);
        JsonFileStore s = store(dir, ops);
        LoadResult r = s.load();
        assertNull(r.data());
        assertTrue(r.note().contains("x.json") && r.note().contains(why), r.note());
        assertThrows(IOException.class, () -> s.save(json(1)));
        List<String> told = new ArrayList<>();
        s.saveLater(json(2), List.of(() -> told.add("saved")), e -> told.add("failed"));
        assertEquals(List.of("failed"), told, "never claimed as saved");
        assertEquals(content, Files.readString(file), "still in place and unchanged");
        assertEquals(0, asideCount(dir));
        return s;
    }

    /** CODE-03: newer is not damaged. */
    @Test
    void aFileOfANewerSinyalStaysWhereItIsAndIsNotWritten(@TempDir Path dir) throws IOException {
        for (String schema : new String[] {"2", "4294967297"}) {
            assertLeftAlone(dir, new NioFileOps(), "{\"schema\":" + schema + ",\"v\":7}", "newer Sinyal");
        }
    }

    /** CODE-04: a read error says nothing about the content. */
    @Test
    void aFileThatCannotBeReadIsNotTouchedUntilItCanBeRead(@TempDir Path dir) throws IOException {
        FlakyOps ops = new FlakyOps();
        ops.failReads = true;
        JsonFileStore s = assertLeftAlone(dir, ops, "{\"schema\":1,\"v\":7}", "could not be read");
        ops.failReads = false;
        assertEquals(7, s.load().data().get("v").getAsInt());
        s.save(json(8));
        assertEquals(8, s.load().data().get("v").getAsInt());
    }

    /** Neither "exists" nor "does not exist": no system can look up a name this long. */
    @Test
    void aFileNobodyCanLookUpIsNotCalledMissing(@TempDir Path dir) {
        JsonFileStore s = new JsonFileStore(dir.resolve("x".repeat(5000)), new NioFileOps(), CLOCK, 1);
        assertEquals(LoadResult.Status.PROTECTED, s.load().status());
    }

    @Test
    void aDamagedFileThatCannotBeMovedAsideIsNotOverwritten(@TempDir Path dir) throws IOException {
        FlakyOps ops = new FlakyOps();
        ops.failMoves = true;
        assertLeftAlone(dir, ops, "{ my only copy", "could not be moved aside");
    }

    /** The user may still ask for the file to go. Then nothing is left to protect. */
    @Test
    void anExplicitDeletionRemovesAProtectedFileAndSavingWorksAgain(@TempDir Path dir) throws IOException {
        JsonFileStore s = assertLeftAlone(dir, new NioFileOps(), "{\"schema\":2}", "newer Sinyal");
        List<String> told = new ArrayList<>();
        s.deleteLater(() -> told.add("deleted"), e -> told.add("failed"));
        assertEquals(List.of("deleted"), told);
        assertFalse(Files.exists(s.file()));
        s.save(json(3));
        assertEquals(3, s.load().data().get("v").getAsInt());
    }

    /** TEST-08: the real write fails at its last step, when the temporary file is already on disk. */
    @Test
    void aFailedMoveLeavesNoTemporaryFile(@TempDir Path dir) throws IOException {
        Path target = dir.resolve("f.json");
        Files.createDirectories(target.resolve("in-the-way"));
        assertThrows(IOException.class, () -> new NioFileOps().writeAtomically(target, new byte[] {1}));
        try (Stream<Path> s = Files.list(dir)) {
            assertEquals(List.of(target), s.toList());
        }
    }
}
