package io.github.codeexplorer430.sinyal.provider;

import static io.github.codeexplorer430.sinyal.provider.GatewayFixtures.SECRET;
import static io.github.codeexplorer430.sinyal.provider.GatewayFixtures.profile;
import static io.github.codeexplorer430.sinyal.provider.GatewayFixtures.request;
import static io.github.codeexplorer430.sinyal.provider.GatewayFixtures.secrets;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.codeexplorer430.sinyal.net.HttpCall;
import io.github.codeexplorer430.sinyal.net.HttpReply;
import io.github.codeexplorer430.sinyal.net.HttpTransport;
import io.github.codeexplorer430.sinyal.net.JdkHttpTransport;
import io.github.codeexplorer430.sinyal.net.LoopbackServer;
import io.github.codeexplorer430.sinyal.net.LoopbackServer.Reply;
import io.github.codeexplorer430.sinyal.provider.GatewayFixtures.FakeTransport;
import java.io.IOException;
import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

/** REQ-05: the full list of requests that may test a connection, what their answers mean, and what they never do. */
class ConnectionTestTest {

    private static final String SID = "AC" + "0a".repeat(16);
    private static final ProviderProfile TWILIO = profile(ProviderType.TWILIO, Map.of("accountSid", SID, "from", "+15005550006"));
    private static final ProviderProfile VONAGE = profile(ProviderType.VONAGE, Map.of("apiKey", "abcd1234", "from", "Sinyal"));
    private static final ProviderProfile JASMIN = jasmin("http://127.0.0.1:8080");
    private static final ProviderProfile JASMIN_WITHOUT_REST = jasmin("");
    private static final Map<ProviderType, String> GOOD = Map.of(
            ProviderType.JASMIN, "{\"data\": {\"balance\": \"10.28\", \"sms_count\": \"ND\"}}",
            ProviderType.TWILIO, "{\"sid\":\"" + SID + "\",\"status\":\"active\",\"auth_token\":\"from-the-provider\"}",
            ProviderType.VONAGE, "{\"value\":10.28,\"autoReload\":false}");

    private static ProviderProfile jasmin(String restUrl) {
        return profile(ProviderType.JASMIN, Map.of("baseUrl", "http://127.0.0.1:1401", "username", "foo", "restUrl", restUrl));
    }

    private static ProviderProfile of(ProviderType type) {
        return switch (type) {
            case TWILIO -> TWILIO;
            case VONAGE -> VONAGE;
            case JASMIN -> JASMIN;
            case GAMMU -> profile(type, Map.of("executable", "gammu-smsd-inject", "timeoutSeconds", "20"));
            case ANDROID_GATEWAY -> profile(type, Map.of("baseUrl", "http://127.0.0.1:8080", "username", "u"));
            case SIMULATOR -> ProviderProfile.simulator(SimulatorScenario.SUCCESS);
        };
    }

    private static SecretStore ready(ProviderProfile p) {
        return secrets(p, ProviderSchema.fields(p.type()).stream().filter(ProviderField::secret).map(ProviderField::key).findFirst()
                .orElse("none"));
    }

    private static ConnectionTest.Answer answer(ProviderProfile p, HttpTransport transport) {
        return new ConnectionTest(transport, ready(p)).run(p);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            TWILIO  | GET  | https://api.twilio.com/2010-04-01/Accounts/AC0a0a0a0a0a0a0a0a0a0a0a0a0a0a0a0a.json
            VONAGE  | GET  | https://rest.nexmo.com/account/get-balance
            JASMIN  | GET  | http://127.0.0.1:8080/secure/balance
            """)
    void theseAreTheOnlyRequestsAndTheSecretIsNotInTheAddress(ProviderType type, String method, String address) {
        FakeTransport transport = new FakeTransport(new HttpReply(200, GOOD.get(type), false));
        assertTrue(answer(of(type), transport).accepted());
        assertEquals(List.of(method), transport.methods);
        HttpCall call = transport.calls.get(0);
        assertEquals(address, call.uri().toString());
        assertEquals(HttpCall.basic(switch (type) {
            case TWILIO -> SID;
            case VONAGE -> "abcd1234";
            default -> "foo";
        }, SECRET), call.authorization());
        assertNull(call.body());
        assertEquals(Duration.ofSeconds(15), call.timeout(), "the form says so while it waits");
    }

    @ParameterizedTest
    @EnumSource(names = {"SIMULATOR", "GAMMU", "ANDROID_GATEWAY"})
    void theOthersSayWhyAndContactNobody(ProviderType type) {
        FakeTransport transport = new FakeTransport(new HttpReply(200, "{}", false));
        ConnectionTest.Answer answer = answer(of(type), transport);
        assertFalse(answer.accepted());
        assertNotNull(ConnectionTest.whyNot(type));
        assertEquals(ConnectionTest.whyNot(type), answer.detail());
        assertTrue(transport.calls.isEmpty());
    }

    @Test
    void noTestRequestCanReachASendingPath() {
        for (ProviderProfile p : List.of(TWILIO, VONAGE, JASMIN, JASMIN_WITHOUT_REST)) {
            FakeTransport test = new FakeTransport(new HttpReply(200, "{}", false));
            answer(p, test);
            FakeTransport send = new FakeTransport(new HttpReply(200, "{}", false));
            ProviderRegistry.withAllProviders(send, null, ready(p)).gateway(p.type()).orElseThrow().send(request(p));
            assertEquals(List.of("GET"), test.methods, "nothing is handed over that could be a message");
            assertEquals(List.of("POST"), send.methods);
            assertNotEquals(send.calls.get(0).uri(), test.calls.get(0).uri());
            assertNull(test.calls.get(0).uri().getRawQuery());
        }
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            TWILIO | 200 | {"sid":"AC11111111111111111111111111111111"} | Unexpected answer
            TWILIO | 401 | {"message":"leak-me"} | Credentials refused
            TWILIO | 403 | {"message":"leak-me"} | Request refused
            TWILIO | 404 | leak-me               | Unexpected answer
            VONAGE | 200 | {"value":"leak-me"}   | Unexpected answer
            VONAGE | 200 | <html>leak-me</html>  | Unexpected answer
            VONAGE | 401 | leak-me               | Credentials refused
            VONAGE | 429 | leak-me               | No usable answer
            VONAGE | 201 | {"value":1}           | Unexpected answer
            VONAGE | 302 | leak-me               | Unexpected answer
            VONAGE | 400 | leak-me               | Unexpected answer
            VONAGE | 403 | leak-me               | Credentials refused
            VONAGE | 500 | leak-me               | Unexpected answer
            JASMIN | 200 | {"data": "leak-me"}   | Unexpected answer
            JASMIN | 200 | {"data": {"balance": "leak-me"}} | Unexpected answer
            JASMIN | 400 | leak-me               | Credentials refused
            JASMIN | 401 | leak-me               | Credentials refused
            JASMIN | 403 | leak-me               | Credentials refused
            JASMIN | 404 | leak-me               | Unexpected answer
            JASMIN | 500 | leak-me               | Unexpected answer
            """, quoteCharacter = '`')
    void otherAnswersAreNamedWithoutProviderText(ProviderType type, int status, String body, String title) {
        ConnectionTest.Answer answer = answer(of(type), new FakeTransport(new HttpReply(status, body, false)));
        assertFalse(answer.accepted());
        assertEquals(title, answer.title());
        assertFalse(answer.toString().contains("leak-me"));
    }

    @Test
    void anAcceptedAnswerClaimsNoMoreAndShowsNothingOfTheAccount() {
        GOOD.forEach((type, body) -> {
            ConnectionTest.Answer answer = answer(of(type), new FakeTransport(new HttpReply(200, body, false)));
            assertEquals("The server answered and accepted the credentials. That does not prove that messages can be sent.", answer.detail());
            assertFalse(answer.toString().matches("(?s).*(10\\.28|100|from-the-provider|" + SID + ").*"), answer.toString());
            assertFalse(answer(of(type), new FakeTransport(new HttpReply(200, body, true))).accepted(), "cut off");
        });
        assertTrue(answer(TWILIO, new FakeTransport(new HttpReply(403, "", false))).detail().contains("Test credentials always get this"));
    }

    @Test
    void aConnectionThatFailsSaysNothingAboutTheCredentials() {
        assertEquals("Could not connect", answer(TWILIO, new FakeTransport(new HttpTransport.ConnectFailure("leak-me"))).title());
        ConnectionTest.Answer broken = answer(TWILIO, new FakeTransport(new IOException("leak-me")));
        assertEquals("No usable answer", broken.title());
        assertFalse(broken.toString().contains("leak-me"));
    }

    @Test
    void withoutTrustNoCredentialIsReadAndNobodyIsContacted() {
        FakeTransport transport = new FakeTransport(new HttpReply(200, "{}", false));
        List<String> lookups = new ArrayList<>();
        SecretStore untrusted = new SecretStore(name -> {
            lookups.add(name);
            return SECRET;
        });
        ProviderProfile p = profile(ProviderType.JASMIN, Map.of("baseUrl", "https://sms.example.com:1401", "username", "foo",
                "restUrl", "https://sms.example.com:8080", "password.useEnv", "true"));
        ConnectionTest.Answer answer = new ConnectionTest(transport, untrusted).run(p);
        assertEquals("Not tested", answer.title());
        assertTrue(answer.detail().contains("not trusted"), answer.detail());
        assertEquals(List.of(), lookups);
        ProviderProfile bad = profile(ProviderType.TWILIO, Map.of("accountSid", "AC1/../x", "from", "1234"));
        assertEquals("Not tested", new ConnectionTest(transport, ready(bad)).run(bad).title());
        assertEquals("Not tested", new ConnectionTest(transport, new SecretStore(name -> null)).run(TWILIO).title());
        assertTrue(transport.calls.isEmpty());
    }

    /** Jasmin's two interfaces are two servers. Trust in one must not carry the password to the other. */
    @Test
    void trustCoversBothAddressesOfJasminAndEndsWhenEitherChanges() {
        SecretStore store = ready(JASMIN);
        assertTrue(store.isOriginTrusted(JASMIN));
        for (ProviderProfile changed : List.of(jasmin("http://127.0.0.1:8081"), JASMIN_WITHOUT_REST, jasmin("http://sms.example.com"))) {
            FakeTransport transport = new FakeTransport(new HttpReply(200, GOOD.get(ProviderType.JASMIN), false));
            assertFalse(store.isOriginTrusted(changed));
            assertEquals("Not tested", new ConnectionTest(transport, store).run(changed).title());
            assertTrue(transport.calls.isEmpty());
        }
        store.trustOrigin(jasmin("http://sms.example.com")); // plain http over a network: no trust at all
        assertFalse(store.isOriginTrusted(jasmin("http://sms.example.com")));
    }

    @Test
    void withoutARestAddressJasminIsOnlyAskedWhetherItIsThere() {
        FakeTransport transport = new FakeTransport(new HttpReply(200, "Jasmin/PONG", false));
        ConnectionTest.Answer answer = answer(JASMIN_WITHOUT_REST, transport);
        assertEquals(ConnectionTest.Verdict.REACHED, answer.verdict());
        assertFalse(answer.accepted());
        assertEquals("Jasmin answers", answer.title());
        assertTrue(answer.detail().contains("were not checked"), answer.detail());
        HttpCall call = transport.calls.get(0);
        assertEquals("http://127.0.0.1:1401/ping", call.uri().toString());
        assertNull(call.authorization(), "no credential for a question that needs none");
        assertNull(call.body());
        for (HttpReply other : List.of(new HttpReply(200, "<html>sign in</html>", false), new HttpReply(401, "Jasmin/PONG", false),
                new HttpReply(200, "Jasmin/PONG", true))) {
            assertEquals("Unexpected answer", answer(JASMIN_WITHOUT_REST, new FakeTransport(other)).title());
        }
    }

    /** Its REST interface splits the sign-in at every colon and then fails with 500. */
    @Test
    void aColonThatJasminCannotReadIsNamedBeforeAnybodyIsContacted() {
        FakeTransport transport = new FakeTransport(new HttpReply(200, GOOD.get(ProviderType.JASMIN), false));
        SecretStore store = new SecretStore(name -> null);
        store.put(JASMIN.id(), "password", "with:colon".toCharArray());
        store.trustOrigin(JASMIN);
        ConnectionTest.Answer answer = new ConnectionTest(transport, store).run(JASMIN);
        assertEquals("Not tested", answer.title());
        assertTrue(answer.detail().contains("colon"), answer.detail());
        assertFalse(answer.detail().contains("with:colon"));
        assertTrue(transport.calls.isEmpty());
    }

    /** The real transport against loopback: one request, nothing followed, no secret in the request line. */
    @Test
    void overTheRealTransportARedirectIsNotFollowedAndALongAnswerIsNotTrusted() throws IOException {
        try (LoopbackServer server = new LoopbackServer(Reply.json(200, GOOD.get(ProviderType.TWILIO)), Reply.json(302, "{}"),
                Reply.json(200, GOOD.get(ProviderType.VONAGE) + " ".repeat(HttpCall.MAX_RESPONSE_BYTES)))) {
            URI here = URI.create(server.baseUrl());
            JdkHttpTransport real = new JdkHttpTransport();
            assertTrue(new ConnectionTest(real, ready(TWILIO), here, here).run(TWILIO).accepted());
            assertEquals("Unexpected answer", new ConnectionTest(real, ready(VONAGE), here, here).run(VONAGE).title());
            assertEquals("Unexpected answer", new ConnectionTest(real, ready(VONAGE), here, here).run(VONAGE).title(), "cut off");
            assertEquals(List.of("GET /2010-04-01/Accounts/" + SID + ".json HTTP/1.1", "GET /account/get-balance HTTP/1.1",
                    "GET /account/get-balance HTTP/1.1"), server.requests().stream().map(LoopbackServer.Captured::requestLine).toList());
        }
    }

    /** The question names the server and both credentials, and promises only what the documentation says. */
    @Test
    void theQuestionNamesTheServerAndWhatGoesThere() {
        assertTrue(ConnectionTest.question(TWILIO).contains("https://api.twilio.com and sends your Account SID and Auth Token"));
        assertTrue(ConnectionTest.question(VONAGE).contains("https://rest.nexmo.com and sends your API key and API secret"));
        String jasmin = ConnectionTest.question(JASMIN);
        assertTrue(jasmin.contains("http://127.0.0.1:8080 and sends your username and password"), jasmin);
        assertTrue(jasmin.contains("No message is sent."), jasmin);
        assertTrue(jasmin.contains("its own access log"), "the one cost of this test: " + jasmin);
        String ping = ConnectionTest.question(JASMIN_WITHOUT_REST);
        assertTrue(ping.contains("http://127.0.0.1:1401 ") && ping.contains("No username, password or message is sent."), ping);
        for (ProviderProfile p : List.of(TWILIO, VONAGE)) {
            assertTrue(ConnectionTest.question(p).contains("No message is sent. The provider's documentation names no cost"));
        }
    }
}
