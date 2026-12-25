package io.github.codeexplorer430.sinyal.storage;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;

/**
 * Writes files on one background thread so a slow disk never blocks the screen. Per file only the
 * newest job waits (a snapshot taken when it was queued): an older pending write is dropped, and a
 * delete replaces a pending save, so nothing queued earlier can bring back a record the operator
 * has since removed. Jobs for one file always run in the order they were queued.
 */
public final class OrderedWriter implements AutoCloseable {

    private interface Action {
        void run() throws IOException;
    }

    private record Job(Path file, Action action, List<Runnable> onSuccess, Consumer<IOException> onFailure) {

        /** The newer job also settles what the one it replaces was asked to do, so both are told. */
        Job replacing(Job older) {
            if (older == null || older.onSuccess.isEmpty()) {
                return this;
            }
            List<Runnable> both = new ArrayList<>(older.onSuccess);
            both.addAll(onSuccess);
            return new Job(file, action, both, onFailure);
        }
    }

    private final Map<Path, Job> pending = new LinkedHashMap<>();
    /** The latest job of each file that failed. It leaves as soon as a newer one for that file is queued or running. */
    private final Map<Path, Job> failed = new LinkedHashMap<>();
    private final Consumer<Runnable> callbackExecutor;
    private final Thread worker;
    private Job running;
    private boolean closed;

    /**
     * @param callbackExecutor where callbacks run (the FX thread in the app, direct in tests)
     * @param onStopped runs once on the writer thread after its last write; the app releases the folder lock
     *     here, so no write of ours can follow the handover to another process, however slow the disk is
     */
    public OrderedWriter(Consumer<Runnable> callbackExecutor, Runnable onStopped) {
        this.callbackExecutor = callbackExecutor;
        this.worker = new Thread(() -> {
            try {
                loop();
            } finally {
                onStopped.run();
            }
        }, "sinyal-writer");
        worker.setDaemon(true);
        worker.start();
    }

    void save(JsonFileStore store, com.google.gson.JsonObject snapshot, List<Runnable> onSuccess, Consumer<IOException> onFailure) {
        enqueue(new Job(store.file(), () -> store.save(snapshot), onSuccess, onFailure));
    }

    void delete(JsonFileStore store, Runnable onSuccess, Consumer<IOException> onFailure) {
        enqueue(new Job(store.file(), store::delete, List.of(onSuccess), onFailure));
    }

    private synchronized void enqueue(Job job) {
        if (closed) {
            callbackExecutor.accept(() -> job.onFailure().accept(new IOException("Sinyal is closing.")));
            return;
        }
        // Re-queue at the end; the replaced job never runs. A file has a failed or a waiting job, never both.
        Job failedBefore = failed.remove(job.file());
        Job replaced = pending.remove(job.file());
        pending.put(job.file(), job.replacing(failedBefore).replacing(replaced));
        notifyAll();
    }

    private void loop() {
        while (true) {
            Job job;
            synchronized (this) {
                while (pending.isEmpty() && !closed) {
                    try {
                        wait();
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        return;
                    }
                }
                if (pending.isEmpty()) {
                    return;
                }
                var first = pending.entrySet().iterator().next();
                job = first.getValue();
                pending.remove(first.getKey());
                running = job;
            }
            boolean done = false;
            try {
                job.action().run();
                done = true;
                job.onSuccess().forEach(callbackExecutor);
            } catch (IOException | RuntimeException e) {
                IOException failure = e instanceof IOException io ? io : new IOException("Write failed.");
                callbackExecutor.accept(() -> job.onFailure().accept(failure));
            } finally {
                synchronized (this) {
                    running = null;
                    if (!done && pending.computeIfPresent(job.file(), (f, newer) -> newer.replacing(job)) == null) {
                        failed.put(job.file(), job);
                    }
                    notifyAll();
                }
            }
        }
    }

    /** Waits until everything queued so far has been written. @return false on timeout */
    public synchronized boolean flush(Duration timeout) {
        long deadline = System.nanoTime() + timeout.toNanos();
        while (!pending.isEmpty() || running != null) {
            long left = deadline - System.nanoTime();
            if (left <= 0) {
                return false;
            }
            try {
                wait(Math.max(1, left / 1_000_000));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        return true;
    }

    /** Tries failed jobs once more, waits, and names the files whose latest change is still not on disk. */
    public synchronized List<String> unsaved(Duration timeout) {
        pending.putAll(failed);
        failed.clear();
        notifyAll();
        flush(timeout);
        Set<Path> files = new TreeSet<>(failed.keySet());
        files.addAll(pending.keySet());
        if (running != null) {
            files.add(running.file());
        }
        return files.stream().map(f -> f.getFileName().toString()).toList();
    }

    /**
     * Drains (up to two seconds), then stops. What is still queued after that is dropped and reported; a
     * write already running finishes on its own thread, which then runs {@code onStopped}.
     */
    @Override
    public void close() {
        flush(Duration.ofSeconds(2));
        List<Job> lost;
        synchronized (this) {
            closed = true;
            lost = new ArrayList<>(pending.values());
            pending.clear();
            notifyAll();
        }
        for (Job job : lost) {
            callbackExecutor.accept(() -> job.onFailure().accept(new IOException("Not written before closing.")));
        }
        try {
            worker.join(500);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
