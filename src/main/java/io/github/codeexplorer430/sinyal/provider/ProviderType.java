package io.github.codeexplorer430.sinyal.provider;

/** The six gateway choices. */
public enum ProviderType {
    SIMULATOR("Local simulator"),
    GAMMU("Gammu SMSD"),
    ANDROID_GATEWAY("SMS Gateway for Android"),
    JASMIN("Jasmin"),
    TWILIO("Twilio Messages"),
    VONAGE("Vonage SMS");

    private final String displayName;

    ProviderType(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }

    public boolean isSimulated() {
        return this == SIMULATOR;
    }
}
