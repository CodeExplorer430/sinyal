package io.github.codeexplorer430.sinyal.provider;

import static io.github.codeexplorer430.sinyal.provider.SimulatorGatewayTest.request;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.codeexplorer430.sinyal.domain.DeliveryStatus;
import io.github.codeexplorer430.sinyal.domain.SendOutcome;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class SendServiceTest {

    private static SendService serviceWith(SmsGateway gateway) {
        return new SendService(new ProviderRegistry(Map.of(ProviderType.SIMULATOR, gateway)));
    }

    @Test
    void secondSendWhileOneRunsIsRefusedAndGatewayIsCalledOnce() throws Exception {
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicInteger calls = new AtomicInteger();
        SendService service = serviceWith(r -> {
            calls.incrementAndGet();
            entered.countDown();
            try {
                release.await(20, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return new SendOutcome(DeliveryStatus.SIMULATED, "Nothing sent");
        });
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            Future<SendOutcome> first = pool.submit(() -> service.sendNow(request(SimulatorScenario.SUCCESS)));
            assertTrue(entered.await(20, TimeUnit.SECONDS));
            assertTrue(service.isBusy());
            assertThrows(IllegalStateException.class, () -> service.sendNow(request(SimulatorScenario.SUCCESS)));
            release.countDown();
            assertEquals(DeliveryStatus.SIMULATED, first.get(20, TimeUnit.SECONDS).status());
            assertEquals(1, calls.get());
            assertFalse(service.isBusy());
            assertEquals(DeliveryStatus.SIMULATED, service.sendNow(request(SimulatorScenario.SUCCESS)).status());
        } finally {
            release.countDown();
            pool.shutdownNow();
            service.close();
        }
    }

    @Test
    void gatewayExceptionBecomesUnknownWithoutLeakingItsMessageAndIsNotRetried() {
        AtomicInteger calls = new AtomicInteger();
        SendService service = serviceWith(r -> {
            calls.incrementAndGet();
            throw new IllegalStateException("https://user:hunter2@host/09171234567");
        });
        SendOutcome outcome = service.sendNow(request(SimulatorScenario.SUCCESS));
        assertEquals(DeliveryStatus.UNKNOWN, outcome.status());
        assertFalse(outcome.summary().contains("hunter2"));
        assertFalse(outcome.summary().contains("0917"));
        assertEquals(1, calls.get());
        assertFalse(service.isBusy());
        service.close();
    }

    @Test
    void nullOutcomeBecomesUnknown() {
        SendService service = serviceWith(r -> null);
        assertEquals(DeliveryStatus.UNKNOWN, service.sendNow(request(SimulatorScenario.SUCCESS)).status());
        service.close();
    }

    @Test
    void providerWithoutGatewayIsUnavailableNeverSimulatedSuccess() {
        SendService service = new SendService(ProviderRegistry.withSimulatorOnly());
        var twilio = new ProviderProfile("t", "Twilio", ProviderType.TWILIO, Map.of());
        var request = new io.github.codeexplorer430.sinyal.domain.SendRequest(
                request(SimulatorScenario.SUCCESS).recipient(), "hi",
                request(SimulatorScenario.SUCCESS).estimate(), twilio, java.time.Instant.EPOCH);
        SendOutcome outcome = service.sendNow(request);
        assertEquals(DeliveryStatus.UNAVAILABLE, outcome.status());
        service.close();
    }

    @Test
    void submitAfterCloseIsRefusedAndReleasesTheGuard() {
        SendService service = new SendService(ProviderRegistry.withSimulatorOnly());
        service.close();
        assertThrows(IllegalStateException.class, () -> service.submit(request(SimulatorScenario.SUCCESS)));
        assertFalse(service.isBusy());
    }
}
