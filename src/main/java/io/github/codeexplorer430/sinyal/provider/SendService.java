package io.github.codeexplorer430.sinyal.provider;

import io.github.codeexplorer430.sinyal.domain.DeliveryStatus;
import io.github.codeexplorer430.sinyal.domain.SendOutcome;
import io.github.codeexplorer430.sinyal.domain.SendRequest;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import javafx.concurrent.Task;

/**
 * Runs sends off the FX thread: one thread, one send at a time, no retries and no
 * failover. A second request while one is running is refused, not queued.
 */
public final class SendService implements AutoCloseable {

    private final ProviderRegistry registry;
    private final ExecutorService executor = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "sinyal-send");
        thread.setDaemon(true);
        return thread;
    });
    private final AtomicBoolean inFlight = new AtomicBoolean();
    private final LiveMode liveMode;

    public SendService(ProviderRegistry registry) {
        this(registry, new LiveMode());
    }

    public SendService(ProviderRegistry registry, LiveMode liveMode) {
        this.registry = registry;
        this.liveMode = liveMode;
    }

    public boolean isBusy() {
        return inFlight.get();
    }

    /** Starts a send in the background. Throws if one is already running. */
    public Task<SendOutcome> submit(SendRequest request) {
        acquire();
        Task<SendOutcome> task = new Task<>() {
            @Override
            protected SendOutcome call() {
                return dispatch(request);
            }
        };
        try {
            executor.execute(() -> {
                try {
                    task.run();
                } finally {
                    inFlight.set(false);
                }
            });
        } catch (RejectedExecutionException e) {
            inFlight.set(false);
            throw new IllegalStateException("Sinyal is closing.", e);
        }
        return task;
    }

    /** Blocking variant on the caller's thread; same single-flight rule. */
    public SendOutcome sendNow(SendRequest request) {
        acquire();
        try {
            return dispatch(request);
        } finally {
            inFlight.set(false);
        }
    }

    private void acquire() {
        if (!inFlight.compareAndSet(false, true)) {
            throw new IllegalStateException("A send is already in progress.");
        }
    }

    private SendOutcome dispatch(SendRequest request) {
        var type = request.profile().type();
        String refusal = liveMode.admit(request);
        if (refusal != null) {
            return new SendOutcome(DeliveryStatus.UNAVAILABLE, refusal);
        }
        var gateway = registry.gateway(type);
        if (gateway.isEmpty()) {
            return new SendOutcome(DeliveryStatus.UNAVAILABLE, registry.availability(type).reason());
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
