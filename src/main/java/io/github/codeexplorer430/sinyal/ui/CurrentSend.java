package io.github.codeexplorer430.sinyal.ui;

import io.github.codeexplorer430.sinyal.data.HistoryBook;
import io.github.codeexplorer430.sinyal.data.HistoryEntry;
import io.github.codeexplorer430.sinyal.domain.DeliveryStatus;
import io.github.codeexplorer430.sinyal.domain.SendOutcome;
import io.github.codeexplorer430.sinyal.domain.SendRequest;
import io.github.codeexplorer430.sinyal.domain.Unconfirmed;
import io.github.codeexplorer430.sinyal.provider.SendService;
import io.github.codeexplorer430.sinyal.provider.UnresolvedSends;
import java.time.Clock;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.concurrent.Task;

/**
 * The one send that may be running, and the single history entry it leaves: its result, or "not confirmed" when Sinyal
 * quits before there is one. Used on the FX thread only, so the end of a send and quitting cannot cross.
 */
final class CurrentSend {

    private static final SendOutcome NO_RESULT = SendOutcome.unconfirmed(Unconfirmed.ENDED_EARLY, "The send did not end normally.");

    private final SendService service;
    private final HistoryBook history;
    private final UnresolvedSends unresolved;
    private final Clock clock;
    private final ReadOnlyBooleanWrapper running = new ReadOnlyBooleanWrapper();
    private SendRequest request;
    private Task<SendOutcome> task;
    private SendOutcome last;
    private Consumer<SendOutcome> afterwards = outcome -> { };

    CurrentSend(SendService service, HistoryBook history, UnresolvedSends unresolved, Clock clock) {
        this.service = service;
        this.history = history;
        this.unresolved = unresolved;
        this.clock = clock;
    }

    ReadOnlyBooleanProperty runningProperty() {
        return running.getReadOnlyProperty();
    }

    /** True while a real message may be on its way. */
    boolean isLive() {
        return running.get() && !request.profile().type().isSimulated();
    }

    /**
     * @param onFinished gets the history entry and the outcome, unless Sinyal quits first
     * @throws IllegalStateException when nothing was started; the message can be shown
     */
    void start(SendRequest request, BiConsumer<HistoryEntry, SendOutcome> onFinished) {
        Task<SendOutcome> started = service.submit(request);
        this.request = request;
        this.task = started;
        running.set(true);
        Runnable end = () -> {
            if (task == started) { // not when quitting has recorded it already
                SendOutcome outcome = result();
                onFinished.accept(record(outcome), outcome);
                Consumer<SendOutcome> then = afterwards;
                afterwards = o -> { };
                then.accept(outcome);
            }
        };
        started.setOnSucceeded(e -> end.run());
        started.setOnFailed(e -> end.run());
        started.setOnCancelled(e -> end.run());
    }

    /** Runs once, after the running send has ended and its result is on screen. Not when Sinyal quits before that. */
    void whenDone(Consumer<SendOutcome> next) {
        afterwards = next;
    }

    /** The result of the send that ended last, or null. */
    SendOutcome last() {
        return last;
    }

    /** Quitting, after the service has stopped and before the last write. An answer that was not shown yet still counts. */
    void leave() {
        if (task != null) {
            SendOutcome outcome = task.isDone() ? result() : NO_RESULT;
            // Stopping the service breaks the connection, which the adapter reports as "no answer".
            boolean stopped = outcome.why() == Unconfirmed.NO_ANSWER || outcome.why() == Unconfirmed.ENDED_EARLY;
            record(stopped ? SendOutcome.unconfirmed(Unconfirmed.CLOSED_EARLY, outcome.detail()) : outcome);
        }
    }

    /** JavaFX reports the end a moment before isDone() does, so this asks for the value and does not look at isDone(). */
    private SendOutcome result() {
        try {
            return task.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException | CancellationException e) {
            // no result, and the exception text could echo a URL or a recipient
        }
        return NO_RESULT;
    }

    /** Without the message text or the full number. */
    private HistoryEntry record(SendOutcome outcome) {
        SendRequest sent = request;
        last = outcome;
        task = null;
        request = null;
        running.set(false);
        if (outcome.status() == DeliveryStatus.UNKNOWN && !sent.profile().type().isSimulated()) {
            unresolved.add(sent.recipient().e164(), sent.body());
        }
        return history.record(clock.instant(), sent.profile().alias(), sent.profile().type(),
                sent.recipient().masked(), sent.estimate().segments(), outcome);
    }
}
