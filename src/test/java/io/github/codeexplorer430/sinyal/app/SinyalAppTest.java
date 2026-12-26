package io.github.codeexplorer430.sinyal.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.codeexplorer430.sinyal.storage.AppDataDir;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.control.ButtonType;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Button;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.stage.WindowEvent;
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

    /** Starts Sinyal, changes the window as the second argument says, says where it is and closes it as a user would. */
    static final class Visit {

        private Visit() {
        }

        public static void main(String[] args) {
            System.setProperty(AppDataDir.OVERRIDE_PROPERTY, args[0]);
            Thread visitor = new Thread(() -> {
                try {
                    while (true) {
                        Thread.sleep(300);
                        try {
                            Platform.runLater(() -> visit(args[1]));
                        } catch (IllegalStateException e) {
                            // the toolkit is not up yet
                        }
                    }
                } catch (InterruptedException e) {
                    // the end
                }
            });
            visitor.setDaemon(true);
            visitor.start();
            SinyalApp.main(args);
        }

        private static void visit(String change) {
            Stage stage = Window.getWindows().stream().filter(Stage.class::isInstance).map(Stage.class::cast).findFirst().orElse(null);
            if (stage == null || !stage.isShowing()) {
                return;
            }
            Button menu = (Button) stage.getScene().getRoot().lookup("#collapseButton");
            if (change.equals("move") && stage.getWidth() != 1111) {
                stage.setX(222);
                stage.setY(111);
                stage.setWidth(1111);
                stage.setHeight(777);
                menu.fire();
                return; // and look again when the system has done it
            }
            if (change.equals("maximize") && !stage.isMaximized()) {
                stage.setMaximized(true);
                return;
            }
            System.out.println("window: " + stage.getX() + " " + stage.getY() + " " + stage.getWidth() + " " + stage.getHeight() + " " + menu.getText());
            stage.fireEvent(new WindowEvent(stage, WindowEvent.WINDOW_CLOSE_REQUEST));
        }
    }

    /** UI-21 */
    @Test
    void theWindowOpensWhereItWasClosed(@TempDir Path dir) throws Exception {
        Path data = dir.resolve("data");
        String moved = run(0, dir, Visit.class, data.toString(), "move");
        assertTrue(moved.contains("window: 222.0 111.0 1111.0 777.0 Expand menu"), moved);
        String again = run(0, dir, Visit.class, data.toString(), "look");
        assertTrue(again.contains("window: 222.0 111.0 1111.0 777.0 Expand menu"), again);
        Path settings = data.resolve("settings.json");
        run(0, dir, Visit.class, data.toString(), "maximize");
        String saved = Files.readString(settings).replaceAll("\\s", "");
        assertTrue(saved.contains("\"x\":222.0,\"y\":111.0,\"width\":1111.0,\"height\":777.0,\"maximized\":true"), saved);
        Files.writeString(settings, saved.replace("\"maximized\":true", "\"maximized\":false"));
        Files.writeString(settings, Files.readString(settings).replaceAll("\"x\": ?222(\\.0)?", "\"x\":9000"));
        assertTrue(Files.readString(settings).contains("9000"));
        String gone = run(0, dir, Visit.class, data.toString(), "look");
        assertTrue(gone.contains(" 1040.0 720.0 Expand menu") && !gone.contains("9000"), gone);
    }

    @Test
    void aFailedStartEndsWithExitCodeOneAndTheHandlerIsInstalled(@TempDir Path dir) throws Exception {
        String text = run(1, dir, Probe.class);
        assertTrue(text.contains("message: Sinyal could not start"), text);
        assertTrue(text.contains("handler: UnexpectedErrors"), text);
    }

    /** @return what the program wrote */
    private static String run(int exitCode, Path dir, Class<?> main, String... arguments) throws Exception {
        String os = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT);
        org.junit.jupiter.api.Assumptions.assumeTrue(!os.contains("linux") || System.getenv("DISPLAY") != null
                || System.getenv("WAYLAND_DISPLAY") != null, "No display available");
        String modules = System.getProperty("jdk.module.path");
        String path = Path.of("target", "test-classes").toAbsolutePath() + File.pathSeparator
                + (modules == null ? System.getProperty("java.class.path") : modules);
        Path out = dir.resolve("out.txt");
        List<String> command = new ArrayList<>(List.of(Path.of(System.getProperty("java.home"), "bin", "java").toString(), "-cp", path,
                main.getName()));
        command.addAll(List.of(arguments));
        Process program = new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(out.toFile()).start();
        try {
            assertTrue(program.waitFor(180, TimeUnit.SECONDS), "still running");
        } finally {
            program.destroyForcibly();
        }
        String text = Files.readString(out);
        assertEquals(exitCode, program.exitValue(), text);
        return text;
    }
}
