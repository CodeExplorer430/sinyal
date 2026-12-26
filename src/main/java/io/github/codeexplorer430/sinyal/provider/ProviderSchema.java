package io.github.codeexplorer430.sinyal.provider;

import io.github.codeexplorer430.sinyal.net.EndpointPolicy;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * The single description of what each provider needs. Settings screens, validation and
 * gateways all read this, so a field cannot exist in one place and be forgotten in another.
 */
public final class ProviderSchema {

    private static final String TAG_LIST = "[0-9]{1,9}(,[0-9]{1,9}){0,7}";
    /** Twilio's rule for sender names: up to 11 of these characters, not only digits. Sinyal asks for a letter. */
    private static final String SENDER_NAME = "(?=.*[A-Za-z])[A-Za-z0-9 +_&-]{1,11}";
    static final Pattern SERVICE_SID = Pattern.compile("MG[0-9a-fA-F]{32}");
    private static final String URL_MSG = "Use https, or http://127.0.0.1 with a port for this computer.";

    /** Jasmin's second interface. Used by the connection test only (ADR 0021). */
    static final String REST_URL = "restUrl";

    private ProviderSchema() {
    }

    public static List<ProviderField> fields(ProviderType type) {
        return switch (type) {
            case SIMULATOR -> List.of();
            case GAMMU -> List.of(
                    ProviderField.text("executable", "gammu-smsd-inject command",
                            "Command name or full path. Never run through a shell.", "gammu-smsd-inject", true),
                    ProviderField.text("config", "SMSD config file",
                            "Optional path passed with -c. Leave empty for the system default.", "/etc/gammu-smsdrc", false),
                    ProviderField.checked("timeoutSeconds", "Timeout (seconds)", "How long to wait for the command.",
                            "20", true, "([1-9]|[1-5][0-9]|60)", "Use a whole number from 1 to 60."));
            case ANDROID_GATEWAY -> List.of(
                    ProviderField.checked("baseUrl", "Server address",
                            "An https address, with any path prefix. For a phone's plain local server, tunnel it to this "
                                    + "computer first (Help, F1, shows how).", "http://127.0.0.1:8080", true, "https?://\\S+", URL_MSG),
                    ProviderField.text("username", "Username", "Shown in the app's Local Server card.", "", true),
                    ProviderField.secret("password", "Password", "Kept in memory for this session only."),
                    ProviderField.checked("simNumber", "SIM card (optional)",
                            "Empty uses the device's own SIM setting. Otherwise the SIM number, counted from 1, as the "
                                    + "app lists it. Sinyal cannot check that this SIM exists; if the app refuses it, "
                                    + "the send fails and no other SIM is used.", "", false, "[1-3]",
                            "Use 1, 2 or 3, or leave it empty for the device default.").asAdvanced());
            case JASMIN -> List.of(
                    ProviderField.checked("baseUrl", "HTTP API address", "Jasmin's HTTP API, normally port 1401.",
                            "http://127.0.0.1:1401", true, "https?://\\S+", URL_MSG),
                    ProviderField.text("username", "Username", "A Jasmin user with an MT route. Jasmin takes 1 to 16 characters.", "", true),
                    ProviderField.secret("password", "Password", "Kept in memory for this session only. Jasmin takes 1 to 16 characters."),
                    ProviderField.text("from", "Sender (optional)", "Sender address if your route allows one.", "", false),
                    ProviderField.checked(REST_URL, "REST API address (optional)",
                            "Only for \"Test connection\": Jasmin's REST API, normally port 8080, can check the username and "
                                    + "password. Messages never go there.", "http://127.0.0.1:8080", false, "https?://\\S+", URL_MSG),
                    ProviderField.checked("priority", "Priority (optional)",
                            "0 (lowest) to 3. Empty leaves it out. Your server's policy decides what it means.", "", false,
                            "[0-3]", "Use 0, 1, 2 or 3, or leave it empty.").asAdvanced(),
                    ProviderField.checked("tags", "Routing tags (optional)",
                            "Numbers separated by commas, for example 1,702. Tags influence your server's routing and "
                                    + "filter policy. They do not guarantee a route.", "", false, TAG_LIST,
                            "Use up to 8 numbers separated by commas, like 1,702.").asAdvanced(),
                    ProviderField.checked("allowedTags", "Approved tags (optional)",
                            "If your deployment accepts only certain tags, list them here (same format). Sinyal then "
                                    + "refuses any other tag before sending.", "", false, TAG_LIST,
                            "Use up to 8 numbers separated by commas, like 1,702.").asAdvanced());
            case TWILIO -> List.of(
                    ProviderField.checked("accountSid", "Account SID", "Starts with AC and is 34 characters.",
                            "AC00000000000000000000000000000000", true, "AC[0-9a-fA-F]{32}",
                            "An Account SID is AC followed by 32 hex characters."),
                    ProviderField.checked("from", "Sender (number, name or Messaging Service SID)",
                            "One that your Twilio account may use: a number with +, a registered name, a short code, or a Messaging "
                                    + "Service SID starting with MG.", "+15005550006", true,
                            "\\+[1-9]\\d{7,14}|" + SERVICE_SID.pattern() + "|[0-9]{3,7}|" + SENDER_NAME,
                            "Use a number with +, a name of up to 11 letters, digits, spaces or + - _ & with at least one letter, "
                                    + "a short code of 3 to 7 digits, or an MG… Messaging Service SID."),
                    ProviderField.secret("authToken", "Auth Token", "Kept in memory for this session only."));
            case VONAGE -> List.of(
                    ProviderField.checked("apiKey", "API key", "Shown on your Vonage dashboard.", "", true,
                            "[A-Za-z0-9]{4,32}", "An API key is 4-32 letters or digits."),
                    ProviderField.checked("from", "Sender ID", "A number of up to 15 digits, or a registered name of up to 11 letters "
                                    + "and digits.", "", true, "[0-9]{1,15}|[A-Za-z0-9]{1,11}",
                            "Use up to 15 digits, or up to 11 letters and digits. No spaces or +."),
                    ProviderField.secret("apiSecret", "API secret", "Kept in memory for this session only."));
        };
    }

    private static Set<String> tagSet(String value) {
        return value == null || value.isBlank() ? Set.of() : new HashSet<>(List.of(value.strip().split(",")));
    }

    /** Local checks only: shape of values. No network, no credential test. */
    public static List<String> validate(ProviderType type, Map<String, String> settings) {
        return FieldProblem.texts(problems(type, settings));
    }

    /** The same, with the field each one belongs to. */
    public static List<FieldProblem> problems(ProviderType type, Map<String, String> settings) {
        List<FieldProblem> problems = new ArrayList<>();
        for (ProviderField field : fields(type)) {
            if (field.secret()) {
                String env = settings.getOrDefault(field.useEnvKey(), "").strip();
                if (!env.isEmpty() && !env.equals("true")) {
                    problems.add(new FieldProblem(field.key(), field.label() + ": the environment option is not valid."));
                }
                continue;
            }
            String problem = field.validate(settings.get(field.key()));
            if (problem != null) {
                problems.add(new FieldProblem(field.key(), problem));
            }
        }
        if (type == ProviderType.JASMIN) {
            Set<String> approved = tagSet(settings.get("allowedTags"));
            if (!approved.isEmpty() && !approved.containsAll(tagSet(settings.get("tags")))) {
                problems.add(new FieldProblem("tags", "Routing tags: use only tags from your approved list."));
            }
        }
        if (type == ProviderType.ANDROID_GATEWAY || type == ProviderType.JASMIN) {
            String problem = addressProblem(settings);
            if (problem != null) {
                problems.add(new FieldProblem(problem.startsWith("REST API address: ") ? "restUrl" : "baseUrl", problem));
            }
        }
        return problems;
    }

    /** Why one of the addresses in these settings must not get a credential, or null. For types with addresses of their own. */
    public static String addressProblem(Map<String, String> settings) {
        String problem = EndpointPolicy.problem(settings.getOrDefault("baseUrl", ""));
        String rest = settings.getOrDefault(REST_URL, "");
        if (problem == null && !rest.isBlank() && EndpointPolicy.problem(rest) != null) {
            return "REST API address: " + EndpointPolicy.problem(rest);
        }
        return problem;
    }
}
