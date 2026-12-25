package io.github.codeexplorer430.sinyal.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.codeexplorer430.sinyal.storage.AppDataDir;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.control.ButtonType;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Button;
import javafx.stage.Window;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** CODE-06: what only a whole program shows, so {@code main} runs in a Java of its own. */
@Tag("display")
class SinyalAppTest {

    /** Starts Sinyal with a data folder that no system allows, and closes the message about it. */
    static final class Probe {

        private Probe() {
        }

        public static void main(String[] args) {
            System.setProperty(AppDataDir.OVERRIDE_PROPERTY, "not\0possible");
            Thread closer = new Thread(() -> {
                while (true) {
                    try {
                        Thread.sleep(100);
                        Platform.runLater(Probe::closeMessage);
                    } catch (IllegalStateException e) {
                        // the toolkit is not up yet
                    } catch (InterruptedException e) {
                        return;
                    }
                }
            });
            closer.setDaemon(true);
            closer.start();
            SinyalApp.main(args);
        }

        private static void closeMessage() {
            for (Window window : List.copyOf(Window.getWindows())) {
                if (window.isShowing() && window.getScene().getRoot() instanceof DialogPane pane) {
                    var handler = Thread.getDefaultUncaughtExceptionHandler();
                    System.out.println("message: " + pane.getHeaderText());
                    System.out.println("handler: " + (handler == null ? "none" : handler.getClass().getSimpleName()));
                    ((Button) pane.lookupButton(ButtonType.OK)).fire();
                }
            }
        }
    }

    @Test
    void aFailedStartEndsWithExitCodeOneAndTheHandlerIsInstalled(@TempDir Path dir) throws Exception {
        String os = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT);
        org.junit.jupiter.api.Assumptions.assumeTrue(!os.contains("linux") || System.getenv("DISPLAY") != null
                || System.getenv("WAYLAND_DISPLAY") != null, "No display available");
        String modules = System.getProperty("jdk.module.path");
        String path = Path.of("target", "test-classes").toAbsolutePath() + File.pathSeparator
                + (modules == null ? System.getProperty("java.class.path") : modules);
        Path out = dir.resolve("out.txt");
        Process program = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(), "-cp", path,
                Probe.class.getName()).redirectErrorStream(true).redirectOutput(out.toFile()).start();
        try {
            assertTrue(program.waitFor(60, TimeUnit.SECONDS), "still running");
        } finally {
            program.destroyForcibly();
        }
        String text = Files.readString(out);
        assertTrue(text.contains("message: Sinyal could not start"), text);
        assertTrue(text.contains("handler: UnexpectedErrors"), text);
        assertEquals(1, program.exitValue(), text);
    }
}
