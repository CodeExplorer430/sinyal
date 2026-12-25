package io.github.codeexplorer430.sinyal.provider;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** The non-secret facts that decide where and how a live send goes, for the confirmation dialog. */
public final class SendSummary {

    private SendSummary() {
    }

    public static List<String> lines(ProviderProfile profile) {
        Map<String, String> s = profile.settings();
        List<String> out = new ArrayList<>();
        String base = s.getOrDefault("baseUrl", "");
        if (!base.isEmpty()) {
            out.add("Server: " + origin(base));
        }
        if (profile.type() == ProviderType.GAMMU) {
            out.add("Command: " + s.getOrDefault("executable", "(not set)"));
        }
        if (!s.getOrDefault("from", "").isEmpty()) {
            boolean test = profile.type() == ProviderType.TWILIO && s.get("from").strip().equals(TwilioGateway.TEST_SENDER);
            out.add("Sender: " + s.get("from") + (test ? " (Twilio's test sender)" : ""));
        }
        if (profile.type() == ProviderType.ANDROID_GATEWAY) {
            String sim = s.getOrDefault("simNumber", "");
            out.add("SIM: " + (sim.isEmpty() ? "device default" : sim));
        }
        if (profile.type() == ProviderType.JASMIN) {
            if (!s.getOrDefault("priority", "").isEmpty()) {
                out.add("Priority: " + s.get("priority"));
            }
            if (!s.getOrDefault("tags", "").isEmpty()) {
                out.add("Routing tags: " + s.get("tags"));
            }
        }
        return out;
    }

    /** Every server of its own that these settings send credentials to, or "" for a vendor with fixed addresses. */
    public static String origins(Map<String, String> settings) {
        return Stream.of("baseUrl", ProviderSchema.REST_URL).map(key -> settings.getOrDefault(key, "").strip())
                .filter(url -> !url.isEmpty()).map(SendSummary::origin).distinct().collect(Collectors.joining(" and "));
    }

    /** Scheme, host and port only: the part a credential is bound to. */
    public static String origin(String url) {
        try {
            URI uri = URI.create(url.strip());
            String port = uri.getPort() < 0 ? "" : ":" + uri.getPort();
            return uri.getScheme() + "://" + uri.getHost() + port;
        } catch (IllegalArgumentException | NullPointerException e) {
            return "(invalid address)";
        }
    }
}
