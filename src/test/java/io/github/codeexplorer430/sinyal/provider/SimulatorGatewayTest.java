package io.github.codeexplorer430.sinyal.provider;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import io.github.codeexplorer430.sinyal.domain.DeliveryStatus;
import io.github.codeexplorer430.sinyal.domain.PhoneNumber;
import io.github.codeexplorer430.sinyal.domain.SegmentEstimator;
import io.github.codeexplorer430.sinyal.domain.SendOutcome;
import io.github.codeexplorer430.sinyal.domain.SendRequest;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class SimulatorGatewayTest {

    static SendRequest request(SimulatorScenario scenario) {
        return new SendRequest(PhoneNumber.parse("09171234567").value(), "secret body text",
                SegmentEstimator.estimate("secret body text"), ProviderProfile.simulator(scenario),
                Instant.parse("2026-12-23T00:00:00Z"));
    }

    @Test
    void eachScenarioMapsToItsStatus() {
        var gateway = new SimulatorGateway();
        assertEquals(DeliveryStatus.SIMULATED, gateway.send(request(SimulatorScenario.SUCCESS)).status());
        assertEquals(DeliveryStatus.REJECTED, gateway.send(request(SimulatorScenario.REJECTED)).status());
        assertEquals(DeliveryStatus.UNKNOWN, gateway.send(request(SimulatorScenario.TIMEOUT)).status());
        assertEquals(DeliveryStatus.UNAVAILABLE, gateway.send(request(SimulatorScenario.UNAVAILABLE)).status());
    }

    @Test
    void successSaysNothingWasSent() {
        assertEquals("✓ Simulated • Nothing sent", new SimulatorGateway().send(request(SimulatorScenario.SUCCESS)).summary());
    }

    @Test
    void isDeterministic() {
        var gateway = new SimulatorGateway();
        for (SimulatorScenario s : SimulatorScenario.values()) {
            assertEquals(gateway.send(request(s)), gateway.send(request(s)));
        }
    }

    @Test
    void outcomesNeverEchoRecipientOrBody() {
        var gateway = new SimulatorGateway();
        for (SimulatorScenario s : SimulatorScenario.values()) {
            SendOutcome outcome = gateway.send(request(s));
            assertFalse(outcome.summary().contains("0917"));
            assertFalse(outcome.summary().contains("secret"));
        }
    }

    @Test
    void unknownScenarioTextFallsBackToSuccess() {
        var profile = new ProviderProfile("x", "x", ProviderType.SIMULATOR, java.util.Map.of("scenario", "BOGUS"));
        assertEquals(SimulatorScenario.SUCCESS, profile.scenario());
    }
}
