package io.github.codeexplorer430.sinyal.storage;

import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.encoder.PatternLayoutEncoder;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.util.LogbackMDCAdapter;
import ch.qos.logback.core.rolling.RollingFileAppender;
import ch.qos.logback.core.rolling.RollingPolicyBase;
import ch.qos.logback.core.rolling.RolloverFailure;
import ch.qos.logback.core.rolling.SizeBasedTriggeringPolicy;
import ch.qos.logback.core.util.Duration;
import ch.qos.logback.core.util.FileSize;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import org.slf4j.Logger;

/**
 * The only class that writes a log: three small files, error.log and two older ones, for unexpected errors (ADR 0022).
 * It writes the time, the thread, a fixed word, class names and places in the code. Never the text of an exception:
 * that can hold a number, a message, an address or a credential.
 *
 * <p>Set up here and nowhere else. The logger comes from a context of its own, so Logback never looks for a configuration
 * file, a system property or a service. Every failure of the log itself is swallowed. When it cannot start a new file it
 * stops for good, so that the last one cannot grow without limit.
 */
public final class ErrorLog implements AutoCloseable {

    /** The fixed words. */
    public enum Event {
        UNEXPECTED("unexpected error"),
        START_FAILED("start failed");

        private final String words;

        Event(String words) {
            this.words = words;
        }
    }

    public static final String NAME = "error.log";
    private static final int OLDER_FILES = 2;
    private static final int MAX_BYTES = 256 * 1024;
    private static final int MAX_FRAMES = 40; // of one exception; a stack overflow has a thousand
    private static final int MAX_EXCEPTIONS = 30; // of one entry: causes and suppressed ones

    private final LoggerContext context = new LoggerContext();
    private final Logger logger = context.getLogger("sinyal");
    private final Path file;
    private volatile boolean stopped;

    private ErrorLog(Path file) {
        this.file = file;
        context.setMDCAdapter(new LogbackMDCAdapter()); // a context without the usual start-up has none, and then writes nothing
        SizeBasedTriggeringPolicy<ILoggingEvent> size = new SizeBasedTriggeringPolicy<>();
        size.setContext(context);
        size.setMaxFileSize(new FileSize(MAX_BYTES));
        size.setCheckIncrement(Duration.buildByMilliseconds(0)); // otherwise it looks once a minute only
        PatternLayoutEncoder encoder = new PatternLayoutEncoder();
        encoder.setContext(context);
        encoder.setPattern("%d{\"yyyy-MM-dd'T'HH:mm:ss.SSSXXX\"} [%thread] %msg%n");
        PrivateFiles appender = new PrivateFiles();
        appender.setContext(context);
        appender.setFile(file.toString());
        Shift shift = new Shift();
        shift.setContext(context);
        shift.setParent(appender);
        appender.setRollingPolicy(shift);
        appender.setTriggeringPolicy(size);
        appender.setEncoder(encoder);
        size.start();
        encoder.start();
        shift.start();
        appender.start();
        if (!appender.isStarted()) {
            throw new IllegalStateException("The error log could not be opened.");
        }
        context.getLogger("sinyal").addAppender(appender);
    }

    /** @param dir a folder this process holds the lock of; empty when no log can be written there */
    public static Optional<ErrorLog> open(Path dir) {
        try {
            NioFileOps.restrictDirectory(dir);
            return Optional.of(new ErrorLog(dir.toAbsolutePath().resolve(NAME)));
        } catch (RuntimeException | LinkageError e) {
            return Optional.empty();
        }
    }

    /** Where the newest entries are. */
    public Path file() {
        return file;
    }

    /** True once the log has given up. */
    public boolean isStopped() {
        return stopped;
    }

    /** Never throws. Writes nothing when it has stopped. */
    public void record(Event event, Throwable error) {
        if (stopped) {
            return;
        }
        try {
            List<String> lines = new ArrayList<>(List.of(event.words));
            describe("", error, lines, Collections.newSetFromMap(new IdentityHashMap<>()));
            logger.error(String.join("\n", lines));
        } catch (RuntimeException | Error e) {
            // the log must not become a second problem
        }
    }

    private static void describe(String role, Throwable error, List<String> lines, Set<Throwable> seen) {
        if (error == null || seen.size() == MAX_EXCEPTIONS || !seen.add(error)) {
            return;
        }
        lines.add(role + error.getClass().getName());
        StackTraceElement[] frames = ask(error::getStackTrace, new StackTraceElement[0]);
        for (int i = 0; i < Math.min(frames.length, MAX_FRAMES); i++) {
            lines.add("\tat " + frames[i]);
        }
        if (frames.length > MAX_FRAMES) {
            lines.add("\t...");
        }
        describe("Caused by: ", ask(error::getCause, null), lines, seen);
        for (Throwable suppressed : error.getSuppressed()) {
            describe("Suppressed: ", suppressed, lines, seen);
        }
    }

    /** An exception may have methods of its own that fail. The rest of the entry is still worth writing. */
    private static <T> T ask(Supplier<T> question, T otherwise) {
        try {
            T answer = question.get();
            return answer == null ? otherwise : answer;
        } catch (RuntimeException | Error e) {
            return otherwise;
        }
    }

    private Path older(int n) {
        return n == 0 ? file : file.resolveSibling("error." + n + ".log");
    }

    @Override
    public void close() {
        context.stop();
    }

    /**
     * Every file is made with owner-only permissions before anything is written to it. Runs at the start and after each
     * change of files; when it fails, Logback has no file to write to.
     */
    private final class PrivateFiles extends RollingFileAppender<ILoggingEvent> {

        @Override
        public void openFile(String name) throws IOException {
            for (int n = 0; n <= OLDER_FILES; n++) {
                stopped |= Files.isSymbolicLink(older(n)); // it would lead to a file that is not ours
            }
            if (stopped) {
                throw new IOException("The error log has stopped.");
            }
            if (Files.notExists(file)) {
                Files.createFile(file);
            }
            NioFileOps.restrictFile(file);
            super.openFile(name);
        }
    }

    /** error.log becomes error.1.log, and so on. Logback's own policy would read a "%" in the folder's name as a pattern. */
    private final class Shift extends RollingPolicyBase {

        @Override
        public void rollover() {
            try {
                for (int n = OLDER_FILES; n > 0; n--) {
                    if (Files.exists(older(n - 1))) {
                        Files.move(older(n - 1), older(n), StandardCopyOption.REPLACE_EXISTING);
                    }
                }
            } catch (IOException e) {
                stopped = true;
                throw new RolloverFailure("The error log could not start a new file.");
            }
        }

        @Override
        public String getActiveFileName() {
            return file.toString();
        }
    }
}
