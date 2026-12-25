package io.github.codeexplorer430.sinyal.domain;

/**
 * Typed result of one send attempt. {@code detail} is safe to show and log: it never
 * contains the recipient, the message text, credentials or raw provider responses.
 *
 * @param refusedHere Sinyal said no itself, before anything was handed to a provider
 */
public record SendOutcome(DeliveryStatus status, String detail, boolean refusedHere) {

    public SendOutcome {
        if (status == null || detail == null) {
            throw new IllegalArgumentException("status and detail are required");
        }
    }

    public SendOutcome(DeliveryStatus status, String detail) {
        this(status, detail, false);
    }

    public static SendOutcome refused(String reason) {
        return new SendOutcome(DeliveryStatus.UNAVAILABLE, reason, true);
    }

    public String summary() {
        return status.symbol() + " " + status.label() + " • " + detail;
    }
}
