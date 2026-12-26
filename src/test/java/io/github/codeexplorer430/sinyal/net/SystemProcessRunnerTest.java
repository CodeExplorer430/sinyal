package io.github.codeexplorer430.sinyal.net;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The real runner against a tiny Java child on this JDK. Never Gammu, never a shell. */
class SystemProcessRunnerTest {

    private static final String CHILD = """
            public class Child {
                public static void main(String[] a) throws Exception {
                    switch (a[0]) {
                        case "echo" -> System.out.print(new String(System.in.readAllBytes(), "UTF-8") + "|" + System.getenv().size());
                        case "deaf" -> { System.in.close(); System.out.print("Written message with ID 1"); }
                        case "hang" -> { java.nio.file.Files.createFile(java.nio.file.Path.of(a[1])); Thread.sleep(60_000); }
                        default -> System.exit(7);
                    }
                }
            }
            """;

    @TempDir Path dir;

    private List<String> child(String... args) throws IOException {
        Path source = dir.resolve("Child.java");
        Files.writeString(source, CHILD);
        List<String> command = new java.util.ArrayList<>(List.of(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-Dfile.encoding=UTF-8", source.toString()));
        command.addAll(List.of(args));
        return command;
    }

    private static ProcessResult run(List<String> command, byte[] stdin, Duration timeout) throws IOException {
        return new SystemProcessRunner().run(command, Map.of(), stdin, timeout);
    }

    @Test
    void deliversTheBodyAndReportsTheExitCode() throws IOException {
        ProcessResult result = run(child("echo"), "Kumusta ñ".getBytes(StandardCharsets.UTF_8), Duration.ofSeconds(30));
        assertEquals(0, result.exitCode());
        assertTrue(result.output().startsWith("Kumusta ñ|"), result.output());
        assertTrue(result.inputDelivered());
        assertEquals(7, run(child("other"), new byte[0], Duration.ofSeconds(30)).exitCode());
    }

    @Test
    void aProgramThatNeverStartedIsToldApartFromOneThatDid() {
        assertThrows(ProcessRunner.NotStarted.class,
                () -> run(List.of(dir.resolve("missing").toString()), new byte[0], Duration.ofSeconds(5)));
    }

    @Test
    void inputTheProgramDidNotTakeIsReported() throws IOException {
        assertFalse(run(child("deaf"), new byte[4 * 1024 * 1024], Duration.ofSeconds(30)).inputDelivered());
    }

    private static Set<ProcessHandle> children() {
        return ProcessHandle.current().children().filter(ProcessHandle::isAlive).collect(Collectors.toSet());
    }

    /** The child sleeps for a minute, so one that was not killed is still there when this gives up. */
    private static void assertKilled(Set<ProcessHandle> before) throws InterruptedException {
        Set<ProcessHandle> left = children();
        for (int i = 0; i < 400 && !before.containsAll(left); i++) {
            Thread.sleep(50);
            left = children();
        }
        assertTrue(before.containsAll(left), "the program is still running");
    }

    @Test
    void aTimeoutKillsTheProgramAndIsNotAFailedStart() throws Exception {
        Set<ProcessHandle> before = children();
        assertThrows(ProcessRunner.TimedOut.class, () -> assertTimeoutPreemptively(Duration.ofSeconds(20),
                () -> run(child("hang", dir.resolve("a").toString()), new byte[0], Duration.ofMillis(300))));
        assertKilled(before);
    }

    @Test
    void anInterruptionAfterTheStartIsNotAFailedStart() throws Exception {
        Set<ProcessHandle> before = children();
        Path started = dir.resolve("started");
        AtomicReference<IOException> seen = new AtomicReference<>();
        List<String> command = child("hang", started.toString());
        Thread caller = new Thread(() -> seen.set(assertThrows(IOException.class,
                () -> run(command, new byte[0], Duration.ofSeconds(60)))));
        caller.start();
        for (int i = 0; i < 300 && !Files.exists(started); i++) {
            Thread.sleep(50);
        }
        assertTrue(Files.exists(started), "the child is running");
        caller.interrupt();
        caller.join(20_000);
        assertInstanceOf(IOException.class, seen.get());
        assertFalse(seen.get() instanceof ProcessRunner.NotStarted);
        assertKilled(before);
    }
}
