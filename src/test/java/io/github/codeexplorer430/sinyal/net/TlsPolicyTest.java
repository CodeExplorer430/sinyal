package io.github.codeexplorer430.sinyal.net;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** Tripwire: nothing in the app may weaken certificate or host-name checking. */
class TlsPolicyTest {

    private static final List<String> FORBIDDEN = List.of("TrustManager", "HostnameVerifier", "SSLContext",
            "SSLParameters", "setDefaultSSLSocketFactory", "disableHostnameVerification", "followRedirects(",
            "Redirect.ALWAYS", "Redirect.NORMAL");

    @Test
    void mainSourcesNeverReplaceTlsVerificationOrFollowRedirects() throws IOException {
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            for (Path file : files.filter(f -> f.toString().endsWith(".java")).toList()) {
                String text = Files.readString(file);
                for (String token : FORBIDDEN) {
                    if (text.contains(token) && !(token.equals("followRedirects(") && text.contains("Redirect.NEVER"))) {
                        throw new AssertionError(file + " uses " + token);
                    }
                }
            }
        }
        assertTrue(Files.readString(Path.of("src/main/java/io/github/codeexplorer430/sinyal/net/JdkHttpTransport.java"))
                .contains("Redirect.NEVER"), "redirects stay off");
    }
}
