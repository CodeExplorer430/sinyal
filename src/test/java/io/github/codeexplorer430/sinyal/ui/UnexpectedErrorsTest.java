package io.github.codeexplorer430.sinyal.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.codeexplorer430.sinyal.app.SinyalApp;
import io.github.codeexplorer430.sinyal.config.BuildInfo;
import io.github.codeexplorer430.sinyal.storage.AppDataDir;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.DialogPane;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** CODE-06: an error nobody expected gives one plain message and a line in the log, and Sinyal goes on. */
@Tag("display")
class UnexpectedErrorsTest {

    private static final String SECRET = "+639171234567 synthetic-secret-123";

    /** Remembers what was shown; {@code whileOpen} runs while it is on screen. */
    private static final class Messages implements Dialogs {
        final List<String> asked = new ArrayList<>();
        Runnable whileOpen = () -> { };

        @Override
        public boolean confirm(Node anchor, String title, String message, String actionLabel) {
            throw new AssertionError("nothing to ask");
        }

        @Override
        public int choose(Node anchor, String title, String message, String... actions) {
            throw new AssertionError("nothing to ask");
        }

        @Override
        public boolean confirmMasked(Node anchor, String title, String message, String actionLabel, String masked, String full) {
            throw new AssertionError("nothing to ask");
        }

        @Override
        public void inform(Node anchor, String title, String message) {
            asked.add(title + " | " + message);
            whileOpen.run();
        }

        @Override
        public java.util.Optional<Path> saveFile(Node anchor, String title, String suggestedName) {
            throw new AssertionError("nothing to save");
        }

        @Override
        public void openFolder(Path folder, Runnable onFailure) {
            throw new AssertionError("nothing to open");
        }
    }

    @TempDir Path data;
    private final Messages dialogs = new Messages();
    private Thread.UncaughtExceptionHandler before;

    @BeforeEach
    void start() {
        FxSupport.requireDisplay();
        before = Thread.getDefaultUncaughtExceptionHandler();
    }

    @AfterEach
    void restore() {
        Thread.setDefaultUncaughtExceptionHandler(before);
    }

    private UnexpectedErrors install(Dialogs dialogs, Duration quiet) {
        UnexpectedErrors errors = new UnexpectedErrors(dialogs, quiet);
        Thread.setDefaultUncaughtExceptionHandler(errors);
        return errors;
    }

    private AppContext context(UnexpectedErrors errors) throws Exception {
        return FxSupport.onFx(() -> AppContext.create(new BuildInfo(false, "simulation", "test"), data, n -> null, dialogs, errors));
    }

    private static void throwOnFx() throws Exception {
        Platform.runLater(() -> {
            throw new IllegalStateException(SECRET);
        });
        settle();
    }

    /** The message comes one turn after the error. */
    private static void settle() throws Exception {
        FxSupport.runFx(() -> { });
        FxSupport.runFx(() -> { });
    }

    private static void throwOnAnotherThread() throws Exception {
        Thread thread = new Thread(() -> {
            throw new IllegalArgumentException(SECRET);
        }, "some-thread");
        thread.start();
        thread.join();
        settle();
    }

    /** What {@code action} wrote to standard error. */
    private static String console(java.util.concurrent.Callable<Void> action) throws Exception {
        java.io.PrintStream real = System.err;
        var text = new java.io.ByteArrayOutputStream();
        try (var captured = new java.io.PrintStream(text)) {
            System.setErr(captured);
            action.call();
        } finally {
            System.setErr(real);
        }
        return text.toString();
    }

    /** Linux only: whether this process still has the log open. */
    private boolean logIsOpen() throws Exception {
        Path descriptors = Path.of("/proc/self/fd");
        if (!Files.isDirectory(descriptors)) {
            return false;
        }
        try (var all = Files.list(descriptors)) {
            return all.anyMatch(fd -> {
                try {
                    return Files.readSymbolicLink(fd).equals(data.toRealPath().resolve("error.log"));
                } catch (java.io.IOException e) {
                    return false; // closed meanwhile
                }
            });
        }
    }

    private String log() throws Exception {
        return Files.readString(data.resolve("error.log"));
    }

    @Test
    void errorsOnAnyThreadGiveAMessageAndALineInTheLog() throws Exception {
        try (AppContext context = context(install(dialogs, Duration.ZERO))) {
            assertEquals("", log(), "nothing to say yet");
            throwOnFx();
            assertEquals(1, dialogs.asked.size());
            throwOnAnotherThread();
            assertEquals(2, dialogs.asked.size());
            String shown = dialogs.asked.toString();
            assertTrue(shown.contains("Something went wrong") && shown.contains(data.resolve("error.log").toString()), shown);
            assertFalse(shown.contains("6391") || shown.contains("synthetic") || shown.contains("Exception"), shown);
            assertTrue(log().contains("[JavaFX Application Thread] unexpected error\njava.lang.IllegalStateException\n"), log());
            assertTrue(log().contains("[some-thread] unexpected error\njava.lang.IllegalArgumentException\n"), log());
            assertFalse(log().contains("6391") || log().contains("synthetic"), log());
            FxSupport.runFx(() -> context.recipientProperty().set("still working"));
        }
        assertFalse(logIsOpen(), "the file is given back");
        String closed = log();
        throwOnFx();
        assertEquals(closed, log(), "nothing is written once the folder is handed over");
    }

    @Test
    void oneMessageAtATimeAndAPauseAfterIt() throws Exception {
        try (AppContext context = context(install(dialogs, Duration.ofMinutes(1)))) {
            assertEquals(data.toString(), context.dataLocation());
            var closed = new java.util.concurrent.atomic.AtomicBoolean();
            dialogs.whileOpen = () -> {
                dialogs.whileOpen = () -> { };
                Object end = new Object();
                Platform.runLater(() -> {
                    throw new IllegalStateException(SECRET); // while the message is on screen
                });
                // Two turns later, so that a second message would have its turn while this one is open.
                Platform.runLater(() -> Platform.runLater(() -> Platform.exitNestedEventLoop(end, null)));
                Platform.enterNestedEventLoop(end);
                closed.set(true);
            };
            throwOnFx();
            assertTrue(FxSupport.waitFor(closed::get));
            assertEquals(1, dialogs.asked.size(), "while it was open");
            throwOnAnotherThread(); // right after it was closed
            assertEquals(1, dialogs.asked.size(), dialogs.asked.toString());
            assertEquals(3, log().split("unexpected error", -1).length - 1, "the log has them all");
        }
    }

    @Test
    void aMessageThatCannotBeShownEndsThere() throws Exception {
        dialogs.whileOpen = () -> {
            throw new IllegalStateException("cannot show");
        };
        try (AppContext context = context(install(dialogs, Duration.ZERO))) {
            assertEquals(data.toString(), context.dataLocation());
            throwOnFx();
            settle();
            assertEquals(1, dialogs.asked.size(), "no loop");
            assertEquals(2, log().split("unexpected error", -1).length - 1, "the error, and the one of the message");
            throwOnFx();
            assertEquals(2, dialogs.asked.size(), "the next error gets its own try");
        }
    }

    @Test
    void aWindowWithoutTheFolderWritesNoLogAndSaysSo() throws Exception {
        try (AppContext first = context(new UnexpectedErrors())) {
            assertEquals(data.toString(), first.dataLocation());
            try (AppContext second = context(install(dialogs, Duration.ZERO))) {
                assertTrue(second.dataLocation().startsWith("none"));
                String console = console(() -> {
                    throwOnFx();
                    throwOnAnotherThread();
                    return null;
                });
                assertTrue(dialogs.asked.get(0).contains("No details were saved"), dialogs.asked.toString());
                assertEquals("", log());
                assertTrue(console.contains("java.lang.IllegalStateException") && console.contains("java.lang.IllegalArgumentException"), console);
                assertFalse(console.contains("6391") || console.contains("synthetic"), console);
            }
        }
    }

    @Test
    void aLogThatStoppedIsNotPromisedAndLeavesTheClassNameOnTheConsole() throws Exception {
        Files.createDirectory(data.resolve("error.2.log"));
        Files.writeString(data.resolve("error.2.log").resolve("in the way"), "");
        Files.writeString(data.resolve("error.1.log"), "older");
        Files.writeString(data.resolve("error.log"), "x".repeat(256 * 1024));
        try (AppContext context = context(install(dialogs, Duration.ZERO))) {
            assertEquals(data.toString(), context.dataLocation());
            String console = console(() -> {
                throwOnFx();
                return null;
            });
            assertTrue(console.contains("java.lang.IllegalStateException"), console);
            assertTrue(dialogs.asked.get(0).contains("No details were saved"), dialogs.asked.toString());
        }
        assertEquals(256 * 1024, Files.size(data.resolve("error.log")));
    }

    @Test
    void aFailingStartShowsAReasonInAWindow() throws Exception {
        String old = System.getProperty(AppDataDir.OVERRIDE_PROPERTY);
        System.setProperty(AppDataDir.OVERRIDE_PROPERTY, "not\0possible");
        CountDownLatch ended = new CountDownLatch(1);
        try {
            Platform.runLater(() -> {
                new SinyalApp().start(new Stage());
                ended.countDown();
            });
            assertTrue(FxSupport.waitFor(() -> InteractionFlowTest.showingDialog() != null), "no window");
            FxSupport.runFx(() -> {
                DialogPane pane = InteractionFlowTest.showingDialog();
                assertEquals("Sinyal could not start", pane.getHeaderText());
                assertTrue(pane.getContentText().contains("name of the data folder"), pane.getContentText());
                InteractionFlowTest.button(pane, ButtonData.OK_DONE).fire();
            });
            assertTrue(ended.await(20, TimeUnit.SECONDS));
        } finally {
            if (old == null) {
                System.clearProperty(AppDataDir.OVERRIDE_PROPERTY);
            } else {
                System.setProperty(AppDataDir.OVERRIDE_PROPERTY, old);
            }
        }
    }
}
