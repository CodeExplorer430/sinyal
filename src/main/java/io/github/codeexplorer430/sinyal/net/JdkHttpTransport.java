package io.github.codeexplorer430.sinyal.net;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.ConnectException;
import java.net.http.HttpClient;
import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.cert.CertificateException;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Flow;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/** JDK HttpClient: no redirects, default TLS validation, one deadline for the whole exchange, bounded response body. */
public final class JdkHttpTransport implements HttpTransport {

    private final HttpClient client = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NEVER)
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    public JdkHttpTransport() {
        // stateless besides the client
    }

    @Override
    public HttpReply post(HttpCall call) throws IOException {
        return exchange(call, HttpRequest.newBuilder(call.uri())
                .header("Content-Type", call.contentType())
                .POST(HttpRequest.BodyPublishers.ofByteArray(call.body())));
    }

    @Override
    public HttpReply get(HttpCall call) throws IOException {
        return exchange(call, HttpRequest.newBuilder(call.uri()).GET());
    }

    private HttpReply exchange(HttpCall call, HttpRequest.Builder builder) throws IOException {
        builder.header("Accept", "application/json, text/plain");
        if (call.authorization() != null) {
            builder.header("Authorization", call.authorization());
        }
        BoundedBody body = new BoundedBody();
        // HttpRequest.timeout() stops at the headers, so the deadline is kept here, over the body as well.
        CompletableFuture<HttpResponse<byte[]>> exchange = client.sendAsync(builder.build(), info -> body);
        try {
            HttpResponse<byte[]> response = exchange.get(call.timeout().toMillis(), TimeUnit.MILLISECONDS);
            byte[] data = response.body();
            int length = Math.min(data.length, HttpCall.MAX_RESPONSE_BYTES);
            return new HttpReply(response.statusCode(), new String(data, 0, length, StandardCharsets.UTF_8),
                    data.length > length);
        } catch (TimeoutException e) {
            throw new IOException("The provider did not finish answering in time.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted while waiting for the provider.");
        } catch (ExecutionException e) {
            throw neverSent(e.getCause()) ? new ConnectFailure("Could not connect.")
                    : new IOException("The connection failed.");
        } finally {
            exchange.cancel(true); // no effect once the exchange is complete
            body.cancel();
        }
    }

    /** True when no connection was made, or this side refused the server's certificate during the handshake. */
    private static boolean neverSent(Throwable failure) {
        for (Throwable t = failure; t != null; t = t.getCause()) {
            if (t instanceof HttpConnectTimeoutException || t instanceof ConnectException || t instanceof CertificateException) {
                return true;
            }
        }
        return false;
    }

    /** Keeps at most one byte more than the cap, then refuses the rest. */
    private static final class BoundedBody implements HttpResponse.BodySubscriber<byte[]> {

        private final CompletableFuture<byte[]> result = new CompletableFuture<>();
        private final ByteArrayOutputStream data = new ByteArrayOutputStream();
        private Flow.Subscription subscription;
        private boolean cancelled;

        @Override
        public CompletionStage<byte[]> getBody() {
            return result;
        }

        @Override
        public synchronized void onSubscribe(Flow.Subscription s) {
            subscription = s;
            if (cancelled) {
                s.cancel();
            } else {
                s.request(Long.MAX_VALUE);
            }
        }

        @Override
        public void onNext(List<ByteBuffer> items) {
            for (ByteBuffer item : items) {
                byte[] bytes = new byte[Math.min(item.remaining(), HttpCall.MAX_RESPONSE_BYTES + 1 - data.size())];
                item.get(bytes);
                data.writeBytes(bytes);
            }
            if (data.size() > HttpCall.MAX_RESPONSE_BYTES) {
                result.complete(data.toByteArray());
                cancel();
            }
        }

        @Override
        public void onError(Throwable failure) {
            result.completeExceptionally(failure);
        }

        @Override
        public void onComplete() {
            result.complete(data.toByteArray());
        }

        synchronized void cancel() {
            cancelled = true;
            if (subscription != null) {
                subscription.cancel();
            }
        }
    }
}
