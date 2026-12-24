import com.sun.net.httpserver.HttpsConfigurator;
import com.sun.net.httpserver.HttpsServer;
import io.github.codeexplorer430.sinyal.net.HttpCall;
import io.github.codeexplorer430.sinyal.net.JdkHttpTransport;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.time.Duration;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;

/** Two halves of scripts/check-image-tls.sh: a loopback HTTPS fixture (full JDK) and Sinyal's own transport (image runtime). */
final class ImageTlsProbe {

    /** Args: key store, password, file that receives the port. Runs until killed. */
    static final class Server {
        public static void main(String[] args) throws Exception {
            KeyStore keys = KeyStore.getInstance("PKCS12");
            try (InputStream in = Files.newInputStream(Path.of(args[0]))) {
                keys.load(in, args[1].toCharArray());
            }
            KeyManagerFactory managers = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
            managers.init(keys, args[1].toCharArray());
            SSLContext tls = SSLContext.getInstance("TLS");
            tls.init(managers.getKeyManagers(), null, null);
            HttpsServer server = HttpsServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
            server.setHttpsConfigurator(new HttpsConfigurator(tls));
            server.createContext("/", exchange -> {
                exchange.getRequestBody().readAllBytes();
                byte[] body = "fixture".getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
                exchange.close();
            });
            server.start();
            Files.writeString(Path.of(args[2]), String.valueOf(server.getAddress().getPort()));
        }
    }

    /** Args: port. Prints the runtime it runs on and either the reply or the kind of failure. */
    static final class Client {
        public static void main(String[] args) {
            System.out.println("runtime: " + System.getProperty("java.home"));
            System.out.println("jdk.crypto.ec: " + ModuleLayer.boot().findModule("jdk.crypto.ec").isPresent());
            try {
                var reply = new JdkHttpTransport().post(new HttpCall(URI.create("https://localhost:" + args[0] + "/"),
                        "text/plain", "synthetic".getBytes(StandardCharsets.UTF_8), null, Duration.ofSeconds(10)));
                System.out.println("result: " + reply.status());
            } catch (Exception e) {
                System.out.println("result: " + e.getClass().getSimpleName());
            }
        }
    }
}
