package io.github.codeexplorer430.sinyal.provider;

import com.google.gson.JsonElement;
import io.github.codeexplorer430.sinyal.domain.DeliveryStatus;
import io.github.codeexplorer430.sinyal.domain.SendOutcome;
import io.github.codeexplorer430.sinyal.domain.SendRequest;
import io.github.codeexplorer430.sinyal.net.HttpCall;
import io.github.codeexplorer430.sinyal.net.HttpTransport;
import java.net.URI;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Twilio Messages: POST /2010-04-01/Accounts/{sid}/Messages.json, form encoded, Basic auth.
 * The origin is fixed in code, so credentials can only ever be sent to Twilio.
 * A 201 with a message SID and a status such as queued only means Twilio took the request.
 */
public final class TwilioGateway implements SmsGateway {

    static final URI ORIGIN = URI.create("https://api.twilio.com");
    private static final Pattern MESSAGE_SID = Pattern.compile("(SM|MM)[0-9a-fA-F]{32}");
    private static final Set<String> TAKEN = Set.of("accepted", "scheduled", "queued", "sending", "sent", "delivered");
    private static final Set<String> FAILED = Set.of("failed", "undelivered", "canceled");

    private final HttpTransport transport;
    private final SecretStore secrets;
    private final URI origin;

    public TwilioGateway(HttpTransport transport, SecretStore secrets) {
        this(transport, secrets, ORIGIN);
    }

    /** Fixture constructor: tests point the gateway at a loopback server. */
    TwilioGateway(HttpTransport transport, SecretStore secrets, URI origin) {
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
        var token = secrets.resolve(profile, ProviderSchema.fields(ProviderType.TWILIO).get(2));
        String sid = profile.settings().get("accountSid");
        String from = profile.settings().get("from").strip();
        if (token.isEmpty()) {
            return HttpOutcomes.NO_CREDENTIALS;
        }
        Map<String, String> form = new LinkedHashMap<>();
        form.put("To", request.recipient().e164());
        form.put(ProviderSchema.SERVICE_SID.matcher(from).matches() ? "MessagingServiceSid" : "From", from);
        form.put("Body", request.body());
        HttpCall call = new HttpCall(URI.create(origin + "/2010-04-01/Accounts/" + sid + "/Messages.json"),
                "application/x-www-form-urlencoded", HttpCall.form(form), HttpCall.basic(sid, token.get()),
                Duration.ofSeconds(20));
        return HttpOutcomes.post(transport, call, reply -> {
            var json = HttpOutcomes.json(reply.body());
            if (json.isEmpty() || !MESSAGE_SID.matcher(HttpOutcomes.string(json.get(), "sid")).matches()) {
                return HttpOutcomes.unreadable();
            }
            String status = HttpOutcomes.string(json.get(), "status");
            JsonElement error = json.get().get("error_code");
            if (FAILED.contains(status)) {
                return new SendOutcome(DeliveryStatus.REJECTED, "Twilio reported the message as " + status + ".");
            }
            if (!TAKEN.contains(status) || error != null && !error.isJsonNull()) {
                return HttpOutcomes.unreadable();
            }
            return new SendOutcome(DeliveryStatus.ACCEPTED,
                    "Twilio accepted the request. Delivery to the handset is not confirmed.");
        });
    }
}
