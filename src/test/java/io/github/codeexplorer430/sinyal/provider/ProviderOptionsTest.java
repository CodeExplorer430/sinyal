package io.github.codeexplorer430.sinyal.provider;

import static io.github.codeexplorer430.sinyal.provider.GatewayFixtures.profile;
import static io.github.codeexplorer430.sinyal.provider.GatewayFixtures.request;
import static io.github.codeexplorer430.sinyal.provider.GatewayFixtures.secrets;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import io.github.codeexplorer430.sinyal.domain.DeliveryStatus;
import io.github.codeexplorer430.sinyal.domain.SendOutcome;
import io.github.codeexplorer430.sinyal.domain.Unconfirmed;
import io.github.codeexplorer430.sinyal.net.JdkHttpTransport;
import io.github.codeexplorer430.sinyal.net.LoopbackServer;
import io.github.codeexplorer430.sinyal.net.LoopbackServer.Reply;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Android SIM selection and Jasmin priority/tags, against loopback fixtures only. */
class ProviderOptionsTest {

    private static final JdkHttpTransport REAL = new JdkHttpTransport();

    private static ProviderProfile android(String url, String sim) {
        Map<String, String> s = new HashMap<>(Map.of("baseUrl", url, "username", "dev"));
        if (sim != null) {
            s.put("simNumber", sim);
        }
        return profile(ProviderType.ANDROID_GATEWAY, s);
    }

    private static ProviderProfile jasmin(String url, Map<String, String> extra) {
        Map<String, String> s = new HashMap<>(Map.of("baseUrl", url, "username", "foo"));
        s.putAll(extra);
        return profile(ProviderType.JASMIN, s);
    }

    // ------------------------------------------------------------ Android SIM
    @Test
    void androidOmitsSimNumberForTheDeviceDefaultAndSendsAnIntegerOtherwise() throws IOException {
        for (String sim : new String[] {null, "", "1", "2"}) {
            try (LoopbackServer server = new LoopbackServer(Reply.json(202, "{\"id\":\"a\",\"state\":\"Pending\"}"))) {
                ProviderProfile p = android(server.baseUrl(), sim);
                SendOutcome out = new AndroidGateway(REAL, secrets(p, "password")).send(request(p));
                assertEquals(DeliveryStatus.ACCEPTED, out.status());
                var json = JsonParser.parseString(server.only().body()).getAsJsonObject();
                if (sim == null || sim.isEmpty()) {
                    assertFalse(json.has("simNumber"), "device default means the field is absent");
                } else {
                    assertTrue(json.get("simNumber").getAsJsonPrimitive().isNumber());
                    assertEquals(Integer.parseInt(sim), json.get("simNumber").getAsInt());
                    assertTrue(out.detail().contains("does not prove"), "acceptance is not proof the SIM exists");
                }
            }
        }
    }

    @Test
    void invalidSimValuesAreRefusedBeforeAnythingIsSent() {
        for (String bad : new String[] {"0", "-1", "abc", "1.5", "4", "100", "1 2", "01", " "}) {
            var transport = new GatewayFixtures.FakeTransport(new io.github.codeexplorer430.sinyal.net.HttpReply(202, "{\"id\":\"a\",\"state\":\"Pending\"}", false));
            ProviderProfile p = android("http://127.0.0.1:8080", bad.isBlank() ? "x" : bad);
            SendOutcome out = new AndroidGateway(transport, secrets(p, "password")).send(request(p));
            assertEquals(DeliveryStatus.UNAVAILABLE, out.status(), bad);
            assertTrue(transport.calls.isEmpty(), bad);
        }
        assertFalse(ProviderSchema.validate(ProviderType.ANDROID_GATEWAY,
                Map.of("baseUrl", "https://10.0.0.2:8443", "username", "u", "simNumber", "3")).stream()
                .anyMatch(s -> s.contains("SIM")));
    }

    @Test
    void aRefusedSimSelectionIsReportedAndNeverRetriedOnAnotherSim() throws IOException {
        try (LoopbackServer server = new LoopbackServer(Reply.json(400, "{\"message\":\"no such sim\"}"))) {
            ProviderProfile p = android(server.baseUrl(), "2");
            SendOutcome out = new AndroidGateway(REAL, secrets(p, "password")).send(request(p));
            assertEquals(DeliveryStatus.REJECTED, out.status());
            assertTrue(out.detail().contains("SIM 2") && out.detail().contains("does not switch"), out.detail());
            assertEquals(1, server.requests().size(), "exactly one attempt: no fallback to another SIM");
            assertFalse(out.summary().contains("no such sim"), "provider text is not echoed");
        }
    }

    /** SIN-07: the SIM choice changes the request and the refusal wording, never what a status proves. */
    @ParameterizedTest(name = "HTTP {0}, SIM {1} -> {2}")
    @CsvSource({
            "400,,REJECTED", "400,1,REJECTED", "400,2,REJECTED", "400,3,REJECTED",
            "401,,REJECTED", "401,1,REJECTED", "401,2,REJECTED", "401,3,REJECTED",
            "403,,REJECTED", "403,1,REJECTED", "403,2,REJECTED", "403,3,REJECTED",
            "408,,UNKNOWN", "408,1,UNKNOWN", "408,2,UNKNOWN", "408,3,UNKNOWN",
            "429,,UNAVAILABLE", "429,1,UNAVAILABLE", "429,2,UNAVAILABLE", "429,3,UNAVAILABLE",
            "500,,UNKNOWN", "500,1,UNKNOWN", "500,2,UNKNOWN", "500,3,UNKNOWN",
            "202,,ACCEPTED", "202,1,ACCEPTED", "202,2,ACCEPTED", "202,3,ACCEPTED"})
    void androidStatusMeansTheSameForEverySimChoice(int status, String sim, DeliveryStatus expected) throws IOException {
        String raw = "raw-provider-text +639171234567 " + GatewayFixtures.BODY;
        String reply = status == 202 ? "{\"id\":\"a\",\"state\":\"Pending\"}" : "{\"message\":\"" + raw + "\"}";
        try (LoopbackServer server = new LoopbackServer(Reply.json(status, reply))) {
            ProviderProfile p = android(server.baseUrl(), sim);
            SendOutcome out = new AndroidGateway(REAL, secrets(p, "password")).send(request(p));

            var sent = server.only(); // exactly one request: no retry, no other SIM
            var json = JsonParser.parseString(sent.body()).getAsJsonObject();
            if (sim == null) {
                assertFalse(json.has("simNumber"));
            } else {
                assertTrue(json.get("simNumber").getAsJsonPrimitive().isNumber());
                assertEquals(Integer.parseInt(sim), json.get("simNumber").getAsInt());
            }
            String shown = out.summary();
            for (String hidden : List.of(GatewayFixtures.SECRET, sent.header("Authorization").substring("Basic ".length()),
                    GatewayFixtures.BODY, "9171234567", "raw-provider-text", "127.0.0.1", String.valueOf(server.port()))) {
                assertFalse(shown.contains(hidden), shown);
            }
            assertEquals(expected, out.status(), shown);
            if (status == 400 && sim != null) {
                assertTrue(shown.contains("SIM " + sim) && shown.contains("does not switch"), shown);
            }
            if (status == 408) {
                assertEquals(Unconfirmed.UNCLEAR_ANSWER, out.why(), shown);
                assertFalse(shown.toLowerCase(Locale.ROOT).matches(".*(reject|refus|nothing was|not sent|again|retry|resend).*"), shown);
            }
        }
    }

    @Test
    void theConfirmationSummaryNamesTheSimChoice() {
        assertTrue(SendSummary.lines(android("https://10.0.0.2:8443", null)).contains("SIM: device default"));
        assertTrue(SendSummary.lines(android("https://10.0.0.2:8443", "2")).contains("SIM: 2"));
    }

    // ------------------------------------------------------------ Jasmin options
    @Test
    void jasminOmitsUnsetOptionsAndSendsPriorityAndTagsWhenSet() throws IOException {
        try (LoopbackServer server = new LoopbackServer(Reply.text(200, "Success \"07033084-5cfd-4812-90a4-e4d24ffb6e3d\""))) {
            ProviderProfile p = jasmin(server.baseUrl(), Map.of());
            new JasminGateway(REAL, secrets(p, "password")).send(request(p));
            String body = server.only().body();
            assertFalse(body.contains("priority=") || body.contains("tags="), body);
        }
        try (LoopbackServer server = new LoopbackServer(Reply.text(200, "Success \"07033084-5cfd-4812-90a4-e4d24ffb6e3d\""))) {
            ProviderProfile p = jasmin(server.baseUrl(), Map.of("priority", "3", "tags", "1,702", "allowedTags", "1,702,9901"));
            assertEquals(DeliveryStatus.QUEUED, new JasminGateway(REAL, secrets(p, "password")).send(request(p)).status());
            String body = server.only().body();
            assertTrue(body.contains("priority=3"), body);
            assertTrue(body.contains("tags=1%2C702"), body);
            assertFalse(body.contains("allowedTags"), "the approved list is local policy, never sent");
        }
    }

    @Test
    void jasminRefusesBadOrUnapprovedOptionsBeforeSending() {
        Map<String, Map<String, String>> bad = Map.of(
                "priority 4", Map.of("priority", "4"),
                "priority text", Map.of("priority", "high"),
                "tag injection", Map.of("tags", "1&username=admin"),
                "tag separator", Map.of("tags", "1;2"),
                "too many tags", Map.of("tags", "1,2,3,4,5,6,7,8,9"),
                "not approved", Map.of("tags", "5", "allowedTags", "1,2"));
        bad.forEach((name, extra) -> {
            var transport = new GatewayFixtures.FakeTransport(new io.github.codeexplorer430.sinyal.net.HttpReply(200, "Success \"x\"", false));
            ProviderProfile p = jasmin("http://127.0.0.1:1401", extra);
            SendOutcome out = new JasminGateway(transport, secrets(p, "password")).send(request(p));
            assertEquals(DeliveryStatus.UNAVAILABLE, out.status(), name);
            assertTrue(transport.calls.isEmpty(), name);
        });
    }

    @Test
    void jasminNoRouteIsRejectedWithAnHonestExplanation() throws IOException {
        try (LoopbackServer server = new LoopbackServer(Reply.text(412, "Error \"No route found\""))) {
            ProviderProfile p = jasmin(server.baseUrl(), Map.of("tags", "1"));
            SendOutcome out = new JasminGateway(REAL, secrets(p, "password")).send(request(p));
            assertEquals(DeliveryStatus.REJECTED, out.status());
            assertTrue(out.detail().contains("only influence"), out.detail());
            assertTrue(out.detail().contains("not connected") && out.detail().contains("HTTP 412"), "PROV-05: the other reason: " + out.detail());
        }
    }

    /** The second address is for the connection test (ADR 0021). A message goes to the first one only. */
    @Test
    void jasminNeverSendsToTheRestAddress() throws Exception {
        try (LoopbackServer api = new LoopbackServer(Reply.text(412, "Error \"No route found\"")); LoopbackServer rest = new LoopbackServer()) {
            ProviderProfile p = jasmin(api.baseUrl(), Map.of("restUrl", rest.baseUrl()));
            new JasminGateway(REAL, secrets(p, "password")).send(request(p));
            assertEquals(1, api.requests().size());
            assertEquals(0, rest.requests().size());
        }
    }

    /** PROV-05: Jasmin answers 403 for three things, so none of them is claimed. */
    @Test
    void jasmin403NamesEveryPossibleReasonAndNoServerText() throws IOException {
        for (String text : List.of("Authentication failure for username:foo", "User throughput exceeded", "Cannot charge submit_sm")) {
            try (LoopbackServer server = new LoopbackServer(Reply.text(403, "Error \"" + text + "\""))) {
                ProviderProfile p = jasmin(server.baseUrl(), Map.of());
                SendOutcome out = new JasminGateway(REAL, secrets(p, "password")).send(request(p));
                assertEquals(DeliveryStatus.REJECTED, out.status());
                assertEquals("Jasmin refused the request (HTTP 403). It does so for a wrong username or password, a rate limit, "
                        + "or a balance that is too low.", out.detail());
            }
        }
    }

    /** PROV-06: said beside the fields, never enforced: Jasmin's own documentation says 30. */
    @Test
    void jasminFormSaysHowLongUsernameAndPasswordMayBe() {
        for (ProviderField field : ProviderSchema.fields(ProviderType.JASMIN)) {
            assertEquals(List.of("username", "password").contains(field.key()), field.hint().contains("1 to 16 characters"), field.key());
        }
        assertTrue(ProviderSchema.validate(ProviderType.JASMIN, Map.of("baseUrl", "https://10.0.0.2", "username", "u".repeat(30))).isEmpty());
    }

    /** PROV-19 */
    @Test
    void theConfirmationSummaryNamesTwiliosTestSender() {
        Map<String, String> s = Map.of("accountSid", "AC" + "0".repeat(32), "from", "+15005550006");
        assertTrue(SendSummary.lines(profile(ProviderType.TWILIO, s)).contains("Sender: +15005550006 (Twilio's test sender)"));
        assertTrue(SendSummary.lines(profile(ProviderType.TWILIO, Map.of("from", "+15005550001"))).contains("Sender: +15005550001"));
    }

    @Test
    void jasminFormHasNoWayToAddHeadersUrlsCallbacksOrFreeParameters() {
        var keys = ProviderSchema.fields(ProviderType.JASMIN).stream().map(ProviderField::key).toList();
        assertEquals(java.util.List.of("baseUrl", "username", "password", "from", "restUrl", "priority", "tags", "allowedTags"), keys);
        assertTrue(ProviderSchema.fields(ProviderType.JASMIN).stream().filter(ProviderField::advanced).map(ProviderField::key)
                .toList().containsAll(java.util.List.of("priority", "tags", "allowedTags")));
    }
}
