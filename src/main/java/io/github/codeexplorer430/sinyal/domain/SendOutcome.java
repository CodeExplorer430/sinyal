package io.github.codeexplorer430.sinyal.domain;

/**
 * Typed result of one send attempt. {@code detail} is safe to show and log: it never
 * contains the recipient, the message text, credentials or raw provider responses.
 *
 * @param refusedHere Sinyal said no itself, before anything was handed to a provider
 * @param why set for UNKNOWN and only then
 */
public record SendOutcome(DeliveryStatus status, String detail, boolean refusedHere, Unconfirmed why) {

    public SendOutcome {
        if (status == null || detail == null) {
            throw new IllegalArgumentException("status and detail are required");
        }
        if ((status == DeliveryStatus.UNKNOWN) != (why != null)) {
            throw new IllegalArgumentException("a reason belongs to UNKNOWN, and only to it");
        }
    }

    public SendOutcome(DeliveryStatus status, String detail) {
        this(status, detail, false, status == DeliveryStatus.UNKNOWN ? Unconfirmed.ENDED_EARLY : null);
    }

    public static SendOutcome unconfirmed(Unconfirmed why, String detail) {
        return new SendOutcome(DeliveryStatus.UNKNOWN, detail, false, why);
    }

    /** The provider, or the simulator in its place, took the message. */
    public boolean isTaken() {
        return status == DeliveryStatus.ACCEPTED || status == DeliveryStatus.QUEUED || status == DeliveryStatus.SIMULATED;
    }

    public static SendOutcome refused(String reason) {
        return new SendOutcome(DeliveryStatus.UNAVAILABLE, reason, true, null);
    }

    public String summary() {
        return status.symbol() + " " + status.label() + " • " + detail;
    }
}
