package io.github.codeexplorer430.sinyal.config;

/** Whether the interface animates. AUTO does, unless SINYAL_REDUCED_MOTION=1 is set; the setting of the system cannot be read. */
public enum MotionPreference {
    AUTO("Environment variable"),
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
