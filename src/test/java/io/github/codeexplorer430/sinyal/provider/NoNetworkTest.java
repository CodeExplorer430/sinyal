package io.github.codeexplorer430.sinyal.provider;

import static io.github.codeexplorer430.sinyal.provider.SimulatorGatewayTest.request;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.codeexplorer430.sinyal.domain.DeliveryStatus;
import java.io.IOException;
import java.net.ProxySelector;
import java.net.SocketAddress;
import java.net.URI;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Tripwire: any JDK network client asks the ProxySelector first, so a call here means a connection attempt. */
class NoNetworkTest {

    private final AtomicInteger attempts = new AtomicInteger();
    private ProxySelector original;

    @BeforeEach
    void install() {
        original = ProxySelector.getDefault();
        ProxySelector.setDefault(new ProxySelector() {
            @Override
            public List<java.net.Proxy> select(URI uri) {
                attempts.incrementAndGet();
                return List.of(java.net.Proxy.NO_PROXY);
            }

            @Override
            public void connectFailed(URI uri, SocketAddress sa, IOException ioe) {
                attempts.incrementAndGet();
            }
        });
    }

    @AfterEach
    void restore() {
        ProxySelector.setDefault(original);
    }

    @Test
    void simulatedSendsOpenNoConnections() {
        try (SendService service = new SendService(ProviderRegistry.withSimulatorOnly())) {
            for (SimulatorScenario s : SimulatorScenario.values()) {
                service.sendNow(request(s));
            }
        }
        assertEquals(0, attempts.get());
    }

    @Test
    void fullyWiredRealTransportsStayQuietWhileLiveModeIsDisarmed() {
        var registry = ProviderRegistry.withAllProviders(new io.github.codeexplorer430.sinyal.net.JdkHttpTransport(),
                new io.github.codeexplorer430.sinyal.net.SystemProcessRunner(), new SecretStore(n -> null));
        for (ProviderType type : ProviderType.values()) { // a connection test without trust or credentials is as quiet
            assertEquals("Not tested", registry.connectionTest().orElseThrow().run(GatewayFixtures.profile(type,
                    java.util.Map.of("baseUrl", "http://127.0.0.1:9", "username", "u"))).title());
        }
        try (SendService service = new SendService(registry)) {
            for (ProviderType type : ProviderType.values()) {
                if (!type.isSimulated()) {
                    var profile = GatewayFixtures.profile(type, java.util.Map.of("baseUrl", "http://127.0.0.1:9",
                            "username", "u", "executable", "gammu-smsd-inject"));
                    assertEquals(DeliveryStatus.UNAVAILABLE, service.sendNow(GatewayFixtures.request(profile)).status());
                }
            }
        }
        assertEquals(0, attempts.get());
    }

    @Test
    void anUnsafeAddressCannotBeArmedAndOpensNoConnection() {
        var registry = ProviderRegistry.withAllProviders(new io.github.codeexplorer430.sinyal.net.JdkHttpTransport(),
                new io.github.codeexplorer430.sinyal.net.SystemProcessRunner(), new SecretStore(n -> null));
        LiveMode mode = new LiveMode();
        var profile = GatewayFixtures.profile(ProviderType.ANDROID_GATEWAY,
                java.util.Map.of("baseUrl", "http://example.com", "username", "u"));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class, () -> mode.arm(profile), "cannot even be armed");
        SecretStore secrets = new SecretStore(n -> null);
        secrets.put(profile.id(), "password", "synthetic".toCharArray());
        secrets.trustOrigin(profile);
        var armedRegistry = ProviderRegistry.withAllProviders(new io.github.codeexplorer430.sinyal.net.JdkHttpTransport(),
                new io.github.codeexplorer430.sinyal.net.SystemProcessRunner(), secrets);
        try (SendService service = new SendService(armedRegistry, mode)) {
            mode.allowDestination(profile, io.github.codeexplorer430.sinyal.domain.PhoneNumber.parse("09171234567").value().e164());
            var base = GatewayFixtures.request(profile);
            assertEquals(DeliveryStatus.UNAVAILABLE, service.sendNow(base).status());
        }
        assertEquals(0, attempts.get());
        assertTrue(registry.availability(ProviderType.TWILIO).available());
    }
}
