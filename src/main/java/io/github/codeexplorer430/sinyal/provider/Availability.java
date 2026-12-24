package io.github.codeexplorer430.sinyal.provider;

/** Whether a provider type can be used now, and why not when it cannot. */
public record Availability(boolean available, String reason) {

    public static Availability yes() {
        return new Availability(true, "");
    }

    public static Availability no(String reason) {
        return new Availability(false, reason);
    }
}
