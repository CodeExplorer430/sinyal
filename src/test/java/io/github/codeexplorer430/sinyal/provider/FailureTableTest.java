package io.github.codeexplorer430.sinyal.provider;

import static io.github.codeexplorer430.sinyal.domain.DeliveryStatus.ACCEPTED;
import static io.github.codeexplorer430.sinyal.domain.DeliveryStatus.QUEUED;
import static io.github.codeexplorer430.sinyal.domain.DeliveryStatus.REJECTED;
import static io.github.codeexplorer430.sinyal.domain.DeliveryStatus.UNAVAILABLE;
import static io.github.codeexplorer430.sinyal.domain.DeliveryStatus.UNKNOWN;
import static io.github.codeexplorer430.sinyal.provider.GatewayFixtures.profile;
import static io.github.codeexplorer430.sinyal.provider.GatewayFixtures.request;
import static io.github.codeexplorer430.sinyal.provider.GatewayFixtures.secrets;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import io.github.codeexplorer430.sinyal.domain.DeliveryStatus;
import io.github.codeexplorer430.sinyal.domain.SendOutcome;
import io.github.codeexplorer430.sinyal.net.HttpCall;
import io.github.codeexplorer430.sinyal.net.HttpReply;
import io.github.codeexplorer430.sinyal.net.HttpTransport;
import io.github.codeexplorer430.sinyal.net.JdkHttpTransport;
import io.github.codeexplorer430.sinyal.net.LoopbackServer;
import io.github.codeexplorer430.sinyal.net.LoopbackServer.Reply;
import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/** REQ-14, TEST-13: every HTTP provider meets every way an answer can go wrong, through the real transport, on loopback only. */
class FailureTableTest {

    private static final HttpTransport REAL = new JdkHttpTransport();
    /** No connection at all. */
    private static final Reply NOBODY = null;

    private enum Provider {
        ANDROID(ProviderType.ANDROID_GATEWAY, "password", 15, 202, ACCEPTED, "{\"id\":\"a\",\"state\":\"Pending\"}"),
        JASMIN(ProviderType.JASMIN, "password", 15, 200, QUEUED, "Success \"07033084-5cfd-4812-90a4-e4d24ffb6e3d\""),
        TWILIO(ProviderType.TWILIO, "authToken", 20, 201, ACCEPTED,
                "{\"sid\":\"SM0123456789abcdef0123456789abcdef\",\"status\":\"queued\"}"),
        VONAGE(ProviderType.VONAGE, "apiSecret", 20, 200, ACCEPTED,
                "{\"message-count\":\"1\",\"messages\":[{\"status\":\"0\",\"message-id\":\"A1\"}]}");

        private final ProviderType type;
        private final String secret;
        private final int seconds;
        private final int goodStatus;
        private final DeliveryStatus goodOutcome;
        private final String goodBody;

        Provider(ProviderType type, String secret, int seconds, int goodStatus, DeliveryStatus goodOutcome, String goodBody) {
            this.type = type;
            this.secret = secret;
            this.seconds = seconds;
            this.goodStatus = goodStatus;
            this.goodOutcome = goodOutcome;
            this.goodBody = goodBody;
        }

        SendOutcome send(HttpTransport transport, String url) {
            ProviderProfile p = profile(type, switch (this) {
                case ANDROID, JASMIN -> Map.of("baseUrl", url, "username", "user");
                case TWILIO -> Map.of("accountSid", "AC" + "0".repeat(32), "from", "+15005550006");
                case VONAGE -> Map.of("apiKey", "abcd1234", "from", "Sinyal");
            });
            SecretStore secrets = secrets(p, secret);
            return (switch (this) {
                case ANDROID -> new AndroidGateway(transport, secrets);
                case JASMIN -> new JasminGateway(transport, secrets);
                case TWILIO -> new TwilioGateway(transport, secrets, URI.create(url));
                case VONAGE -> new VonageGateway(transport, secrets, URI.create(url));
            }).send(request(p));
        }
    }

    /** @param expected null for what a good answer means to this provider */
    private record Failure(String name, DeliveryStatus expected, Function<Provider, Reply> reply) {
        @Override
        public String toString() {
            return name;
        }
    }

    /** With the body of a good answer, so that nothing but the status can make the difference. */
    private static Failure status(int status, DeliveryStatus expected) {
        return new Failure("HTTP " + status, expected, p -> Reply.text(status, p.goodBody));
    }

    private static Failure body(String name, DeliveryStatus expected, Function<Provider, String> body) {
        return new Failure(name, expected, p -> Reply.text(p.goodStatus, body.apply(p)));
    }

    private static final List<Failure> FAILURES = List.of(
            body("a good answer", null, p -> p.goodBody),
            status(302, UNKNOWN), status(400, REJECTED), status(401, REJECTED), status(403, REJECTED), status(404, REJECTED),
            status(408, UNKNOWN), status(429, UNAVAILABLE), status(500, UNKNOWN), status(502, UNKNOWN), status(503, UNKNOWN),
            body("empty", UNKNOWN, p -> ""),
            body("a sign-in page", UNKNOWN, p -> "<html>Success</html>"),
            body("half an answer", UNKNOWN, p -> p.goodBody.substring(0, p.goodBody.length() / 2)),
            body("good, but too large", UNKNOWN, p -> p.goodBody + " ".repeat(HttpCall.MAX_RESPONSE_BYTES)),
            new Failure("no connection", UNAVAILABLE, p -> NOBODY),
            new Failure("hung up before the answer", UNKNOWN, p -> Reply.hangUp()),
            new Failure("hung up within the answer", UNKNOWN, p -> Reply.partial(p.goodStatus, p.goodBody, 5)),
            new Failure("silence within the answer", UNKNOWN, p -> Reply.stall(p.goodStatus, p.goodBody, 5)));

    private static String closedPort() throws IOException {
        try (ServerSocket s = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            return "http://127.0.0.1:" + s.getLocalPort();
        }
    }

    static Stream<Arguments> table() {
        return Arrays.stream(Provider.values()).flatMap(p -> FAILURES.stream().map(f -> Arguments.of(p, f)));
    }

    @ParameterizedTest(name = "{0}: {1}")
    @MethodSource("table")
    void everyProviderJudgesEveryFailureTheSameWay(Provider provider, Failure failure) throws IOException {
        List<HttpCall> calls = new ArrayList<>();
        Reply reply = failure.reply().apply(provider);
        boolean silent = failure.name().startsWith("silence"); // only then the real limit would have to run out
        try (LoopbackServer server = new LoopbackServer(reply == NOBODY ? new Reply[0] : new Reply[] {reply})) {
            SendOutcome out = provider.send(new HttpTransport() {
                @Override
                public HttpReply post(HttpCall call) throws IOException {
                    calls.add(call);
                    return REAL.post(silent ? new HttpCall(call.uri(), call.contentType(), call.body(), call.authorization(),
                            Duration.ofMillis(300)) : call);
                }

                @Override
                public HttpReply get(HttpCall call) {
                    throw new AssertionError("sending never uses GET");
                }
            }, reply == NOBODY ? closedPort() : server.baseUrl());

            assertEquals(failure.expected() == null ? provider.goodOutcome : failure.expected(), out.status(), out.detail());
            assertEquals(1, calls.size(), "no retry");
            assertEquals(reply == NOBODY ? 0 : 1, server.requests().size());
            assertEquals(Duration.ofSeconds(provider.seconds), calls.get(0).timeout(), "the time limit this provider promises");
            for (String hidden : List.of(GatewayFixtures.SECRET, GatewayFixtures.BODY, "9171234567", "127.0.0.1")) {
                assertFalse(out.summary().contains(hidden), out.summary());
            }
        }
    }
}
