package io.github.codeexplorer430.sinyal.provider;

import io.github.codeexplorer430.sinyal.domain.DeliveryStatus;
import io.github.codeexplorer430.sinyal.domain.SendOutcome;
import io.github.codeexplorer430.sinyal.domain.SendRequest;
import io.github.codeexplorer430.sinyal.domain.Unconfirmed;

/** Pure function of the profile's scenario: no I/O, no queue, no randomness. */
public final class SimulatorGateway implements SmsGateway {

    public SimulatorGateway() {
        // stateless
    }

    @Override
    public SendOutcome send(SendRequest request) {
        return switch (request.profile().scenario()) {
            case SUCCESS -> new SendOutcome(DeliveryStatus.SIMULATED, "Nothing sent");
            case REJECTED -> new SendOutcome(DeliveryStatus.REJECTED, "Simulated rejection • Nothing sent");
            case TIMEOUT -> SendOutcome.unconfirmed(Unconfirmed.NO_ANSWER, "Simulated timeout • Nothing sent");
            case UNAVAILABLE -> new SendOutcome(DeliveryStatus.UNAVAILABLE, "Simulated outage • Nothing sent");
        };
    }
}
