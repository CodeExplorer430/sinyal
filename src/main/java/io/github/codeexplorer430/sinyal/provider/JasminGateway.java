package io.github.codeexplorer430.sinyal.provider;

import io.github.codeexplorer430.sinyal.domain.DeliveryStatus;
import io.github.codeexplorer430.sinyal.domain.Encoding;
import io.github.codeexplorer430.sinyal.domain.SendOutcome;
import io.github.codeexplorer430.sinyal.domain.SendRequest;
import io.github.codeexplorer430.sinyal.net.EndpointPolicy;
import io.github.codeexplorer430.sinyal.net.HttpCall;
import io.github.codeexplorer430.sinyal.net.HttpTransport;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Jasmin HTTP API: POST {base}/send, form encoded (credentials in the body, never the URL).
 * Success text is {@code Success "<message-id>"} and only means the message was queued in Jasmin.
 */
public final class JasminGateway implements SmsGateway {

    private static final Pattern SUCCESS =
            Pattern.compile("Success \"[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}\"");
    private static final Pattern ERROR = Pattern.compile("Error \"[^\\r\\n]*\"");

    private final HttpTransport transport;
    private final SecretStore secrets;

    public JasminGateway(HttpTransport transport, SecretStore secrets) {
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
        var password = secrets.resolve(profile, ProviderSchema.fields(ProviderType.JASMIN).get(2));
        if (password.isEmpty()) {
            return HttpOutcomes.NO_CREDENTIALS;
        }
        URI base = EndpointPolicy.parse(profile.settings().get("baseUrl")); // passed preflight
        Map<String, String> form = new LinkedHashMap<>();
        form.put("username", profile.settings().get("username"));
        form.put("password", password.get());
        form.put("to", request.recipient().e164());
        String from = profile.settings().getOrDefault("from", "").strip();
        if (!from.isEmpty()) {
            form.put("from", from);
        }
        for (String option : new String[] {"priority", "tags"}) {
            String value = profile.settings().getOrDefault(option, "").strip();
            if (!value.isEmpty()) {
                form.put(option, value);
            }
        }
        if (request.estimate().encoding() == Encoding.UNICODE) {
            form.put("coding", "8");
            form.put("hex-content", HexFormat.of().formatHex(request.body().getBytes(StandardCharsets.UTF_16BE)));
        } else {
            form.put("content", request.body());
        }
        HttpCall call = new HttpCall(URI.create(base + "/send"), "application/x-www-form-urlencoded",
                HttpCall.form(form), null, Duration.ofSeconds(15));
        return HttpOutcomes.post(transport, call, reply -> {
            String text = reply.body().strip();
            if (SUCCESS.matcher(text).matches()) {
                return new SendOutcome(DeliveryStatus.QUEUED,
                        "Jasmin queued the message. It has not been confirmed as sent or delivered.");
            }
            if (ERROR.matcher(text).matches()) {
                return new SendOutcome(DeliveryStatus.REJECTED, "Jasmin rejected the message.");
            }
            return HttpOutcomes.unreadable();
        }, reply -> switch (reply.status()) {
            case 403 -> new SendOutcome(DeliveryStatus.REJECTED, "Jasmin refused the request (HTTP 403). It does so for a wrong "
                    + "username or password, a rate limit, or a balance that is too low.");
            case 412 -> new SendOutcome(DeliveryStatus.REJECTED, "Jasmin refused the request (HTTP 412). No route fits this message, "
                    + "or its connector is not connected. Priority and tags only influence your server's policy.");
            default -> null;
        });
    }
}
