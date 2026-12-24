package io.github.codeexplorer430.sinyal.config;

/** Whether the interface animates. AUTO follows the operating system hint when one is available. */
public enum MotionPreference {
    AUTO("Follow system"),
    REDUCED("Reduced"),
    FULL("Full");

    private final String label;

    MotionPreference(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    public static MotionPreference parse(String text, MotionPreference fallback) {
        for (MotionPreference m : values()) {
            if (m.name().equalsIgnoreCase(text)) {
                return m;
            }
        }
        return fallback;
    }
}
