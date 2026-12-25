package io.github.codeexplorer430.sinyal.config;

/**
 * Where the window was, as saved.
 *
 * @param maximized then the numbers are those the window goes back to
 */
public record WindowState(double x, double y, double width, double height, boolean maximized) {

    private static final double FARTHEST = 32_767;

    /** False for numbers that no window can have, such as those of a file that was edited by hand. */
    public boolean isPossible() {
        return Math.abs(x) <= FARTHEST && Math.abs(y) <= FARTHEST && width >= 1 && width <= FARTHEST && height >= 1 && height <= FARTHEST;
    }
}
