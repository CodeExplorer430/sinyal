package io.github.codeexplorer430.sinyal.provider;

/** The six gateway choices. */
public enum ProviderType {
    SIMULATOR("Local simulator", false),
    GAMMU("Gammu SMSD", true),
    ANDROID_GATEWAY("SMS Gateway for Android", true),
    JASMIN("Jasmin", true),
    TWILIO("Twilio Messages", false),
    VONAGE("Vonage SMS", false);

    private final String displayName;
    private final boolean selfHosted;

    ProviderType(String displayName, boolean selfHosted) {
        this.displayName = displayName;
        this.selfHosted = selfHosted;
    }

    public String displayName() {
        return displayName;
    }

    public boolean isSelfHosted() {
        return selfHosted;
    }

    public boolean isSimulated() {
        return this == SIMULATOR;
    }
}
