package io.github.codeexplorer430.sinyal.provider;

import io.github.codeexplorer430.sinyal.domain.DeliveryStatus;
import io.github.codeexplorer430.sinyal.domain.SendOutcome;
import io.github.codeexplorer430.sinyal.domain.SendRequest;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import javafx.concurrent.Task;

/**
 * Runs sends off the FX thread: one thread, one send at a time, no retries and no
 * failover. A second request while one is running is refused, not queued. A connection test
 * takes the same single place, so it never runs beside a send.
 */
public final class SendService implements AutoCloseable {

    private final ProviderRegistry registry;
    private final ExecutorService executor = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "sinyal-send");
        thread.setDaemon(true);
        return thread;
    });
    private static final String SENDING = "A send is already in progress.";
    private static final String TESTING = "A connection test is running. Nothing was sent. Try again in a moment.";
    /** Null, or what to say to a second request. */
    private final AtomicReference<String> inFlight = new AtomicReference<>();
    private final LiveMode liveMode;

    public SendService(ProviderRegistry registry) {
        this(registry, new LiveMode());
    }

    public SendService(ProviderRegistry registry, LiveMode liveMode) {
        this.registry = registry;
        this.liveMode = liveMode;
    }

    public boolean isBusy() {
        return inFlight.get() != null;
    }

    /** Starts a send in the background. Throws if one is already running. */
    public Task<SendOutcome> submit(SendRequest request) {
        return start(SENDING, () -> dispatch(request));
    }

    /** Asks the provider once whether it takes the credentials. Never sends, arms or saves anything. Throws if something is running. */
    public Task<ConnectionTest.Answer> testConnection(ProviderProfile profile) {
        return start(TESTING, () -> {
            try {
                return registry.connectionTest().map(test -> test.run(profile))
                        .orElseGet(() -> ConnectionTest.failed("Not tested", "This is a simulation-only build. It contacts no provider."));
            } catch (RuntimeException e) { // its text could echo an address
                return ConnectionTest.failed("Not tested", "The test did not end normally. This says nothing about the credentials.");
            }
        });
    }

    private <T> Task<T> start(String what, Supplier<T> work) {
        acquire(what);
        Task<T> task = new Task<>() {
            @Override
            protected T call() {
                return work.get();
            }
        };
        try {
            executor.execute(() -> {
                try {
                    task.run();
                } finally {
                    inFlight.set(null);
                }
            });
        } catch (RejectedExecutionException e) {
            inFlight.set(null);
            throw new IllegalStateException("Sinyal is closing.", e);
        }
        return task;
    }

    /** Blocking variant on the caller's thread; same single-flight rule. */
    public SendOutcome sendNow(SendRequest request) {
        acquire(SENDING);
        try {
            return dispatch(request);
        } finally {
            inFlight.set(null);
        }
    }

    private void acquire(String what) {
        String running = inFlight.compareAndExchange(null, what);
        if (running != null) {
            throw new IllegalStateException(running);
        }
    }

    private SendOutcome dispatch(SendRequest request) {
        var type = request.profile().type();
        String refusal = liveMode.admit(request);
        if (refusal != null) {
            return SendOutcome.refused(refusal);
        }
        var gateway = registry.gateway(type);
        if (gateway.isEmpty()) {
            return SendOutcome.refused(registry.availability(type).reason());
        }
        try {
            SendOutcome outcome = gateway.get().send(request);
            return outcome != null ? outcome : unknown();
        } catch (RuntimeException e) {
            // Exception text could echo a URL or recipient, so it is not surfaced.
            return unknown();
        }
    }

    private static SendOutcome unknown() {
        return new SendOutcome(DeliveryStatus.UNKNOWN,
                "The provider call failed. The request may or may not have been sent.");
    }

    @Override
    public void close() {
        executor.shutdownNow();
        try {
            executor.awaitTermination(2, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
