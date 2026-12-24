package io.github.codeexplorer430.sinyal.config;

/** The three looks. Classic is a flat, high-contrast desktop style with no gradients or glass. */
public enum Theme {
    LIGHT("Light", "theme-light"),
    DARK("Dark", "theme-dark"),
    CLASSIC("Classic", "theme-classic");

    private final String label;
    private final String stylesheet;

    Theme(String label, String stylesheet) {
        this.label = label;
        this.stylesheet = stylesheet;
    }

    public String label() {
        return label;
    }

    public String stylesheet() {
        return stylesheet;
    }

    public static Theme parse(String text, Theme fallback) {
        for (Theme t : values()) {
            if (t.name().equalsIgnoreCase(text)) {
                return t;
            }
        }
        return fallback;
    }
}
