package io.github.codeexplorer430.sinyal.provider;

import static io.github.codeexplorer430.sinyal.provider.GatewayFixtures.profile;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.codeexplorer430.sinyal.domain.DeliveryStatus;
import io.github.codeexplorer430.sinyal.domain.PhoneNumber;
import io.github.codeexplorer430.sinyal.domain.SegmentEstimator;
import io.github.codeexplorer430.sinyal.domain.SendOutcome;
import io.github.codeexplorer430.sinyal.domain.SendRequest;
import io.github.codeexplorer430.sinyal.net.HttpReply;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;
import org.junit.jupiter.api.Test;

class LiveModeTest {

    private static final ProviderProfile TWILIO = profile(ProviderType.TWILIO,
            Map.of("accountSid", "AC" + "0".repeat(32), "from", "+15005550006"));

    private static final String PH = "09171234567";
    private static final String E164 = "+639171234567";

    private static SendRequest plain(ProviderProfile p, String number, String body) {
        return new SendRequest(PhoneNumber.parse(number).value(), body, SegmentEstimator.estimate(body), p, Instant.EPOCH);
    }

    private static SendRequest req(ProviderProfile p, boolean confirmed) {
        return confirmed ? confirmed(new LiveMode(), p, PH, "Hi") : plain(p, PH, "Hi");
    }

    /** Arms (if needed), allows the number, and returns a request carrying a fresh authorization. */
    private static SendRequest confirmed(LiveMode mode, ProviderProfile p, String number, String body) {
        if (!mode.isArmedFor(p)) {
            mode.arm(p);
        }
        mode.allowDestination(p, PhoneNumber.parse(number).value().e164());
        SendRequest r = plain(p, number, body);
        return r.withAuthorization(mode.authorize(r));
    }

    private static ProviderRegistry countingRegistry(AtomicInteger calls) {
        SmsGateway counting = r -> {
            calls.incrementAndGet();
            return new io.github.codeexplorer430.sinyal.domain.SendOutcome(DeliveryStatus.ACCEPTED, "x");
        };
        return new ProviderRegistry(Map.of(ProviderType.SIMULATOR, new SimulatorGateway(), ProviderType.TWILIO, counting));
    }

    @Test
    void startsDisarmedAndSimulatorAlwaysPasses() {
        LiveMode mode = new LiveMode();
        assertFalse(mode.isArmedFor(TWILIO));
        assertTrue(mode.permits(ProviderProfile.simulator(SimulatorScenario.SUCCESS)));
        assertFalse(mode.permits(TWILIO));
    }

    @Test
    void simulatorCannotBeArmed() {
        assertThrows(IllegalArgumentException.class,
                () -> new LiveMode().arm(ProviderProfile.simulator(SimulatorScenario.SUCCESS)));
    }

    @Test
    void liveSendNeedsArmingAllowListAndAConfirmationForThatExactRequest() {
        AtomicInteger calls = new AtomicInteger();
        LiveMode mode = new LiveMode();
        try (SendService service = new SendService(countingRegistry(calls), mode)) {
            assertEquals(DeliveryStatus.UNAVAILABLE, service.sendNow(plain(TWILIO, PH, "Hi")).status(), "disarmed");
            mode.arm(TWILIO);
            assertEquals(DeliveryStatus.UNAVAILABLE, service.sendNow(plain(TWILIO, PH, "Hi")).status(), "armed, unconfirmed");
            assertEquals(0, calls.get());
            assertEquals(DeliveryStatus.ACCEPTED, service.sendNow(confirmed(mode, TWILIO, PH, "Hi")).status());
            assertEquals(1, calls.get());
            mode.disarm();
            assertEquals(DeliveryStatus.UNAVAILABLE, service.sendNow(plain(TWILIO, PH, "Hi")).status(), "disarmed again");
            assertEquals(1, calls.get());
        }
    }

    @Test
    void emptyAllowListDeniesEvenAConfirmedArmedSend() {
        AtomicInteger calls = new AtomicInteger();
        LiveMode mode = new LiveMode();
        mode.arm(TWILIO);
        SendRequest r = plain(TWILIO, PH, "Hi");
        r = r.withAuthorization(mode.authorize(r));
        try (SendService service = new SendService(countingRegistry(calls), mode)) {
            SendOutcome outcome = service.sendNow(r);
            assertEquals(DeliveryStatus.UNAVAILABLE, outcome.status());
            assertTrue(outcome.detail().contains("allowed destinations"));
        }
        assertEquals(0, calls.get());
    }

    @Test
    void authorizationIsSingleUse() {
        AtomicInteger calls = new AtomicInteger();
        LiveMode mode = new LiveMode();
        SendRequest r = confirmed(mode, TWILIO, PH, "Hi");
        try (SendService service = new SendService(countingRegistry(calls), mode)) {
            assertEquals(DeliveryStatus.ACCEPTED, service.sendNow(r).status());
            assertEquals(DeliveryStatus.UNAVAILABLE, service.sendNow(r).status(), "same authorization again");
        }
        assertEquals(1, calls.get());
    }

    @Test
    void authorizationDoesNotTransferToAnotherBodyNumberOrProfileSettings() {
        AtomicInteger calls = new AtomicInteger();
        LiveMode mode = new LiveMode();
        SendRequest ok = confirmed(mode, TWILIO, PH, "Hi");
        mode.allowDestination(TWILIO, PhoneNumber.parse("09179999999").value().e164());
        ProviderProfile redirected = new ProviderProfile(TWILIO.id(), TWILIO.alias(), TWILIO.type(),
                Map.of("accountSid", "AC" + "1".repeat(32), "from", "+15005550006"));
        try (SendService service = new SendService(countingRegistry(calls), mode)) {
            assertEquals(DeliveryStatus.UNAVAILABLE, service.sendNow(
                    plain(TWILIO, PH, "Different body").withAuthorization(ok.authorization())).status(), "body");
            assertEquals(DeliveryStatus.UNAVAILABLE, service.sendNow(
                    plain(TWILIO, "09179999999", "Hi").withAuthorization(ok.authorization())).status(), "number");
            assertEquals(DeliveryStatus.UNAVAILABLE, service.sendNow(
                    plain(redirected, PH, "Hi").withAuthorization(ok.authorization())).status(), "profile settings");
        }
        assertEquals(0, calls.get());
    }

    @Test
    void changingTheAllowListOrDisarmingRevokesOutstandingAuthorizations() {
        AtomicInteger calls = new AtomicInteger();
        LiveMode mode = new LiveMode();
        SendRequest first = confirmed(mode, TWILIO, PH, "Hi");
        mode.allowDestination(TWILIO, PhoneNumber.parse("09170000001").value().e164());
        SendRequest second = confirmed(mode, TWILIO, PH, "Hi");
        mode.disarm();
        mode.arm(TWILIO);
        mode.allowDestination(TWILIO, PhoneNumber.parse(PH).value().e164());
        try (SendService service = new SendService(countingRegistry(calls), mode)) {
            assertEquals(DeliveryStatus.UNAVAILABLE, service.sendNow(first).status(), "revoked by list change");
            assertEquals(DeliveryStatus.UNAVAILABLE, service.sendNow(second).status(), "revoked by disarm");
        }
        assertEquals(0, calls.get());
    }

    // TEST-05: one change at a time, so each of these fails when that one step no longer protects.

    @Test
    void turningLiveOffAndOnAgainLeavesNoAllowedDestination() {
        LiveMode mode = new LiveMode();
        mode.arm(TWILIO);
        mode.allowDestination(TWILIO, E164);
        mode.disarm();
        mode.arm(TWILIO);
        assertEquals(List.of(), mode.allowedDestinations(TWILIO));
    }

    @Test
    void anyChangeOfTheListCancelsAnOpenConfirmation() {
        List<BiConsumer<LiveMode, String>> changes = List.of(
                (mode, other) -> mode.allowDestination(TWILIO, other),
                (mode, other) -> mode.removeDestination(TWILIO, other));
        for (var change : changes) {
            AtomicInteger calls = new AtomicInteger();
            LiveMode mode = new LiveMode();
            SendRequest open = confirmed(mode, TWILIO, PH, "Hi");
            change.accept(mode, "+639170000001"); // the number of the request stays allowed
            assertEquals(List.of(E164), mode.allowedDestinations(TWILIO).stream().filter(E164::equals).toList());
            try (SendService service = new SendService(countingRegistry(calls), mode)) {
                assertEquals(DeliveryStatus.UNAVAILABLE, service.sendNow(open).status());
            }
            assertEquals(0, calls.get());
        }
    }

    /** The list is left empty: filling it would cancel the confirmation too and hide what is tested here. */
    @Test
    void turningLiveOffAndOnAgainCancelsAnOpenConfirmation() {
        LiveMode mode = new LiveMode();
        SendRequest open = confirmed(mode, TWILIO, PH, "Hi");
        mode.disarm();
        mode.arm(TWILIO);
        String refusal = mode.admit(open);
        assertTrue(refusal != null && refusal.contains("not confirmed"), "refused before the empty list is even looked at: " + refusal);
    }

    @Test
    void editingTheProfileRevokesArmingApprovalsAndTheAllowList() {
        int[] revision = {1};
        LiveMode mode = new LiveMode(id -> revision[0], type -> true, p -> List.of());
        SendRequest r = confirmed(mode, TWILIO, PH, "Hi");
        revision[0]++;
        assertFalse(mode.isArmedFor(TWILIO));
        assertTrue(mode.allowedDestinations(TWILIO).isEmpty());
        AtomicInteger calls = new AtomicInteger();
        try (SendService service = new SendService(countingRegistry(calls), mode)) {
            assertEquals(DeliveryStatus.UNAVAILABLE, service.sendNow(r).status());
        }
        assertEquals(0, calls.get());
    }

    @Test
    void sameVisibleSuffixDifferentNumbersAreDifferentDestinations() {
        LiveMode mode = new LiveMode();
        mode.arm(TWILIO);
        String allowed = PhoneNumber.parse("09171234567").value().e164();
        String lookalike = PhoneNumber.parse("09281234567").value().e164();
        mode.allowDestination(TWILIO, allowed);
        assertEquals(List.of(allowed), mode.allowedDestinations(TWILIO));
        SendRequest r = plain(TWILIO, "09281234567", "Hi");
        r = r.withAuthorization(mode.authorize(r));
        AtomicInteger calls = new AtomicInteger();
        try (SendService service = new SendService(countingRegistry(calls), mode)) {
            assertEquals(DeliveryStatus.UNAVAILABLE, service.sendNow(r).status());
        }
        assertEquals(0, calls.get());
        assertFalse(mode.allowedDestinations(TWILIO).contains(lookalike));
    }

    @Test
    void philippineFormatsNormaliseToOneDestination() {
        LiveMode mode = new LiveMode();
        mode.allowDestination(TWILIO, PhoneNumber.parse("09171234567").value().e164());
        mode.allowDestination(TWILIO, PhoneNumber.parse("+639171234567").value().e164());
        assertEquals(1, mode.allowedDestinations(TWILIO).size());
    }

    @Test
    void allowListIsMemoryOnlyBoundedAndNeverForTheSimulator() {
        LiveMode mode = new LiveMode();
        assertFalse(mode.allowDestination(ProviderProfile.simulator(SimulatorScenario.SUCCESS), "+639171234567"));
        for (int i = 0; i < DestinationAllowList.MAX; i++) {
            assertTrue(mode.allowDestination(TWILIO, "+6391700" + String.format("%05d", i)));
        }
        assertFalse(mode.allowDestination(TWILIO, "+639179999999"), "list is full");
        mode.clearDestinations();
        assertTrue(mode.allowedDestinations(TWILIO).isEmpty());
        assertFalse(mode.toString().contains("+63"));
    }

    @Test
    void unarmedAuthorizeThrows() {
        assertThrows(IllegalStateException.class, () -> new LiveMode().authorize(plain(TWILIO, PH, "Hi")));
    }

    @Test
    void armingAProfileDoesNotArmAnother() {
        LiveMode mode = new LiveMode();
        mode.arm(TWILIO);
        ProviderProfile other = new ProviderProfile("other", "Other", ProviderType.TWILIO, TWILIO.settings());
        assertFalse(mode.permits(other));
    }

    @Test
    void simulatorSendsNeedNeitherArmingNorConfirmation() {
        try (SendService service = new SendService(ProviderRegistry.withSimulatorOnly())) {
            assertEquals(DeliveryStatus.SIMULATED,
                    service.sendNow(req(ProviderProfile.simulator(SimulatorScenario.SUCCESS), false)).status());
        }
    }

    @Test
    void realGatewaysAreWiredButNotReachableWithoutArming() {
        var transport = new GatewayFixtures.FakeTransport(new HttpReply(201, "{\"sid\":\"SM1\",\"status\":\"queued\"}", false));
        var registry = ProviderRegistry.withAllProviders(transport, (c, e, i, t) -> {
            throw new AssertionError("process must not start");
        }, new SecretStore(n -> null));
        try (SendService service = new SendService(registry)) {
            for (ProviderType type : ProviderType.values()) {
                if (type.isSimulated()) {
                    continue;
                }
                assertEquals(DeliveryStatus.UNAVAILABLE, service.sendNow(req(profile(type, Map.of()), true)).status(), type.name());
            }
        }
        assertTrue(transport.calls.isEmpty());
    }

    @Test
    void secretStoreAndRequestsRedactThemselves() {
        SecretStore store = new SecretStore(n -> null);
        store.put("p", "k", "hunter2".toCharArray());
        assertFalse(store.toString().contains("hunter2"));
        assertFalse(req(TWILIO, true).toString().contains("0917"));
        store.clearAll();
        assertFalse(store.hasStored("p", "k"));
    }
}
