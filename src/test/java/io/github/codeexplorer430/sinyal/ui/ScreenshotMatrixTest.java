package io.github.codeexplorer430.sinyal.ui;

import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.codeexplorer430.sinyal.config.Theme;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javafx.scene.SnapshotParameters;
import javafx.scene.image.WritableImage;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Renders every screen in every theme at four window sizes with synthetic data into target/screenshots.
 * Display lane only. The files are evidence for design review, not golden images.
 */
@Tag("display")
class ScreenshotMatrixTest {

    private static final int[][] SIZES = {{800, 600}, {1040, 720}, {1366, 768}, {1920, 1080}};

    @Test
    void renderMatrix(@TempDir Path data) throws Exception {
        Path out = Path.of("target", "screenshots");
        Files.createDirectories(out);
        try (var files = Files.list(out)) {
            for (Path p : (Iterable<Path>) files::iterator) {
                if (p.getFileName().toString().endsWith(".png") && !p.getFileName().toString().startsWith("state-")) { // states are another test's output
                    Files.delete(p);
                }
            }
        }
        int written = 0;
        try (UiFixture ui = new UiFixture(data)) {
            ui.seed();
            for (int[] size : SIZES) {
                ui.show(size[0], size[1]);
                for (Theme theme : Theme.values()) {
                    ui.theme(theme);
                    for (Destination d : Destination.values()) {
                        ui.go(d);
                        written += shoot(ui, out.resolve(d.name().toLowerCase() + "-" + theme.name().toLowerCase() + "-"
                                + size[0] + "x" + size[1] + ".png"));
                    }
                }
            }
        }
        assertTrue(written == SIZES.length * Theme.values().length * Destination.values().length, "wrote " + written);
    }

    static int shoot(UiFixture ui, Path file) throws Exception {
        Thread.sleep(120); // two pulses: a page that was just swapped in is still settling
        FxSupport.runFx(() -> { });
        WritableImage image = FxSupport.onFx(() -> {
            ui.scene.getRoot().applyCss();
            ui.scene.getRoot().layout();
            return ui.scene.snapshot(null);
        });
        try {
            PngWriter.write(image, file);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        return Files.size(file) > 1000 ? 1 : 0;
    }

    @SuppressWarnings("unused")
    private static SnapshotParameters unused() {
        return new SnapshotParameters();
    }
}
