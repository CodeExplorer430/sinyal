package io.github.codeexplorer430.sinyal.provider;

import io.github.codeexplorer430.sinyal.domain.PhoneNumber;
import io.github.codeexplorer430.sinyal.domain.SegmentEstimator;
import io.github.codeexplorer430.sinyal.domain.SendRequest;
import io.github.codeexplorer430.sinyal.net.JdkHttpTransport;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

/** Sinyal's own connection test and Jasmin adapter against a real Jasmin. Run by test-jasmin-container.sh only. */
public final class JasminProbe {

    private static final JdkHttpTransport HTTP = new JdkHttpTransport();
    private static int failed;

    private JasminProbe() {
    }

    public static void main(String[] args) {
        String http = "http://127.0.0.1:" + args[0];
        String rest = "http://127.0.0.1:" + args[1];
        if (args[2].equals("no-route")) {
            is("right password", "Credentials accepted", test(http, rest, "invented", "notreal1"));
            is("wrong password", "Credentials refused", test(http, rest, "invented", "wrong"));
            is("unknown user", "Credentials refused", test(http, rest, "nobody", "notreal1"));
            is("password of 17 characters", "Credentials refused", test(http, rest, "invented", "12345678901234567"));
            is("password with a colon", "Not tested", test(http, rest, "invented", "with:colon"));
            is("no REST address", "Jasmin answers", test(http, "", "invented", "wrong"));
            is("HTTP API given as REST address", "Unexpected answer", test(http, http, "invented", "notreal1"));
            is("REST API given as HTTP address", "Unexpected answer", test(rest, "", "invented", "notreal1"));
            is("nobody there", "Could not connect", test("http://127.0.0.1:1", "", "invented", "notreal1"));
            is("send without a route", "REJECTED", send(http, "notreal1", "Hello", Map.of()));
        } else {
            is("send", "QUEUED", send(http, "notreal1", "Hello from a test", Map.of()));
            is("send with a wrong password", "REJECTED", send(http, "wrong", "Hello", Map.of()));
            is("send Unicode, priority, tags and sender", "QUEUED", send(http, "notreal1", "Kumusta \uD83D\uDE00 ñ",
                    Map.of("priority", "2", "tags", "1,702", "from", "Sinyal")));
            is("send in two parts", "QUEUED", send(http, "notreal1", "\u20B1".repeat(100), Map.of()));
        }
        System.exit(failed == 0 ? 0 : 1);
    }

    private static ProviderProfile profile(String http, String user, Map<String, String> more) {
        Map<String, String> settings = new HashMap<>(more);
        settings.put("baseUrl", http);
        settings.put("username", user);
        return new ProviderProfile("p-probe", "Probe", ProviderType.JASMIN, settings);
    }

    private static SecretStore store(ProviderProfile profile, String password) {
        SecretStore store = new SecretStore(name -> null);
        store.put(profile.id(), "password", password.toCharArray());
        store.trustOrigin(profile);
        return store;
    }

    private static String test(String http, String rest, String user, String password) {
        ProviderProfile profile = profile(http, user, Map.of("restUrl", rest));
        return new ConnectionTest(HTTP, store(profile, password)).run(profile).title();
    }

    /** An invented number. The caller made sure that this Jasmin has no way to a phone network. */
    private static String send(String http, String password, String text, Map<String, String> more) {
        ProviderProfile profile = profile(http, "invented", more);
        return new JasminGateway(HTTP, store(profile, password)).send(new SendRequest(PhoneNumber.parse("09170000000").value(), text,
                SegmentEstimator.estimate(text), profile, Instant.now())).status().name();
    }

    private static void is(String what, String expected, String actual) {
        boolean ok = expected.equals(actual);
        failed += ok ? 0 : 1;
        System.out.println((ok ? "ok: " : "FAIL: ") + what + ": " + actual + (ok ? "" : ", expected " + expected));
    }
}
