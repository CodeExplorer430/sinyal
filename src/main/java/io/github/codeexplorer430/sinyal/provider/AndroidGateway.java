package io.github.codeexplorer430.sinyal.provider;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import io.github.codeexplorer430.sinyal.domain.DeliveryStatus;
import io.github.codeexplorer430.sinyal.domain.SendOutcome;
import io.github.codeexplorer430.sinyal.domain.SendRequest;
import io.github.codeexplorer430.sinyal.net.EndpointPolicy;
import io.github.codeexplorer430.sinyal.net.HttpCall;
import io.github.codeexplorer430.sinyal.net.HttpTransport;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashSet;
import java.util.Set;

/**
 * SMS Gateway for Android (local, cloud or private server): POST {base}/messages with Basic auth.
 * A 202 means the phone or server accepted it for later sending, not that it was sent or delivered.
 */
public final class AndroidGateway implements SmsGateway {

    /** Documented message states (published API schema 1.80.4). "Cancelling" is undecided, so it is in neither set. */
    private static final Set<String> TAKEN = Set.of("Pending", "Processed", "Sent", "Delivered");
    private static final Set<String> REFUSED = Set.of("Failed", "Cancelled");

    private final HttpTransport transport;
    private final SecretStore secrets;

    public AndroidGateway(HttpTransport transport, SecretStore secrets) {
        this.transport = transport;
        this.secrets = secrets;
    }

    @Override
    public SendOutcome send(SendRequest request) {
        var profile = request.profile();
        SendOutcome refusal = HttpOutcomes.preflight(profile, secrets);
        if (refusal != null) {
            return refusal;
        }
        var password = secrets.resolve(profile, ProviderSchema.fields(ProviderType.ANDROID_GATEWAY).get(2));
        if (password.isEmpty()) {
            return HttpOutcomes.NO_CREDENTIALS;
        }
        URI base = EndpointPolicy.parse(profile.settings().get("baseUrl")); // passed preflight
        JsonObject text = new JsonObject();
        text.addProperty("text", request.body());
        JsonArray numbers = new JsonArray();
        numbers.add(request.recipient().e164());
        JsonObject payload = new JsonObject();
        payload.add("textMessage", text);
        payload.add("phoneNumbers", numbers);
        String sim = profile.settings().getOrDefault("simNumber", "");
        if (!sim.isEmpty()) {
            payload.addProperty("simNumber", Integer.parseInt(sim)); // validated above; empty means device default
        }
        HttpCall call = new HttpCall(URI.create(base + "/messages"), "application/json",
                payload.toString().getBytes(StandardCharsets.UTF_8), HttpCall.basic(profile.settings().get("username"), password.get()),
                Duration.ofSeconds(15));
        return HttpOutcomes.post(transport, call, reply -> {
            var json = HttpOutcomes.json(reply.body());
            String id = json.map(j -> HttpOutcomes.string(j, "id")).orElse("");
            if (id.isBlank() || id.length() > 36) {
                return HttpOutcomes.unreadable();
            }
            Set<String> states = states(json.get());
            if (REFUSED.containsAll(states)) {
                return new SendOutcome(DeliveryStatus.REJECTED, "The gateway reported that the message failed or was cancelled.");
            }
            if (!TAKEN.containsAll(states)) {
                return HttpOutcomes.unreadable();
            }
            return new SendOutcome(DeliveryStatus.ACCEPTED,
                    "The gateway accepted the message for sending. Delivery is not confirmed."
                            + (sim.isEmpty() ? "" : " Acceptance does not prove that SIM " + sim + " exists."));
        }, reply -> {
            int status = reply.status();
            return sim.isEmpty() || status < 400 || status >= 500 || status == 401 || status == 403 || status == 429 ? null
                    : new SendOutcome(DeliveryStatus.REJECTED, "The gateway rejected the request (HTTP " + status
                            + "). SIM " + sim + " was selected; Sinyal does not switch to another SIM.");
        });
    }

    /** Every state the reply reports, for the message and its recipients. "" stands for a missing or odd one. */
    private static Set<String> states(JsonObject reply) {
        Set<String> found = new HashSet<>(Set.of(HttpOutcomes.string(reply, "state")));
        JsonElement recipients = reply.get("recipients");
        if (recipients != null && recipients.isJsonArray()) {
            for (JsonElement r : recipients.getAsJsonArray()) {
                found.add(r.isJsonObject() ? HttpOutcomes.string(r.getAsJsonObject(), "state") : "");
            }
        } else if (recipients != null) {
            found.add("");
        }
        return found;
    }
}
