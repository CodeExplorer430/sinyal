package io.github.codeexplorer430.sinyal.provider;

import static io.github.codeexplorer430.sinyal.provider.GatewayFixtures.BODY;
import static io.github.codeexplorer430.sinyal.provider.GatewayFixtures.SECRET;
import static io.github.codeexplorer430.sinyal.provider.GatewayFixtures.profile;
import static io.github.codeexplorer430.sinyal.provider.GatewayFixtures.request;
import static io.github.codeexplorer430.sinyal.provider.GatewayFixtures.secrets;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import io.github.codeexplorer430.sinyal.domain.DeliveryStatus;
import io.github.codeexplorer430.sinyal.domain.SendOutcome;
import io.github.codeexplorer430.sinyal.net.HttpReply;
import io.github.codeexplorer430.sinyal.net.HttpTransport;
import io.github.codeexplorer430.sinyal.net.JdkHttpTransport;
import io.github.codeexplorer430.sinyal.net.LoopbackServer;
import io.github.codeexplorer430.sinyal.net.LoopbackServer.Reply;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Request construction and response parsing against isolated loopback fixtures. No real provider is contacted. */
class GatewayContractTest {

    private static final String SID = "AC" + "0".repeat(32);
    private static final HttpTransport REAL = new JdkHttpTransport();

    private static String basic(String user) {
        return "Basic " + Base64.getEncoder().encodeToString((user + ":" + SECRET).getBytes(StandardCharsets.UTF_8));
    }

    private static void assertNoSecretLeak(SendOutcome outcome) {
        String text = outcome.summary();
        assertFalse(text.contains(SECRET) || text.contains("0917") || text.contains(BODY), text);
    }

    // ---------------------------------------------------------------- Android
    private static ProviderProfile android(String url) {
        return profile(ProviderType.ANDROID_GATEWAY, Map.of("baseUrl", url, "username", "dev"));
    }

    @Test
    void androidPostsJsonWithBasicAuthAndMapsAcceptedTo202() throws IOException {
        try (LoopbackServer server = new LoopbackServer(Reply.json(202, "{\"id\":\"abc\",\"state\":\"Pending\"}"))) {
            ProviderProfile p = android(server.baseUrl());
            SendOutcome out = new AndroidGateway(REAL, secrets(p, "password")).send(request(p));
            assertEquals(DeliveryStatus.ACCEPTED, out.status());
            var seen = server.only();
            assertEquals("POST /messages HTTP/1.1", seen.requestLine());
            assertEquals(basic("dev"), seen.header("Authorization"));
            assertTrue(seen.header("Content-Type").startsWith("application/json"));
            var json = JsonParser.parseString(seen.body()).getAsJsonObject();
            assertEquals(BODY, json.getAsJsonObject("textMessage").get("text").getAsString());
            assertEquals("+639171234567", json.getAsJsonArray("phoneNumbers").get(0).getAsString());
            assertFalse(seen.requestLine().contains(SECRET));
            assertNoSecretLeak(out);
        }
    }

    @Test
    void androidClassifiesErrors() throws IOException {
        assertAndroid(Reply.json(401, "{}"), DeliveryStatus.REJECTED);
        assertAndroid(Reply.json(400, "{}"), DeliveryStatus.REJECTED);
        assertAndroid(Reply.json(429, "{}"), DeliveryStatus.UNAVAILABLE);
        assertAndroid(Reply.json(503, "{}"), DeliveryStatus.UNKNOWN);
        assertAndroid(Reply.json(202, "not json"), DeliveryStatus.UNKNOWN);
        assertAndroid(Reply.json(202, "{\"state\":\"Pending\"}"), DeliveryStatus.UNKNOWN);
        assertAndroid(Reply.json(302, ""), DeliveryStatus.UNKNOWN);
    }

    private static void assertAndroid(Reply reply, DeliveryStatus expected) throws IOException {
        try (LoopbackServer server = new LoopbackServer(reply)) {
            ProviderProfile p = android(server.baseUrl());
            assertEquals(expected, new AndroidGateway(REAL, secrets(p, "password")).send(request(p)).status());
        }
    }

    @Test
    void androidWithoutPasswordNeverTouchesTheNetwork() {
        var transport = new GatewayFixtures.FakeTransport(new HttpReply(202, "{}", false));
        ProviderProfile p = android("http://127.0.0.1:9");
        SendOutcome out = new AndroidGateway(transport, new SecretStore(n -> null)).send(request(p));
        assertEquals(DeliveryStatus.UNAVAILABLE, out.status());
        assertTrue(transport.calls.isEmpty());
    }

    @Test
    void androidRefusesAnUnsafeAddressAtSendTime() {
        var transport = new GatewayFixtures.FakeTransport(new HttpReply(202, "{}", false));
        ProviderProfile p = android("http://example.com");
        assertEquals(DeliveryStatus.UNAVAILABLE, new AndroidGateway(transport, secrets(p, "password")).send(request(p)).status());
        assertTrue(transport.calls.isEmpty());
    }

    @Test
    void passwordFromEnvironmentVariableIsUsed() throws IOException {
        try (LoopbackServer server = new LoopbackServer(Reply.json(202, "{\"id\":\"1\",\"state\":\"Pending\"}"))) {
            ProviderProfile p = profile(ProviderType.ANDROID_GATEWAY, Map.of("baseUrl", server.baseUrl(), "username", "dev",
                    "password.useEnv", "true"));
            String derived = ProviderSchema.fields(ProviderType.ANDROID_GATEWAY).get(2).envName(p.id());
            SecretStore env = new SecretStore(name -> name.equals(derived) ? SECRET : null);
            env.trustOrigin(p);
            assertEquals(DeliveryStatus.ACCEPTED, new AndroidGateway(REAL, env).send(request(p)).status());
            assertEquals(basic("dev"), server.only().header("Authorization"));
        }
    }

    // ---------------------------------------------------------------- Jasmin
    private static ProviderProfile jasmin(String url) {
        return profile(ProviderType.JASMIN, Map.of("baseUrl", url, "username", "foo", "from", "Sinyal"));
    }

    @Test
    void jasminPostsFormWithCredentialsInBodyNotUrl() throws IOException {
        try (LoopbackServer server = new LoopbackServer(Reply.text(200, "Success \"07033084-5cfd-4812-90a4-e4d24ffb6e3d\""))) {
            ProviderProfile p = jasmin(server.baseUrl());
            SendOutcome out = new JasminGateway(REAL, secrets(p, "password")).send(request(p));
            assertEquals(DeliveryStatus.QUEUED, out.status());
            var seen = server.only();
            assertEquals("POST /send HTTP/1.1", seen.requestLine());
            assertTrue(seen.body().contains("username=foo"));
            assertTrue(seen.body().contains("password=" + SECRET));
            assertTrue(seen.body().contains("to=%2B639171234567"));
            assertTrue(seen.body().contains("from=Sinyal"));
            assertTrue(seen.body().contains("content=Hello+from+the+fixture"));
            assertFalse(seen.body().contains("coding="));
            assertFalse(seen.requestLine().contains("password"));
            assertNoSecretLeak(out);
        }
    }

    @Test
    void jasminSendsUnicodeAsUcs2HexContent() throws IOException {
        try (LoopbackServer server = new LoopbackServer(Reply.text(200, "Success \"07033084-5cfd-4812-90a4-e4d24ffb6e3d\""))) {
            ProviderProfile p = jasmin(server.baseUrl());
            new JasminGateway(REAL, secrets(p, "password")).send(request(p, "Kumusta 😀"));
            assertTrue(server.only().body().contains("coding=8"));
            assertTrue(server.only().body().contains("hex-content=004b0075006d00750073007400610020d83dde00"));
            assertFalse(server.only().body().contains("content=Kumusta"));
        }
    }

    @Test
    void jasminClassifiesReplies() throws IOException {
        assertJasmin(Reply.text(403, "Error \"Authentication failure for username:foo\""), DeliveryStatus.REJECTED);
        assertJasmin(Reply.text(200, "Error \"No route found\""), DeliveryStatus.REJECTED);
        assertJasmin(Reply.text(500, "Error \"Cannot send submit_sm\""), DeliveryStatus.UNKNOWN);
        assertJasmin(Reply.text(200, "<html>proxy</html>"), DeliveryStatus.UNKNOWN);
    }

    private static void assertJasmin(Reply reply, DeliveryStatus expected) throws IOException {
        try (LoopbackServer server = new LoopbackServer(reply)) {
            ProviderProfile p = jasmin(server.baseUrl());
            assertEquals(expected, new JasminGateway(REAL, secrets(p, "password")).send(request(p)).status());
        }
    }

    // ---------------------------------------------------------------- Twilio
    private static ProviderProfile twilio(String from) {
        return profile(ProviderType.TWILIO, Map.of("accountSid", SID, "from", from));
    }

    @Test
    void twilioPostsFormToTheAccountMessagesResource() throws IOException {
        try (LoopbackServer server = new LoopbackServer(Reply.json(201, "{\"sid\":\"SM00000000000000000000000000000000\",\"status\":\"queued\"}"))) {
            ProviderProfile p = twilio("+15005550006");
            SendOutcome out = new TwilioGateway(REAL, secrets(p, "authToken"), URI.create(server.baseUrl())).send(request(p));
            assertEquals(DeliveryStatus.ACCEPTED, out.status());
            var seen = server.only();
            assertEquals("POST /2010-04-01/Accounts/" + SID + "/Messages.json HTTP/1.1", seen.requestLine());
            assertEquals(basic(SID), seen.header("Authorization"));
            assertTrue(seen.body().contains("To=%2B639171234567"));
            assertTrue(seen.body().contains("From=%2B15005550006"));
            assertTrue(seen.body().contains("Body=Hello+from+the+fixture"));
            assertNoSecretLeak(out);
        }
    }

    @Test
    void twilioUsesMessagingServiceSidWhenGiven() throws IOException {
        try (LoopbackServer server = new LoopbackServer(Reply.json(201, "{\"sid\":\"SM00000000000000000000000000000000\",\"status\":\"accepted\"}"))) {
            ProviderProfile p = twilio("MG" + "a".repeat(32));
            new TwilioGateway(REAL, secrets(p, "authToken"), URI.create(server.baseUrl())).send(request(p));
            assertTrue(server.only().body().contains("MessagingServiceSid=MG"));
            assertFalse(server.only().body().contains("From="));
        }
    }

    /** PROV-03: a name may start with MG too; only the full form of a service SID goes into its own field. */
    @Test
    void twilioSendsNamesAndShortCodesAsFrom() throws IOException {
        for (String from : new String[] {"MGA Clinic", "12345"}) {
            try (LoopbackServer server = new LoopbackServer(Reply.json(201, "{\"sid\":\"SM00000000000000000000000000000000\",\"status\":\"accepted\"}"))) {
                ProviderProfile p = twilio(from);
                new TwilioGateway(REAL, secrets(p, "authToken"), URI.create(server.baseUrl())).send(request(p));
                String body = server.only().body();
                assertTrue(body.contains("From=" + from.replace(' ', '+') + "&"), from);
                assertFalse(body.contains("MessagingServiceSid"), from);
            }
        }
    }

    @Test
    void twilioClassifiesReplies() throws IOException {
        assertTwilio(Reply.json(401, "{\"code\":20003}"), DeliveryStatus.REJECTED);
        assertTwilio(Reply.json(400, "{\"code\":21211}"), DeliveryStatus.REJECTED);
        assertTwilio(Reply.json(429, "{}"), DeliveryStatus.UNAVAILABLE);
        assertTwilio(Reply.json(500, "{}"), DeliveryStatus.UNKNOWN);
        assertTwilio(Reply.json(201, "{\"sid\":\"SM00000000000000000000000000000000\",\"status\":\"failed\"}"), DeliveryStatus.REJECTED);
        assertTwilio(Reply.json(201, "{\"status\":\"queued\"}"), DeliveryStatus.UNKNOWN);
        assertTwilio(Reply.json(201, "[]"), DeliveryStatus.UNKNOWN);
    }

    private static void assertTwilio(Reply reply, DeliveryStatus expected) throws IOException {
        try (LoopbackServer server = new LoopbackServer(reply)) {
            ProviderProfile p = twilio("+15005550006");
            assertEquals(expected, new TwilioGateway(REAL, secrets(p, "authToken"), URI.create(server.baseUrl()))
                    .send(request(p)).status());
        }
    }

    @Test
    void twilioAndVonageOriginsAreFixedToTheirVendors() {
        assertEquals("https://api.twilio.com", TwilioGateway.ORIGIN.toString());
        assertEquals("https://rest.nexmo.com", VonageGateway.ORIGIN.toString());
    }

    // ---------------------------------------------------------------- Vonage
    private static ProviderProfile vonage() {
        return profile(ProviderType.VONAGE, Map.of("apiKey", "abcd1234", "from", "Sinyal"));
    }

    @Test
    void vonagePostsFormWithBasicAuthAndStripsPlus() throws IOException {
        String ok = "{\"message-count\":\"1\",\"messages\":[{\"to\":\"639171234567\",\"message-id\":\"x\",\"status\":\"0\"}]}";
        try (LoopbackServer server = new LoopbackServer(Reply.json(200, ok))) {
            ProviderProfile p = vonage();
            SendOutcome out = new VonageGateway(REAL, secrets(p, "apiSecret"), URI.create(server.baseUrl())).send(request(p));
            assertEquals(DeliveryStatus.ACCEPTED, out.status());
            var seen = server.only();
            assertEquals("POST /sms/json HTTP/1.1", seen.requestLine());
            assertEquals(basic("abcd1234"), seen.header("Authorization"));
            assertTrue(seen.body().contains("to=639171234567"));
            assertTrue(seen.body().contains("from=Sinyal"));
            assertFalse(seen.body().contains("api_secret"));
            assertNoSecretLeak(out);
        }
    }

    @Test
    void vonageJudgesPerMessageStatusInsideHttp200() throws IOException {
        assertVonage(Reply.json(200, "{\"message-count\":\"1\",\"messages\":[{\"status\":\"1\"}]}"), DeliveryStatus.UNAVAILABLE);
        assertVonage(Reply.json(200, "{\"message-count\":\"1\",\"messages\":[{\"status\":\"2\",\"error-text\":\"Missing params\"}]}"),
                DeliveryStatus.REJECTED);
        assertVonage(Reply.json(200, "{\"message-count\":\"1\",\"messages\":[{\"status\":\"4\"}]}"), DeliveryStatus.REJECTED);
        assertVonage(Reply.json(200, "{\"message-count\":\"2\",\"messages\":[{\"status\":\"0\",\"message-id\":\"x\"},{\"status\":\"9\"}]}"),
                DeliveryStatus.UNKNOWN);
        assertVonage(Reply.json(200, "{\"messages\":[]}"), DeliveryStatus.UNKNOWN);
        assertVonage(Reply.json(200, "{}"), DeliveryStatus.UNKNOWN);
        assertVonage(Reply.json(200, "{\"messages\":[{}]}"), DeliveryStatus.UNKNOWN);
        assertVonage(Reply.json(401, "{}"), DeliveryStatus.REJECTED);
        assertVonage(Reply.json(502, "{}"), DeliveryStatus.UNKNOWN);
    }

    private static void assertVonage(Reply reply, DeliveryStatus expected) throws IOException {
        try (LoopbackServer server = new LoopbackServer(reply)) {
            ProviderProfile p = vonage();
            assertEquals(expected, new VonageGateway(REAL, secrets(p, "apiSecret"), URI.create(server.baseUrl()))
                    .send(request(p)).status());
        }
    }

    // ------------------------------------------------- transport failure classes
    @Test
    void connectFailureIsUnavailableButAmbiguousFailureIsUnknownForEveryHttpGateway() {
        ProviderProfile a = android("http://127.0.0.1:9");
        ProviderProfile j = jasmin("http://127.0.0.1:9");
        ProviderProfile t = twilio("+15005550006");
        ProviderProfile v = vonage();
        record Case(SmsGateway gateway, ProviderProfile profile) { }
        for (boolean connect : new boolean[] {true, false}) {
            IOException failure = connect ? new HttpTransport.ConnectFailure("x") : new IOException("boom " + SECRET);
            var tr = new GatewayFixtures.FakeTransport(failure);
            for (Case c : new Case[] {
                    new Case(new AndroidGateway(tr, secrets(a, "password")), a),
                    new Case(new JasminGateway(tr, secrets(j, "password")), j),
                    new Case(new TwilioGateway(tr, secrets(t, "authToken")), t),
                    new Case(new VonageGateway(tr, secrets(v, "apiSecret")), v)}) {
                SendOutcome out = c.gateway().send(request(c.profile()));
                assertEquals(connect ? DeliveryStatus.UNAVAILABLE : DeliveryStatus.UNKNOWN, out.status(), c.profile().type().name());
                assertNoSecretLeak(out);
            }
        }
    }

    @Test
    void oversizedSuccessReplyIsUnknownNotAccepted() {
        ProviderProfile t = twilio("+15005550006");
        var tr = new GatewayFixtures.FakeTransport(new HttpReply(201, "{\"sid\":\"SM00000000000000000000000000000000\",\"status\":\"queued\"}", true));
        assertEquals(DeliveryStatus.UNKNOWN, new TwilioGateway(tr, secrets(t, "authToken")).send(request(t)).status());
    }
}
