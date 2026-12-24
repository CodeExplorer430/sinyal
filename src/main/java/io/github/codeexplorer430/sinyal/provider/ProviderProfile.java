package io.github.codeexplorer430.sinyal.provider;

import java.util.Map;

/** A named, non-secret provider configuration. Secrets never live here. */
public record ProviderProfile(String id, String alias, ProviderType type, Map<String, String> settings) {

    /** Ids Sinyal generates look like p-1a2b3c4d. Anything else is refused on load. */
    public static final java.util.regex.Pattern SAFE_ID = java.util.regex.Pattern.compile("[a-z0-9-]{1,24}");
    public static final String SIMULATOR_ID = "local-simulator";
    public static final String SCENARIO_KEY = "scenario";
    private static final int MAX_ALIAS = 40;

    public ProviderProfile {
        if (id == null || id.isBlank() || type == null || alias == null || alias.isBlank()
                || alias.length() > MAX_ALIAS) {
            throw new IllegalArgumentException("A profile needs an id, a type and an alias of 1-" + MAX_ALIAS
                    + " characters");
        }
        settings = Map.copyOf(settings);
    }

    public static ProviderProfile simulator(SimulatorScenario scenario) {
        return new ProviderProfile(SIMULATOR_ID, "Local simulator", ProviderType.SIMULATOR,
                Map.of(SCENARIO_KEY, scenario.name()));
    }

    public SimulatorScenario scenario() {
        try {
            return SimulatorScenario.valueOf(settings.getOrDefault(SCENARIO_KEY, SimulatorScenario.SUCCESS.name()));
        } catch (IllegalArgumentException e) {
            return SimulatorScenario.SUCCESS;
        }
    }
}
