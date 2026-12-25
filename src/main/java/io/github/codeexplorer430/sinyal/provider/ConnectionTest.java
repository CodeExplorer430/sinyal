package io.github.codeexplorer430.sinyal.provider;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import io.github.codeexplorer430.sinyal.net.HttpCall;
import io.github.codeexplorer430.sinyal.net.HttpReply;
import io.github.codeexplorer430.sinyal.net.HttpTransport;
import java.io.IOException;
import java.net.URI;
import java.time.Duration;
import java.util.Map;

/**
 * One request that shows whether a provider takes the credentials, and that cannot send a message (ADR 0021).
 * This class holds the whole list of such requests. Only {@link SendService} runs it.
 */
public final class ConnectionTest {

    private static final Duration DEADLINE = Duration.ofSeconds(15);

    /** Fixed wording for the screen: never provider text, an address, a balance or a credential. */
    public record Answer(boolean accepted, String title, String detail) {
    }

    private final HttpTransport transport;
    private final SecretStore secrets;
    private final URI twilio;
    private final URI vonage;

    public ConnectionTest(HttpTransport transport, SecretStore secrets) {
        this(transport, secrets, TwilioGateway.ORIGIN, VonageGateway.ORIGIN);
    }

    /** Fixture constructor: tests point the fixed addresses at a loopback server. */
    ConnectionTest(HttpTransport transport, SecretStore secrets, URI twilio, URI vonage) {
        this.transport = transport;
        this.secrets = secrets;
        this.twilio = twilio;
        this.vonage = vonage;
    }

    /** Why a provider of this type has local checks only, or null when its connection can be tested. */
    public static String whyNot(ProviderType type) {
        return switch (type) {
            case TWILIO, VONAGE -> null;
            case ANDROID_GATEWAY -> "Local checks only. Sinyal knows no documented request to this app that proves the "
                    + "username and password without sending a message.";
            case JASMIN -> "Local checks only. Jasmin answers questions about an account only with the password in the address, "
                    + "and Sinyal never puts it there.";
            case GAMMU -> "Local checks only. Sinyal starts a program on this computer, so there is no connection to test.";
            case SIMULATOR -> "The simulator never opens a connection.";
        };
    }

    /** What the operator agrees to before anything is contacted. Only for types that can be tested. */
    public static String question(ProviderProfile profile) {
        String what = switch (profile.type()) {
            case TWILIO -> TwilioGateway.ORIGIN + " and sends your Account SID and Auth Token there. It asks for the account's record";
            case VONAGE -> VonageGateway.ORIGIN + " and sends your API key and API secret there. It asks for the account's balance";
            default -> throw new IllegalArgumentException("This provider has no connection test.");
        };
        return "Sinyal contacts " + what + ", which it does not show or keep. No message is sent. The provider's documentation "
                + "names no cost for this request.";
    }

    /** Contacts the provider once, or nobody when something is missing. Blocks until the answer or the deadline. */
    Answer run(ProviderProfile profile) {
        if (whyNot(profile.type()) != null) {
            return failed("Not tested", whyNot(profile.type()));
        }
        var problems = ProfileCheck.problems(profile, secrets); // address and trust before any credential is read
        if (!problems.isEmpty()) {
            return failed("Not tested", String.join("\n", problems));
        }
        ProviderField field = ProviderSchema.fields(profile.type()).stream().filter(ProviderField::secret).findFirst().orElseThrow();
        var secret = secrets.resolve(profile, field);
        if (secret.isEmpty()) {
            return failed("Not tested", "The credentials are missing. Sinyal contacted nobody.");
        }
        HttpReply reply;
        try {
            reply = exchange(profile, secret.get());
        } catch (HttpTransport.ConnectFailure e) {
            return failed("Could not connect", "Check your network. A proxy can also be in the way, or replace the server's certificate.");
        } catch (IOException e) {
            return failed("No usable answer", "The connection broke or the server took too long. This says nothing about the credentials.");
        }
        return judge(profile, reply);
    }

    private HttpReply exchange(ProviderProfile profile, String secret) throws IOException {
        Map<String, String> s = profile.settings();
        return switch (profile.type()) {
            case TWILIO -> transport.get(new HttpCall(
                    URI.create(twilio + "/2010-04-01/Accounts/" + s.get("accountSid") + ".json"), null, null,
                    HttpCall.basic(s.get("accountSid"), secret), DEADLINE));
            case VONAGE -> transport.get(new HttpCall(URI.create(vonage + "/account/get-balance"), null, null,
                    HttpCall.basic(s.get("apiKey"), secret), DEADLINE));
            default -> throw new IllegalArgumentException("This provider has no connection test.");
        };
    }

    private static Answer judge(ProviderProfile profile, HttpReply reply) {
        ProviderType type = profile.type();
        int status = reply.status();
        if (status == 200) {
            boolean expected = !reply.truncated()
                    && HttpOutcomes.json(reply.body()).filter(json -> isExpected(profile, json)).isPresent();
            return expected ? new Answer(true, "Credentials accepted",
                    "The server answered and accepted the credentials. That does not prove that messages can be sent.")
                    : failed("Unexpected answer", "Something answered, but not the way this provider does. A proxy or a sign-in page of your network can be the reason.");
        }
        if (type == ProviderType.TWILIO && status == 403) {
            return failed("Request refused", "Twilio refused this request (HTTP 403). Test credentials always get this answer here, "
                    + "even when they are right. With other credentials, check the Account SID and the Auth Token.");
        }
        if (status == 401 || status == 403) {
            return failed("Credentials refused", "The server refused the credentials (HTTP " + status + ").");
        }
        if (status == 429) {
            return failed("No usable answer", "The provider is limiting requests (HTTP 429). Wait before you try again.");
        }
        return failed("Unexpected answer", "The server answered HTTP " + status + ". This says nothing about the credentials.");
    }

    /** The one documented sign that this really is the answer that was asked for. */
    private static boolean isExpected(ProviderProfile profile, JsonObject json) {
        return switch (profile.type()) {
            case TWILIO -> HttpOutcomes.string(json, "sid").equalsIgnoreCase(profile.settings().get("accountSid"));
            case VONAGE -> isNumber(json.get("value"));
            default -> false;
        };
    }

    private static boolean isNumber(JsonElement value) {
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber();
    }

    static Answer failed(String title, String detail) {
        return new Answer(false, title, detail);
    }
}
