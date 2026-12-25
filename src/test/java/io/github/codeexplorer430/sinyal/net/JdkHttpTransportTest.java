package io.github.codeexplorer430.sinyal.net;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.codeexplorer430.sinyal.net.LoopbackServer.Reply;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.URI;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class JdkHttpTransportTest {

    private static HttpCall call(String url, Duration timeout) {
        return new HttpCall(URI.create(url + "/x"), "text/plain", "hello".getBytes(), HttpCall.basic("u", "p"), timeout);
    }

    @Test
    void postsBodyAndAuthorizationAndReadsReply() throws IOException {
        try (LoopbackServer server = new LoopbackServer(Reply.text(202, "ok"))) {
            HttpReply reply = new JdkHttpTransport().post(call(server.baseUrl(), Duration.ofSeconds(5)));
            assertEquals(202, reply.status());
            assertEquals("ok", reply.body());
            assertEquals("POST /x HTTP/1.1", server.only().requestLine());
            assertEquals("hello", server.only().body());
            assertTrue(server.only().header("Authorization").startsWith("Basic "));
        }
    }

    @Test
    void getSendsTheAuthorizationAndNoBody() throws IOException {
        try (LoopbackServer server = new LoopbackServer(Reply.json(200, "{}"))) {
            HttpCall call = new HttpCall(URI.create(server.baseUrl() + "/x"), null, null, HttpCall.basic("u", "p"), Duration.ofSeconds(5));
            assertEquals("{}", new JdkHttpTransport().get(call).body());
            assertEquals("GET /x HTTP/1.1", server.only().requestLine());
            assertEquals(HttpCall.basic("u", "p"), server.only().header("Authorization"));
            assertEquals("", server.only().body());
            assertEquals(null, server.only().header("Content-Type"));
        }
    }

    /** TEST-13. The limit itself is read, not waited for: a host that never answers cannot be faked on loopback everywhere. */
    @Test
    void connectingHasALimitOfItsOwnBelowEveryProvidersDeadline() {
        assertEquals(Duration.ofSeconds(10), new JdkHttpTransport().client.connectTimeout().orElseThrow());
    }

    @Test
    void redirectsAreNotFollowed() throws IOException {
        try (LoopbackServer server = new LoopbackServer(Reply.text(302, ""))) {
            assertEquals(302, new JdkHttpTransport().post(call(server.baseUrl(), Duration.ofSeconds(5))).status());
            assertEquals(1, server.requests().size());
        }
    }

    @Test
    void oversizedBodiesAreCutAndFlagged() throws IOException {
        try (LoopbackServer server = new LoopbackServer(Reply.text(200, "x".repeat(HttpCall.MAX_RESPONSE_BYTES + 500)))) {
            HttpReply reply = new JdkHttpTransport().post(call(server.baseUrl(), Duration.ofSeconds(5)));
            assertTrue(reply.truncated());
            assertEquals(HttpCall.MAX_RESPONSE_BYTES, reply.body().length());
        }
    }

    @Test
    void hangUpAfterSendIsNotAConnectFailure() throws IOException {
        try (LoopbackServer server = new LoopbackServer(Reply.hangUp())) {
            IOException e = assertThrows(IOException.class,
                    () -> new JdkHttpTransport().post(call(server.baseUrl(), Duration.ofSeconds(5))));
            assertFalse(e instanceof HttpTransport.ConnectFailure);
            assertEquals(1, server.requests().size());
        }
    }

    @Test
    void slowReplyHitsTheDeadlineAndIsAmbiguous() throws IOException {
        try (LoopbackServer server = new LoopbackServer(Reply.slow(3000))) {
            IOException e = assertThrows(IOException.class,
                    () -> new JdkHttpTransport().post(call(server.baseUrl(), Duration.ofMillis(500))));
            assertFalse(e instanceof HttpTransport.ConnectFailure);
        }
    }

    // ---- SIN-02: one deadline for the whole exchange, body included
    private static final Duration BUDGET = Duration.ofMillis(500);

    private static IOException failsWithinTheBudget(LoopbackServer server) {
        long start = System.nanoTime();
        IOException e = assertTimeoutPreemptively(Duration.ofSeconds(8), () -> assertThrows(IOException.class,
                () -> new JdkHttpTransport().post(call(server.baseUrl(), BUDGET))));
        long millis = (System.nanoTime() - start) / 1_000_000;
        assertTrue(millis < 1400, "gave up after " + millis + " ms, budget 500 ms");
        assertFalse(e instanceof HttpTransport.ConnectFailure, "the request had been sent");
        assertEquals(1, server.requests().size(), "no retry");
        return e;
    }

    @Test
    void theDeadlineCoversABodyThatTricklesIn() throws Exception {
        try (LoopbackServer server = new LoopbackServer(Reply.trickle(200, "{}", 1, 1600))) {
            failsWithinTheBudget(server);
            assertTrue(server.awaitClientGone(), "the connection is closed, not left running");
        }
    }

    @Test
    void theDeadlineCoversABodyThatNeverFinishes() throws Exception {
        try (LoopbackServer server = new LoopbackServer(Reply.stall(200, "{\"id\":\"x\"}", 3))) {
            failsWithinTheBudget(server);
            assertTrue(server.awaitClientGone(), "the connection is closed, not left running");
        }
    }

    @Test
    void aBodyCutShortIsAmbiguousNotAReply() throws IOException {
        try (LoopbackServer server = new LoopbackServer(Reply.partial(200, "{\"id\":\"x\"}", 3))) {
            IOException e = assertThrows(IOException.class,
                    () -> new JdkHttpTransport().post(call(server.baseUrl(), Duration.ofSeconds(5))));
            assertFalse(e instanceof HttpTransport.ConnectFailure);
            assertEquals(1, server.requests().size());
        }
    }

    @Test
    void anOversizedBodyIsCutWithoutWaitingForTheRest() throws Exception {
        String big = "x".repeat(HttpCall.MAX_RESPONSE_BYTES + 5000);
        try (LoopbackServer server = new LoopbackServer(Reply.stall(200, big, HttpCall.MAX_RESPONSE_BYTES + 100))) {
            HttpReply reply = assertTimeoutPreemptively(Duration.ofSeconds(8),
                    () -> new JdkHttpTransport().post(call(server.baseUrl(), Duration.ofSeconds(5))));
            assertTrue(reply.truncated());
            assertTrue(server.awaitClientGone(), "the rest is refused");
        }
    }

    @Test
    void interruptingACallCancelsItAndStaysAmbiguous() throws Exception {
        try (LoopbackServer server = new LoopbackServer(Reply.stall(200, "{}", 1))) {
            AtomicReference<IOException> seen = new AtomicReference<>();
            AtomicBoolean flagged = new AtomicBoolean();
            Thread caller = new Thread(() -> {
                try {
                    new JdkHttpTransport().post(call(server.baseUrl(), Duration.ofSeconds(30)));
                } catch (IOException e) {
                    seen.set(e);
                    flagged.set(Thread.currentThread().isInterrupted());
                }
            });
            caller.start();
            assertTrue(server.awaitReplyStarted());
            caller.interrupt();
            caller.join(5000);
            assertFalse(caller.isAlive());
            assertFalse(seen.get() == null || seen.get() instanceof HttpTransport.ConnectFailure);
            assertTrue(flagged.get(), "the interrupt flag is kept");
            assertTrue(server.awaitClientGone());
        }
    }

    @Test
    void closedPortIsAConnectFailure() throws IOException {
        int port;
        try (ServerSocket s = new ServerSocket(0, 1, java.net.InetAddress.getLoopbackAddress())) {
            port = s.getLocalPort();
        }
        assertInstanceOf(HttpTransport.ConnectFailure.class, assertThrows(IOException.class,
                () -> new JdkHttpTransport().post(call("http://127.0.0.1:" + port, Duration.ofSeconds(3)))));
    }

    @Test
    void callsNeverPrintCredentials() {
        String text = call("http://127.0.0.1:9", Duration.ofSeconds(1)).toString();
        assertFalse(text.contains("Basic"));
        assertFalse(text.contains("hello"));
    }
}
