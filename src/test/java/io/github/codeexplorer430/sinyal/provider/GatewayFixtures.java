package io.github.codeexplorer430.sinyal.provider;

import io.github.codeexplorer430.sinyal.domain.PhoneNumber;
import io.github.codeexplorer430.sinyal.domain.SegmentEstimator;
import io.github.codeexplorer430.sinyal.domain.SendRequest;
import io.github.codeexplorer430.sinyal.net.HttpCall;
import io.github.codeexplorer430.sinyal.net.HttpReply;
import io.github.codeexplorer430.sinyal.net.HttpTransport;
import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Synthetic profiles, credentials and requests. Nothing here is a real account or number. */
final class GatewayFixtures {

    static final String SECRET = "synthetic-secret-123";
    static final String BODY = "Hello from the fixture";

    private GatewayFixtures() {
    }

    static SendRequest request(ProviderProfile profile, String body) {
        return new SendRequest(PhoneNumber.parse("09171234567").value(), body, SegmentEstimator.estimate(body), profile,
                Instant.parse("2026-12-23T00:00:00Z"));
    }

    static SendRequest request(ProviderProfile profile) {
        return request(profile, BODY);
    }

    static ProviderProfile profile(ProviderType type, Map<String, String> settings) {
        return new ProviderProfile("p-" + type.name().toLowerCase().replace('_', '-'), "Fixture " + type.name(), type, settings);
    }

    static SecretStore secrets(ProviderProfile profile, String key) {
        SecretStore store = new SecretStore(name -> null);
        store.put(profile.id(), key, SECRET.toCharArray());
        store.trustOrigin(profile);
        return store;
    }

    /** Transport double: returns a reply or throws, and records calls. */
    static final class FakeTransport implements HttpTransport {
        final List<HttpCall> calls = new ArrayList<>();
        /** The method of each call. */
        final List<String> methods = new ArrayList<>();
        private final HttpReply reply;
        private final IOException failure;

        FakeTransport(HttpReply reply) {
            this.reply = reply;
            this.failure = null;
        }

        FakeTransport(IOException failure) {
            this.reply = null;
            this.failure = failure;
        }

        @Override
        public HttpReply post(HttpCall call) throws IOException {
            return answer("POST", call);
        }

        @Override
        public HttpReply get(HttpCall call) throws IOException {
            return answer("GET", call);
        }

        private HttpReply answer(String method, HttpCall call) throws IOException {
            methods.add(method);
            calls.add(call);
            if (failure != null) {
                throw failure;
            }
            return reply;
        }
    }
}
