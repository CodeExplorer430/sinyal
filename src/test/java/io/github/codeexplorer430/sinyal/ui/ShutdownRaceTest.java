package io.github.codeexplorer430.sinyal.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.codeexplorer430.sinyal.domain.DeliveryStatus;
import io.github.codeexplorer430.sinyal.domain.PhoneNumber;
import io.github.codeexplorer430.sinyal.domain.SegmentEstimator;
import io.github.codeexplorer430.sinyal.provider.ProviderProfile;
import io.github.codeexplorer430.sinyal.domain.SendRequest;
import java.time.Instant;
import io.github.codeexplorer430.sinyal.domain.SendOutcome;
import io.github.codeexplorer430.sinyal.provider.ProviderRegistry;
import io.github.codeexplorer430.sinyal.provider.ProviderType;
import io.github.codeexplorer430.sinyal.provider.SendService;
import io.github.codeexplorer430.sinyal.provider.SimulatorScenario;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javafx.concurrent.Task;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Closing the app while a send is in flight. The JavaFX Task needs the toolkit, so this runs in the display lane. */
@Tag("display")
class ShutdownRaceTest {

    private static SendRequest request(SimulatorScenario scenario) {
        return new SendRequest(PhoneNumber.parse("09171234567").value(), "body", SegmentEstimator.estimate("body"),
                ProviderProfile.simulator(scenario), Instant.parse("2026-12-23T00:00:00Z"));
    }

    @Test
    void closeDuringASendEndsUnknownNotSuccessAndReleasesTheGuard() throws Exception {
        FxSupport.requireDisplay();
        CountDownLatch entered = new CountDownLatch(1);
        SendService service = new SendService(new ProviderRegistry(Map.of(ProviderType.SIMULATOR, r -> {
            entered.countDown();
            try {
                new CountDownLatch(1).await(30, TimeUnit.SECONDS); // a provider call that never answers
            } catch (InterruptedException e) {
                throw new IllegalStateException("interrupted by shutdown", e);
            }
            return new SendOutcome(DeliveryStatus.SIMULATED, "should not be reported");
        })));
        Task<SendOutcome> task = service.submit(request(SimulatorScenario.SUCCESS));
        assertTrue(entered.await(20, TimeUnit.SECONDS));
        assertTrue(service.isBusy());
        service.close();
        SendOutcome outcome = task.get(20, TimeUnit.SECONDS);
        assertEquals(DeliveryStatus.UNKNOWN, outcome.status());
        assertFalse(service.isBusy());
        assertThrows(IllegalStateException.class, () -> service.submit(request(SimulatorScenario.SUCCESS)));
    }
}
