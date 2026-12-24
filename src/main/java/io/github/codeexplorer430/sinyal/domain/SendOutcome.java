package io.github.codeexplorer430.sinyal.domain;

/**
 * Typed result of one send attempt. {@code detail} is safe to show and log: it never
 * contains the recipient, the message text, credentials or raw provider responses.
 */
public record SendOutcome(DeliveryStatus status, String detail) {

    public SendOutcome {
        if (status == null || detail == null) {
            throw new IllegalArgumentException("status and detail are required");
        }
    }

    public String summary() {
        return status.symbol() + " " + status.label() + " • " + detail;
    }
}
