package io.github.codeexplorer430.sinyal.provider;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import io.github.codeexplorer430.sinyal.domain.DeliveryStatus;
import io.github.codeexplorer430.sinyal.domain.Encoding;
import io.github.codeexplorer430.sinyal.domain.SendOutcome;
import io.github.codeexplorer430.sinyal.domain.SendRequest;
import io.github.codeexplorer430.sinyal.domain.Unconfirmed;
import io.github.codeexplorer430.sinyal.net.HttpCall;
import io.github.codeexplorer430.sinyal.net.HttpTransport;
import java.net.URI;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Vonage SMS API: POST /sms/json, form encoded, Basic auth. HTTP 200 does not mean success: each
 * part in the reply carries its own status, and only "0" with an ID means Vonage accepted it.
 */
public final class VonageGateway implements SmsGateway {

    static final URI ORIGIN = URI.create("https://rest.nexmo.com");

    /** Documented refusals. 5 (internal error) is left out: it does not say what happened to the message. */
    private static final Set<String> REFUSED = Set.of("2", "3", "4", "6", "7", "8", "9", "10", "11", "12", "14", "15", "17",
            "22", "23", "29", "32", "33");

    private final HttpTransport transport;
    private final SecretStore secrets;
    private final URI origin;

    public VonageGateway(HttpTransport transport, SecretStore secrets) {
        this(transport, secrets, ORIGIN);
    }

    VonageGateway(HttpTransport transport, SecretStore secrets, URI origin) {
        this.transport = transport;
        this.secrets = secrets;
        this.origin = origin;
    }

    @Override
    public SendOutcome send(SendRequest request) {
        var profile = request.profile();
        SendOutcome refusal = HttpOutcomes.preflight(profile, secrets);
        if (refusal != null) {
            return refusal;
        }
        var secret = secrets.resolve(profile, ProviderSchema.fields(ProviderType.VONAGE).get(2));
        String key = profile.settings().get("apiKey");
        String from = profile.settings().get("from");
        if (secret.isEmpty()) {
            return HttpOutcomes.NO_CREDENTIALS;
        }
        Map<String, String> form = new LinkedHashMap<>();
        form.put("from", from);
        form.put("to", request.recipient().e164().substring(1)); // Vonage expects digits without "+"
        form.put("text", request.body());
        // Without this Vonage assumes GSM text and characters outside it can arrive as "?".
        form.put("type", request.estimate().encoding() == Encoding.UNICODE ? "unicode" : "text");
        HttpCall call = new HttpCall(URI.create(origin + "/sms/json"), "application/x-www-form-urlencoded",
                HttpCall.form(form), HttpCall.basic(key, secret.get()), Duration.ofSeconds(20));
        return HttpOutcomes.post(transport, call, reply -> {
            var json = HttpOutcomes.json(reply.body());
            JsonElement messages = json.map(j -> j.get("messages")).orElse(null);
            if (messages == null || !messages.isJsonArray() || messages.getAsJsonArray().isEmpty()
                    || !HttpOutcomes.string(json.get(), "message-count").equals(String.valueOf(messages.getAsJsonArray().size()))) {
                return HttpOutcomes.unreadable();
            }
            return judge(messages.getAsJsonArray());
        });
    }

    /** Reads every part before deciding: one accepted part next to a refused one must not look like "nothing sent". */
    private static SendOutcome judge(JsonArray messages) {
        Set<String> statuses = new TreeSet<>();
        for (JsonElement element : messages) {
            if (!element.isJsonObject()) {
                return HttpOutcomes.unreadable();
            }
            JsonObject message = element.getAsJsonObject();
            String status = HttpOutcomes.string(message, "status");
            if (status.equals("0") && HttpOutcomes.string(message, "message-id").isBlank()) {
                return HttpOutcomes.unreadable();
            }
            statuses.add(status);
        }
        if (statuses.equals(Set.of("0"))) {
            return new SendOutcome(DeliveryStatus.ACCEPTED,
                    "Vonage accepted the message. Delivery to the handset is not confirmed.");
        }
        if (statuses.equals(Set.of("1"))) {
            return new SendOutcome(DeliveryStatus.UNAVAILABLE, "Vonage is throttling requests. Nothing was queued.");
        }
        if (REFUSED.containsAll(statuses)) {
            return new SendOutcome(DeliveryStatus.REJECTED,
                    "Vonage rejected the message (status " + String.join(", ", statuses) + ").");
        }
        if (statuses.contains("0")) {
            return SendOutcome.unconfirmed(Unconfirmed.PARTLY_TAKEN,
                    "Vonage took some parts of the message but not all. Sending again could repeat them.");
        }
        return HttpOutcomes.unknown("Vonage reported a problem that does not say whether the message was queued.");
    }
}
