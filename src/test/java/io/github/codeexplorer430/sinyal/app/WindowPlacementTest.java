package io.github.codeexplorer430.sinyal.app;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.codeexplorer430.sinyal.config.WindowState;
import java.util.List;
import java.util.Optional;
import javafx.geometry.Rectangle2D;
import org.junit.jupiter.api.Test;

/** UI-21: a saved place against the screens there are now. */
class WindowPlacementTest {

    private static final Rectangle2D LEFT = new Rectangle2D(0, 30, 1920, 1050); // a panel of 30 at the top
    private static final Rectangle2D RIGHT = new Rectangle2D(1920, 0, 2560, 1440);

    private static Rectangle2D window(double x, double y, double width, double height) {
        return new Rectangle2D(x, y, width, height);
    }

    private static void assertKept(Rectangle2D saved, Rectangle2D... screens) {
        assertEquals(Optional.of(saved), WindowPlacement.fit(saved, List.of(screens)));
    }

    private static void assertDefault(Rectangle2D saved, Rectangle2D... screens) {
        assertEquals(Optional.empty(), WindowPlacement.fit(saved, List.of(screens)));
    }

    @Test
    void aPlaceOnAnyScreenIsKept() {
        assertKept(window(100, 100, 1040, 720), LEFT);
        assertKept(window(2500, 200, 2000, 1300), LEFT, RIGHT);
        assertKept(window(1500, 200, 1000, 700), LEFT, RIGHT);
    }

    @Test
    void aWindowOnAScreenThatIsGoneGetsTheDefault() {
        assertDefault(window(2500, 200, 1000, 700), LEFT);
        assertDefault(window(100, 100, 1040, 720));
    }

    @Test
    void enoughOfTheTitleBarMustBeInReach() {
        assertKept(window(1820, 100, 1040, 720), LEFT);
        assertDefault(window(1821, 100, 1040, 720), LEFT);
        assertKept(window(-940, 100, 1040, 720), LEFT);
        assertDefault(window(-941, 100, 1040, 720), LEFT);
        assertKept(window(100, 1060, 1040, 720), LEFT);
        assertDefault(window(100, 1061, 1040, 720), LEFT);
        assertKept(window(100, 30, 1040, 720), LEFT);
        assertDefault(window(100, 29, 1040, 720), LEFT);
    }

    @Test
    void theSizeFitsTheScreenButIsNeverBelowTheMinimum() {
        assertEquals(Optional.of(window(0, 30, 1920, 1050)), WindowPlacement.fit(window(0, 30, 3000, 2000), List.of(LEFT)));
        assertEquals(Optional.of(window(5, 40, 800, 600)), WindowPlacement.fit(window(5, 40, 10, 10), List.of(LEFT)));
        assertEquals(Optional.of(window(0, 0, 800, 600)), WindowPlacement.fit(window(0, 0, 1040, 720), List.of(window(0, 0, 640, 480))));
        assertDefault(window(-1800, 100, 1950, 720), window(0, 0, 1000, 800)); // in reach only before it is made smaller
    }

    @Test
    void aMaximizedWindowKeepsThePlaceItGoesBackTo() {
        WindowState normal = new WindowState(100, 90, 1000, 700, false);
        WindowState full = new WindowState(0, 30, 1920, 1050, true);
        WindowState kept = WindowPlacement.next(normal, full);
        assertEquals(new WindowState(100, 90, 1000, 700, true), kept);
        assertEquals(kept, WindowPlacement.next(kept, full));
        assertEquals(normal, WindowPlacement.next(kept, normal));
        assertEquals(full, WindowPlacement.next(null, full));
    }
}
