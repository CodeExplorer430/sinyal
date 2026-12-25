package io.github.codeexplorer430.sinyal.ui;

import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import javafx.application.Platform;
import org.junit.jupiter.api.Assumptions;

/**
 * Starts the real JavaFX toolkit once. Needs a display: with none, tests are skipped and
 * reported as skipped. Every suite that calls this carries {@code @Tag("display")}, so that
 * {@code verify.sh --no-display} leaves it out. With a display present, a startup failure is a failure.
 */
final class FxSupport {

    private static boolean started;

    private FxSupport() {
    }

    static void requireDisplay() {
        String os = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT);
        boolean linux = os.contains("linux");
        boolean hasDisplay = !linux || notEmpty(System.getenv("DISPLAY")) || notEmpty(System.getenv("WAYLAND_DISPLAY"));
        Assumptions.assumeTrue(hasDisplay, "No display available: JavaFX display lane skipped");
        synchronized (FxSupport.class) {
            if (!started) {
                CountDownLatch ready = new CountDownLatch(1);
                Platform.startup(ready::countDown);
                try {
                    if (!ready.await(20, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("JavaFX toolkit did not start");
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(e);
                }
                Platform.setImplicitExit(false);
                started = true;
            }
        }
    }

    static <T> T onFx(Callable<T> action) throws Exception {
        FutureTask<T> task = new FutureTask<>(action);
        Platform.runLater(task);
        return task.get(10, TimeUnit.SECONDS);
    }

    static void runFx(Runnable action) throws Exception {
        onFx(() -> {
            action.run();
            return null;
        });
    }

    static boolean waitFor(BooleanSupplier condition) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            if (onFx(condition::getAsBoolean)) {
                return true;
            }
            Thread.sleep(25);
        }
        return false;
    }

    private static boolean notEmpty(String value) {
        return value != null && !value.isBlank();
    }
}
