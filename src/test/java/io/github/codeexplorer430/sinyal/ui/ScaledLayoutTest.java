package io.github.codeexplorer430.sinyal.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.codeexplorer430.sinyal.config.Theme;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javafx.scene.Node;
import javafx.scene.control.Labeled;
import javafx.scene.text.Text;
import javafx.stage.Screen;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Real display scaling (125, 150, 200 percent), not the app's large-text option. The surefire executions in the
 * maintained profile start a fresh JVM with {@code -Dglass.gtk.uiScale=...} and {@code -Dsinyal.scale=<percent>};
 * the default execution excludes this class. It checks that the toolkit really runs at that scale, that no
 * control, table cell or wrapping label truncates its text on any screen, and writes screenshots for review.
 */
class ScaledLayoutTest {

    private static final int[][] SIZES = {{800, 600}, {1040, 720}};

    @Test
    void screensKeepTheirTextWholeAtTheRequestedScale(@TempDir Path data) throws Exception {
        int percent = Integer.parseInt(System.getProperty("sinyal.scale", "100"));
        Path out = Path.of("target", "screenshots-scaled", String.valueOf(percent));
        Files.createDirectories(out);
        List<String> truncated = new ArrayList<>();
        try (UiFixture ui = new UiFixture(data)) {
            ui.seed();
            for (int[] size : SIZES) {
                ui.show(size[0], size[1]);
                FxSupport.runFx(() -> {
                    Stage stage = new Stage();
                    stage.setScene(ui.scene);
                    stage.show();
                });
                double scale = FxSupport.onFx(() -> Screen.getPrimary().getOutputScaleX());
                assertEquals(percent / 100.0, scale, 0.01, "the toolkit is not running at the requested scale");
                System.out.println("observed display scale: " + Math.round(scale * 100) + "%"); // read by scripts/check-reports.py
                for (Theme theme : new Theme[] {Theme.LIGHT, Theme.CLASSIC}) {
                    ui.theme(theme);
                    for (Destination d : Destination.values()) {
                        ui.go(d);
                        Thread.sleep(200); // let two pulses run: a page just swapped in is still being laid out
                        FxSupport.runFx(() -> { });
                        truncated.addAll(FxSupport.onFx(() -> truncatedTexts(ui.scene.getRoot(), d + "@" + size[0] + "x" + size[1])));
                        assertTrue(ScreenshotMatrixTest.shoot(ui, out.resolve(d.name().toLowerCase() + "-" + theme.name().toLowerCase()
                                + "-" + size[0] + "x" + size[1] + ".png")) == 1);
                    }
                }
                FxSupport.runFx(() -> ui.scene.getWindow().hide());
            }
        }
        assertTrue(truncated.isEmpty(), "truncated text at " + percent + "%: " + truncated);
    }

    static List<String> truncatedTexts(Node root, String where) {
        root.applyCss();
        ((javafx.scene.Parent) root).layout();
        List<String> found = new ArrayList<>();
        for (Node n : root.lookupAll("*")) {
            if (n instanceof Labeled labeled && shown(n) && labeled.getText() != null && !labeled.getText().isEmpty()
                    && n.getLayoutBounds().getWidth() > 0 && n.localToScene(n.getBoundsInLocal()) != null) {
                Node text = labeled.lookup(".text");
                if (text instanceof Text t && !t.getText().equals(labeled.getText())
                        && t.getText().endsWith(labeled.getEllipsisString())) {
                    found.add(where + ": " + labeled.getText() + " [" + labeled.getStyleClass() + " in " + labeled.getParent().getStyleClass()
                            + ", width " + Math.round(labeled.getWidth()) + ", pref " + Math.round(labeled.prefWidth(-1)) + "]");
                }
            }
        }
        return found;
    }

    /** Visible and managed all the way up: tab pages that are not selected stay in the graph, unlaid-out. */
    private static boolean shown(Node n) {
        for (Node p = n; p != null; p = p.getParent()) {
            if (!p.isVisible() || !p.isManaged()) {
                return false;
            }
        }
        return true;
    }
}
