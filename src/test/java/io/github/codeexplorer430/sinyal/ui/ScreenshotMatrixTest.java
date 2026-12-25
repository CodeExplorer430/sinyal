package io.github.codeexplorer430.sinyal.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.codeexplorer430.sinyal.config.Theme;
import java.nio.file.Files;
import java.nio.file.Path;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.scene.image.PixelReader;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Renders every screen in every theme at four window sizes with synthetic data into target/screenshots.
 * Display lane only. The files are evidence for design review, not golden images: checked are the size and that something is drawn.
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
        try (UiFixture ui = new UiFixture(data)) {
            ui.seed();
            for (int[] size : SIZES) {
                ui.show(size[0], size[1]);
                for (Theme theme : Theme.values()) {
                    ui.theme(theme);
                    for (Destination d : Destination.values()) {
                        ui.go(d);
                        shoot(ui, out.resolve(d.name().toLowerCase() + "-" + theme.name().toLowerCase() + "-"
                                + size[0] + "x" + size[1] + ".png"));
                    }
                }
            }
        }
    }

    static void shoot(UiFixture ui, Path file) throws Exception {
        Thread.sleep(120); // two pulses: a page that was just swapped in is still settling
        FxSupport.runFx(() -> { });
        FxSupport.runFx(() -> {
            ui.scene.getRoot().applyCss();
            ui.scene.getRoot().layout();
        });
        shoot(ui.scene, file);
    }

    /** Saves the scene as it is now, then checks the saved file: the size of the scene, and not one colour all over. */
    static void shoot(Scene scene, Path file) throws Exception {
        PngWriter.write(FxSupport.onFx(() -> scene.snapshot(null)), file);
        Image saved = new Image(file.toUri().toString());
        assertFalse(saved.isError(), file + " cannot be read: " + saved.getException());
        assertEquals(Math.ceil(scene.getWidth()) + " x " + Math.ceil(scene.getHeight()), saved.getWidth() + " x " + saved.getHeight(), file.toString());
        assertTrue(hasTwoColours(saved), file + " shows one colour and nothing else");
    }

    private static boolean hasTwoColours(Image image) {
        PixelReader pixels = image.getPixelReader();
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                if (pixels.getArgb(x, y) != pixels.getArgb(0, 0)) {
                    return true;
                }
            }
        }
        return false;
    }
}
