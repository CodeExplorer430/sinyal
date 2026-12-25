package io.github.codeexplorer430.sinyal.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.codeexplorer430.sinyal.net.TestPermissions;
import io.github.codeexplorer430.sinyal.storage.ErrorLog.Event;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** CODE-06: the error log says what broke and where, and nothing about whom or what. */
class ErrorLogTest {

    /** Everything Sinyal handles and must never write down. */
    private static final List<String> SENSITIVE = List.of("+639171234567", "09171234567", "Kumusta, tapos na ang lab",
            "https://10.0.0.2:8080/send?user=me", "10.0.0.2", "synthetic-secret-123", "AC" + "0".repeat(32), "My phone (LAN)",
            "/home/someone/private", "SINYAL_P_1A2B3C4D_AUTH_TOKEN", "Basic c3ludGhldGlj");

    @TempDir Path dir;

    /** Its text would reach a log that prints exceptions the usual way. */
    private static final class Talkative extends RuntimeException {
        private static final long serialVersionUID = 1L;

        Talkative(String message, Throwable cause) {
            super(message, cause);
        }

        @Override
        public String toString() {
            return "Talkative " + String.join(" ", SENSITIVE);
        }

        @Override
        public String getLocalizedMessage() {
            return String.join(" ", SENSITIVE);
        }
    }

    private static String all(Path dir) throws IOException {
        StringBuilder text = new StringBuilder();
        try (Stream<Path> files = Files.list(dir)) {
            for (Path file : files.filter(f -> f.getFileName().toString().startsWith("error")).toList()) {
                text.append(Files.readString(file));
            }
        }
        return text.toString();
    }

    @Test
    void itHoldsClassNamesAndPlacesButNoTextOfAnyException() throws Exception {
        Exception deepest = new IOException(String.join("\n", SENSITIVE));
        Exception cause = new IllegalStateException(String.join(" ", SENSITIVE), deepest);
        for (String text : SENSITIVE) {
            cause.addSuppressed(new IllegalArgumentException(text, new NumberFormatException(text)));
        }
        deepest.addSuppressed(cause); // a circle must end
        try (ErrorLog log = ErrorLog.open(dir).orElseThrow()) {
            log.record(Event.UNEXPECTED, new Talkative(SENSITIVE.get(0), cause));
            log.record(Event.START_FAILED, new Error());
        }
        String text = all(dir);
        for (String sensitive : SENSITIVE) {
            assertFalse(text.contains(sensitive), sensitive);
        }
        for (String part : List.of("unexpected error", "start failed", "[" + Thread.currentThread().getName() + "]", Talkative.class.getName(),
                "java.io.IOException", "java.lang.IllegalStateException", "java.lang.NumberFormatException",
                "ErrorLogTest.itHoldsClassNamesAndPlacesButNoTextOfAnyException(ErrorLogTest.java:", "java.lang.Error")) {
            assertTrue(text.contains(part), part + " in\n" + text);
        }
        assertTrue(text.matches("(?s)\\d{4}-\\d\\d-\\d\\dT\\d\\d:\\d\\d:\\d\\d.*"), text);
    }

    @Test
    void itStaysSmallPrivateAndInThreeFiles() throws Exception {
        Path odd = Files.createDirectory(dir.resolve("50% off %d %i (x)")); // Logback gives such signs a meaning in file names
        Files.writeString(odd.resolve("error.log"), "from an earlier start\n");
        TestPermissions.set(odd.resolve("error.log"), "rw-r--r--");
        Exception deep = new Exception();
        StackTraceElement[] frames = new StackTraceElement[5000];
        java.util.Arrays.fill(frames, new StackTraceElement("some.example.Klass", "method", "Klass.java", 1));
        deep.setStackTrace(frames);
        try (ErrorLog log = ErrorLog.open(odd).orElseThrow()) {
            log.record(Event.UNEXPECTED, new Error());
            assertTrue(Files.readString(odd.resolve("error.log")).startsWith("from an earlier start"), "kept over a restart");
            for (int i = 0; i < 400; i++) {
                log.record(Event.UNEXPECTED, deep);
            }
        }
        try (Stream<Path> files = Files.list(odd)) {
            List<Path> found = files.sorted().toList();
            assertEquals(List.of("error.1.log", "error.2.log", "error.log"), found.stream().map(f -> f.getFileName().toString()).toList());
            for (Path file : found) {
                assertTrue(Files.size(file) > 0 && Files.size(file) < 300 * 1024, file + ": " + Files.size(file));
                if (TestPermissions.POSIX) {
                    assertEquals("rw-------", PosixFilePermissions.toString(Files.getPosixFilePermissions(file)), file.toString());
                }
            }
        }
        if (TestPermissions.POSIX) {
            assertEquals("rwx------", PosixFilePermissions.toString(Files.getPosixFilePermissions(odd)));
        }
        try (Stream<Path> files = Files.list(dir)) {
            assertEquals(1, files.count(), "nothing beside the folder");
        }
    }

    @Test
    void nothingFromOutsideConfiguresItAndTheConsoleStaysQuiet() throws Exception {
        Path config = Files.writeString(dir.resolve("other.xml"), """
                <configuration debug="true"><appender name="F" class="ch.qos.logback.core.FileAppender"><file>%s</file>
                <encoder><pattern>%%msg</pattern></encoder></appender><root level="ALL"><appender-ref ref="F"/></root></configuration>
                """.formatted(dir.resolve("elsewhere.txt")));
        PrintStream out = System.out;
        PrintStream err = System.err;
        ByteArrayOutputStream console = new ByteArrayOutputStream();
        System.setProperty("logback.configurationFile", config.toString());
        try (PrintStream captured = new PrintStream(console)) {
            System.setOut(captured);
            System.setErr(captured);
            Path data = Files.createDirectory(dir.resolve("data"));
            try (ErrorLog log = ErrorLog.open(data).orElseThrow()) {
                log.record(Event.UNEXPECTED, new Error());
            }
            Path blocked = Files.createDirectory(dir.resolve("blocked"));
            Files.createDirectory(blocked.resolve("error.log")); // cannot be opened as a file
            assertTrue(ErrorLog.open(blocked).isEmpty());
            assertTrue(ErrorLog.open(config).isEmpty(), "not a folder");
        } finally {
            System.setOut(out);
            System.setErr(err);
            System.clearProperty("logback.configurationFile");
        }
        assertFalse(Files.exists(dir.resolve("elsewhere.txt")));
        assertEquals("", console.toString());
    }

    @Test
    void aLogThatCannotWriteDisturbsNobody() throws Exception {
        ErrorLog log = ErrorLog.open(dir).orElseThrow();
        Files.delete(dir.resolve("error.log"));
        Files.createDirectory(dir.resolve("error.1.log"));
        Files.writeString(dir.resolve("error.1.log").resolve("in the way"), "");
        Throwable broken = new RuntimeException() {
            private static final long serialVersionUID = 1L;

            @Override
            public StackTraceElement[] getStackTrace() {
                throw new IllegalStateException("broken");
            }
        };
        log.record(Event.UNEXPECTED, broken);
        for (int i = 0; i < 2000; i++) {
            log.record(Event.UNEXPECTED, new Error());
        }
        log.close();
        log.record(Event.UNEXPECTED, new Error());
        log.close();
    }

    /** One class writes, so one test can look at everything that is written. */
    @Test
    void noOtherClassLogsOrPrints() throws Exception {
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            for (Path file : files.filter(f -> f.toString().endsWith(".java")).toList()) {
                String name = file.getFileName().toString();
                String text = Files.readString(file);
                for (String word : new String[] {"org.slf4j", "ch.qos.logback", "java.util.logging", "System.getLogger", "System.Logger"}) {
                    assertTrue(!text.contains(word) || name.equals("ErrorLog.java") || name.equals("module-info.java"), file + " uses " + word);
                }
                for (String word : new String[] {"printStackTrace", "System.out", "System.err"}) {
                    assertTrue(!text.contains(word) || name.equals("UnexpectedErrors.java") && word.equals("System.err"), file + " uses " + word);
                }
            }
        }
    }
}
