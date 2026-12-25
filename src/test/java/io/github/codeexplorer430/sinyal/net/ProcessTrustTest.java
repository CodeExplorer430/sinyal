package io.github.codeexplorer430.sinyal.net;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Real temp files, no real program is ever run except the harmless `env` in the scrubbing test. */
class ProcessTrustTest {

    @TempDir Path dir;
    private Path bin;
    private Path exe;
    private Path cfg;
    private ProcessTrust trust;

    @BeforeEach
    void files() throws IOException {
        TestPermissions.set(dir, "rwx------");
        bin = Files.createDirectory(dir.resolve("bin"));
        TestPermissions.set(bin, "rwx------");
        exe = bin.resolve("inject");
        write(exe, "#!/bin/sh\n", "rwx------");
        cfg = dir.resolve("smsdrc");
        write(cfg, "[smsd]\n", "rw-------");
        trust = new ProcessTrust(() -> bin.toString());
    }

    private static void write(Path file, String text, String perms) throws IOException {
        Files.writeString(file, text);
        TestPermissions.set(file, perms);
    }

    @Test
    void approvesTheCanonicalFilesAndVerifiesThemAgain() throws Exception {
        var resolved = trust.approve("p-1", exe.toString(), cfg.toString());
        assertEquals(exe.toRealPath(), resolved.executable());
        assertEquals(cfg.toRealPath(), resolved.config());
        assertEquals(resolved, trust.verify("p-1", exe.toString(), cfg.toString()));
        assertTrue(trust.isApproved("p-1", exe.toString(), cfg.toString()));
    }

    @Test
    void aBareNameIsFoundOnPathOnceAndShown() throws Exception {
        var resolved = trust.approve("p-1", "inject", "");
        assertEquals(exe.toRealPath(), resolved.executable());
        assertEquals(null, resolved.config());
        assertThrows(ProcessTrust.Untrusted.class, () -> trust.approve("p-1", "missing-command", ""));
    }

    @Test
    void nothingIsApprovedByDefaultAndProfilesDoNotShareApprovals() throws Exception {
        assertThrows(ProcessTrust.Untrusted.class, () -> trust.verify("p-1", exe.toString(), ""));
        trust.approve("p-1", exe.toString(), "");
        assertThrows(ProcessTrust.Untrusted.class, () -> trust.verify("p-2", exe.toString(), ""));
        trust.revoke("p-1");
        assertFalse(trust.isApproved("p-1", exe.toString(), ""));
    }

    @Test
    void editedSettingsNeedANewApprovalEvenIfTheyPointAtTheSameFile() throws Exception {
        trust.approve("p-1", exe.toString(), cfg.toString());
        assertThrows(ProcessTrust.Untrusted.class, () -> trust.verify("p-1", "inject", cfg.toString()));
        assertThrows(ProcessTrust.Untrusted.class, () -> trust.verify("p-1", exe.toString(), ""));
    }

    @Test
    void changedContentMissingFileAndRetargetedSymlinkAllFailClosed() throws Exception {
        trust.approve("p-1", exe.toString(), cfg.toString());
        write(exe, "#!/bin/sh\necho changed\n", "rwx------");
        assertThrows(ProcessTrust.Untrusted.class, () -> trust.verify("p-1", exe.toString(), cfg.toString()));

        write(exe, "#!/bin/sh\n", "rwx------");
        trust.approve("p-1", exe.toString(), cfg.toString());
        Files.delete(cfg);
        assertThrows(ProcessTrust.Untrusted.class, () -> trust.verify("p-1", exe.toString(), cfg.toString()));

        write(cfg, "[smsd]\n", "rw-------");
        Path linkExe = dir.resolve("link-inject");
        Files.createSymbolicLink(linkExe, exe);
        trust.approve("p-2", linkExe.toString(), "");
        Path evil = bin.resolve("evil");
        write(evil, "#!/bin/sh\n", "rwx------");
        Files.delete(linkExe);
        Files.createSymbolicLink(linkExe, evil);
        assertThrows(ProcessTrust.Untrusted.class, () -> trust.verify("p-2", linkExe.toString(), ""), "link now points elsewhere");
    }

    /** TEST-07: size and time are easy to fake, so the content decides, for the program and for its config. */
    @Test
    void anotherContentOfTheSameSizeAndTimeEndsTheApproval() throws Exception {
        for (Path file : List.of(exe, cfg)) {
            trust.approve("p-1", exe.toString(), cfg.toString());
            var time = Files.getLastModifiedTime(file);
            String before = Files.readString(file);
            Files.writeString(file, "X" + before.substring(1));
            Files.setLastModifiedTime(file, time);
            assertThrows(ProcessTrust.Untrusted.class, () -> trust.verify("p-1", exe.toString(), cfg.toString()), file.getFileName().toString());
            Files.writeString(file, before);
            Files.setLastModifiedTime(file, time);
            trust.verify("p-1", exe.toString(), cfg.toString()); // proof that nothing else had changed
        }
    }

    /** TEST-07 */
    @Test
    void aConfigAboveOneMegabyteIsNotRead() throws Exception {
        try (var channel = java.nio.channels.FileChannel.open(cfg, java.nio.file.StandardOpenOption.WRITE)) {
            channel.write(java.nio.ByteBuffer.wrap(new byte[] {'#'}), 1024 * 1024); // one byte over
        }
        var e = assertThrows(ProcessTrust.Untrusted.class, () -> trust.approve("p-1", exe.toString(), cfg.toString()));
        assertTrue(e.getMessage().contains("larger"), e.getMessage());
        trust.approve("p-1", exe.toString(), "");
    }

    @Test
    void refusesUnsafePermissionsRelativePathsAndNonFiles() throws Exception {
        if (TestPermissions.POSIX) {
            write(cfg, "[smsd]\n", "rw-rw-rw-");
            assertThrows(ProcessTrust.Untrusted.class, () -> trust.approve("p-1", exe.toString(), cfg.toString()), "world-writable config");
            write(cfg, "[smsd]\n", "rw-rw----");
            assertThrows(ProcessTrust.Untrusted.class, () -> trust.approve("p-1", exe.toString(), cfg.toString()), "group-writable config");
            write(cfg, "[smsd]\n", "rw-------");
            write(exe, "#!/bin/sh\n", "rwxrwx---");
            assertThrows(ProcessTrust.Untrusted.class, () -> trust.approve("p-1", exe.toString(), ""), "group-writable command");
            write(exe, "#!/bin/sh\n", "rwx------");
            TestPermissions.set(bin, "rwxrwxrwx");
            assertThrows(ProcessTrust.Untrusted.class, () -> trust.approve("p-1", exe.toString(), ""), "writable folder");
            TestPermissions.set(bin, "rwx------");
        }
        assertThrows(ProcessTrust.Untrusted.class, () -> trust.approve("p-1", "bin/inject", ""), "relative path");
        assertThrows(ProcessTrust.Untrusted.class, () -> trust.approve("p-1", exe.toString(), "smsdrc"), "relative config");
        assertThrows(ProcessTrust.Untrusted.class, () -> trust.approve("p-1", bin.toString(), ""), "a directory");
        assertThrows(ProcessTrust.Untrusted.class, () -> trust.approve("p-1", exe + "\u0000x", ""), "control characters");
        assertThrows(ProcessTrust.Untrusted.class, () -> trust.approve("p-1", "", ""), "empty");
        if (TestPermissions.POSIX) { // on Windows every readable file counts as executable
            write(exe, "#!/bin/sh\n", "rw-------");
            assertThrows(ProcessTrust.Untrusted.class, () -> trust.approve("p-1", exe.toString(), ""), "not executable");
        }
    }

    /** B2-10: a zip file system really cannot name an owner, a missing file cannot be read, and the third path is denied. */
    @Test
    void aConfigWhoseOwnerCannotBeVerifiedIsRefused() throws Exception {
        Path noOwners = dir.resolve("no-owners.zip");
        try (FileSystem zip = FileSystems.newFileSystem(noOwners, Map.of("create", "true"))) {
            Path inZip = Files.writeString(zip.getPath("/smsdrc"), "[smsd]\n");
            assertThrows(UnsupportedOperationException.class, () -> Files.getOwner(inZip), "the case this test needs");
            assertOwnerNotVerified(inZip);
        }
        assertOwnerNotVerified(dir.resolve("missing"));
        assertOwnerNotVerified((Path) Proxy.newProxyInstance(Path.class.getClassLoader(), new Class<?>[] {Path.class},
                (proxy, method, args) -> {
                    throw new SecurityException("denied");
                }));
    }

    private static void assertOwnerNotVerified(Path config) {
        var e = assertThrows(ProcessTrust.Untrusted.class, () -> ProcessTrust.requireOwner(config));
        assertEquals("The config owner could not be verified.", e.getMessage());
    }

    @Test
    void anExplicitConfigIsRefusedWhenTheAccountIsNotItsOwnerOrIsUnknown() throws Exception {
        trust.approve("p-1", exe.toString(), cfg.toString());
        String account = System.getProperty("user.name");
        try {
            System.setProperty("user.name", "sinyal-no-such-account");
            assertThrows(ProcessTrust.Untrusted.class, () -> trust.approve("p-2", exe.toString(), cfg.toString()));
            assertThrows(ProcessTrust.Untrusted.class, () -> trust.verify("p-1", exe.toString(), cfg.toString()), "checked at every use");
            assertFalse(trust.isApproved("p-2", exe.toString(), cfg.toString()));
            trust.approve("p-3", exe.toString(), ""); // no config, no owner to check
        } finally {
            System.setProperty("user.name", account);
        }
        trust.verify("p-1", exe.toString(), cfg.toString());
    }

    @Test
    void messagesNameNoPathsAndToStringRedacts() {
        var e = assertThrows(ProcessTrust.Untrusted.class, () -> trust.approve("p-1", dir.resolve("nope").toString(), ""));
        assertFalse(e.getMessage().contains(dir.toString()));
        assertFalse(trust.toString().contains(dir.toString()));
    }

    @Test
    void theRealRunnerHandsTheChildOnlyTheVariablesItWasGiven() throws Exception {
        List<String> printEnvironment = TestPermissions.POSIX ? List.of("/usr/bin/env")
                : List.of(System.getenv("SystemRoot") + "\\System32\\cmd.exe", "/c", "set");
        ProcessResult result = new SystemProcessRunner().run(printEnvironment, Map.of("LC_ALL", "C.UTF-8"),
                new byte[0], Duration.ofSeconds(5));
        assertEquals(0, result.exitCode());
        List<String> seen = result.output().strip().lines().toList();
        if (TestPermissions.POSIX) {
            assertEquals(List.of("LC_ALL=C.UTF-8"), seen, "no HOME, PATH, tokens or anything else inherited");
        } else { // Windows and cmd.exe always add a few of their own, such as SystemRoot and PROMPT
            assertTrue(seen.contains("LC_ALL=C.UTF-8"), "the given variable arrives");
            assertTrue(seen.stream().noneMatch(line -> line.matches("(?i)(PATH|TEMP|APPDATA|USERPROFILE|USERNAME|JAVA_HOME)=.*")),
                    "nothing of the user's is inherited");
        }
    }
}
