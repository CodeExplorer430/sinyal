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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.codeexplorer430.sinyal.domain.DeliveryStatus;
import io.github.codeexplorer430.sinyal.domain.PhoneNumber;
import io.github.codeexplorer430.sinyal.domain.SendOutcome;
import io.github.codeexplorer430.sinyal.domain.Unconfirmed;
import io.github.codeexplorer430.sinyal.net.HttpCall;
import io.github.codeexplorer430.sinyal.net.HttpReply;
import io.github.codeexplorer430.sinyal.net.HttpTransport;
import io.github.codeexplorer430.sinyal.net.JdkHttpTransport;
import io.github.codeexplorer430.sinyal.net.LoopbackServer;
import io.github.codeexplorer430.sinyal.net.LoopbackServer.Reply;
import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** ADR 0015: an outcome may claim only what the provider's documented reply proves. */
class OutcomeEvidenceTest {

    private static final String HEX32 = "0123456789abcdef0123456789ABCDEF";
    private static final String SECRET_TEXT = "raw-provider-text";

    private static final ProviderProfile VONAGE = profile(ProviderType.VONAGE, Map.of("apiKey", "abcd1234", "from", "Sinyal"));
    private static final ProviderProfile TWILIO = profile(ProviderType.TWILIO,
            Map.of("accountSid", "AC" + "0".repeat(32), "from", "+15005550006"));
    private static final ProviderProfile JASMIN = profile(ProviderType.JASMIN,
            Map.of("baseUrl", "http://127.0.0.1:1401", "username", "foo"));
    private static final ProviderProfile ANDROID = profile(ProviderType.ANDROID_GATEWAY,
            Map.of("baseUrl", "http://127.0.0.1:8080", "username", "dev"));

    private static SendOutcome judge(ProviderProfile p, int status, String body) {
        return send(p, new GatewayFixtures.FakeTransport(new HttpReply(status, body, false)), GatewayFixtures.BODY);
    }

    private static SendOutcome send(ProviderProfile p, GatewayFixtures.FakeTransport tr, String text) {
        SendOutcome out = switch (p.type()) {
            case VONAGE -> new VonageGateway(tr, secrets(p, "apiSecret")).send(request(p, text));
            case TWILIO -> new TwilioGateway(tr, secrets(p, "authToken")).send(request(p, text));
            case JASMIN -> new JasminGateway(tr, secrets(p, "password")).send(request(p, text));
            default -> new AndroidGateway(tr, secrets(p, "password")).send(request(p, text));
        };
        assertFalse(out.summary().contains(SECRET_TEXT), "provider text is never shown: " + out.summary());
        assertTrue(tr.calls.size() <= 1, "no retry");
        return out;
    }

    // ---------------------------------------------------------------- OWN-1
    /** What a person reads in History later depends on this reason, so each cause has its own. */
    @Test
    void anUnconfirmedSendSaysWhy() {
        for (ProviderProfile p : List.of(ANDROID, JASMIN, TWILIO, VONAGE)) {
            assertEquals(Unconfirmed.NO_ANSWER, send(p, new GatewayFixtures.FakeTransport(new java.io.IOException("x")), "Hi").why());
            assertEquals(Unconfirmed.UNCLEAR_ANSWER, judge(p, 200, "not what was asked for").why(), p.type().name());
            assertEquals(Unconfirmed.UNCLEAR_ANSWER, judge(p, 502, "").why(), p.type().name());
        }
        assertEquals(Unconfirmed.PARTLY_TAKEN, judge(VONAGE, 200, vonage("\"2\"", "0", "5")).why());
        assertNull(judge(VONAGE, 200, vonage("\"1\"", "0")).why(), "only an unconfirmed result has one");
        assertThrows(IllegalArgumentException.class, () -> new SendOutcome(UNKNOWN, "x", false, null));
        assertThrows(IllegalArgumentException.class, () -> new SendOutcome(ACCEPTED, "x", false, Unconfirmed.NO_ANSWER));
        assertEquals("[no-answer, unclear-answer, partly-taken, closed-early, ended-early]",
                java.util.Arrays.stream(Unconfirmed.values()).map(Unconfirmed::code).toList().toString(), "history files hold these");
    }

    // ---------------------------------------------------------------- SIN-03 Vonage
    /** Each entry is a status; a trailing "!" leaves its message-id out. */
    private static String vonage(String count, String... statuses) {
        StringBuilder entries = new StringBuilder();
        for (String s : statuses) {
            boolean id = !s.endsWith("!");
            entries.append(entries.length() == 0 ? "" : ",").append("{\"status\":\"").append(id ? s : s.substring(0, s.length() - 1))
                    .append('"').append(id ? ",\"message-id\":\"0A0000000123ABCD1\"" : "").append('}');
        }
        return "{" + (count == null ? "" : "\"message-count\":" + count + ",") + "\"messages\":[" + entries + "]}";
    }

    @Test
    void vonageAcceptsOnlyWhenEveryPartIsAcceptedAndIdentified() {
        assertEquals(ACCEPTED, judge(VONAGE, 200, vonage("\"1\"", "0")).status());
        assertEquals(ACCEPTED, judge(VONAGE, 200, vonage("\"3\"", "0", "0", "0")).status());
    }

    @Test
    void vonageMixedPartsAreUnknownInAnyOrder() {
        for (String other : List.of("1", "2", "5", "9", "99")) {
            assertEquals(UNKNOWN, judge(VONAGE, 200, vonage("\"2\"", "0", other)).status(), "0 then " + other);
            assertEquals(UNKNOWN, judge(VONAGE, 200, vonage("\"2\"", other, "0")).status(), other + " then 0");
        }
    }

    @Test
    void vonageUniformRefusalsAreRejectedAndUniformThrottlingIsUnavailable() {
        for (String code : List.of("2", "3", "4", "6", "7", "8", "9", "10", "11", "12", "14", "15", "17", "22", "23", "29", "32", "33")) {
            assertEquals(REJECTED, judge(VONAGE, 200, vonage("\"1\"", code + "!")).status(), code);
        }
        assertEquals(REJECTED, judge(VONAGE, 200, vonage("\"2\"", "9!", "9!")).status());
        assertEquals(UNAVAILABLE, judge(VONAGE, 200, vonage("\"2\"", "1!", "1!")).status());
    }

    @Test
    void vonageAmbiguousOrUnsupportedRepliesAreUnknown() {
        Map<String, String> bad = Map.ofEntries(
                Map.entry("internal error", vonage("\"1\"", "5!")),
                Map.entry("undocumented status", vonage("\"1\"", SECRET_TEXT)),
                Map.entry("undocumented number", vonage("\"1\"", "77")),
                Map.entry("count too high", vonage("\"2\"", "0")),
                Map.entry("count too low", vonage("\"1\"", "0", "0")),
                Map.entry("no count", vonage(null, "0")),
                Map.entry("count is not a string", vonage("1", "0")),
                Map.entry("count is not a number", vonage("\"one\"", "0")),
                Map.entry("accepted without an id", vonage("\"1\"", "0!")),
                Map.entry("status is a number", "{\"message-count\":\"1\",\"messages\":[{\"status\":0,\"message-id\":\"A\"}]}"),
                Map.entry("blank id", "{\"message-count\":\"1\",\"messages\":[{\"status\":\"0\",\"message-id\":\" \"}]}"),
                Map.entry("id is a number", "{\"message-count\":\"1\",\"messages\":[{\"status\":\"0\",\"message-id\":7}]}"),
                Map.entry("second entry is not an object", "{\"message-count\":\"2\",\"messages\":[{\"status\":\"9\"},7]}"),
                Map.entry("zero entries", "{\"message-count\":\"0\",\"messages\":[]}"),
                Map.entry("cut short", "{\"message-count\":\"1\",\"messages\":[{\"status\":\"0\""));
        bad.forEach((name, body) -> assertEquals(UNKNOWN, judge(VONAGE, 200, body).status(), name));
    }

    // ---------------------------------------------------------------- SIN-06 Vonage request
    @Test
    void vonageTypeFollowsTheEncodingTheOperatorSaw() {
        assertEquals("text", vonageForm("Hello @ {} €").get("type"));
        Map<String, String> unicode = vonageForm("Kumusta ñ 你好 😀 ş");
        assertEquals("unicode", unicode.get("type"));
        assertEquals("Kumusta ñ 你好 😀 ş", unicode.get("text"));
    }

    private static Map<String, String> vonageForm(String text) {
        var tr = new GatewayFixtures.FakeTransport(new HttpReply(200, vonage("\"1\"", "0"), false));
        send(VONAGE, tr, text);
        HttpCall call = tr.calls.get(0);
        Map<String, String> form = new java.util.HashMap<>();
        for (String pair : new String(call.body(), StandardCharsets.UTF_8).split("&")) {
            String[] kv = pair.split("=", 2);
            form.put(kv[0], URLDecoder.decode(kv[1], StandardCharsets.UTF_8));
        }
        return form;
    }

    @ParameterizedTest
    @CsvSource({"Sinyal,true", "ABCDEFGHIJK,true", "ABCDEFGHIJKL,false", "639171234567,true", "123456789012345,true",
            "1234567890123456,false", "12345678901a,false", "Sin yal,false", "Sinyál,false", "+639171234567,false"})
    void vonageSenderIsUpTo15DigitsOrUpTo11LettersAndDigits(String sender, boolean ok) {
        assertEquals(ok, ProviderSchema.validate(ProviderType.VONAGE, Map.of("apiKey", "abcd1234", "from", sender)).isEmpty(), sender);
    }

    // ---------------------------------------------------------------- SIN-07 Twilio
    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '`', value = {
            "accepted | null | ACCEPTED", "queued | null | ACCEPTED", "scheduled | null | ACCEPTED", "sending | null | ACCEPTED",
            "sent | null | ACCEPTED", "delivered | null | ACCEPTED", "failed | 30008 | REJECTED", "undelivered | 30003 | REJECTED",
            "canceled | null | REJECTED", "queued | 30001 | UNKNOWN", "received | null | UNKNOWN", "receiving | null | UNKNOWN",
            "raw-provider-text | null | UNKNOWN"})
    void twilioStatusMustBeDocumentedForACreateReply(String status, String error, DeliveryStatus expected) {
        assertEquals(expected, judge(TWILIO, 201, "{\"sid\":\"SM" + HEX32 + "\",\"status\":\"" + status + "\",\"error_code\":" + error + "}")
                .status());
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"SM123\"", "\"AC0123456789abcdef0123456789abcdef\"", "\"SM0123456789abcdef0123456789abcdeg\"",
            "\"sm0123456789abcdef0123456789abcdef\"", "\"SM0123456789abcdef0123456789abcdef0\"", "\"SM0123456789abcdef0123456789abcde\"", "\"\"", "7", "null", "true"})
    void twilioNeedsAMessageSid(String sid) {
        assertEquals(UNKNOWN, judge(TWILIO, 201, "{\"sid\":" + sid + ",\"status\":\"queued\"}").status());
    }

    @Test
    void twilioTakesMmsStyleSidsAndRefusesMissingOrMistypedStatus() {
        assertEquals(ACCEPTED, judge(TWILIO, 201, "{\"sid\":\"MM" + HEX32 + "\",\"status\":\"queued\"}").status());
        assertEquals(UNKNOWN, judge(TWILIO, 201, "{\"sid\":\"SM" + HEX32 + "\"}").status());
        assertEquals(UNKNOWN, judge(TWILIO, 201, "{\"sid\":\"SM" + HEX32 + "\",\"status\":0}").status());
        assertEquals(UNKNOWN, judge(TWILIO, 201, "{\"sid\":\"SM" + HEX32 + "\",\"status\":\"\"}").status());
    }

    /** PROV-19: the number is Twilio's, the words are ours. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '`', value = {
            "400 | 21211 | Twilio code 21211: the recipient's number is not valid.",
            "400 | 21408 | Twilio code 21408: your account may not send to this region, or Twilio does not serve it.",
            "400 | 21606 | Twilio code 21606: your account cannot use this sender.",
            "400 | 21610 | Twilio code 21610: the recipient has opted out or is blocked for your account.",
            "400 | 21612 | Twilio code 21612: this sender cannot reach this number.",
            "400 | 21614 | Twilio code 21614: this is not a mobile number.",
            "401 | 20003 | Twilio code 20003.", "403 | 20008 | Twilio code 20008.", "400 | 1234 | Twilio code 1234.",
            "422 | 123456 | Twilio code 123456."})
    void twilioRefusalsNameTwiliosOwnCode(int status, String code, String shown) {
        SendOutcome out = judge(TWILIO, status, "{\"status\":" + status + ",\"message\":\"raw-provider-text\",\"code\":" + code
                + ",\"more_info\":\"raw-provider-text\"}");
        assertEquals(REJECTED, out.status());
        assertTrue(out.detail().contains("(HTTP " + status + ")") && out.detail().endsWith(" " + shown), out.detail());
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"21211\"", "\"raw-provider-text\"", "123", "1234567", "-21211", "21211.0", "2121e1", "21211.5", "null", "true",
            "[21211]", "{\"code\":21211}", "21211,\"code\":21211", "21211} trailing"})
    void anythingButAPlainCodeIsLeftOut(String code) {
        SendOutcome out = judge(TWILIO, 400, "{\"code\":" + code + "}");
        assertEquals("The provider rejected the request (HTTP 400).", out.detail());
        assertEquals(REJECTED, out.status());
    }

    @Test
    void aTwilioCodeNeverChangesWhatAStatusProves() {
        for (int status : new int[] {302, 408, 429, 500, 503}) {
            SendOutcome with = judge(TWILIO, status, "{\"code\":21211}");
            assertEquals(judge(TWILIO, status, ""), with, "HTTP " + status);
        }
        SendOutcome cut = send(TWILIO, new GatewayFixtures.FakeTransport(new HttpReply(400, "{\"code\":21211}", true)), GatewayFixtures.BODY);
        assertFalse(cut.detail().contains("21211"), "a reply that was cut is not read");
        SendOutcome failed = judge(TWILIO, 201, "{\"sid\":\"SM" + HEX32 + "\",\"status\":\"failed\",\"error_code\":30008}");
        assertEquals("Twilio reported the message as failed. Twilio code 30008.", failed.detail());
    }

    // ---------------------------------------------------------------- SIN-07 Jasmin
    @Test
    void jasminNeedsTheExactDocumentedSuccessLine() {
        assertEquals(QUEUED, judge(JASMIN, 200, "Success \"07033084-5cfd-4812-90a4-e4d24ffb6e3d\"").status());
        for (String body : List.of("Success", "Success \"\"", "Success \"id\"", "Successfully refused", "Success \"07033084-5cfd-4812-90a4-e4d24ffb6e3d",
                "Success \"07033084-5cfd-4812-90a4-e4d24ffb6e3d\" but raw-provider-text", "success \"07033084-5cfd-4812-90a4-e4d24ffb6e3d\"",
                "Errors were not found", "")) {
            assertEquals(UNKNOWN, judge(JASMIN, 200, body).status(), body);
        }
        assertEquals(REJECTED, judge(JASMIN, 200, "Error \"raw-provider-text\"").status());
    }

    // ---------------------------------------------------------------- SIN-07 Android
    @ParameterizedTest
    @CsvSource({"Pending,ACCEPTED", "Processed,ACCEPTED", "Sent,ACCEPTED", "Delivered,ACCEPTED", "Failed,REJECTED", "Cancelled,REJECTED",
            "Cancelling,UNKNOWN", "raw-provider-text,UNKNOWN", "pending,UNKNOWN"})
    void androidRespectsTheReportedState(String state, DeliveryStatus expected) {
        SendOutcome out = judge(ANDROID, 202, "{\"id\":\"PyDmBQZZXYmyxMwED8Fzy\",\"state\":\"" + state + "\"}");
        assertEquals(expected, out.status());
        assertFalse(out.detail().contains("delivered") && expected == ACCEPTED, "never claims delivery: " + out.detail());
    }

    @Test
    void androidNeedsAnIdAStateAndNoContradiction() {
        Map<String, String> bad = Map.of(
                "id is a number", "{\"id\":7,\"state\":\"Pending\"}",
                "id is blank", "{\"id\":\" \",\"state\":\"Pending\"}",
                "id is too long", "{\"id\":\"" + "x".repeat(37) + "\",\"state\":\"Pending\"}",
                "no state", "{\"id\":\"a\"}",
                "state is a number", "{\"id\":\"a\",\"state\":1}",
                "recipient failed", "{\"id\":\"a\",\"state\":\"Pending\",\"recipients\":[{\"phoneNumber\":\"x\",\"state\":\"Failed\"}]}",
                "recipient went out", "{\"id\":\"a\",\"state\":\"Failed\",\"recipients\":[{\"phoneNumber\":\"x\",\"state\":\"Sent\"}]}",
                "recipient is not an object", "{\"id\":\"a\",\"state\":\"Pending\",\"recipients\":[{\"state\":\"Pending\"},7]}",
                "recipients is text", "{\"id\":\"a\",\"state\":\"Pending\",\"recipients\":\"x\"}");
        bad.forEach((name, body) -> assertEquals(UNKNOWN, judge(ANDROID, 202, body).status(), name));
        assertEquals(ACCEPTED, judge(ANDROID, 202,
                "{\"id\":\"a\",\"state\":\"Pending\",\"recipients\":[{\"phoneNumber\":\"x\",\"state\":\"Pending\"}]}").status());
    }

    @Test
    void androidSimIsOneToThreeAsPublished() {
        for (String sim : List.of("1", "2", "3", "")) {
            assertTrue(ProviderSchema.validate(ProviderType.ANDROID_GATEWAY, Map.of("baseUrl", "https://10.0.0.2", "username", "u",
                    "simNumber", sim)).isEmpty(), sim);
        }
        for (String sim : List.of("0", "4", "10", "99")) {
            assertFalse(ProviderSchema.validate(ProviderType.ANDROID_GATEWAY, Map.of("baseUrl", "https://10.0.0.2", "username", "u",
                    "simNumber", sim)).isEmpty(), sim);
        }
    }

    // ---------------------------------------------------------------- shared
    @Test
    void aRequestTimeoutReportedByAProxyIsUnknown() {
        for (ProviderProfile p : List.of(VONAGE, TWILIO, JASMIN, ANDROID)) {
            assertEquals(UNKNOWN, judge(p, 408, "").status(), p.type().name());
        }
    }

    /** REQ-08: a reply that is not proper JSON proves nothing, however good it looks. */
    @Test
    void aGoodReplyThatIsNotStrictJsonIsUnknown() {
        Map<ProviderProfile, String> good = Map.of(
                VONAGE, vonage("\"1\"", "0"),
                TWILIO, "{\"sid\":\"SM" + HEX32 + "\",\"status\":\"queued\"}",
                ANDROID, "{\"id\":\"a\",\"state\":\"Pending\",\"recipients\":[{\"state\":\"Pending\"}]}");
        good.forEach((p, body) -> {
            String name = p.type().name();
            assertEquals(ACCEPTED, judge(p, 200, body).status(), name);
            assertEquals(UNKNOWN, judge(p, 200, body + " // comment").status(), name);
            assertEquals(UNKNOWN, judge(p, 200, body + body).status(), name);
            assertEquals(UNKNOWN, judge(p, 200, body.replace('"', '\'')).status(), name);
            for (String key : List.of("status", "state", "sid", "id")) { // first the bad value, then the good one that used to win
                String repeated = body.replaceAll("\"" + key + "\":", "\"" + key + "\":\"x\",\"" + key + "\":");
                assertEquals(repeated.equals(body) ? ACCEPTED : UNKNOWN, judge(p, 200, repeated).status(), name + " " + key);
            }
        });
    }

    /** SIN-02 at the level the operator sees: UNKNOWN, one request, and the send slot is free again. */
    @Test
    void aStalledReplyIsUnknownAndFreesTheSendSlot() throws IOException {
        try (LoopbackServer server = new LoopbackServer(Reply.stall(202, "{\"id\":\"a\"}", 2))) {
            ProviderProfile p = profile(ProviderType.ANDROID_GATEWAY, Map.of("baseUrl", server.baseUrl(), "username", "dev"));
            var real = new JdkHttpTransport();
            SmsGateway gateway = new AndroidGateway(new HttpTransport() {
                @Override
                public HttpReply post(HttpCall call) throws IOException {
                    return real.post(new HttpCall(call.uri(), call.contentType(), call.body(), call.authorization(),
                            Duration.ofSeconds(2)));
                }

                @Override
                public HttpReply get(HttpCall call) {
                    throw new AssertionError("sending never uses GET");
                }
            }, secrets(p, "password"));
            LiveMode mode = new LiveMode();
            mode.arm(p);
            mode.allowDestination(p, PhoneNumber.parse("09171234567").value().e164());
            try (SendService service = new SendService(new ProviderRegistry(Map.of(ProviderType.ANDROID_GATEWAY, gateway)), mode)) {
                var base = request(p);
                var confirmed = base.withAuthorization(mode.authorize(base));
                assertEquals(UNKNOWN, assertTimeoutPreemptively(Duration.ofSeconds(20), () -> service.sendNow(confirmed)).status());
                assertFalse(service.isBusy());
                assertEquals(1, server.requests().size());
            }
        }
    }
}
