package io.github.codeexplorer430.sinyal.net;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.codeexplorer430.sinyal.net.LoopbackServer.Reply;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.time.Duration;
import java.util.List;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * SIN-01 over real TLS on loopback: a trusted certificate works, everything else fails before the
 * request is written. Keys are made by this JDK's keytool at test time and never leave the temp folder.
 */
class TlsHandshakeTest {

    private static final char[] PASS = "fixture-only".toCharArray();

    @TempDir static Path dir;
    private static SSLContext original;
    private static SSLContext rightHost;
    private static SSLContext wrongHost;

    @BeforeAll
    static void keys() throws Exception {
        original = SSLContext.getDefault();
        rightHost = context("right", "ip:127.0.0.1");
        wrongHost = context("wrong", "dns:other.example");
    }

    @AfterAll
    static void restore() {
        SSLContext.setDefault(original);
    }

    /** One self-signed EC key; the same store serves as the server's identity and the client's trust. */
    private static SSLContext context(String name, String san) throws Exception {
        Path store = dir.resolve(name + ".p12");
        Process keytool = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "keytool").toString(),
                "-genkeypair", "-alias", name, "-keyalg", "EC", "-groupname", "secp256r1", "-dname", "CN=fixture",
                "-ext", "san=" + san, "-validity", "2", "-storetype", "PKCS12", "-keystore", store.toString(),
                "-storepass", new String(PASS)).redirectErrorStream(true).start();
        String output = new String(keytool.getInputStream().readAllBytes());
        assertEquals(0, keytool.waitFor(), output);
        KeyStore keys = KeyStore.getInstance("PKCS12");
        try (InputStream in = Files.newInputStream(store)) {
            keys.load(in, PASS);
        }
        KeyManagerFactory identity = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        identity.init(keys, PASS);
        KeyStore anchors = KeyStore.getInstance("PKCS12");
        anchors.load(null, null);
        anchors.setCertificateEntry(name, keys.getCertificate(name));
        TrustManagerFactory trust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        trust.init(anchors);
        SSLContext context = SSLContext.getInstance("TLS");
        context.init(identity.getKeyManagers(), trust.getTrustManagers(), null);
        return context;
    }

    private static HttpReply post(SSLContext client, LoopbackServer server) throws IOException {
        SSLContext.setDefault(client);
        return new JdkHttpTransport().post(new HttpCall(URI.create(server.baseUrl() + "/x"), "text/plain", new byte[] {1},
                HttpCall.basic("u", "synthetic"), Duration.ofSeconds(10)));
    }

    @Test
    void aTrustedCertificateForTheRightHostWorks() throws IOException {
        try (LoopbackServer server = new LoopbackServer(rightHost, Reply.text(200, "ok"))) {
            assertEquals("ok", post(rightHost, server).body());
        }
    }

    @Test
    void untrustedAndWrongHostCertificatesFailBeforeAnythingIsSent() throws IOException {
        for (List<SSLContext> pair : List.of(List.of(original, rightHost), List.of(wrongHost, wrongHost))) {
            try (LoopbackServer server = new LoopbackServer(pair.get(1), Reply.text(200, "ok"))) {
                assertInstanceOf(HttpTransport.ConnectFailure.class, assertThrows(IOException.class, () -> post(pair.get(0), server)));
                assertTrue(server.requests().stream().allMatch(r -> r.requestLine().isEmpty()), "no request, no credentials");
            }
        }
    }

    @Test
    void aRedirectToPlainHttpIsNotFollowed() throws IOException {
        try (LoopbackServer server = new LoopbackServer(rightHost, Reply.text(307, ""))) {
            assertEquals(307, post(rightHost, server).status());
            assertEquals(1, server.requests().size());
        }
    }
}
