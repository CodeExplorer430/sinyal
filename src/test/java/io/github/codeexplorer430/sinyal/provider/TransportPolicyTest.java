package io.github.codeexplorer430.sinyal.provider;

import static io.github.codeexplorer430.sinyal.provider.GatewayFixtures.profile;
import static io.github.codeexplorer430.sinyal.provider.GatewayFixtures.request;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.codeexplorer430.sinyal.domain.DeliveryStatus;
import io.github.codeexplorer430.sinyal.net.HttpReply;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** SIN-01: outside loopback, credentials are not even looked up for an address without https. */
class TransportPolicyTest {

    private static final List<String> INSECURE = List.of("http://192.168.1.20:8080", "http://10.0.0.5", "http://172.16.0.1:1401",
            "http://example.com", "http://phone.local:8080");

    private final List<String> lookups = new ArrayList<>();
    private final SecretStore secrets = new SecretStore(name -> {
        lookups.add(name);
        return "synthetic";
    });

    private static ProviderProfile hosted(ProviderType type, String url) {
        return profile(type, Map.of("baseUrl", url, "username", "dev", "password.useEnv", "true"));
    }

    @Test
    void anInsecureAddressIsRefusedEverywhereBeforeAnyCredentialLookup() {
        for (ProviderType type : List.of(ProviderType.ANDROID_GATEWAY, ProviderType.JASMIN)) {
            for (String url : INSECURE) {
                ProviderProfile p = hosted(type, url);
                assertFalse(ProviderSchema.validate(type, p.settings()).isEmpty(), "local check and save: " + url);
                secrets.put(p.id(), "password", "synthetic".toCharArray());
                secrets.trustOrigin(p);
                assertFalse(secrets.isOriginTrusted(p), "cannot be trusted: " + url);
                assertTrue(secrets.resolve(p, ProviderSchema.fields(type).get(2)).isEmpty(), "stored secret stays put: " + url);
                secrets.clearProfile(p.id());
                secrets.trustOrigin(p);
                var transport = new GatewayFixtures.FakeTransport(new HttpReply(200, "", false));
                SmsGateway gateway = type == ProviderType.JASMIN ? new JasminGateway(transport, secrets) : new AndroidGateway(transport, secrets);
                assertEquals(DeliveryStatus.UNAVAILABLE, gateway.send(request(p)).status(), url);
                assertTrue(transport.calls.isEmpty(), url);
                assertEquals(List.of(), lookups, "no environment lookup: " + url);
            }
        }
    }

    @Test
    void trustCoversOneExactOriginOnly() {
        ProviderProfile p = hosted(ProviderType.ANDROID_GATEWAY, "https://192.168.1.20:8443/api");
        secrets.trustOrigin(p);
        assertTrue(secrets.isOriginTrusted(p));
        for (String other : List.of("https://192.168.1.20:8444/api", "https://192.168.1.21:8443/api", "http://127.0.0.1:8443")) {
            assertFalse(secrets.isOriginTrusted(hosted(ProviderType.ANDROID_GATEWAY, other)), other);
        }
        assertTrue(secrets.isOriginTrusted(hosted(ProviderType.ANDROID_GATEWAY, "https://192.168.1.20:8443/other")), "same origin");
    }

    /** TEST-05: "Forget credentials" ends the trust in a server as well. */
    @Test
    void forgettingTheCredentialsAlsoForgetsTheTrustedServer() {
        ProviderProfile p = hosted(ProviderType.ANDROID_GATEWAY, "https://192.168.1.20:8443");
        secrets.trustOrigin(p);
        secrets.clearAll();
        assertFalse(secrets.isOriginTrusted(p));
        assertTrue(secrets.resolve(p, ProviderSchema.fields(ProviderType.ANDROID_GATEWAY).get(2)).isEmpty());
        assertEquals(List.of(), lookups);
    }

    @Test
    void vendorGatewaysCheckTheirSettingsBeforeLookingForTheSecret() {
        ProviderProfile twilio = profile(ProviderType.TWILIO, Map.of("accountSid", "ACx/../y", "from", "+15005550006", "authToken.useEnv", "true"));
        ProviderProfile vonage = profile(ProviderType.VONAGE, Map.of("apiKey", "a:b", "from", "Sinyal", "apiSecret.useEnv", "true"));
        var transport = new GatewayFixtures.FakeTransport(new HttpReply(200, "", false));
        assertEquals(DeliveryStatus.UNAVAILABLE, new TwilioGateway(transport, secrets).send(request(twilio)).status());
        assertEquals(DeliveryStatus.UNAVAILABLE, new VonageGateway(transport, secrets).send(request(vonage)).status());
        assertTrue(transport.calls.isEmpty());
        assertEquals(List.of(), lookups);
    }
}
