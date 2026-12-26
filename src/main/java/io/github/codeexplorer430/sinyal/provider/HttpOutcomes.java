package io.github.codeexplorer430.sinyal.provider;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import io.github.codeexplorer430.sinyal.domain.DeliveryStatus;
import io.github.codeexplorer430.sinyal.domain.SendOutcome;
import io.github.codeexplorer430.sinyal.domain.Unconfirmed;
import io.github.codeexplorer430.sinyal.json.StrictJson;
import io.github.codeexplorer430.sinyal.net.HttpCall;
import io.github.codeexplorer430.sinyal.net.HttpReply;
import io.github.codeexplorer430.sinyal.net.HttpTransport;
import java.io.IOException;
import java.util.Optional;
import java.util.function.Function;

/**
 * Shared, honest mapping from transport results to typed outcomes. Detail text is fixed wording:
 * it never repeats provider text, URLs, recipients or message bodies.
 */
final class HttpOutcomes {

    static final SendOutcome NO_CREDENTIALS = new SendOutcome(DeliveryStatus.UNAVAILABLE,
            "Credentials are missing for this profile. Nothing was sent.");

    private HttpOutcomes() {
    }

    /** Checks everything that can be checked before a credential is looked up. Null means go on. */
    static SendOutcome preflight(ProviderProfile profile, SecretStore secrets) {
        if (!ProviderSchema.validate(profile.type(), profile.settings()).isEmpty()) {
            return new SendOutcome(DeliveryStatus.UNAVAILABLE, "The provider settings are not valid. Nothing was sent.");
        }
        if (!secrets.isOriginTrusted(profile)) {
            return new SendOutcome(DeliveryStatus.UNAVAILABLE, "This server address is not trusted for this session. "
                    + "Open Settings, SMS providers, and trust it. Nothing was sent.");
        }
        return null;
    }

    /** Sends and lets {@code onSuccess} judge 2xx replies; everything else is classified here. */
    static SendOutcome post(HttpTransport transport, HttpCall call, Function<HttpReply, SendOutcome> onSuccess) {
        return post(transport, call, onSuccess, reply -> null);
    }

    /** As above; {@code onOther} may return a provider-specific outcome for a non-2xx reply, or null for the default.
     * It is not asked about 408: a timeout proves nothing, whatever the provider or its options. */
    static SendOutcome post(HttpTransport transport, HttpCall call, Function<HttpReply, SendOutcome> onSuccess,
                            Function<HttpReply, SendOutcome> onOther) {
        HttpReply reply;
        try {
            reply = transport.post(call);
        } catch (HttpTransport.ConnectFailure e) {
            return new SendOutcome(DeliveryStatus.UNAVAILABLE, "Could not connect to the provider. Nothing was sent.");
        } catch (IOException e) {
            return SendOutcome.unconfirmed(Unconfirmed.NO_ANSWER, "The connection failed or timed out after the request was sent.");
        }
        int status = reply.status();
        if (status >= 200 && status < 300) {
            if (reply.truncated()) {
                return unknown("The provider's reply was too large to read safely.");
            }
            return onSuccess.apply(reply);
        }
        if (status == 408) {
            return unknown("The provider reported a timeout (HTTP 408).");
        }
        SendOutcome specific = onOther.apply(reply);
        return specific != null ? specific : usual(status);
    }

    /** What a non-2xx status proves for every provider. */
    static SendOutcome usual(int status) {
        return switch (status) {
            case 401, 403 -> new SendOutcome(DeliveryStatus.REJECTED, "The provider refused the credentials (HTTP "
                    + status + ").");
            case 429 -> new SendOutcome(DeliveryStatus.UNAVAILABLE,
                    "The provider is rate limiting requests (HTTP 429). Nothing was queued. Wait before trying again.");
            default -> status >= 400 && status < 500
                    ? new SendOutcome(DeliveryStatus.REJECTED, "The provider rejected the request (HTTP " + status + ").")
                    : unknown("The provider answered HTTP " + status + ".");
        };
    }

    static SendOutcome unknown(String detail) {
        return SendOutcome.unconfirmed(Unconfirmed.UNCLEAR_ANSWER, detail);
    }

    static SendOutcome unreadable() {
        return unknown("The provider replied, but the reply could not be understood.");
    }

    static Optional<JsonObject> json(String body) {
        try {
            JsonElement root = StrictJson.parse(body);
            return root.isJsonObject() ? Optional.of(root.getAsJsonObject()) : Optional.empty();
        } catch (JsonParseException e) {
            return Optional.empty();
        }
    }

    /** The value when it is a JSON string; numbers, booleans and null count as missing. */
    static String string(JsonObject object, String key) {
        JsonElement element = object.get(key);
        return element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()
                ? element.getAsString() : "";
    }
}
