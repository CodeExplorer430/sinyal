package io.github.codeexplorer430.sinyal.provider;

import java.util.regex.Pattern;

/**
 * One configurable value of a provider. Secret fields never reach a {@link ProviderProfile};
 * they live in the session {@code SecretStore} (or come from a named environment variable).
 */
public record ProviderField(String key, String label, String hint, String example, boolean required,
                            boolean secret, Pattern pattern, String patternMessage, boolean advanced) {

    public static ProviderField text(String key, String label, String hint, String example, boolean required) {
        return new ProviderField(key, label, hint, example, required, false, null, null, false);
    }

    public static ProviderField checked(String key, String label, String hint, String example, boolean required,
                                        String regex, String message) {
        return new ProviderField(key, label, hint, example, required, false, Pattern.compile(regex), message, false);
    }

    public static ProviderField secret(String key, String label, String hint) {
        return new ProviderField(key, label, hint, "", true, true, null, null, false);
    }

    /** The same field, shown under "Advanced" in the form. */
    public ProviderField asAdvanced() {
        return new ProviderField(key, label, hint, example, required, secret, pattern, patternMessage, true);
    }

    /** Settings key (value "true") meaning: read this secret from the environment variable Sinyal derives for it. */
    public String useEnvKey() {
        return key + ".useEnv";
    }

    /**
     * The one environment variable this secret may come from on this profile, built by code from the
     * profile id and field and never typed or loaded from a file, e.g. SINYAL_P_1A2B3C4D_AUTH_TOKEN.
     * Null when the id is not a safe Sinyal id, so nothing can be looked up.
     */
    public String envName(String profileId) {
        if (profileId == null || !ProviderProfile.SAFE_ID.matcher(profileId).matches()) {
            return null;
        }
        return "SINYAL_" + profileId.toUpperCase(java.util.Locale.ROOT).replace('-', '_') + "_"
                + key.replaceAll("([a-z0-9])([A-Z])", "$1_$2").toUpperCase(java.util.Locale.ROOT);
    }

    /** Older versions saved a free-text variable name under "<key>.env". Such keys are never read. */
    public static boolean isLegacyReference(String settingsKey) {
        return settingsKey.endsWith(".env");
    }

    /** Null when the (non-secret) value is acceptable. */
    public String validate(String value) {
        String text = value == null ? "" : value.strip();
        if (text.isEmpty()) {
            return required ? label + " is required." : null;
        }
        if (text.length() > 300 || text.chars().anyMatch(Character::isISOControl)) {
            return label + " is too long or contains control characters.";
        }
        if (pattern != null && !pattern.matcher(text).matches()) {
            return patternMessage;
        }
        return null;
    }
}
