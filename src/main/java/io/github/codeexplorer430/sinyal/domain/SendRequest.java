package io.github.codeexplorer430.sinyal.domain;

import io.github.codeexplorer430.sinyal.provider.ProviderProfile;
import io.github.codeexplorer430.sinyal.provider.SendAuthorization;
import java.time.Instant;

/**
 * Immutable snapshot of one send: later edits in the UI cannot change it. {@code authorization} is
 * set only when the operator confirmed this exact send in the live-send dialog.
 */
public record SendRequest(PhoneNumber recipient, String body, SegmentEstimate estimate,
                          ProviderProfile profile, Instant createdAt, SendAuthorization authorization) {

    public SendRequest(PhoneNumber recipient, String body, SegmentEstimate estimate, ProviderProfile profile,
                       Instant createdAt) {
        this(recipient, body, estimate, profile, createdAt, null);
    }

    public SendRequest withAuthorization(SendAuthorization authorization) {
        return new SendRequest(recipient, body, estimate, profile, createdAt, authorization);
    }

    @Override
    public String toString() {
        return "SendRequest[redacted]";
    }
}
