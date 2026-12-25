package io.github.codeexplorer430.sinyal.ui;

import io.github.codeexplorer430.sinyal.storage.ErrorLog;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicBoolean;
import javafx.application.Platform;
import javafx.scene.Group;
import javafx.scene.Node;

/**
 * What nobody caught, on any thread: one line in the log and one plain message, then Sinyal goes on (ADR 0022).
 * At most one message is open at a time, and none follows right after it, so an error that repeats cannot lock the user in.
 */
public final class UnexpectedErrors implements Thread.UncaughtExceptionHandler {

    private final Dialogs dialogs;
    private final long quietNanos;
    private final AtomicBoolean busy = new AtomicBoolean();
    private volatile ErrorLog log;
    private volatile Path logFile;
    private Node anchor;
    /** FX thread only: no message before this moment of {@link System#nanoTime}. */
    private long quietUntil = System.nanoTime();

    public UnexpectedErrors() {
        this(new FxDialogs(), Duration.ofSeconds(10));
    }

    UnexpectedErrors(Dialogs dialogs, Duration quiet) {
        this.dialogs = dialogs;
        this.quietNanos = quiet.toNanos();
    }

    /** From now on messages belong to this window. */
    public void attach(Node root) {
        anchor = root;
    }

    /** Call only while this process holds the lock of the folder. */
    void openLog(Path dir) {
        log = ErrorLog.open(dir).orElse(null);
        logFile = log == null ? null : dir.toAbsolutePath().resolve(ErrorLog.NAME);
    }

    void closeLog() {
        ErrorLog open = log;
        log = null;
        logFile = null;
        if (open != null) {
            open.close();
        }
    }

    private void record(ErrorLog.Event event, Throwable error) {
        ErrorLog open = log;
        if (open != null) {
            open.record(event, error);
        }
    }

    @Override
    public void uncaughtException(Thread thread, Throwable error) {
        record(ErrorLog.Event.UNEXPECTED, error);
        if (!busy.compareAndSet(false, true)) {
            return;
        }
        try {
            Platform.runLater(this::show);
        } catch (IllegalStateException e) { // no window yet, or not possible: the console is all there is
            busy.set(false);
            System.err.println("Sinyal stopped because of an unexpected error: " + error.getClass().getName());
        }
    }

    private void show() {
        if (System.nanoTime() - quietUntil < 0) {
            busy.set(false);
            return;
        }
        try {
            dialogs.inform(anchor(), "Something went wrong", "Sinyal ran into an error it did not expect. What you did last may not "
                    + "have worked. If you were sending a message, look into History and at your provider before you send it "
                    + "again.\n\nSinyal keeps running. If it behaves strangely, close it and start it again.\n\n" + details());
        } catch (RuntimeException | Error e) {
            record(ErrorLog.Event.UNEXPECTED, e); // and nothing more: a message about the message could go on for ever
        } finally {
            quietUntil = System.nanoTime() + quietNanos;
            busy.set(false);
        }
    }

    /** Instead of vanishing: says why there is no main window. Returns when the message is closed. */
    public void startFailed(Throwable error) {
        record(ErrorLog.Event.START_FAILED, error);
        dialogs.inform(anchor(), "Sinyal could not start", (error instanceof InvalidPathException
                ? "The name of the data folder cannot be used on this system. Check the folder given to Sinyal at the start: --data-dir, "
                        + "or the variable XDG_DATA_HOME (Linux) or APPDATA (Windows)."
                : "Something unexpected went wrong. Start Sinyal again. If it happens every time, move the files in its data folder "
                        + "to another place and try once more; do not delete them.")
                + " Nothing was sent.\n\n" + details());
    }

    private Node anchor() {
        return anchor == null ? new Group() : anchor;
    }

    private String details() {
        Path file = logFile;
        return file == null ? "No details were saved, because this window writes no log."
                : "The place in the program is noted in " + file + ", without numbers, texts or credentials.";
    }
}
