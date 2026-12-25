package io.github.codeexplorer430.sinyal.provider;

import static io.github.codeexplorer430.sinyal.provider.GatewayFixtures.SECRET;
import static io.github.codeexplorer430.sinyal.provider.GatewayFixtures.profile;
import static io.github.codeexplorer430.sinyal.provider.GatewayFixtures.request;
import static io.github.codeexplorer430.sinyal.provider.GatewayFixtures.secrets;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
import java.nio.charset.StandardCharsets;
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
    private static final ProviderProfile JASMIN = jasmin("http://127.0.0.1:1401");
    private static final Map<ProviderType, String> GOOD = Map.of(
            ProviderType.TWILIO, "{\"sid\":\"" + SID + "\",\"status\":\"active\",\"auth_token\":\"from-the-provider\"}",
            ProviderType.VONAGE, "{\"value\":10.28,\"autoReload\":false}",
            ProviderType.JASMIN, "{\"balance\": 100.0, \"sms_count\": \"ND\"}");

    private static ProviderProfile jasmin(String baseUrl) {
        return profile(ProviderType.JASMIN, Map.of("baseUrl", baseUrl, "username", "foo", "from", "Sinyal", "tags", "1"));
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
            JASMIN  | POST | http://127.0.0.1:1401/balance
            """)
    void theseAreTheOnlyRequestsAndTheSecretIsNotInTheAddress(ProviderType type, String method, String address) {
        FakeTransport transport = new FakeTransport(new HttpReply(200, GOOD.get(type), false));
        assertTrue(answer(of(type), transport).accepted());
        assertEquals(List.of(method), transport.methods);
        HttpCall call = transport.calls.get(0);
        assertEquals(address, call.uri().toString());
        if (type == ProviderType.JASMIN) {
            assertEquals("username=foo&password=" + SECRET, new String(call.body(), StandardCharsets.UTF_8));
            assertNull(call.authorization());
        } else {
            assertEquals(HttpCall.basic(type == ProviderType.TWILIO ? SID : "abcd1234", SECRET), call.authorization());
            assertNull(call.body());
        }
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

    /** Whatever a user can save as an address, the test asks one fixed path that is not the one a send of that profile uses. */
    @Test
    void noTestRequestCanReachASendingPath() {
        List<ProviderProfile> profiles = new ArrayList<>(List.of(TWILIO, VONAGE));
        for (String base : List.of("http://127.0.0.1:1401", "http://127.0.0.1:1401/", "https://sms.example.com/send", "https://sms.example.com/send/",
                "https://sms.example.com/a/send%3F", "https://sms.example.com/send;x", "https://sms.example.com/send%23",
                "https://sms.example.com/send?to=1", "https://sms.example.com/send#", "https://sms.example.com/x/../send")) {
            profiles.add(jasmin(base));
        }
        int tested = 0;
        for (ProviderProfile p : profiles) {
            FakeTransport test = new FakeTransport(new HttpReply(200, "{}", false));
            answer(p, test);
            FakeTransport send = new FakeTransport(new HttpReply(200, "{}", false));
            ProviderRegistry.withAllProviders(send, null, ready(p)).gateway(p.type()).orElseThrow().send(request(p));
            assertEquals(send.calls.size(), test.calls.size(), "both refuse the same addresses");
            if (test.calls.isEmpty()) {
                continue;
            }
            tested++;
            URI asked = test.calls.get(0).uri();
            String path = asked.getPath();
            assertTrue(path.endsWith("/balance") || path.endsWith("/get-balance") || path.endsWith("/Accounts/" + SID + ".json"), path);
            assertNull(asked.getRawQuery());
            assertNull(asked.getRawFragment());
            assertFalse(asked.equals(send.calls.get(0).uri()), path);
            String body = test.calls.get(0).body() == null ? "" : new String(test.calls.get(0).body(), StandardCharsets.UTF_8);
            assertFalse(body.contains("to=") || body.contains("content=") || body.contains("text="), "nothing that makes a message");
        }
        assertEquals(9, tested, "Twilio, Vonage and the seven addresses that may be used");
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
            JASMIN | 200 | {"other":"leak-me"}   | Unexpected answer
            JASMIN | 201 | {"balance":1,"sms_count":1} | Unexpected answer
            JASMIN | 302 | leak-me               | Unexpected answer
            JASMIN | 400 | "leak-me"             | Request refused
            JASMIN | 403 | "leak-me"             | Credentials refused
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
        ProviderProfile p = profile(ProviderType.JASMIN, Map.of("baseUrl", "https://sms.example.com", "username", "foo", "password.useEnv", "true"));
        ConnectionTest.Answer answer = new ConnectionTest(transport, untrusted).run(p);
        assertEquals("Not tested", answer.title());
        assertTrue(answer.detail().contains("not trusted"), answer.detail());
        assertEquals(List.of(), lookups);
        for (ProviderProfile bad : List.of(jasmin("http://sms.example.com"), profile(ProviderType.TWILIO, Map.of("accountSid", "AC1/../x", "from", "1234")))) {
            assertEquals("Not tested", new ConnectionTest(transport, ready(bad)).run(bad).title());
        }
        assertEquals("Not tested", new ConnectionTest(transport, new SecretStore(name -> null)).run(TWILIO).title());
        assertTrue(transport.calls.isEmpty());
    }

    /** The real transport against loopback: one request, nothing followed, no secret in the request line. */
    @Test
    void overTheRealTransportARedirectIsNotFollowed() throws IOException {
        try (LoopbackServer server = new LoopbackServer(Reply.json(200, GOOD.get(ProviderType.TWILIO)), Reply.json(302, "{}"),
                Reply.json(200, GOOD.get(ProviderType.JASMIN)))) {
            URI here = URI.create(server.baseUrl());
            JdkHttpTransport real = new JdkHttpTransport();
            assertTrue(new ConnectionTest(real, ready(TWILIO), here, here).run(TWILIO).accepted());
            assertEquals("Unexpected answer", new ConnectionTest(real, ready(VONAGE), here, here).run(VONAGE).title());
            assertTrue(answer(jasmin(server.baseUrl()), real).accepted());
            assertEquals(List.of("GET /2010-04-01/Accounts/" + SID + ".json HTTP/1.1", "GET /account/get-balance HTTP/1.1",
                    "POST /balance HTTP/1.1"), server.requests().stream().map(LoopbackServer.Captured::requestLine).toList());
        }
    }

    /** The question names the server and both credentials, and promises only what the documentation says. */
    @Test
    void theQuestionNamesTheServerAndWhatGoesThere() {
        assertTrue(ConnectionTest.question(TWILIO).contains("https://api.twilio.com and sends your Account SID and Auth Token"));
        assertTrue(ConnectionTest.question(VONAGE).contains("https://rest.nexmo.com and sends your API key and API secret"));
        assertTrue(ConnectionTest.question(JASMIN).contains("http://127.0.0.1:1401 and sends your username and password"));
        for (ProviderProfile p : List.of(TWILIO, VONAGE, JASMIN)) {
            assertTrue(ConnectionTest.question(p).contains("No message is sent. The provider's documentation names no cost"));
        }
    }
}
