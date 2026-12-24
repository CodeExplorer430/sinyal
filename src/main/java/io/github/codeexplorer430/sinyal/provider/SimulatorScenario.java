package io.github.codeexplorer430.sinyal.provider;

/** Deterministic outcomes the local simulator can produce. */
public enum SimulatorScenario {
    SUCCESS("Success"),
    REJECTED("Rejected"),
    TIMEOUT("Timeout (unknown outcome)"),
    UNAVAILABLE("Unavailable");

    private final String label;

    SimulatorScenario(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
