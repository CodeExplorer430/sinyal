package io.github.codeexplorer430.sinyal.net;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javax.net.ServerSocketFactory;
import javax.net.ssl.SSLContext;

/** Scripted HTTP/1.1 fixture bound to 127.0.0.1 only. One scripted reply per connection, in order. */
public final class LoopbackServer implements AutoCloseable {

    /** One captured request. */
    public record Captured(String requestLine, String headers, String body) {
        public String header(String name) {
            for (String line : headers.split("\r\n")) {
                if (line.toLowerCase().startsWith(name.toLowerCase() + ":")) {
                    return line.substring(name.length() + 1).strip();
                }
            }
            return null;
        }
    }

    /** What to do with the next connection. */
    public record Reply(int status, String contentType, String body, boolean disconnect, long delayMillis,
                        int firstBytes, long restAfterMillis) {

        private static final long NEVER = -1;
        private static final long HANG_UP = -2;

        private Reply(int status, String contentType, String body, boolean disconnect, long delayMillis) {
            this(status, contentType, body, disconnect, delayMillis, Integer.MAX_VALUE, 0);
        }

        /** Headers and the first bytes at once, the rest only after {@code millis}. */
        public static Reply trickle(int status, String body, int firstBytes, long millis) {
            return new Reply(status, "application/json", body, false, 0, firstBytes, millis);
        }

        /** Headers and the first bytes at once, then silence with the connection held open. */
        public static Reply stall(int status, String body, int firstBytes) {
            return trickle(status, body, firstBytes, NEVER);
        }

        /** Announces the whole body, sends part of it, then hangs up. */
        public static Reply partial(int status, String body, int firstBytes) {
            return trickle(status, body, firstBytes, HANG_UP);
        }

        public static Reply json(int status, String body) {
            return new Reply(status, "application/json", body, false, 0);
        }

        public static Reply text(int status, String body) {
            return new Reply(status, "text/plain", body, false, 0);
        }

        public static Reply hangUp() {
            return new Reply(0, "", "", true, 0);
        }

        public static Reply slow(long millis) {
            return new Reply(200, "text/plain", "late", false, millis);
        }
    }

    private final ServerSocket server;
    private final List<Reply> script = new ArrayList<>();
    private final List<Captured> captured = new CopyOnWriteArrayList<>();
    private final Thread thread;
    private final String scheme;
    private final CountDownLatch replyStarted = new CountDownLatch(1);
    private final CountDownLatch clientGone = new CountDownLatch(1);
    private int next;

    public LoopbackServer(Reply... replies) throws IOException {
        this(null, replies);
    }

    /** @param tls null for plain http, otherwise the server side of an https fixture */
    public LoopbackServer(SSLContext tls, Reply... replies) throws IOException {
        ServerSocketFactory factory = tls == null ? ServerSocketFactory.getDefault() : tls.getServerSocketFactory();
        scheme = tls == null ? "http" : "https";
        server = factory.createServerSocket(0, 5, InetAddress.getLoopbackAddress());
        script.addAll(List.of(replies));
        thread = new Thread(this::serve, "loopback-fixture");
        thread.setDaemon(true);
        thread.start();
    }

    public String baseUrl() {
        return scheme + "://127.0.0.1:" + server.getLocalPort();
    }

    public int port() {
        return server.getLocalPort();
    }

    /** True once the first bytes of a reply are on the wire. */
    public boolean awaitReplyStarted() throws InterruptedException {
        return replyStarted.await(10, TimeUnit.SECONDS);
    }

    /** True once the client closed a connection whose reply was still being held back. */
    public boolean awaitClientGone() throws InterruptedException {
        return clientGone.await(10, TimeUnit.SECONDS);
    }

    public List<Captured> requests() {
        return captured;
    }

    public Captured only() {
        if (captured.size() != 1) {
            throw new AssertionError("expected exactly one request, got " + captured.size());
        }
        return captured.get(0);
    }

    private void serve() {
        while (!server.isClosed()) {
            try (Socket socket = server.accept()) {
                socket.setSoTimeout(5000);
                Captured request = read(socket.getInputStream());
                captured.add(request);
                Reply reply = next < script.size() ? script.get(next++) : Reply.text(500, "no script");
                if (reply.delayMillis() > 0) {
                    Thread.sleep(reply.delayMillis());
                }
                if (reply.disconnect()) {
                    continue; // close without answering
                }
                byte[] body = reply.body().getBytes(StandardCharsets.UTF_8);
                OutputStream out = socket.getOutputStream();
                out.write(("HTTP/1.1 " + reply.status() + " X\r\nContent-Type: " + reply.contentType()
                        + "\r\nContent-Length: " + body.length + "\r\nConnection: close\r\n\r\n")
                        .getBytes(StandardCharsets.UTF_8));
                int first = Math.min(reply.firstBytes(), body.length);
                out.write(body, 0, first);
                out.flush();
                replyStarted.countDown();
                if (first < body.length && reply.restAfterMillis() != Reply.HANG_UP && clientStays(socket, reply)) {
                    out.write(body, first, body.length - first);
                    out.flush();
                }
            } catch (IOException | InterruptedException e) {
                if (server.isClosed()) {
                    return;
                }
            }
        }
    }

    /** Holds the rest of a reply back. False when the client gave up first. */
    private boolean clientStays(Socket socket, Reply reply) throws IOException {
        socket.setSoTimeout(reply.restAfterMillis() == Reply.NEVER ? 0 : (int) reply.restAfterMillis());
        try {
            if (socket.getInputStream().read() >= 0) {
                return true;
            }
        } catch (SocketTimeoutException e) {
            return true;
        } catch (IOException e) {
            // reset by the client: gone, like an orderly close
        }
        clientGone.countDown();
        return false;
    }

    private static Captured read(InputStream in) throws IOException {
        ByteArrayOutputStream head = new ByteArrayOutputStream();
        int match = 0;
        while (match < 4) {
            int b = in.read();
            if (b < 0) {
                break;
            }
            head.write(b);
            match = (b == (match % 2 == 0 ? '\r' : '\n')) ? match + 1 : (b == '\r' ? 1 : 0);
        }
        String text = head.toString(StandardCharsets.UTF_8);
        int firstBreak = text.indexOf("\r\n");
        String line = firstBreak < 0 ? text : text.substring(0, firstBreak);
        String headers = firstBreak < 0 ? "" : text.substring(firstBreak + 2);
        int length = 0;
        for (String h : headers.split("\r\n")) {
            if (h.toLowerCase().startsWith("content-length:")) {
                length = Integer.parseInt(h.substring(15).strip());
            }
        }
        String body = new String(in.readNBytes(length), StandardCharsets.UTF_8);
        return new Captured(line, headers, body);
    }

    @Override
    public void close() throws IOException {
        server.close();
    }
}
